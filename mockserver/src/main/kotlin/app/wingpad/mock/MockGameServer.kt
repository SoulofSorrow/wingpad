package app.wingpad.mock

import app.wingpad.core.DemoGame
import io.grpc.InsecureServerCredentials
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerCall
import io.grpc.ServerCallHandler
import io.grpc.ServerInterceptor
import io.grpc.Status
import io.grpc.okhttp.OkHttpServerBuilder
import io.grpc.stub.ServerCallStreamObserver
import io.grpc.stub.StreamObserver
import sc.game.telemetry.v1.Api.ListTriggerableActionsRequest
import sc.game.telemetry.v1.Api.ListTriggerableActionsResponse
import sc.game.telemetry.v1.Api.TelemetryStreamRequest
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Api.TriggerGameActionRequest
import sc.game.telemetry.v1.Api.TriggerGameActionResponse
import sc.game.telemetry.v1.Api.TriggerGameActionStatus
import sc.game.telemetry.v1.Api.TriggerableAction
import sc.game.telemetry.v1.GameTelemetryServiceGrpc
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A stand-in for the game's telemetry service. The public fields let tests provoke failures. */
class MockGameServer(
    host: InetAddress = InetAddress.getLoopbackAddress(),
    port: Int = 0,
    private val passphrase: String?,
    private val intervalMs: Long = 50,
) : AutoCloseable {
    private val game = DemoGame()
    private val startedAt = System.nanoTime()
    private val timer = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "mock-frames").apply { isDaemon = true } }
    private val streams = CopyOnWriteArrayList<ServerCallStreamObserver<TelemetryStreamResponse>>()
    private val workers = Executors.newCachedThreadPool { task -> Thread(task, "mock-calls").apply { isDaemon = true } }

    /** Names and hold times of all actions received, in order. */
    val presses = CopyOnWriteArrayList<Pair<String, Int?>>()

    /** While true, open streams stay silent. */
    @Volatile
    var frozen = false

    /** While true, no call is answered, as if the computer had vanished from the network. */
    @Volatile
    var mute = false

    /** When set, `ListTriggerableActions` fails with this status. */
    @Volatile
    var listFailure: Status? = null

    /** When set, `TriggerGameAction` fails with this status. */
    @Volatile
    var triggerFailure: Status? = null

    /** When set, `TriggerGameAction` answers with this instead of asking the game. */
    @Volatile
    var triggerAnswer: TriggerGameActionStatus? = null

    /** Number of calls refused because of the passphrase. */
    @Volatile
    var refused = 0
        private set

    /** Number of clients that receive frames. */
    val openStreams: Int get() = streams.size

    private val server: Server = OkHttpServerBuilder
        .forPort(InetSocketAddress(host, port), InsecureServerCredentials.create())
        .executor(workers)
        .intercept(PassphraseCheck())
        .addService(Service())
        .build()
        .start()

    val port: Int get() = server.port

    init {
        timer.scheduleAtFixedRate(::sendFrame, 0, intervalMs, TimeUnit.MILLISECONDS)
    }

    /** Ends every open stream with [status], as the game does when the passphrase is regenerated. */
    fun endStreams(status: Status) {
        for (stream in streams) {
            streams.remove(stream)
            synchronized(stream) { stream.onError(status.asRuntimeException()) }
        }
    }

    fun awaitTermination() = server.awaitTermination()

    override fun close() {
        timer.shutdownNow()
        server.shutdownNow()
        workers.shutdownNow()
    }

    private fun elapsedMs(): Long = (System.nanoTime() - startedAt) / 1_000_000

    private fun sendFrame() {
        if (frozen || mute || streams.isEmpty()) return
        val frame = game.frame(elapsedMs())
        for (stream in streams) {
            try {
                synchronized(stream) { if (stream.isCancelled) streams.remove(stream) else if (stream.isReady) stream.onNext(frame) }
            } catch (error: RuntimeException) {
                // The client went away between the check and the write.
                streams.remove(stream)
            }
        }
    }

    private inner class PassphraseCheck : ServerInterceptor {
        private val key = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)

        override fun <Q, R> interceptCall(call: ServerCall<Q, R>, headers: Metadata, next: ServerCallHandler<Q, R>): ServerCall.Listener<Q> {
            if (passphrase == null || headers[key] == "Bearer $passphrase") return next.startCall(call, headers)
            refused++
            call.close(Status.UNAUTHENTICATED.withDescription("wrong or missing passphrase"), Metadata())
            return object : ServerCall.Listener<Q>() {}
        }
    }

    private inner class Service : GameTelemetryServiceGrpc.GameTelemetryServiceImplBase() {
        override fun telemetryStream(request: TelemetryStreamRequest, observer: StreamObserver<TelemetryStreamResponse>) {
            val stream = observer as ServerCallStreamObserver<TelemetryStreamResponse>
            stream.setOnCancelHandler { streams.remove(stream) }
            streams.add(stream)
        }

        override fun listTriggerableActions(request: ListTriggerableActionsRequest, observer: StreamObserver<ListTriggerableActionsResponse>) {
            if (mute) return
            listFailure?.let { return observer.onError(it.asRuntimeException()) }
            val response = ListTriggerableActionsResponse.newBuilder()
            game.actions.forEach { response.addActions(TriggerableAction.newBuilder().setActionName(it.name).setHoldable(it.holdable)) }
            observer.onNext(response.build())
            observer.onCompleted()
        }

        override fun triggerGameAction(request: TriggerGameActionRequest, observer: StreamObserver<TriggerGameActionResponse>) {
            if (mute) return
            val hold = if (request.hasHoldMs()) request.holdMs else null
            presses.add(request.actionName to hold)
            triggerFailure?.let { return observer.onError(it.asRuntimeException()) }
            val status = triggerAnswer ?: game.trigger(request.actionName, hold, elapsedMs())
            observer.onNext(TriggerGameActionResponse.newBuilder().setStatus(status).build())
            observer.onCompleted()
        }
    }
}
