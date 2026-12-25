package app.wingpad.core

/** How the computer, the connection and the game server are doing. The game refreshes it once a second. */
data class Tech(
    val fps: Float,
    val mainThreadMs: Float,
    val renderThreadMs: Float,
    val gpuMs: Float?,
    val vramUsedMb: Int?,
    val vramBudgetMb: Int?,
    val network: Network?,
    val server: GameServer?,
    val shard: String?,
)

data class Network(val pingMs: Float, val lossPercent: Float, val bitsIn: Long, val bitsOut: Long)

data class GameServer(val fps: Float, val longestFrameMs: Float, val hitches: Int)

/** What slows the game down. */
enum class Trouble { SERVER, PACKET_LOSS, PING, GPU, CPU, VRAM }

/**
 * Every likely cause of a jerky game. The limits are rules of thumb of this app, not values of the
 * game: its servers aim at 30 frames per second.
 */
fun Tech.troubles(): List<Trouble> = buildList {
    if (server != null && server.fps < 15f) add(Trouble.SERVER)
    if (network != null && network.lossPercent >= 2f) add(Trouble.PACKET_LOSS)
    if (network != null && network.pingMs >= 150f) add(Trouble.PING)
    if (fps in 0.1f..40f) {
        val cpuMs = maxOf(mainThreadMs, renderThreadMs)
        add(if (gpuMs != null && gpuMs > cpuMs) Trouble.GPU else Trouble.CPU)
    }
    if (vramUsedMb != null && vramBudgetMb != null && vramBudgetMb > 0 && vramUsedMb > vramBudgetMb) add(Trouble.VRAM)
}
