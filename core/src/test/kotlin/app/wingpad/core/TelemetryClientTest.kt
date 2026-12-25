package app.wingpad.core

import app.wingpad.mock.MockGameServer
import io.grpc.Status
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

/** Runs the real client against the mock game over a real socket. */
class TelemetryClientTest {
    private val quick = LinkTiming(callTimeoutMs = 500, staleAfterMs = 300, probeAfterMs = 600, tickMs = 50, backoff = { 50 })

    private fun client(port: Int, passphrase: String? = "secret", timing: LinkTiming = quick) = TelemetryClient(
        Endpoint("127.0.0.1", port),
        (Passphrase.parse(passphrase.orEmpty()) as Parsed.Ok).value,
        timing,
    )

    private fun scenario(server: MockGameServer, client: TelemetryClient = client(server.port), body: suspend CoroutineScope.() -> Unit) =
        runBlocking(Dispatchers.Default) {
            server.use {
                val job = launch { client.run() }
                try {
                    withTimeout(10_000) { body() }
                } finally {
                    job.cancelAndJoin()
                }
            }
        }

    @Test
    fun `connects, streams and triggers`() {
        val server = MockGameServer(passphrase = "secret")
        val client = client(server.port)
        scenario(server, client) {
            client.telemetry.first { it?.ship?.name == "Demo Pathfinder" && it.contract?.title == "Demo cargo run" }
            assertEquals(193, client.actions.value?.size)
            assertEquals(TriggerResult.OK, client.trigger("v_toggle_landing_system"))
            client.telemetry.filterNotNull().first { it.toggles["v_toggle_landing_system"] == true }
            assertEquals(TriggerResult.OK, client.trigger("v_invoke_ping", 1_500))
            assertEquals(listOf("v_toggle_landing_system" to null, "v_invoke_ping" to 1_500), server.presses.toList())
            assertEquals(TriggerResult.HOLD_NOT_ALLOWED, client.trigger("v_lights", 500))
            assertEquals(TriggerResult.UNKNOWN_ACTION, client.trigger("nonsense"))
        }
        assertNull(client.telemetry.value)
        assertEquals(TriggerResult.NOT_CONNECTED, runBlocking { client.trigger("v_lights") })
    }

    @Test
    fun `a wrong passphrase is tried only once`() {
        val server = MockGameServer(passphrase = "other")
        val client = client(server.port)
        scenario(server, client) {
            client.state.first { it == LinkState.BadPassphrase }
            delay(300)
            assertEquals(1, server.refused)
        }
    }

    @Test
    fun `a regenerated passphrase stops the client`() {
        val server = MockGameServer(passphrase = "secret")
        val client = client(server.port)
        scenario(server, client) {
            client.telemetry.filterNotNull().first()
            server.endStreams(Status.UNAUTHENTICATED)
            client.state.first { it == LinkState.BadPassphrase }
            assertNull(client.telemetry.value)
        }
    }

    @Test
    fun `reconnects after the stream breaks`() {
        val server = MockGameServer(passphrase = "secret")
        val client = client(server.port)
        scenario(server, client) {
            client.telemetry.filterNotNull().first()
            server.endStreams(Status.INTERNAL)
            client.state.first { it is LinkState.Offline }
            client.telemetry.filterNotNull().first()
        }
    }

    @Test
    fun `silence is stale but a living game is not dropped`() {
        val server = MockGameServer(passphrase = "secret")
        val client = client(server.port)
        scenario(server, client) {
            client.telemetry.filterNotNull().first()
            server.frozen = true
            client.state.first { it == LinkState.Online(stale = true) }
            delay(1_500)
            assertEquals(LinkState.Online(stale = true), client.state.value)
            server.frozen = false
            client.state.first { it == LinkState.Online(stale = false) }
        }
    }

    @Test
    fun `a vanished computer is noticed`() {
        val server = MockGameServer(passphrase = "secret")
        val client = client(server.port, timing = quick.copy(backoff = { 60_000 }))
        scenario(server, client) {
            client.telemetry.filterNotNull().first()
            server.mute = true
            assertEquals(LinkState.Offline(OfflineReason.STREAM_LOST), client.state.first { it is LinkState.Offline })
            server.mute = false
            client.retryNow()
            client.telemetry.filterNotNull().first()
        }
    }

    @Test
    fun `telemetry works when actions are switched off`() {
        val server = MockGameServer(passphrase = "secret").apply { listFailure = Status.PERMISSION_DENIED }
        val client = client(server.port)
        scenario(server, client) {
            client.telemetry.filterNotNull().first()
            assertEquals(emptyList<GameAction>(), client.actions.value)
        }
    }

    @Test
    fun `a closed port is reported as unreachable`() = runBlocking(Dispatchers.Default) {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val client = client(port)
        val job = launch { client.run() }
        withTimeout(5_000) {
            assertEquals(LinkState.Offline(OfflineReason.UNREACHABLE), client.state.first { (it as? LinkState.Offline)?.reason != null })
        }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
