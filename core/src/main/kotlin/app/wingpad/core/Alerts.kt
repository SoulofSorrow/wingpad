package app.wingpad.core

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** What the player has to notice at once, most urgent first. */
enum class Alert { MISSILE, HIT, DOWNED, SHIELDS_LOW, FUEL_LOW, ARRIVAL }

/**
 * Decides from the telemetry which alerts are on. Not thread safe.
 *
 * The warning lights of the ship blink and may drop out for a frame, so an alert stays on until its
 * cause has been gone for [LINGER_MS]. Without that, every blink would start it anew.
 */
class AlertWatch {
    private val lastSeenMs = mutableMapOf<Alert, Long>()
    private var downsBefore = 0

    /** [telemetry] is null while there are no current values; that ends every alert. */
    fun update(telemetry: Telemetry?, nowMs: Long): Set<Alert> {
        val wentDown = telemetry != null && telemetry.downs > downsBefore
        if (telemetry != null) downsBefore = telemetry.downs
        if (telemetry == null || telemetry.dead) {
            lastSeenMs.clear()
            return emptySet()
        }
        // The game reports going down but not getting up again, so this alert ends by itself.
        if (wentDown) lastSeenMs[Alert.DOWNED] = nowMs + DOWNED_MS
        val ship = telemetry.ship
        if (ship == null) lastSeenMs.keys.retainAll(setOf(Alert.DOWNED)) else watch(ship, nowMs)
        lastSeenMs.values.removeAll { nowMs - it > LINGER_MS }
        return lastSeenMs.keys.toSortedSet()
    }

    private fun watch(ship: Ship, nowMs: Long) {
        if (ship.lit(WarningLamp.MISL)) lastSeenMs[Alert.MISSILE] = nowMs
        if (ship.lit(WarningLamp.HIT)) lastSeenMs[Alert.HIT] = nowMs
        if (ship.shieldsLow(already = Alert.SHIELDS_LOW in lastSeenMs)) lastSeenMs[Alert.SHIELDS_LOW] = nowMs
        if (ship.arriving(already = Alert.ARRIVAL in lastSeenMs)) lastSeenMs[Alert.ARRIVAL] = nowMs
        if (ship.fuelLow(already = Alert.FUEL_LOW in lastSeenMs)) lastSeenMs[Alert.FUEL_LOW] = nowMs
    }

    private fun Ship.lit(lamp: WarningLamp): Boolean =
        lamps.any { it.lamp == lamp && (it.level == WarningLevel.MINOR || it.level == WarningLevel.MAJOR) }

    private fun Ship.shieldsLow(already: Boolean): Boolean {
        val level = shield ?: return false
        // Parked or switched off on purpose is no emergency.
        if (flight?.landed == true || lamps.any { it.lamp == WarningLamp.SHLD && it.level == WarningLevel.OFF }) return false
        // Two limits, so that a level swinging around one of them does not ring again and again.
        return level < if (already) SHIELDS_RECOVERED else SHIELDS_LOW
    }

    private fun Ship.fuelLow(already: Boolean): Boolean {
        val flight = flight?.takeIf { it.landed != true } ?: return false
        val level = minOf(flight.hydrogenFuel, flight.quantumFuel ?: 1f)
        return level < if (already) FUEL_REFILLED else FUEL_LOW
    }

    /** Once announced it lasts to the end of the jump, even if the estimate rises again. */
    private fun Ship.arriving(already: Boolean): Boolean {
        val travel = quantum?.takeIf { it.state == QuantumState.TRAVELING } ?: return false
        return already || (travel.etaSeconds ?: return false) in 0f..ARRIVAL_SECONDS
    }

    companion object {
        const val ARRIVAL_SECONDS = 15f
        const val DOWNED_MS = 10_000L
        const val FUEL_LOW = 0.15f
        const val FUEL_REFILLED = 0.2f
        const val LINGER_MS = 1_500L
        const val SHIELDS_LOW = 0.25f
        const val SHIELDS_RECOVERED = 0.35f
    }
}

/**
 * Plays the sounds for [active] alerts until cancelled: the missile warning over and over, any
 * other alert once when it starts. The missile warning keeps the others quiet.
 */
suspend fun ringAlerts(
    active: Flow<Set<Alert>>,
    enabled: Flow<Boolean>,
    repeatMs: Long = 900,
    play: (Alert) -> Unit,
): Unit = coroutineScope {
    val audible = combine(active, enabled) { alerts, on -> if (on) alerts else emptySet() }
    launch {
        audible.map { Alert.MISSILE in it }.distinctUntilChanged().collectLatest { incoming ->
            while (incoming) {
                play(Alert.MISSILE)
                delay(repeatMs)
            }
        }
    }
    launch {
        var before = emptySet<Alert>()
        audible.distinctUntilChanged().collect { now ->
            val started = now - before
            before = now
            if (Alert.MISSILE !in now) started.minOrNull()?.let(play)
        }
    }
}

/** The sounds, computed so that no recording is needed. */
object AlertSound {
    const val SAMPLE_RATE = 22_050

    /** Pitch in hertz and length in milliseconds of each note; pitch 0 is a pause. */
    private fun notes(alert: Alert): List<Pair<Int, Int>> = when (alert) {
        Alert.MISSILE -> listOf(1_480 to 90, 0 to 40, 1_480 to 90, 0 to 40, 1_480 to 90)
        Alert.HIT -> listOf(330 to 110, 220 to 180)
        Alert.DOWNED -> listOf(440 to 200, 0 to 60, 330 to 200, 0 to 60, 247 to 300)
        Alert.FUEL_LOW -> listOf(392 to 130, 0 to 90, 392 to 130)
        Alert.SHIELDS_LOW -> listOf(880 to 140, 0 to 50, 660 to 140, 0 to 50, 520 to 220)
        Alert.ARRIVAL -> listOf(523 to 120, 659 to 120, 784 to 260)
    }

    /** Mono samples of 16 bits. */
    fun samples(alert: Alert): ShortArray {
        val fade = SAMPLE_RATE / 200
        return notes(alert).flatMap { (pitch, ms) ->
            val length = SAMPLE_RATE * ms / 1_000
            List(length) { index ->
                // Soft edges, since a hard start or end clicks. The third harmonic cuts through game sound.
                val edge = min(1.0, min(index, length - 1 - index).toDouble() / fade)
                val angle = 2 * PI * pitch * index / SAMPLE_RATE
                ((sin(angle) + sin(3 * angle) / 3) * 0.7 * edge * Short.MAX_VALUE).toInt().toShort()
            }
        }.toShortArray()
    }
}
