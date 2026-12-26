package app.wingpad.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wingpad.AppViewModel
import app.wingpad.R
import app.wingpad.Settings
import app.wingpad.core.Alert
import app.wingpad.core.GameState
import app.wingpad.core.LinkState
import app.wingpad.core.OfflineReason
import app.wingpad.core.Telemetry
import app.wingpad.core.TriggerResult
import kotlinx.coroutines.launch

enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    SPLIT(R.string.tab_split, R.drawable.nav_split),
    COCKPIT(R.string.tab_cockpit, R.drawable.nav_cockpit),
    DECK(R.string.tab_deck, R.drawable.nav_deck),
    PILOT(R.string.tab_pilot, R.drawable.nav_pilot),
    TECH(R.string.tab_tech, R.drawable.nav_tech),
    SETTINGS(R.string.tab_settings, R.drawable.nav_settings),
}

@Composable
fun WingPadApp(model: AppViewModel, onAllowNetwork: () -> Unit) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val state by model.linkState.collectAsStateWithLifecycle()
    val telemetry by model.telemetry.collectAsStateWithLifecycle()
    val networkAllowed by model.localNetworkAllowed.collectAsStateWithLifecycle()
    val alerts by model.alerts.collectAsStateWithLifecycle()
    val onPc by model.panelsOnPc.collectAsStateWithLifecycle()
    val picture by model.bannerPicture.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf<Tab?>(null) }
    // Set while the player arranges the layout: what "discard" returns to.
    var before by remember { mutableStateOf<Settings?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val resources by rememberUpdatedState(LocalResources.current)

    LaunchedEffect(model) {
        model.feedback.collect { (_, result) ->
            val message = result.message() ?: return@collect
            snackbar.currentSnackbarData?.dismiss()
            // Not awaited: the next press must not wait for this message to go away.
            launch { snackbar.showSnackbar(resources.getString(message)) }
        }
    }

    WingPadTheme {
        Surface(Modifier.fillMaxSize().backdrop(), color = Color.Transparent, contentColor = Palette.text) {
            BoxWithConstraints {
                val maxHeight = maxHeight
                val wide = maxWidth > maxHeight && maxWidth >= 600.dp
                // False on a tablet too while the app shares the screen with another one.
                val tablet = min(maxWidth, maxHeight) >= 600.dp
                val tabs = Tab.entries.filter { tablet || it != Tab.SPLIT }
                val tab = chosen?.takeIf { it in tabs } ?: tabs.first()
                val arrangeable = tab == Tab.DECK || (tab == Tab.COCKPIT || tab == Tab.SPLIT) && telemetry != null
                val arranging = before != null && arrangeable
                // The page must not turn away while the player rearranges it.
                DisposableEffect(arranging) {
                    model.setEditing(arranging)
                    onDispose { model.setEditing(false) }
                }
                BackHandler(arranging) { before = null }
                fun open(next: Tab) {
                    chosen = next
                    before = null
                }

                val cockpit = @Composable { values: Telemetry, minColumn: Dp ->
                    CockpitScreen(values, settings.panels, arranging, minColumn, onPc.orEmpty()) { change ->
                        model.change { it.copy(panels = change(it.panels)) }
                    }
                }
                val deck = @Composable { fill: Boolean -> 
                    DeckScreen(model, settings, telemetry, state, fill, arranging) { if (before == null) before = settings }
                }
                Row(Modifier.fillMaxSize()) {
                    if (wide) SideNavigation(tabs, tab, ::open)
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Column(
                            Modifier.weight(1f).windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    if (wide) WindowInsetsSides.Vertical + WindowInsetsSides.End
                                    else WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                                ),
                            ),
                        ) {
                            // A phone lying on its side has no height to spare.
                            if (settings.banner && maxHeight >= 600.dp) Banner(picture, if (tablet && !wide) 88.dp else 64.dp)
                            StatusStrip(settings, state, telemetry, alerts, onEndDemo = { model.setDemo(false) })
                            Box(Modifier.weight(1f).imePadding()) {
                                when (tab) {
                                    Tab.SETTINGS -> SettingsScreen(model, settings, networkAllowed, onAllowNetwork)
                                    Tab.TECH -> LiveOrHint(settings, state, telemetry, networkAllowed, model, onAllowNetwork, { chosen = Tab.SETTINGS }) {
                                        Magnified(tablet) { TechScreen(it.tech) }
                                    }
                                    Tab.DECK -> Magnified(tablet) { deck(tablet) }
                                    Tab.SPLIT -> LiveOrHint(settings, state, telemetry, networkAllowed, model, onAllowNetwork, { chosen = Tab.SETTINGS }) {
                                        SplitScreen(
                                            sideBySide = wide,
                                            layout = settings.split,
                                            editing = arranging,
                                            onChange = { split -> model.change { it.copy(split = split) } },
                                            cockpit = { cockpit(it, 270.dp) },
                                            deck = { deck(true) },
                                        )
                                    }
                                    Tab.COCKPIT -> LiveOrHint(settings, state, telemetry, networkAllowed, model, onAllowNetwork, { chosen = Tab.SETTINGS }) {
                                        Magnified(tablet) { cockpit(it, 300.dp) }
                                    }
                                    Tab.PILOT -> LiveOrHint(settings, state, telemetry, networkAllowed, model, onAllowNetwork, { chosen = Tab.SETTINGS }) {
                                        Magnified(tablet) { PilotScreen(it) }
                                    }
                                }
                                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                            }
                            if (arrangeable) {
                                EditBar(
                                    arranging,
                                    onEdit = { before = settings },
                                    onDiscard = {
                                        before?.let { old -> model.change { it.arrangedLike(old) } }
                                        before = null
                                    },
                                    onDone = { before = null },
                                ) {
                                    if (tab == Tab.SPLIT) {
                                        TextButton({ model.change { it.copy(split = it.split.swapped()) } }) { Caps(stringResource(R.string.swap_sides)) }
                                    }
                                }
                            }
                        }
                        if (!wide) BottomNavigation(tabs, tab, ::open)
                    }
                }
                if (settings.alertFrame) AlertFrame(alerts)
            }
        }
    }
}

/** Draws everything larger on a tablet, which stands further away than a phone in the hand. */
@Composable
private fun Magnified(on: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides if (on) Density(density.density * TABLET_SCALE, density.fontScale) else density,
        content = content,
    )
}

/** The largest step that keeps three columns of panels on an 11 inch screen in landscape, and two upright. */
private const val TABLET_SCALE = 1.25f

@Composable
private fun BottomNavigation(tabs: List<Tab>, selected: Tab, onSelect: (Tab) -> Unit) = Row(
    Modifier.fillMaxWidth().background(Palette.panel)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .height(72.dp).selectableGroup(),
) {
    tabs.forEach { NavigationKey(it, it == selected, false, Modifier.weight(1f).fillMaxHeight()) { onSelect(it) } }
}

@Composable
private fun SideNavigation(tabs: List<Tab>, selected: Tab, onSelect: (Tab) -> Unit) = Column(
    Modifier.fillMaxHeight().background(Palette.panel)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
        .width(92.dp).selectableGroup(),
    verticalArrangement = Arrangement.Center,
) {
    // Shrinks on a phone in landscape, where four full keys do not fit.
    tabs.forEach {
        NavigationKey(it, it == selected, true, Modifier.fillMaxWidth().weight(1f, fill = false).height(88.dp)) { onSelect(it) }
    }
}

/** A key of the navigation. The open screen has a light along the edge that faces it. */
@Composable
private fun NavigationKey(tab: Tab, selected: Boolean, side: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) Palette.data else Palette.dim
    Column(
        modifier.selectable(selected, role = Role.Tab, onClick = onClick).drawBehind {
            if (!selected) return@drawBehind
            val light = 3.dp.toPx()
            val shades = listOf(Color.Transparent, Palette.lit.copy(alpha = 0.75f))
            if (side) {
                drawRect(Brush.horizontalGradient(shades))
                drawRect(Palette.data, Offset(size.width - light, 0f), Size(light, size.height))
            } else {
                drawRect(Brush.verticalGradient(shades.asReversed()))
                drawRect(Palette.data, size = Size(size.width, light))
            }
        },
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(tab.icon), contentDescription = null, tint = color)
        Caps(stringResource(tab.label), color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun StatusStrip(settings: Settings, state: LinkState, telemetry: Telemetry?, alerts: Set<Alert>, onEndDemo: () -> Unit) {
    val dead = telemetry?.dead == true
    val (label, color) = when {
        dead -> R.string.status_dead to Palette.danger
        settings.demo -> R.string.status_demo to Palette.caution
        state is LinkState.Online && state.stale -> R.string.status_stale to Palette.caution
        state is LinkState.Online && telemetry?.game == GameState.MENU -> R.string.status_menu to Palette.data
        state is LinkState.Online && telemetry?.game == GameState.LOADING -> R.string.status_loading to Palette.data
        state is LinkState.Online -> R.string.status_online to Palette.data
        state == LinkState.Connecting -> R.string.status_connecting to Palette.dim
        state == LinkState.BadPassphrase -> R.string.status_bad_passphrase to Palette.danger
        else -> R.string.status_offline to Palette.dim
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CutCornerShape(50)).background(color))
        Caps(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (dead) Palette.danger else Palette.text)
        if (alerts.isNotEmpty()) {
            // Alerts matter more than the name of the ship, and a phone has no room for both.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { AlertTags(alerts) }
        } else {
            Caps(
                telemetry?.ship?.name.orEmpty(),
                Modifier.weight(1f),
                color = Palette.dim,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End,
            )
        }
        if (settings.demo) TextButton(onEndDemo) { Caps(stringResource(R.string.end_demo)) }
    }
}

/** Shows live content, or what keeps it from appearing together with the way out. */
@Composable
private fun LiveOrHint(
    settings: Settings,
    state: LinkState,
    telemetry: Telemetry?,
    networkAllowed: Boolean,
    model: AppViewModel,
    onAllowNetwork: () -> Unit,
    onSetUp: () -> Unit,
    content: @Composable (Telemetry) -> Unit,
) {
    if (telemetry != null) {
        val stale = (state as? LinkState.Online)?.stale == true
        Box(Modifier.fillMaxSize().alpha(if (stale) 0.45f else 1f)) { content(telemetry) }
        return
    }
    val unset = settings.endpoint == null
    val text = when {
        unset -> R.string.offline_not_set_up
        !networkAllowed -> R.string.no_permission
        state == LinkState.BadPassphrase -> R.string.offline_bad_passphrase
        state is LinkState.Offline -> state.reason.message()
        else -> R.string.offline_waiting
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(text), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.size(4.dp))
        when {
            !unset && !networkAllowed -> HudButton(stringResource(R.string.allow_access), onAllowNetwork)
            unset || state == LinkState.BadPassphrase -> HudButton(stringResource(R.string.set_up), onSetUp)
            state is LinkState.Offline -> HudButton(stringResource(R.string.retry), model::retry)
        }
        HudOutlinedButton(stringResource(R.string.start_demo)) { model.setDemo(true) }
    }
}

@StringRes
private fun OfflineReason?.message(): Int = when (this) {
    OfflineReason.UNREACHABLE -> R.string.offline_unreachable
    OfflineReason.NO_ANSWER -> R.string.offline_no_answer
    OfflineReason.NO_PASSPHRASE_YET -> R.string.offline_no_passphrase
    OfflineReason.NOT_THE_GAME -> R.string.offline_not_the_game
    OfflineReason.STREAM_LOST -> R.string.offline_lost
    null -> R.string.offline_waiting
}

@StringRes
private fun TriggerResult.message(): Int? = when (this) {
    TriggerResult.OK -> null
    TriggerResult.UNKNOWN_ACTION -> R.string.result_unknown
    TriggerResult.MAP_INACTIVE -> R.string.result_inactive
    TriggerResult.RATE_LIMITED -> R.string.result_rate
    TriggerResult.HOLD_NOT_ALLOWED -> R.string.result_hold
    TriggerResult.FILTERED -> R.string.result_filtered
    TriggerResult.NOT_CONNECTED -> R.string.result_not_connected
    TriggerResult.BAD_PASSPHRASE -> R.string.offline_bad_passphrase
    TriggerResult.NO_ANSWER -> R.string.result_no_answer
    TriggerResult.FAILED -> R.string.result_failed
}

/** Colour for a level that is worse the lower it gets. */
fun levelColor(ratio: Float?): Color = when {
    ratio == null -> Palette.dim
    ratio < 0.15f -> Palette.danger
    ratio < 0.35f -> Palette.caution
    else -> Palette.data
}
