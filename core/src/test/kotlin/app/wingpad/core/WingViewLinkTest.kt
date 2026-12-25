package app.wingpad.core

import app.wingpad.mock.MockWingView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real client against a stand-in for WingView over a real socket. */
class WingViewLinkTest {
    private val quick = WingViewTiming(silenceMs = 600, keepMs = 300, retryMs = 50, reconnectMs = 50, deniedMs = 60_000)

    private fun passphrase(text: String) = (Passphrase.parse(text) as Parsed.Ok).value!!

    private fun scenario(pc: MockWingView, timing: WingViewTiming = quick, body: suspend CoroutineScope.(WingViewLink) -> Unit) =
        runBlocking(Dispatchers.Default) {
            val link = WingViewLink("127.0.0.1", passphrase("correct horse"), pc.port, timing)
            pc.use {
                val job = launch { link.run() }
                try {
                    withTimeout(10_000) { body(link) }
                } finally {
                    withTimeout(1_000) { job.cancelAndJoin() }
                }
            }
        }

    @Test
    fun `proofs match the values in the protocol`() {
        val pc = "000102030405060708090a0b0c0d0e0f"
        val tablet = "f0e0d0c0b0a090807060504030201000"
        val key = passphrase(" correct horse ")
        assertEquals("4f55076c699e73187ec8c05ae29514f77794fe6fe1c2c643d1d3363dbde1246c", wingViewProof(key, "tablet", pc, tablet))
        assertEquals("60f2185902ca8a1dd7942f3dc6acb819086c374639e9578b12a46343acd489e3", wingViewProof(key, "pc", pc, tablet))
    }

    @Test
    fun `follows the panels on the PC and confirms each list`() {
        val pc = MockWingView("correct horse").apply { panels = "FLIGHT,NEW_THING,SHIP" }
        scenario(pc) { link ->
            link.onPc.first { it == setOf(PanelId.FLIGHT, PanelId.SHIP) }
            pc.say("PANELS -")
            link.onPc.first { it == emptySet<PanelId>() }
            pc.say("PANELS LAMPS")
            link.onPc.first { it == setOf(PanelId.LAMPS) }
            delay(100)
            assertEquals(listOf("OK", "OK", "OK"), pc.received.drop(1))
        }
    }

    @Test
    fun `a computer without the passphrase is not believed`() {
        val pc = MockWingView("correct horse").apply { panels = "FLIGHT"; impostor = true }
        scenario(pc) { link ->
            delay(300)
            assertNull(link.onPc.value)
            assertTrue("no list confirmed", pc.received.none { it == "OK" })
        }
    }

    @Test
    fun `one try after a refusal`() {
        val pc = MockWingView("another one")
        scenario(pc) { link ->
            delay(400)
            assertNull(link.onPc.value)
            assertEquals(1, pc.received.size)
        }
    }

    @Test
    fun `a short break changes nothing`() {
        val pc = MockWingView("correct horse").apply { panels = "FLIGHT" }
        scenario(pc, quick.copy(keepMs = 2_000)) { link ->
            link.onPc.first { it != null }
            pc.panels = "SHIP"
            pc.dropAll()
            assertEquals(setOf(PanelId.SHIP), link.onPc.first { it != setOf(PanelId.FLIGHT) })
            delay(2_200)
            // The old break must not end the new connection.
            pc.say("PANELS SHIP")
            assertEquals(setOf(PanelId.SHIP), link.onPc.value)
        }
    }

    @Test
    fun `the own layout returns after WingView has gone`() {
        val pc = MockWingView("correct horse").apply { panels = "FLIGHT" }
        scenario(pc) { link ->
            link.onPc.first { it != null }
            pc.close()
            delay(100)
            assertEquals("kept for a moment", setOf(PanelId.FLIGHT), link.onPc.value)
            link.onPc.first { it == null }
        }
    }

    @Test
    fun `silence and nonsense end the connection`() {
        val silent = MockWingView("correct horse").apply { panels = "FLIGHT" }
        scenario(silent) { link ->
            link.onPc.first { it != null }
            withTimeout(3_000) { while (silent.received.count { it.startsWith("WINGPAD") } < 2) delay(20) }
        }
        for (line in listOf("HELLO", "PANELS", "PANELS " + "X".repeat(600))) {
            val pc = MockWingView("correct horse")
            scenario(pc, quick.copy(silenceMs = 60_000)) { link ->
                link.onPc.first { it != null }
                pc.say(line)
                withTimeout(3_000) { while (pc.received.count { it.startsWith("WINGPAD") } < 2) delay(20) }
            }
        }
    }
}
