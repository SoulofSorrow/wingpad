package app.wingpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Types

class TechTest {
    private val healthy = Tech(
        fps = 75f, mainThreadMs = 9f, renderThreadMs = 7f, gpuMs = 13f, vramUsedMb = 8_000, vramBudgetMb = 11_000,
        network = Network(35f, 0f, 1_000_000, 100_000), server = GameServer(29f, 40f, 0), shard = "EU 1",
    )

    @Test
    fun `the cause of trouble is named`() {
        assertEquals(emptyList<Trouble>(), healthy.troubles())
        assertEquals(listOf(Trouble.SERVER), healthy.copy(server = GameServer(8f, 300f, 9)).troubles())
        assertEquals(listOf(Trouble.PACKET_LOSS, Trouble.PING), healthy.copy(network = Network(220f, 4f, 0, 0)).troubles())
        assertEquals(listOf(Trouble.GPU), healthy.copy(fps = 25f, gpuMs = 38f).troubles())
        assertEquals(listOf(Trouble.CPU), healthy.copy(fps = 25f, mainThreadMs = 38f).troubles())
        assertEquals(listOf(Trouble.CPU), healthy.copy(fps = 25f, gpuMs = null).troubles())
        assertEquals(listOf(Trouble.VRAM), healthy.copy(vramUsedMb = 12_000).troubles())
        assertEquals(emptyList<Trouble>(), healthy.copy(fps = 0f, network = null, server = null, vramUsedMb = null).troubles())
    }

    @Test
    fun `statistics are read and absent parts stay absent`() {
        fun read(game: Types.GameFrame.Builder) = TelemetryReducer().absorb(TelemetryStreamResponse.newBuilder().setGame(game).build()).tech
        assertNull(read(Types.GameFrame.newBuilder()))
        val bare = read(Types.GameFrame.newBuilder().setDebug(Types.GameDebugInfo.newBuilder().setFps(60f).setShardId("abc")))
        assertEquals(Tech(60f, 0f, 0f, null, null, null, null, null, "abc"), bare)
        val fast = Types.NetworkStats.newBuilder().setPingMs(20f).setBitsPerSecondIn(3_000_000_000L.toInt())
        val net = read(Types.GameFrame.newBuilder().setDebug(Types.GameDebugInfo.newBuilder().setNetwork(fast)))?.network
        assertEquals(3_000_000_000L, net?.bitsIn)
    }
}
