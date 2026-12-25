package app.wingpad.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class AlertsTest {
    private fun telemetry(
        shield: Float? = 1f,
        misl: WarningLevel = WarningLevel.NOMINAL,
        hit: WarningLevel = WarningLevel.NOMINAL,
        shld: WarningLevel = WarningLevel.NOMINAL,
        dead: Boolean = false,
        downs: Int = 0,
        quantum: Quantum? = null,
    ) = Telemetry(
        sequence = 1, gameTimeUnixMs = 0, game = GameState.IN_GAME,
        ship = Ship(
            name = "Test", manufacturer = "", flight = null, shield = shield, shieldFaces = emptyList(), hull = 1f,
            masterMode = null, masterModeReady = true, quantum = quantum,
            lamps = listOf(
                Lamp(WarningLamp.MISL, misl, true), Lamp(WarningLamp.HIT, hit, true), Lamp(WarningLamp.SHLD, shld, false),
            ),
        ),
        weapons = null, pilot = null, contract = null, dead = dead, downs = downs, toggles = emptyMap(),
    )

    @Test
    fun `lamps raise alerts and blinking does not end them`() {
        val watch = AlertWatch()
        assertEquals(emptySet<Alert>(), watch.update(telemetry(), 0))
        assertEquals(setOf(Alert.MISSILE), watch.update(telemetry(misl = WarningLevel.MAJOR), 100))
        assertEquals(setOf(Alert.MISSILE), watch.update(telemetry(), 1_500))
        assertEquals(setOf(Alert.HIT), watch.update(telemetry(hit = WarningLevel.MINOR), 2_000))
        assertEquals(emptySet<Alert>(), watch.update(telemetry(), 4_000))
    }

    @Test
    fun `low shields ring once until they have recovered`() {
        val watch = AlertWatch()
        assertEquals(emptySet<Alert>(), watch.update(telemetry(shield = 0.3f), 0))
        assertEquals(setOf(Alert.SHIELDS_LOW), watch.update(telemetry(shield = 0.2f), 100))
        assertEquals(setOf(Alert.SHIELDS_LOW), watch.update(telemetry(shield = 0.3f), 9_000))
        assertEquals(emptySet<Alert>(), watch.update(telemetry(shield = 0.4f), 20_000))
    }

    @Test
    fun `arrival is announced once per jump`() {
        fun jump(eta: Float?, state: QuantumState = QuantumState.TRAVELING) =
            telemetry(quantum = Quantum(state, 1f, 1f, "Somewhere", eta, null))

        val watch = AlertWatch()
        assertEquals(emptySet<Alert>(), watch.update(jump(null), 0))
        assertEquals(emptySet<Alert>(), watch.update(jump(40f), 100))
        assertEquals(setOf(Alert.ARRIVAL), watch.update(jump(14f), 200))
        assertEquals("estimate rises", setOf(Alert.ARRIVAL), watch.update(jump(18f), 9_000))
        assertEquals(emptySet<Alert>(), watch.update(jump(0f, QuantumState.COOLDOWN), 20_000))
    }

    @Test
    fun `going down is announced once and ends by itself`() {
        val watch = AlertWatch()
        assertEquals(emptySet<Alert>(), watch.update(telemetry(), 0))
        val onFoot = telemetry(downs = 1).copy(ship = null)
        assertEquals(setOf(Alert.DOWNED), watch.update(onFoot, 100))
        assertEquals(setOf(Alert.DOWNED), watch.update(onFoot, 9_000))
        assertEquals(emptySet<Alert>(), watch.update(onFoot, 20_000))
        assertEquals("a new connection counts from zero", emptySet<Alert>(), watch.update(telemetry(), 21_000))
        assertEquals(setOf(Alert.DOWNED), watch.update(onFoot, 22_000))
        assertEquals("dead", emptySet<Alert>(), watch.update(telemetry(downs = 1, dead = true), 23_000))
    }

    @Test
    fun `no alert without need`() {
        val watch = AlertWatch()
        assertEquals("switched off", emptySet<Alert>(), watch.update(telemetry(shield = 0f, shld = WarningLevel.OFF), 0))
        assertEquals("no shields fitted", emptySet<Alert>(), watch.update(telemetry(shield = null), 0))
        watch.update(telemetry(misl = WarningLevel.MAJOR), 0)
        assertEquals("dead", emptySet<Alert>(), watch.update(telemetry(misl = WarningLevel.MAJOR, dead = true), 10))
        watch.update(telemetry(misl = WarningLevel.MAJOR), 20)
        assertEquals("no current values", emptySet<Alert>(), watch.update(null, 30))
    }

    @Test
    fun `missile sound repeats and the others play once`() = runBlocking {
        val active = MutableStateFlow(emptySet<Alert>())
        val enabled = MutableStateFlow(true)
        val played = CopyOnWriteArrayList<Alert>()
        val ringing = launch { ringAlerts(active, enabled, repeatMs = 40) { played += it } }
        delay(50)
        active.value = setOf(Alert.SHIELDS_LOW)
        delay(200)
        assertEquals(listOf(Alert.SHIELDS_LOW), played.toList())
        active.value = setOf(Alert.MISSILE, Alert.HIT)
        delay(300)
        assertTrue("$played", played.count { it == Alert.MISSILE } >= 3)
        assertEquals("quiet beside a missile", 0, played.count { it == Alert.HIT })
        enabled.value = false
        delay(100)
        val before = played.size
        delay(200)
        assertEquals("switched off", before, played.size)
        ringing.cancel()
    }

    @Test
    fun `sounds are short and start and end silently`() {
        for (alert in Alert.entries) {
            val samples = AlertSound.samples(alert)
            assertTrue(samples.size in 1..AlertSound.SAMPLE_RATE * 9 / 10)
            assertEquals(0, samples.first().toInt())
            assertEquals(0, samples.last().toInt())
            assertTrue(samples.any { it > 10_000 })
        }
    }

    @Test
    fun `demo shows every alert and starts calm`() {
        val game = DemoGame()
        val reducer = TelemetryReducer()
        val watch = AlertWatch()
        val seen = (0L..110_000L step 100).associateWith {
            if (it == 95_000L) game.trigger("v_eject", null, it)
            watch.update(reducer.absorb(game.frame(it)), it)
        }
        assertEquals(Alert.entries.toSet(), seen.values.flatten().toSet())
        assertTrue(seen.filterKeys { it < 15_000 }.values.all { it.isEmpty() })
    }
}
