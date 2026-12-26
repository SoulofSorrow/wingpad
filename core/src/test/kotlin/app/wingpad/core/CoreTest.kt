package app.wingpad.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Types
import java.util.Locale
import kotlin.random.Random

class CoreTest {
    @Test
    fun `local addresses are accepted and public ones refused`() {
        for (host in listOf("192.168.1.20", "10.0.0.5", "172.16.4.1", "127.0.0.1", "100.101.1.2", "gaming-pc", "pc.fritz.box", "fe80::1", "fd12::3")) {
            assertEquals(host, Parsed.Ok(Endpoint(host, 2942)), parseEndpoint(" $host ", "2942"))
        }
        for (host in listOf("8.8.8.8", "172.32.0.1", "example.com", "2001:db8::1")) {
            assertEquals(host, Parsed.Bad(InputError.HOST_PUBLIC), parseEndpoint(host, "2942"))
        }
        assertEquals(Parsed.Bad(InputError.HOST_EMPTY), parseEndpoint(" ", "2942"))
        assertEquals(Parsed.Bad(InputError.HOST_INVALID), parseEndpoint("192.168.1.300", "2942"))
        assertEquals(Parsed.Bad(InputError.HOST_INVALID), parseEndpoint("my pc", "2942"))
        assertEquals(Parsed.Bad(InputError.PORT_INVALID), parseEndpoint("10.0.0.1", "80"))
        assertEquals("[fe80::1]:2942", Endpoint("fe80::1", 2942).toString())
    }

    @Test
    fun `passphrase follows the rules of the game and stays hidden`() {
        assertEquals("a b", (Passphrase.parse("  a b\n") as Parsed.Ok).value?.secret)
        assertEquals(Parsed.Ok(null), Passphrase.parse(" "))
        assertEquals(Parsed.Bad(InputError.PASSPHRASE_NOT_ASCII), Passphrase.parse("w\u00f6rter"))
        assertEquals(Parsed.Bad(InputError.PASSPHRASE_TOO_LONG), Passphrase.parse("a".repeat(129)))
        assertFalse(Passphrase.parse("secret").toString().contains("secret"))
    }

    @Test
    fun `catalogue is complete and every default button exists`() {
        assertEquals(193, ActionCatalog.all.size)
        assertEquals(193, ActionCatalog.all.map { it.name }.toSet().size)
        val names = ActionCatalog.all.map { it.name }.toSet()
        DeckLayout.DEFAULT.pages.values.flatten().forEach { assertTrue(it, it in names) }
        assertEquals(
            setOf("v_ifcs_core_toggle", "v_ifcs_core_off", "v_eject", "v_emergency_exit", "v_self_destruct", "v_jettison_volatile_cargo"),
            ActionCatalog.all.filter { it.confirm }.map { it.name }.toSet(),
        )
        assertEquals("Fahrwerk", ActionCatalog.info("v_toggle_landing_system").label(Locale.GERMANY))
        assertEquals("New thing", ActionCatalog.info("v_new_thing").label(Locale.GERMANY))
    }

    @Test
    fun `deck layout survives saving and editing`() {
        val edited = DeckLayout.DEFAULT.remove(DeckPage.SCAN, "v_invoke_ping").add(DeckPage.SCAN, "v_lights")
        assertEquals(edited, DeckLayout.decode(edited.encode()))
        val empty = DeckLayout.decode("SCAN:\nGONE:a,b")
        assertEquals(emptyList<String>(), empty.buttons(DeckPage.SCAN))
        assertEquals(DeckLayout.DEFAULT.buttons(DeckPage.FLIGHT), empty.buttons(DeckPage.FLIGHT))
        val moved = DeckLayout(mapOf(DeckPage.SCAN to listOf("a", "b", "c")))
        assertEquals(listOf("b", "a", "c"), moved.move(DeckPage.SCAN, "a", 1).buttons(DeckPage.SCAN))
        assertEquals(listOf("a", "b", "c"), moved.move(DeckPage.SCAN, "a", -1).buttons(DeckPage.SCAN))
        assertEquals(moved, moved.move(DeckPage.SCAN, "x", 1))
        assertEquals(moved, moved.add(DeckPage.SCAN, "b"))
    }

    @Test
    fun `the own page of older versions is taken over`() {
        val old = DeckLayout.decode("FLIGHT:v_lights\nOWN:v_eject,mobiglas")
        val key = OwnKey("own")
        assertEquals(listOf("v_eject", "mobiglas"), old.buttons(key))
        assertEquals(listOf("v_lights"), old.buttons(DeckPage.FLIGHT))
        assertEquals(old, DeckLayout.decode(old.encode(), encodeOwnPages(old.own)))
        assertEquals(listOf(key), DeckLayout.decode(null).keys - DeckPage.entries.toSet())
        // Once the player has deleted it, it does not come back.
        assertEquals(emptyList<OwnPage>(), DeckLayout.decode("OWN:v_eject", encodeOwnPages(old.delete(key).own)).own)
    }

    @Test
    fun `own pages are edited one by one`() {
        val deck = DeckLayout(emptyMap(), listOf(OwnPage("a", "A"), OwnPage("b", "B")))
        val edited = deck.add(OwnKey("b"), "x").add(OwnKey("b"), "y").move(OwnKey("b"), "x", 1).rename(OwnKey("a"), "C")
        assertEquals(listOf(OwnPage("a", "C"), OwnPage("b", "B", listOf("y", "x"))), edited.own)
        assertEquals(edited, edited.add(OwnKey("gone"), "x"))
        assertEquals("C", edited.delete(OwnKey("b")).own.single().name)
    }

    @Test
    fun `own pages keep to the rules of the protocol`() {
        val pages = listOf(OwnPage("own", ""), OwnPage("a1", "M\u00fcll \ud83d\ude80", listOf("v_lights", "mobiglas")))
        assertEquals(pages, decodeOwnPages(encodeOwnPages(pages)))
        assertEquals("-", encodeOwnPages(emptyList()))
        assertEquals(emptyList<OwnPage>(), decodeOwnPages("-"))
        val long = "61".repeat(25)
        for (text in listOf("", "a", "a:", "A::", "::", "a::;", "a::;a::", "a:6:", "a:C3BC:", "a:ff:", "a:2061:", "a:0a:", "a:$long:", "a::x,x", "a::x,", "a::x y", "a::${"x".repeat(65)}")) {
            assertNull(text, decodeOwnPages(text))
        }
        assertEquals("a b", cleanPageName("  a\n b "))
        assertEquals("\ud83d\ude80".repeat(24), cleanPageName("\ud83d\ude80".repeat(30)))
    }

    @Test
    fun `page follows the situation but respects the player`() {
        var follower = PageFollower().suggest(DeckPage.FLIGHT)
        follower = follower.opened(DeckPage.EMOTES).suggest(DeckPage.FLIGHT).suggest(null)
        assertEquals(DeckPage.EMOTES, follower.page)
        assertEquals(DeckPage.MINING, follower.suggest(DeckPage.MINING).page)
    }

    @Test
    fun `suggested page depends on seat and mode`() {
        val game = DemoGame()
        fun page(at: Long) = suggestedPage(TelemetryReducer().absorb(game.frame(at)))
        assertEquals(DeckPage.FLIGHT, page(0))
        game.trigger("v_set_mining_mode", null, 1_000)
        assertEquals(DeckPage.MINING, page(1_000))
        game.trigger("v_emergency_exit", null, 2_000)
        assertEquals(DeckPage.ON_FOOT, page(2_000))
        assertEquals(DeckPage.FLIGHT, page(30_000))
        assertNull(suggestedPage(null))
    }

    @Test
    fun `contract details are kept until the contract changes`() {
        val reducer = TelemetryReducer()
        fun frame(revision: Int?, title: String?) = TelemetryStreamResponse.newBuilder().apply {
            val state = Types.ActorState.newBuilder().setPlayerName("x")
            if (revision != null) {
                val contract = Types.ActorContract.newBuilder().setRevision(revision)
                if (title != null) contract.setDetails(Types.ContractDetails.newBuilder().setTitle(title))
                state.setTrackedContract(contract)
            }
            setActor(Types.ActorFrame.newBuilder().setState(state))
        }.build()
        assertNull(reducer.absorb(frame(1, null)).contract)
        assertEquals("Haul", reducer.absorb(frame(1, "Haul")).contract?.title)
        assertEquals("Haul", reducer.absorb(frame(1, null)).contract?.title)
        assertEquals("Haul II", reducer.absorb(frame(2, "Haul II")).contract?.title)
        assertNull(reducer.absorb(frame(null, null)).contract)
    }

    @Test
    fun `death holds until respawn`() {
        val reducer = TelemetryReducer()
        fun frame(vararg types: Types.GameEvent.GameEventType) = TelemetryStreamResponse.newBuilder().apply {
            setEvents(Types.EventsFrame.newBuilder().addAllEvents(types.map { Types.GameEvent.newBuilder().setType(it).build() }))
        }.build()
        assertTrue(reducer.absorb(frame(Types.GameEvent.GameEventType.GAME_EVENT_TYPE_ACTOR_DEAD)).dead)
        assertTrue(reducer.absorb(frame()).dead)
        assertFalse(reducer.absorb(frame(Types.GameEvent.GameEventType.GAME_EVENT_TYPE_ACTOR_RESPAWN)).dead)
    }

    @Test
    fun `missing and absurd values are not shown as numbers`() {
        val frame = TelemetryStreamResponse.newBuilder().apply {
            val read = Types.VehicleFlightInstruments.newBuilder()
                .setSpeed(Float.NaN).setRadarAltitude(3.4e38f).setVerticalSpeedIndicator(Float.POSITIVE_INFINITY)
            val flight = Types.VehicleFlight.newBuilder().setInstruments(read)
            setVehicle(Types.VehicleFrame.newBuilder().setState(Types.VehicleState.newBuilder().setFlight(flight)))
        }.build()
        val telemetry = TelemetryReducer().absorb(frame)
        val flight = checkNotNull(telemetry.ship?.flight)
        assertEquals(0f, flight.speed)
        assertNull(flight.altitude)
        assertNull(flight.radarAltitude)
        assertNull(flight.verticalSpeed)
        assertNull(flight.quantumFuel)
        assertNull(telemetry.ship?.hull)
        assertNull(telemetry.pilot)
        assertFalse("v_toggle_landing_system" in telemetry.toggles)
    }

    @Test
    fun `inverted switches read as their label says`() {
        val game = DemoGame()
        val reducer = TelemetryReducer()
        assertEquals(false, reducer.absorb(game.frame(0)).toggles["v_ifcs_vector_decoupling_toggle"])
        game.trigger("v_ifcs_vector_decoupling_toggle", null, 0)
        assertEquals(true, reducer.absorb(game.frame(1)).toggles["v_ifcs_vector_decoupling_toggle"])
        assertEquals(true, reducer.absorb(game.frame(1)).toggles["v_weapon_gimbals_state_toggle"])
    }

    @Test
    fun `values are formatted for the locale`() {
        val german = Format(Locale.GERMANY)
        assertEquals("1.284.500", german.whole(1_284_500))
        assertEquals("0,0", german.decimal(-0.01f))
        assertEquals("--", german.decimal(null))
        assertEquals("000\u00b0", german.heading(359.7f))
        assertEquals("9.400 m", german.distance(9_400.0))
        assertEquals("42 km", german.distance(42_000.0))
        assertEquals("4,2 Gm", german.distance(4.2e9))
        assertEquals("1:05", german.duration(65))
        assertEquals("1:01:05", german.duration(3665))
        assertEquals("0:00", german.duration(-3))
    }

    @Test
    fun `backoff grows to its ceiling`() {
        val random = Random(1)
        assertTrue(backoffMillis(0, random) in 800..1_200)
        assertTrue(backoffMillis(3, random) in 6_400..9_600)
        assertTrue(backoffMillis(Int.MAX_VALUE, random) in 24_000..36_000)
    }
}
