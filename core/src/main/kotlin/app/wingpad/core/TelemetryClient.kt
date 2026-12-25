package app.wingpad.core

import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import io.grpc.okhttp.OkHttpChannelBuilder
import io.grpc.stub.ClientCallStreamObserver
import io.grpc.stub.ClientResponseObserver
import io.grpc.stub.MetadataUtils
import io.grpc.stub.StreamObserver
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import sc.game.telemetry.v1.Api.ListTriggerableActionsRequest
import sc.game.telemetry.v1.Api.ListTriggerableActionsResponse
import sc.game.telemetry.v1.Api.TelemetryStreamRequest
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Api.TriggerGameActionRequest
import sc.game.telemetry.v1.Api.TriggerGameActionResponse
import sc.game.telemetry.v1.Api.TriggerGameActionStatus
import sc.game.telemetry.v1.GameTelemetryServiceGrpc
import sc.game.telemetry.v1.GameTelemetryServiceGrpc.GameTelemetryServiceStub
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Timing of the connection. The tests shorten it. */
data class LinkTiming(
    val callTimeoutMs: Long = 5_000,
    val staleAfterMs: Long = STALE_AFTER_MS,
    /** Silence after which the client asks the game whether it is still there. */
    val probeAfterMs: Long = 10_000,
    val tickMs: Long = 500,
    val backoff: (Int) -> Long = { backoffMillis(it) },
)

/** Talks to the telemetry service of a running game over gRPC. */
class TelemetryClient(
    private val endpoint: Endpoint,
    private val passphrase: Passphrase?,
    private val timing: LinkTiming = LinkTiming(),
) : GameLink {
    private val mutableState = MutableStateFlow<LinkState>(LinkState.Offline())
    private val mutableTelemetry = MutableStateFlow<Telemetry?>(null)
    private val mutableActions = MutableStateFlow<List<GameAction>?>(null)
    private val retry = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var live: GameTelemetryServiceStub? = null

    @Volatile
    private var lastMessageAt = 0L

    @Volatile
    private var lastFreshAt = 0L

    override val state: StateFlow<LinkState> = mutableState.asStateFlow()
    override val telemetry: StateFlow<Telemetry?> = mutableTelemetry.asStateFlow()
    override val actions: StateFlow<List<GameAction>?> = mutableActions.asStateFlow()

    override fun retryNow() {
        retry.trySend(Unit)
    }

    override suspend fun run() {
        var attempt = 0
        while (true) {
            mutableState.value = LinkState.Connecting
            val startedAt = now()
            val end = try {
                session()
                Status.OK
            } catch (error: StatusException) {
                error.status
            } catch (error: StatusRuntimeException) {
                error.status
            } finally {
                live = null
                mutableTelemetry.value = null
                mutableActions.value = null
            }
            if (end.code == Status.Code.UNAUTHENTICATED) {
                // Another try with the same passphrase would only trip the game's rate limit.
                mutableState.value = LinkState.BadPassphrase
                return
            }
            val wasOnline = mutableState.value is LinkState.Online
            // Before the state changes: whoever sees it may ask for a retry at once.
            while (retry.tryReceive().isSuccess) Unit
            mutableState.value = LinkState.Offline(offlineReason(end, wasOnline))
            if (wasOnline && now() - startedAt >= 1_000) attempt = 0
            val asked = withTimeoutOrNull(timing.backoff(attempt)) { retry.receive() } != null
            attempt = if (asked) 0 else attempt + 1
        }
    }

    override suspend fun trigger(action: String, holdMs: Int?): TriggerResult {
        val stub = live ?: return TriggerResult.NOT_CONNECTED
        val request = TriggerGameActionRequest.newBuilder().setActionName(action)
        if (holdMs != null && holdMs > 0) request.holdMs = holdMs
        val response: TriggerGameActionResponse = try {
            unary { observer -> stub.withTimeout().triggerGameAction(request.build(), observer) }
        } catch (error: StatusRuntimeException) {
            return when (error.status.code) {
                Status.Code.UNAUTHENTICATED -> TriggerResult.BAD_PASSPHRASE
                Status.Code.DEADLINE_EXCEEDED -> TriggerResult.NO_ANSWER
                Status.Code.UNAVAILABLE -> TriggerResult.NOT_CONNECTED
                Status.Code.RESOURCE_EXHAUSTED -> TriggerResult.RATE_LIMITED
                else -> TriggerResult.FAILED
            }
        }
        return when (response.status) {
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK -> TriggerResult.OK
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_UNKNOWN_ACTION -> TriggerResult.UNKNOWN_ACTION
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE -> TriggerResult.MAP_INACTIVE
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED -> TriggerResult.RATE_LIMITED
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED -> TriggerResult.HOLD_NOT_ALLOWED
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_FILTERED -> TriggerResult.FILTERED
            else -> TriggerResult.FAILED
        }
    }

    private suspend fun session() {
        val channel = openChannel(endpoint)
        try {
            val stub = GameTelemetryServiceGrpc.newStub(channel).authorized()
            mutableActions.value = try {
                listActions(stub)
            } catch (error: StatusRuntimeException) {
                // Telemetry works without actions, so only a dead or refusing game ends the session.
                if (error.status.code in SESSION_ENDING) throw error
                emptyList()
            }
            live = stub
            lastMessageAt = now()
            lastFreshAt = now()
            mutableState.value = LinkState.Online()
            coroutineScope {
                val watchdog = launch { watch(stub) }
                stream(stub)
                watchdog.cancel()
            }
        } finally {
            channel.shutdownNow()
        }
    }

    private fun GameTelemetryServiceStub.authorized(): GameTelemetryServiceStub {
        val secret = passphrase?.secret ?: return this
        val headers = Metadata().apply { put(AUTHORIZATION, "Bearer $secret") }
        return withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    private fun GameTelemetryServiceStub.withTimeout(): GameTelemetryServiceStub =
        withDeadlineAfter(timing.callTimeoutMs, TimeUnit.MILLISECONDS)

    private suspend fun listActions(stub: GameTelemetryServiceStub): List<GameAction> {
        val response: ListTriggerableActionsResponse = unary { observer ->
            stub.withTimeout().listTriggerableActions(ListTriggerableActionsRequest.getDefaultInstance(), observer)
        }
        return response.actionsList.map { GameAction(it.actionName, it.holdable) }
    }

    /** Marks old values and ends the session when the computer has silently gone away. */
    private suspend fun watch(stub: GameTelemetryServiceStub) {
        while (true) {
            delay(timing.tickMs)
            mutableState.value = LinkState.Online(stale = now() - lastFreshAt >= timing.staleAfterMs)
            if (now() - lastMessageAt < timing.probeAfterMs) continue
            try {
                mutableActions.value = listActions(stub)
            } catch (error: StatusRuntimeException) {
                if (error.status.code in SESSION_ENDING) throw error
            }
            lastMessageAt = now()
        }
    }

    /** Suspends until the stream ends. Frames are handled on the call's own thread, in order. */
    private suspend fun stream(stub: GameTelemetryServiceStub) = suspendCancellableCoroutine { waiter ->
        val reducer = TelemetryReducer()
        var sequence: Long? = null
        stub.telemetryStream(
            TelemetryStreamRequest.getDefaultInstance(),
            object : CancellableObserver<TelemetryStreamRequest, TelemetryStreamResponse>(waiter) {
                override fun onNext(value: TelemetryStreamResponse) {
                    lastMessageAt = now()
                    if (value.header.sequence != sequence) {
                        sequence = value.header.sequence
                        lastFreshAt = lastMessageAt
                    }
                    val next = reducer.absorb(value)
                    if (waiter.isActive) mutableTelemetry.value = next
                }

                override fun onCompleted() {
                    if (waiter.isActive) waiter.resume(Unit)
                }
            },
        )
    }

    private fun offlineReason(end: Status, wasOnline: Boolean): OfflineReason? = when (end.code) {
        Status.Code.OK -> null
        Status.Code.UNAVAILABLE -> when {
            wasOnline -> OfflineReason.STREAM_LOST
            end.lacksPassphrase() -> OfflineReason.NO_PASSPHRASE_YET
            else -> OfflineReason.UNREACHABLE
        }
        Status.Code.DEADLINE_EXCEEDED -> if (wasOnline) OfflineReason.STREAM_LOST else OfflineReason.NO_ANSWER
        Status.Code.UNIMPLEMENTED -> OfflineReason.NOT_THE_GAME
        else -> if (wasOnline) OfflineReason.STREAM_LOST else OfflineReason.NO_ANSWER
    }

    private fun now(): Long = System.nanoTime() / 1_000_000

    private companion object {
        val AUTHORIZATION: Metadata.Key<String> = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)
        val SESSION_ENDING = setOf(
            Status.Code.UNAUTHENTICATED,
            Status.Code.UNAVAILABLE,
            Status.Code.DEADLINE_EXCEEDED,
            Status.Code.RESOURCE_EXHAUSTED,
        )
    }
}

private const val MAX_MESSAGE_BYTES = 1024 * 1024

private fun openChannel(endpoint: Endpoint): ManagedChannel = OkHttpChannelBuilder.forAddress(endpoint.host, endpoint.port)
    .usePlaintext()
    .maxInboundMessageSize(MAX_MESSAGE_BYTES)
    // The game is on the local network; a system wide web proxy must not see this traffic.
    .proxyDetector { null }
    .build()

/** The game has no passphrase yet. Without a cause the answer came from the game itself, not from the network. */
private fun Status.lacksPassphrase(): Boolean = code == Status.Code.UNAVAILABLE && cause == null &&
    description?.contains("passphrase", ignoreCase = true) == true

/** Calls the service without a passphrase and tells from the refusal whether it is the game. */
internal suspend fun answersLikeTheGame(endpoint: Endpoint, timeoutMs: Long = 2_000): Boolean {
    val channel = openChannel(endpoint)
    return try {
        val stub = GameTelemetryServiceGrpc.newStub(channel).withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS)
        unary { observer -> stub.listTriggerableActions(ListTriggerableActionsRequest.getDefaultInstance(), observer) }
        true
    } catch (error: StatusRuntimeException) {
        error.status.code == Status.Code.UNAUTHENTICATED || error.status.code == Status.Code.RESOURCE_EXHAUSTED ||
            error.status.lacksPassphrase()
    } finally {
        channel.shutdownNow()
    }
}

/** Cancels the call when the waiting coroutine is cancelled and passes errors on. */
private abstract class CancellableObserver<Req, Resp>(
    private val waiter: CancellableContinuation<*>,
) : ClientResponseObserver<Req, Resp> {
    override fun beforeStart(requestStream: ClientCallStreamObserver<Req>) {
        waiter.invokeOnCancellation { requestStream.cancel("no longer needed", null) }
    }

    override fun onError(error: Throwable) {
        if (waiter.isActive) waiter.resumeWithException(Status.fromThrowable(error).asRuntimeException())
    }
}

private suspend fun <Resp> unary(call: (StreamObserver<Resp>) -> Unit): Resp = suspendCancellableCoroutine { waiter ->
    call(
        object : CancellableObserver<Any, Resp>(waiter) {
            private var result: Resp? = null

            override fun onNext(value: Resp) {
                result = value
            }

            override fun onCompleted() {
                val value = result
                if (!waiter.isActive) return
                if (value != null) {
                    waiter.resume(value)
                } else {
                    waiter.resumeWithException(Status.INTERNAL.withDescription("empty answer").asRuntimeException())
                }
            }
        },
    )
}
