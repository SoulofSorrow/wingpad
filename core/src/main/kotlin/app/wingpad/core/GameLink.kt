package app.wingpad.core

import kotlinx.coroutines.flow.StateFlow

/** Where the connection to the game stands. */
sealed interface LinkState {
    /** Not connected. [reason] is null before the first attempt and after a clean end. */
    data class Offline(val reason: OfflineReason? = null) : LinkState
    data object Connecting : LinkState

    /** Connected. [stale] is true while the game sends no fresh frame for [STALE_AFTER_MS]. */
    data class Online(val stale: Boolean = false) : LinkState

    /** The game refused the passphrase. Nothing is retried until the player changes it. */
    data object BadPassphrase : LinkState
}

enum class OfflineReason { UNREACHABLE, NO_ANSWER, NO_PASSPHRASE_YET, NOT_THE_GAME, STREAM_LOST }

/** Time without a fresh frame after which shown values count as outdated. */
const val STALE_AFTER_MS: Long = 5_000

/** One action the game accepts. */
data class GameAction(val name: String, val holdable: Boolean)

/** What came of a button press. */
enum class TriggerResult {
    OK, UNKNOWN_ACTION, MAP_INACTIVE, RATE_LIMITED, FAILED, HOLD_NOT_ALLOWED, FILTERED,
    NOT_CONNECTED, BAD_PASSPHRASE, NO_ANSWER,
}

/** A source of telemetry that also accepts button presses: the real game or the built-in demo. */
interface GameLink {
    val state: StateFlow<LinkState>
    val telemetry: StateFlow<Telemetry?>

    /** The actions the game accepts right now, or null while that is not known. */
    val actions: StateFlow<List<GameAction>?>

    /** Connects and keeps the connection up until the calling coroutine is cancelled. */
    suspend fun run()

    /** Ends the wait before the next attempt. */
    fun retryNow()

    /**
     * Sends one action. Call this only in direct response to the player's own press; the
     * developer terms of the game forbid actions that a display update sets off.
     */
    suspend fun trigger(action: String, holdMs: Int? = null): TriggerResult
}
