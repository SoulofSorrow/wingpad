package app.wingpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelsTest {
    private val abc = PanelLayout(listOf(PanelId.FLIGHT, PanelId.LAMPS, PanelId.SHIP).map { PlacedPanel(it) })
    private fun PanelLayout.ids() = panels.map { it.id }

    @Test
    fun `panels move in both directions`() {
        assertEquals(listOf(PanelId.LAMPS, PanelId.SHIP, PanelId.FLIGHT), abc.moveTo(PanelId.FLIGHT, PanelId.SHIP).ids())
        assertEquals(listOf(PanelId.SHIP, PanelId.FLIGHT, PanelId.LAMPS), abc.moveTo(PanelId.SHIP, PanelId.FLIGHT).ids())
        assertEquals(listOf(PanelId.LAMPS, PanelId.FLIGHT, PanelId.SHIP), abc.move(PanelId.FLIGHT, 1).ids())
        assertEquals(abc, abc.move(PanelId.FLIGHT, -1))
        assertEquals(abc, abc.moveTo(PanelId.FLIGHT, PanelId.SERVER))
        assertEquals(PanelLayout(emptyList()), PanelLayout(emptyList()).move(PanelId.FLIGHT, 1))
    }

    @Test
    fun `layout survives saving and tolerates foreign text`() {
        val edited = abc.add(PanelId.VITALS).add(PanelId.VITALS).toggleWide(PanelId.FLIGHT).remove(PanelId.LAMPS).resize(2)
        assertEquals(listOf(PanelId.FLIGHT, PanelId.SHIP, PanelId.VITALS), edited.ids())
        assertEquals(edited, PanelLayout.decode(edited.encode()))
        assertEquals(PanelLayout(emptyList()), PanelLayout.decode(PanelLayout(emptyList()).encode()))
        assertEquals(PanelLayout.DEFAULT, PanelLayout.decode(null))
        assertEquals(PanelLayout.DEFAULT, PanelLayout.decode("nonsense"))
        assertEquals(PanelLayout(listOf(PlacedPanel(PanelId.SHIP, true)), 5), PanelLayout.decode("99|GONE,SHIP+,SHIP"))
        // An untouched cockpit of an older version gains the power panel; one without it on purpose stays so.
        assertEquals(PanelLayout.DEFAULT.resize(1), PanelLayout.decode("1|FLIGHT,LAMPS,SHIP,QUANTUM,WEAPONS"))
        val without = PanelLayout.DEFAULT.remove(PanelId.POWER)
        assertEquals(without, PanelLayout.decode(without.encode()))
        assertEquals(PanelLayout.SIZES.last, abc.resize(100).size)
    }

    @Test
    fun `panels without data are recognised`() {
        val seated = TelemetryReducer().absorb(DemoGame().frame(0))
        assertTrue(PanelId.entries.all { it.hasData(seated) })
        val nothing = seated.copy(ship = null, pilot = null, tech = null)
        assertFalse(PanelId.entries.any { it.hasData(nothing) })
    }

    @Test
    fun `power systems follow the switches`() {
        val game = DemoGame()
        val on = TelemetryReducer().absorb(game.frame(0))
        assertEquals(PowerSystem.entries.toSet(), on.ship!!.power.keys)
        assertTrue(on.ship!!.power.values.all { it } && on.toggles.getValue("v_power_toggle"))
        game.trigger("v_power_toggle_thrusters", null, 1_000)
        val off = TelemetryReducer().absorb(game.frame(1_100))
        assertEquals(setOf(PowerSystem.ENGINES), off.ship!!.power.filterValues { !it }.keys)
        assertFalse(off.toggles.getValue("v_power_toggle"))
    }

    @Test
    fun `weapons are listed by kind and condition`() {
        val game = DemoGame()
        val first = TelemetryReducer().absorb(game.frame(0))
        assertEquals(
            listOf(Gun("Demo cannon", 2, true, true, true), Gun("Demo repeater", 2, true, true, true)),
            first.weapons!!.guns,
        )
        assertEquals("Demo pilot seat", first.pilot!!.seat)
        assertEquals(1f, first.pilot!!.vitals!!.gravity)
    }

    @Test
    fun `split keeps both halves usable`() {
        assertEquals(0.3f, SplitLayout().resized(0f).ratio)
        assertEquals(0.7f, SplitLayout().resized(2f).ratio)
        assertEquals(0.53f, SplitLayout().resized(Float.NaN).ratio)
        val swapped = SplitLayout(0.6f).swapped()
        assertTrue(swapped.deckFirst)
        assertEquals(0.4f, swapped.ratio, 0.001f)
    }

    @Test
    fun `deck buttons move to the place of another`() {
        val deck = DeckLayout(mapOf(DeckPage.SCAN to listOf("a", "b", "c")))
        assertEquals(listOf("b", "c", "a"), deck.moveTo(DeckPage.SCAN, "a", "c").buttons(DeckPage.SCAN))
        assertEquals(deck, deck.moveTo(DeckPage.SCAN, "a", "gone"))
    }
}
