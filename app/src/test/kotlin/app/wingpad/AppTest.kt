package app.wingpad

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import app.wingpad.core.ActionCatalog
import app.wingpad.core.DeckLayout
import app.wingpad.core.DeckPage
import app.wingpad.core.Endpoint
import app.wingpad.core.OwnKey
import app.wingpad.core.OwnPage
import app.wingpad.core.PanelId
import app.wingpad.core.PanelLayout
import app.wingpad.core.Parsed
import app.wingpad.core.Passphrase
import app.wingpad.core.SplitLayout
import app.wingpad.core.WINGVIEW_PORT
import app.wingpad.core.encodeOwnPages
import app.wingpad.mock.MockGameServer
import app.wingpad.mock.MockWingView
import app.wingpad.ui.actionIcon
import app.wingpad.ui.deckColumns
import io.grpc.Status
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import sc.game.telemetry.v1.Api.TriggerGameActionStatus

/** Drives the real activity in demo mode. Screenshots land in `app/build/screens`. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h891dp-xhdpi")
class AppTest {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    /** The demo and the pulsing lamps never go idle, so time is advanced by hand. */
    private fun advance(ms: Long = 600) {
        screen.mainClock.autoAdvance = false
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            Thread.sleep(20)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS)
            screen.mainClock.advanceTimeBy(20)
        }
    }

    private fun startDemo() {
        screen.mainClock.autoAdvance = false
        screen.onNodeWithText("Demo ausprobieren").performClick()
        advance()
    }

    private fun save(name: String) {
        val folder = File("build/screens").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            screen.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `first start offers setup and demo`() {
        advance()
        screen.onNodeWithText("Verbindung einrichten").assertIsDisplayed()
        save("1-start")
        screen.onNodeWithText("Verbindung einrichten").performClick()
        advance()
        screen.onNodeWithText("PC suchen").assertIsDisplayed()
        screen.onNodeWithText("Speichern und verbinden").performScrollTo().performClick()
        advance()
        screen.onNodeWithText("Trag die Adresse deines PCs ein.").assertExists()
        screen.onNodeWithText("Adresse des PCs").performTextInput("8.8.8.8")
        screen.onNodeWithText("Speichern und verbinden").performClick()
        advance()
        assertNull(SettingsStore(RuntimeEnvironment.getApplication()).settings.value.endpoint)
        save("2-settings")
    }

    @Test
    fun `connects over the network and sends a press`() = MockGameServer(passphrase = "pilot words").use { game ->
        screen.onNodeWithText("Verbindung einrichten").performClick()
        advance()
        screen.onNodeWithText("Adresse des PCs").performTextInput("127.0.0.1")
        screen.onNodeWithText("Port").performTextReplacement("${game.port}")
        screen.onNodeWithText("Passphrase").performTextInput("wrong")
        screen.onNodeWithText("Speichern und verbinden").performClick()
        advance(1_500)
        screen.onNodeWithText("Falsche Passphrase").assertIsDisplayed()
        screen.onNodeWithText("Passphrase").performTextInput("pilot words")
        screen.onNodeWithText("Speichern und verbinden").performScrollTo().performClick()
        advance(1_500)
        screen.onNodeWithText("Verbunden").assertIsDisplayed()
        screen.onNodeWithText("Deck").performClick()
        advance()
        screen.onNodeWithContentDescription("Fahrwerk").performClick()
        advance(1_000)
        assertEquals(listOf("v_toggle_landing_system" to null), game.presses.toList())
        assertTrue(hasStateDescription("an").matches(screen.onNodeWithContentDescription("Fahrwerk").fetchSemanticsNode()))
    }

    @Test
    fun `cockpit and pilot show live values`() {
        startDemo()
        screen.onNodeWithText("Demo Pathfinder").assertIsDisplayed()
        screen.onNodeWithText("Tempo").assertIsDisplayed()
        save("3-cockpit")
        screen.onNodeWithText("Pilot").performClick()
        advance()
        screen.onNodeWithText("Demo Pilot").assertIsDisplayed()
        screen.onNodeWithText("Demo cargo run").assertExists()
        save("4-pilot")
    }

    @Test
    fun `a press reaches the game and the lamp shows the answer`() {
        startDemo()
        screen.onNodeWithText("Deck").performClick()
        advance()
        save("5-deck")
        val gear = screen.onNodeWithContentDescription("Fahrwerk")
        assertTrue(hasStateDescription("aus").matches(gear.fetchSemanticsNode()))
        gear.performClick()
        advance()
        assertTrue(hasStateDescription("an").matches(gear.fetchSemanticsNode()))
        save("5-deck")
        // Changing the operator mode turns the page without a further press.
        screen.onNodeWithContentDescription("Bergbaumodus").performClick()
        advance()
        screen.onNodeWithContentDescription("Modul 1").assertIsDisplayed()
        save("6-mining")
    }

    @Test
    fun `eject needs the full hold`() {
        startDemo()
        screen.onNodeWithText("Deck").performClick()
        advance()
        screen.onNodeWithText("Kampf").performClick()
        advance()
        val eject = screen.onNodeWithContentDescription("Schleudersitz")
        eject.performTouchInput { down(center) }
        advance(700)
        save("7-confirm")
        eject.performTouchInput { up() }
        advance()
        screen.onNodeWithContentDescription("Schleudersitz").assertExists()
        eject.performTouchInput { down(center) }
        advance(2_000)
        // On foot now, so the deck has turned to the matching page.
        screen.onNodeWithContentDescription("mobiGlas").assertIsDisplayed()
    }

    @Test
    fun `buttons can be edited`() {
        startDemo()
        screen.onNodeWithText("Deck").performClick()
        advance()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        save("8-edit")
        screen.onNodeWithContentDescription("Fahrwerk: Entfernen").performClick()
        advance()
        screen.onNodeWithText("Fertig").performClick()
        advance()
        assertFalse(screen.onNode(hasContentDescription("Fahrwerk")).isPresent())
        val saved = SettingsStore(RuntimeEnvironment.getApplication()).settings.value.layout
        assertFalse("v_toggle_landing_system" in saved.buttons(DeckPage.FLIGHT))
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `a button is searched and added`() {
        startDemo()
        screen.onNodeWithText("Deck").performClick()
        advance()
        screen.onNodeWithText("Eigene").performScrollTo().performClick()
        advance()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        screen.onNodeWithText("+ Taste").performClick()
        advance()
        screen.onNodeWithText("Aktionen suchen").performTextInput("gibt es nicht")
        advance()
        screen.onNodeWithText("Keine Aktion passt zu deiner Suche.").assertIsDisplayed()
        screen.onNodeWithText("gibt es nicht").performTextReplacement("fahrwerk")
        advance()
        screen.onNodeWithText("Fahrwerk").performClick()
        advance()
        val saved = SettingsStore(RuntimeEnvironment.getApplication()).settings.value.layout
        assertEquals(listOf("v_toggle_landing_system"), saved.buttons(OwnKey("own")))
        screen.onNodeWithText("Fertig").performClick()
        advance()
        screen.onNodeWithContentDescription("Fahrwerk").assertIsDisplayed()
    }

    private fun ownPages() = SettingsStore(RuntimeEnvironment.getApplication()).settings.value.layout.own

    /** Pages out of sight are not on the screen yet. */
    private fun openPage(name: String) {
        repeat(10) {
            if (screen.onNodeWithText(name).isPresent()) return@repeat
            screen.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeLeft() }
            advance()
        }
        screen.onNodeWithText(name).performClick()
        advance()
    }

    private fun namePage(name: String) {
        screen.onNodeWithText("Name der Seite").performTextReplacement(name)
        advance()
        screen.onNodeWithText("Speichern").performClick()
        advance()
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `own pages are added, renamed and deleted`() = editOwnPages("tablet-landscape")

    @Test
    @Config(qualifiers = "de-sw800dp-w800dp-h1280dp-port-hdpi")
    fun `own pages upright`() = editOwnPages("tablet-upright")

    private fun editOwnPages(name: String) {
        startDemo()
        screen.onNodeWithText("Deck").performClick()
        advance()
        for (page in listOf("Handel", "Rettung")) {
            screen.onNodeWithContentDescription("Neue Seite").performClick()
            advance()
            screen.onNodeWithText("Name der Seite").performTextInput(page)
            advance()
            save("$name-seite-name")
            screen.onNodeWithText("Speichern").performClick()
            advance()
            // The new page is open and ready for its buttons.
            screen.onNodeWithText("+ Taste").performClick()
            advance()
            screen.onNodeWithText("Aktionen suchen").performTextInput("fahrwerk")
            advance()
            screen.onNodeWithText("Fahrwerk").performClick()
            advance()
            screen.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
            advance()
            save("$name-seite-bearbeiten")
            screen.onNodeWithText("Fertig").performClick()
            advance()
        }
        assertEquals(listOf("", "Handel", "Rettung"), ownPages().map { it.name })
        assertEquals(listOf("v_toggle_landing_system"), ownPages().last().actions)
        screen.onNodeWithContentDescription("Fahrwerk").assertIsDisplayed()
        save("$name-seite-fertig")

        // Discarding takes back a new page as well.
        screen.onNodeWithContentDescription("Neue Seite").performClick()
        advance()
        namePage("Irrtum")
        screen.onNodeWithText("Verwerfen").performClick()
        advance()
        assertEquals(3, ownPages().size)

        openPage("Handel")
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        screen.onNodeWithText("Umbenennen").performClick()
        advance()
        namePage("  Fracht ")
        assertEquals(listOf("", "Fracht", "Rettung"), ownPages().map { it.name })
        screen.onNodeWithText("Seite löschen").performClick()
        advance()
        assertEquals(listOf("", "Rettung"), ownPages().map { it.name })
        assertFalse(screen.onNodeWithText("Fracht").isPresent())
        screen.onNodeWithText("Verwerfen").performClick()
        advance()
        assertEquals(listOf("", "Handel", "Rettung"), ownPages().map { it.name })
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `the PC edits own pages, but not while the tablet does`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        MockWingView("pilot words", WINGVIEW_PORT).use { pc ->
            pc.panels = "PAGES"
            connect(game)
            // Answers need the main thread, which this test drives.
            fun ask(line: String): String {
                val answer = java.util.concurrent.CompletableFuture.supplyAsync { pc.ask(line) }
                while (!answer.isDone) advance(50)
                return answer.get()
            }
            assertEquals("PAGES free own::", ask("READ"))
            val pages = listOf(OwnPage("own", ""), OwnPage("a1", "Vom PC", listOf("v_eject", "v_toggle_landing_system")))
            assertEquals("PAGES free ${encodeOwnPages(pages)}", ask("WRITE own:: ${encodeOwnPages(pages)}"))
            assertEquals(pages, ownPages())
            advance()
            openPage("Vom PC")
            save("tablet-landscape-seite-vom-pc")

            // A press meant for the button that was here before is dropped.
            val swapped = listOf(pages[0], pages[1].copy(actions = pages[1].actions.reversed()))
            ask("WRITE ${encodeOwnPages(pages)} ${encodeOwnPages(swapped)}")
            androidx.lifecycle.ViewModelProvider(screen.activity)[AppViewModel::class.java].press("v_toggle_landing_system")
            advance()
            assertEquals(emptyList<Any>(), game.presses.toList())
            screen.onNodeWithContentDescription("Fahrwerk").performClick()
            advance()
            assertEquals(1, game.presses.size)

            screen.onNodeWithText("Bearbeiten").performClick()
            advance()
            assertEquals("PAGES busy ${encodeOwnPages(swapped)}", ask("WRITE ${encodeOwnPages(swapped)} -"))
            screen.onNodeWithText("Fertig").performClick()
            advance()
            assertEquals("PAGES free -", ask("WRITE ${encodeOwnPages(swapped)} -"))
            // The open page is gone, so the deck shows one that exists.
            screen.onNodeWithContentDescription("VTOL").assertIsDisplayed()
        }
    }

    @Test
    fun `a panel is added`() {
        startDemo()
        screen.onNodeWithText("Cockpit").performClick()
        advance()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        screen.onNodeWithText("+ Anzeige").performClick()
        advance()
        screen.onNodeWithText("Auftrag").performClick()
        advance()
        val saved = SettingsStore(RuntimeEnvironment.getApplication()).settings.value.panels
        assertEquals(PanelLayout.DEFAULT.panels.map { it.id } + PanelId.CONTRACT, saved.panels.map { it.id })
    }

    private fun connect(game: MockGameServer) {
        screen.onNodeWithText("Verbindung einrichten").performClick()
        advance()
        screen.onNodeWithText("Adresse des PCs").performTextInput("127.0.0.1")
        screen.onNodeWithText("Port").performTextReplacement("${game.port}")
        screen.onNodeWithText("Passphrase").performTextInput("pilot words")
        screen.onNodeWithText("Speichern und verbinden").performScrollTo().performClick()
        advance(1_500)
        screen.onNodeWithText("Deck").performClick()
        advance()
    }

    @Test
    fun `the game connection closes while the app is away`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        connect(game)
        assertEquals(1, game.openStreams)
        screen.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        advance()
        assertEquals(0, game.openStreams)
        screen.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        advance(1_500)
        assertEquals(1, game.openStreams)
    }

    @Test
    fun `the WingView connection closes while the app is away`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        MockWingView("pilot words", WINGVIEW_PORT).use { pc ->
            connect(game)
            fun answers(): Int {
                val before = pc.received.size
                pc.say("PANELS LAMPS")
                advance()
                return pc.received.size - before
            }
            assertEquals(1, answers())
            screen.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            advance()
            assertEquals(0, answers())
        }
    }

    @Test
    fun `a failed connection says why`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        val hints = listOf(
            Status.UNAVAILABLE to "Dein PC antwortet nicht",
            Status.UNAVAILABLE.withDescription("no passphrase configured") to "Das Spiel hat noch keine Passphrase",
            Status.DEADLINE_EXCEEDED to "das Spiel hat nicht geantwortet",
        )
        game.listFailure = hints.first().first
        connect(game)
        screen.onNodeWithText("Cockpit").performClick()
        advance()
        for ((failure, hint) in hints) {
            game.listFailure = failure
            screen.onNodeWithText("Erneut versuchen").performClick()
            advance(1_000)
            screen.onNodeWithText(hint, substring = true).assertIsDisplayed()
        }
        game.listFailure = null
        screen.onNodeWithText("Erneut versuchen").performClick()
        advance(1_000)
        screen.onNodeWithText("Tempo").assertIsDisplayed()
    }

    @Test
    fun `a refused press says why`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        connect(game)
        fun pressShows(message: String) {
            screen.onNodeWithContentDescription("Fahrwerk").performClick()
            advance(800)
            screen.onNodeWithText(message).assertIsDisplayed()
        }
        val answers = mapOf(
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_UNKNOWN_ACTION to "Das Spiel kennt diese Aktion nicht.",
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE to "In deiner jetzigen Situation nicht möglich.",
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED to "Zu schnell. Drück noch einmal.",
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_FAILED to "Das Spiel konnte diese Aktion nicht ausführen.",
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED to "Diese Aktion lässt sich nicht halten.",
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_FILTERED to
                "Das Spiel blockiert diese Aktion, zum Beispiel weil ein Menü offen ist.",
        )
        for ((answer, message) in answers) {
            game.triggerAnswer = answer
            pressShows(message)
        }
        game.triggerFailure = Status.UNAVAILABLE
        pressShows("Nicht gesendet: keine Verbindung zum Spiel.")
        game.triggerFailure = Status.DEADLINE_EXCEEDED
        pressShows("Das Spiel hat nicht geantwortet. Die Aktion kann trotzdem ausgeführt worden sein.")
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `panels on the PC are left out here`(): Unit = MockGameServer(passphrase = "pilot words").use { game ->
        MockWingView("pilot words", WINGVIEW_PORT).use { pc ->
            pc.panels = "LAMPS,SHIP"
            connect(game)
            screen.onNodeWithText("Cockpit").performClick()
            advance()
            screen.onNodeWithText("Tempo").assertIsDisplayed()
            assertFalse(screen.onNodeWithText("Hülle").isPresent())
            save("tablet-landscape-wingview-cockpit")
            screen.onNodeWithText("Bearbeiten").performClick()
            advance()
            assertEquals(2, screen.onAllNodesWithText("Auf dem PC").fetchSemanticsNodes().size)
            save("tablet-landscape-wingview-bearbeiten")
            screen.onNodeWithText("Fertig").performClick()
            advance()
            assertEquals(PanelLayout.DEFAULT, SettingsStore(RuntimeEnvironment.getApplication()).settings.value.panels)
            pc.say("PANELS " + PanelLayout.DEFAULT.panels.joinToString(",") { it.id.name })
            advance()
            screen.onNodeWithText("Dein PC zeigt gerade alle deine Anzeigen.").assertIsDisplayed()
            screen.onNodeWithText("Optionen").performClick()
            advance()
            screen.onRoot().performTouchInput { swipeUp(startY = 1_000f, endY = 400f, durationMillis = 1_500) }
            advance()
            save("tablet-landscape-wingview-optionen")
            screen.onNodeWithText("Mit WingView verbunden. Was der PC zeigt, fehlt hier.").assertIsDisplayed()
            screen.onNodeWithText("Anzeigen und Seiten mit WingView teilen").performClick()
            advance()
            screen.onNodeWithText("Cockpit").performClick()
            advance()
            screen.onNodeWithText("Hülle").assertIsDisplayed()
        }
    }

    /** Touches [from], waits for the long press and carries it to [to]. */
    private fun drag(from: String, to: String) {
        val start = screen.onNodeWithContentDescription(from)
        val end = screen.onNodeWithContentDescription(to).fetchSemanticsNode().boundsInRoot.center
        val way = end - start.fetchSemanticsNode().boundsInRoot.center
        // Through the root, because the item itself moves along.
        val origin = start.fetchSemanticsNode().boundsInRoot.center
        screen.onRoot().performTouchInput { down(origin) }
        advance(700)
        for (step in 1..10) {
            screen.onRoot().performTouchInput { moveTo(origin + way * (step / 10f)) }
            advance(60)
        }
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `buttons and panels are dragged and an edit can be discarded`() {
        startDemo()
        val store = { SettingsStore(RuntimeEnvironment.getApplication()).settings.value }
        screen.onNodeWithText("Deck").performClick()
        advance()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        drag("Fahrwerk", "VTOL")
        save("tablet-landscape-deck-ziehen")
        screen.onRoot().performTouchInput { up() }
        advance()
        assertEquals("v_toggle_landing_system", store().layout.buttons(DeckPage.FLIGHT)[3])
        screen.onNodeWithContentDescription("Tasten größer").performClick()
        advance()
        save("tablet-landscape-deck-gross")
        assertEquals(1, store().buttonSize)
        screen.onNodeWithText("Fertig").performClick()
        advance()

        screen.onNodeWithText("Cockpit").performClick()
        advance()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        drag("Flug", "Warnlampen")
        save("tablet-landscape-cockpit-ziehen")
        screen.onRoot().performTouchInput { up() }
        advance()
        assertEquals(listOf(PanelId.LAMPS, PanelId.FLIGHT), store().panels.panels.take(2).map { it.id })
        screen.onNodeWithContentDescription("Waffen: Entfernen").performClick()
        advance()
        assertFalse(store().panels.panels.any { it.id == PanelId.WEAPONS })
        screen.onNodeWithText("Verwerfen").performClick()
        advance()
        assertEquals(PanelLayout.DEFAULT, store().panels)
        assertEquals("v_toggle_landing_system", store().layout.buttons(DeckPage.FLIGHT)[3])
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `split view changes its shares and sides`() {
        startDemo()
        screen.onNodeWithText("Bearbeiten").performClick()
        advance()
        val split = { SettingsStore(RuntimeEnvironment.getApplication()).settings.value.split }
        screen.onNodeWithContentDescription("Aufteilung ändern").performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(-30f, 0f)) }
            up()
        }
        advance()
        assertTrue("${split()}", split().ratio < 0.45f)
        screen.onNodeWithText("Seiten tauschen").performClick()
        advance()
        assertTrue(split().deckFirst)
        screen.onNodeWithText("Fertig").performClick()
        advance()
        save("tablet-landscape-geteilt-getauscht")
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `own picture replaces the banner`() {
        advance()
        screen.onNodeWithText("Inoffizieller Begleiter für Star Citizen").assertIsDisplayed()
        val source = File(RuntimeEnvironment.getApplication().cacheDir, "own.png")
        val picture = Bitmap.createBitmap(600, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
        source.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Robolectric cannot decode file:// pictures on Windows; the picker of Android returns content:// as well.
        val uri = android.net.Uri.parse("content://pictures/own.png")
        shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStreamSupplier(uri) { source.inputStream() }
        val store = BannerStore(RuntimeEnvironment.getApplication())
        assertTrue(store.choose(uri))
        assertFalse(store.choose(android.net.Uri.fromFile(File(source.path + ".missing"))))
        androidx.lifecycle.ViewModelProvider(screen.activity)[AppViewModel::class.java].chooseBanner(uri)
        advance(1_000)
        screen.onNodeWithContentDescription("Dein Banner").assertIsDisplayed()
        save("tablet-landscape-eigenes-banner")
        // Opaque in spite of its alpha channel, so it fills the strip instead of being shown whole.
        assertFalse(store.picture.value!!.hasAlpha())
        picture.eraseColor(android.graphics.Color.TRANSPARENT)
        source.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(store.choose(uri))
        assertTrue(store.picture.value!!.hasAlpha())
        val loaded = BannerStore(RuntimeEnvironment.getApplication()).apply { load() }
        assertEquals(600, loaded.picture.value?.width)
        loaded.clear()
        assertNull(BannerStore(RuntimeEnvironment.getApplication()).apply { load() }.picture.value)
        assertEquals(4, sampleSize(8000, 3000))
        assertEquals(1, sampleSize(2048, 100))
    }

    @Test
    fun `every known action has an icon`() {
        assertEquals(emptyList<String>(), ActionCatalog.all.map { it.name }.filter { actionIcon(it) == null })
    }

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land-xhdpi")
    fun `landscape uses the side navigation`() {
        startDemo()
        screen.onNodeWithText("Demo Pathfinder").assertIsDisplayed()
        save("9-landscape")
        screen.onNodeWithText("Deck").performClick()
        advance()
        save("10-landscape-deck")
    }

    /** Galaxy Tab A9+: 1920 x 1200 pixels at 240 dpi, lying on the desk. */
    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `tablet in landscape`() = walkTablet("tablet-landscape")

    @Test
    @Config(qualifiers = "de-sw800dp-w800dp-h1280dp-port-hdpi")
    fun `tablet upright`() = walkTablet("tablet-upright")

    private fun walkTablet(name: String) {
        startDemo()
        screen.onNodeWithText("Demo Pathfinder").assertIsDisplayed()
        // Instruments and buttons share the first screen of a tablet.
        screen.onNodeWithText("Tempo").assertIsDisplayed()
        // The power panel names the weapons a second time.
        screen.onAllNodesWithText("Waffen")[0].assertIsDisplayed()
        screen.onNodeWithContentDescription("Schleudersitz").assertIsDisplayed()
        save("$name-geteilt")
        for (tab in listOf("Geteilt", "Cockpit", "Deck")) {
            screen.onNodeWithText(tab).performClick()
            advance()
            screen.onNodeWithText("Bearbeiten").performClick()
            advance()
            save("$name-${tab.lowercase()}-bearbeiten")
            screen.onNodeWithText("Fertig").performClick()
            advance()
        }
        for (tab in listOf("Cockpit", "Deck", "Pilot", "Technik", "Optionen")) {
            screen.onNodeWithText(tab).performClick()
            advance()
            save("$name-${tab.lowercase()}")
            if (tab == "Cockpit") screen.onNodeWithText("Energiesysteme").assertExists()
            if (tab == "Deck") {
                assertDeckFillsTablet()
                for (page in listOf("Assistenz", "Kampf", "Schiff", "Bergbau", "Bergung", "Scan", "Zu Fuß", "Emotes", "Eigene")) {
                    screen.onNodeWithText(page).performScrollTo().performClick()
                    advance()
                    save("$name-deck-${page.lowercase().replace(" ", "-").replace("ß", "ss")}")
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "de-sw800dp-w1280dp-h800dp-land-hdpi")
    fun `missile warning is named on screen`() {
        startDemo()
        // The demo launches its missile after 20 seconds.
        advance(20_500)
        screen.onNodeWithText("Rakete").assertIsDisplayed()
        save("tablet-landscape-alarm")
    }

    /** Every button is on screen without scrolling and clearly larger than on a phone. */
    private fun assertDeckFillsTablet() {
        for (action in DeckLayout.DEFAULT.buttons(DeckPage.FLIGHT)) {
            val label = ActionCatalog.info(action).label(Locale.GERMAN)
            val tile = screen.onNodeWithContentDescription(label).assertIsDisplayed().fetchSemanticsNode()
            // In pixels, since the dp inside the deck are magnified. 270 pixels are 29 mm on this screen.
            assertTrue("$label: ${tile.size}", tile.size.width >= 270)
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.isPresent(): Boolean =
        runCatching { assertExists() }.isSuccess
}

class DeckColumnsTest {
    @Test
    fun `tiles are as large as the space allows`() {
        assertEquals(6, deckColumns(936.dp, 470.dp, 16))
        assertEquals(4, deckColumns(616.dp, 830.dp, 16))
        // Few buttons do not grow without limit, too many scroll at the smallest size.
        assertEquals(6, deckColumns(936.dp, 470.dp, 2))
        assertEquals(8, deckColumns(936.dp, 470.dp, 100))
        assertEquals(1, deckColumns(50.dp, 50.dp, 3))
    }
}

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val endpoint = Endpoint("192.168.1.20", 2942)
    private val passphrase = (Passphrase.parse("pilot words") as Parsed.Ok).value

    private object Reverse : SecretBox {
        override fun seal(text: String): String = text.reversed()
        override fun open(sealed: String): String = sealed.reversed()
    }

    private object Broken : SecretBox {
        override fun seal(text: String): String? = null
        override fun open(sealed: String): String? = null
    }

    @Test
    fun `connection survives a restart`() {
        assertTrue(SettingsStore(context, Reverse).connect(endpoint, passphrase, "pilot words"))
        val loaded = SettingsStore(context, Reverse)
        assertEquals(endpoint, loaded.settings.value.endpoint)
        assertEquals(passphrase, loaded.settings.value.passphrase)
        assertFalse(context.getSharedPreferences("settings", 0).all.values.contains("pilot words"))

        assertTrue(loaded.connect(Endpoint("10.0.0.2", 3000), null, null))
        assertEquals(passphrase, SettingsStore(context, Reverse).settings.value.passphrase)
        loaded.forget()
        assertNull(SettingsStore(context, Reverse).settings.value.endpoint)
    }

    @Test
    fun `a failing keystore is reported and never falls back to plain text`() {
        val store = SettingsStore(context, Broken)
        assertFalse(store.connect(endpoint, passphrase, "pilot words"))
        assertEquals(passphrase, store.settings.value.passphrase)
        assertNull(SettingsStore(context, Broken).settings.value.passphrase)
    }

    @Test
    fun `the own page of version 0_8 survives the update`() {
        context.getSharedPreferences("settings", 0).edit().putString("layout", "SCAN:v_lights\nOWN:v_eject,mobiglas").commit()
        val store = SettingsStore(context, Reverse)
        val expected = listOf(OwnPage("own", "", listOf("v_eject", "mobiglas")))
        assertEquals(expected, store.settings.value.layout.own)
        store.update { it.copy(vibrate = false) }
        assertEquals(expected, SettingsStore(context, Reverse).settings.value.layout.own)
        store.update { it.copy(layout = it.layout.delete(OwnKey("own"))) }
        assertEquals(emptyList<OwnPage>(), SettingsStore(context, Reverse).settings.value.layout.own)
    }

    @Test
    fun `layout and switches are saved`() {
        val layout = DeckLayout.DEFAULT.remove(DeckPage.SCAN, "v_invoke_ping")
        val panels = PanelLayout.DEFAULT.add(PanelId.VITALS).toggleWide(PanelId.SHIP).resize(-1)
        val split = SplitLayout(0.4f, deckFirst = true)
        SettingsStore(context, Reverse).update { it.copy(panels = panels, split = split, buttonSize = -2, banner = false) }
        SettingsStore(context, Reverse).update { it.copy(layout = layout, vibrate = false, alertSound = false, alertFrame = false, fullScreen = true, shareLayout = false, holdMs = 3_500) }
        val loaded = SettingsStore(context, Reverse).settings.value
        assertEquals(layout, loaded.layout)
        assertEquals(panels, loaded.panels)
        assertEquals(split, loaded.split)
        assertEquals(-2, loaded.buttonSize)
        assertFalse(loaded.banner)
        assertFalse(loaded.vibrate)
        assertFalse(loaded.alertSound)
        assertFalse(loaded.alertFrame)
        assertTrue(loaded.fullScreen)
        assertFalse(loaded.shareLayout)
        assertEquals(3_500, loaded.holdMs)
    }
}
