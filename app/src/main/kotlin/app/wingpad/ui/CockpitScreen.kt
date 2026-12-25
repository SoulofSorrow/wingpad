package app.wingpad.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wingpad.R
import app.wingpad.core.Flight
import app.wingpad.core.Format
import app.wingpad.core.Lamp
import app.wingpad.core.MasterMode
import app.wingpad.core.PanelId
import app.wingpad.core.PanelLayout
import app.wingpad.core.PlacedPanel
import app.wingpad.core.PowerSystem
import app.wingpad.core.Quantum
import app.wingpad.core.QuantumState
import app.wingpad.core.Ship
import app.wingpad.core.Telemetry
import app.wingpad.core.WarningLevel
import app.wingpad.core.Weapons
import app.wingpad.core.troubles
import kotlin.math.min
import kotlin.math.roundToLong

/** The instruments, arranged by the player. While [editing], panels can be moved, widened, added and removed. */
@Composable
fun CockpitScreen(
    telemetry: Telemetry,
    layout: PanelLayout,
    editing: Boolean,
    minColumn: Dp = 300.dp,
    onPc: Set<PanelId> = emptySet(),
    onChange: ((PanelLayout) -> PanelLayout) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    var picking by rememberSaveable { mutableStateOf(false) }
    if (editing) {
        EditTools(
            smaller = R.string.panels_smaller,
            larger = R.string.panels_larger,
            canShrink = layout.size > PanelLayout.SIZES.first,
            canGrow = layout.size < PanelLayout.SIZES.last,
            onResize = { steps -> onChange { it.resize(steps) } },
            reset = R.string.reset_panels,
            onReset = { onChange { PanelLayout.DEFAULT } },
        ) {
            TextButton({ picking = true }, enabled = layout.missing.isNotEmpty()) { Caps("+ " + stringResource(R.string.add_panel)) }
        }
    }
    val shown = layout.panels.filter { editing || (it.id !in onPc && it.id.hasData(telemetry)) }
    if (shown.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(
                    when {
                        layout.panels.isEmpty() -> R.string.no_panels
                        layout.panels.any { it.id in onPc && it.id.hasData(telemetry) } -> R.string.all_on_pc
                        else -> R.string.not_in_ship
                    },
                ),
                textAlign = TextAlign.Center, color = Palette.dim,
            )
        }
    } else {
        PanelGrid(telemetry, shown, layout.scale, editing, minColumn, onPc, onChange)
    }
    if (picking) PanelPicker(layout.missing, onPick = { id -> onChange { it.add(id) } }, onClose = { picking = false })
}

@Composable
private fun PanelGrid(
    telemetry: Telemetry,
    panels: List<PlacedPanel>,
    scale: Float,
    editing: Boolean,
    minColumn: Dp,
    onPc: Set<PanelId>,
    onChange: ((PanelLayout) -> PanelLayout) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val format = rememberFormat()
    val density = LocalDensity.current
    // Even the largest step leaves a panel wide enough for its values.
    val factor = min(scale, (maxWidth / NARROWEST_PANEL).coerceAtLeast(MIN_FACTOR))
    val grid = rememberLazyStaggeredGridState()
    val reorder = rememberReorder(grid)
    CompositionLocalProvider(LocalDensity provides Density(density.density * factor, density.fontScale)) {
        LazyVerticalStaggeredGrid(
            StaggeredGridCells.Adaptive(minColumn),
            Modifier.fillMaxSize().padding(horizontal = 12.dp)
                .reorders(reorder, editing, movable = { true }) { from, to ->
                    onChange { it.moveTo(PanelId.valueOf("$from"), PanelId.valueOf("$to")) }
                },
            state = grid,
            // Otherwise the grid takes the finger away from the drag.
            userScrollEnabled = reorder.dragged == null,
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            items(
                panels,
                key = { it.id.name },
                span = { if (it.wide) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane },
            ) { panel ->
                Box(if (reorder.dragged == panel.id.name) Modifier.lifted(reorder) else Modifier.animateItem()) {
                    if (editing) EditPanel(panel, telemetry, format, panel.id in onPc, onChange) else PanelContent(panel.id, telemetry, format)
                }
            }
        }
    }
}

private val PanelTop = CutCornerShape(topEnd = PanelCut)
private val NARROWEST_PANEL = 270.dp
private const val MIN_FACTOR = 0.7f

/** Draws nothing for a panel without data. */
@Composable
private fun PanelContent(id: PanelId, telemetry: Telemetry, format: Format) {
    val ship = telemetry.ship
    val pilot = telemetry.pilot
    val tech = telemetry.tech
    when (id) {
        PanelId.FLIGHT -> ship?.flight?.let { FlightPanel(ship, it, format) }
        PanelId.LAMPS -> ship?.let { LampPanel(it.lamps) }
        PanelId.SHIP -> ship?.let { ShipPanel(it, format) }
        PanelId.QUANTUM -> ship?.quantum?.let { QuantumPanel(it, format) }
        PanelId.WEAPONS -> telemetry.weapons?.let { WeaponsPanel(it) }
        PanelId.POWER -> ship?.let { PowerPanel(it.power) }
        PanelId.PILOT -> pilot?.let { PilotPanel(it, format) }
        PanelId.VITALS -> pilot?.vitals?.let { VitalsPanel(it, format) }
        PanelId.LOCATION -> pilot?.let { LocationPanel(it) }
        PanelId.CONTRACT -> ContractPanel(telemetry.contract, telemetry.gameTimeUnixMs, format)
        PanelId.VERDICT -> tech?.let { VerdictPanel(it.troubles()) }
        PanelId.COMPUTER -> tech?.let { ComputerPanel(it, it.troubles(), format) }
        PanelId.CONNECTION -> tech?.let { NetworkPanel(it.network, it.troubles(), format) }
        PanelId.SERVER -> tech?.let { ServerPanel(it.server, it.shard, it.troubles(), format) }
    }
}

/** The panel behind a veil that carries its name and its keys. */
@Composable
private fun EditPanel(panel: PlacedPanel, telemetry: Telemetry, format: Format, onPc: Boolean, onChange: ((PanelLayout) -> PanelLayout) -> Unit) {
    val name = stringResource(panel.id.label())
    val before = stringResource(R.string.move_left)
    val after = stringResource(R.string.move_right)
    val width = stringResource(if (panel.wide) R.string.panel_narrow else R.string.panel_wide)
    Box(
        Modifier.semantics {
            contentDescription = name
            // Dragging needs a finger and eyes; these do the same for a screen reader.
            customActions = listOf(
                CustomAccessibilityAction(before) { onChange { it.move(panel.id, -1) }; true },
                CustomAccessibilityAction(after) { onChange { it.move(panel.id, 1) }; true },
            )
        },
    ) {
        if (panel.id.hasData(telemetry)) {
            Box(Modifier.clearAndSetSemantics {}) { PanelContent(panel.id, telemetry, format) }
        } else {
            Panel { Text(stringResource(R.string.panel_no_data), color = Palette.dim, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        Box(Modifier.matchParentSize().background(Palette.background.copy(alpha = 0.5f), PanelShape).border(1.dp, Palette.data, PanelShape))
        if (onPc) Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).background(Palette.background)) { Tag(stringResource(R.string.on_pc), Palette.data) }
        Row(
            Modifier.fillMaxWidth().background(Palette.litLow, PanelTop).padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Caps(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton({ onChange { it.toggleWide(panel.id) } }, Modifier.semantics { contentDescription = "$name: $width" }) { Caps(width) }
            EditKey("\u00d7", "$name: ${stringResource(R.string.remove)}", Palette.danger) { onChange { it.remove(panel.id) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PanelPicker(missing: List<PanelId>, onPick: (PanelId) -> Unit, onClose: () -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.panel) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            if (missing.isEmpty()) Text(stringResource(R.string.all_panels_placed), Modifier.padding(24.dp), color = Palette.dim)
            missing.forEach { id ->
                Text(
                    stringResource(id.label()),
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(id) }.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }

@StringRes
private fun PanelId.label(): Int = when (this) {
    PanelId.FLIGHT -> R.string.panel_flight
    PanelId.LAMPS -> R.string.panel_lamps
    PanelId.SHIP -> R.string.panel_ship
    PanelId.QUANTUM -> R.string.quantum_drive
    PanelId.WEAPONS -> R.string.weapons
    PanelId.POWER -> R.string.power_systems
    PanelId.PILOT -> R.string.panel_pilot
    PanelId.VITALS -> R.string.panel_vitals
    PanelId.LOCATION -> R.string.location
    PanelId.CONTRACT -> R.string.contract
    PanelId.VERDICT -> R.string.tech_verdict
    PanelId.COMPUTER -> R.string.tech_computer
    PanelId.CONNECTION -> R.string.tech_connection
    PanelId.SERVER -> R.string.tech_server
}

@Composable
private fun FlightPanel(ship: Ship, flight: Flight, format: Format) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(format.heading(flight.heading), style = Numbers.copy(fontSize = 20.sp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (flight.boostEngaged) Tag(stringResource(R.string.boost), Palette.caution)
            if (flight.landed) Tag(stringResource(R.string.landed))
            ship.masterMode?.let { mode ->
                val name = when (mode) {
                    MasterMode.NAV -> "NAV"
                    MasterMode.SCM -> "SCM"
                    MasterMode.STEALTH -> "STEALTH"
                }
                Tag(name, if (ship.masterModeReady) Palette.data else Palette.caution)
            }
        }
    }
    HeadingTape(flight.heading, format.heading(flight.heading))
    Reading(stringResource(R.string.speed), format.whole(flight.speed), unit = "m/s", size = 56.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.altitude), format.whole(flight.altitude), Modifier.weight(1f), "m")
        Reading(stringResource(R.string.radar_altitude), format.whole(flight.radarAltitude), Modifier.weight(1f), "m")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.vertical_speed), format.whole(flight.verticalSpeed), Modifier.weight(1f), "m/s")
        Reading(stringResource(R.string.g_force), format.decimal(flight.gForce?.current), Modifier.weight(1f), "G")
    }
    if (flight.atmosphere > 0f) {
        Row {
            Caps(stringResource(R.string.atmosphere), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Palette.dim)
            Text("${format.decimal(flight.atmosphere, 2)} kg/m\u00b3", style = Numbers.copy(fontSize = 14.sp))
        }
    }
    LevelBar(
        stringResource(R.string.boost), flight.boostReserve, format.percent(flight.boostReserve),
        color = if (flight.boostCritical) Palette.danger else Palette.data,
    )
}

@Composable
private fun ShipPanel(ship: Ship, format: Format) = Panel {
    if (ship.shield != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(R.string.shields)
            ShieldRing(ship.shieldFaces, "$name: ${ship.shieldFaces.joinToString { format.percent(it) }}", Modifier.size(112.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Reading(name, format.percent(ship.shield), color = levelColor(ship.shield).takeIf { it != Palette.data } ?: Palette.text)
                LevelBar(stringResource(R.string.hull), ship.hull, format.percent(ship.hull))
            }
        }
    } else {
        LevelBar(stringResource(R.string.hull), ship.hull, format.percent(ship.hull))
    }
    ship.flight?.let { flight ->
        LevelBar(stringResource(R.string.hydrogen), flight.hydrogenFuel, format.percent(flight.hydrogenFuel))
        flight.quantumFuel?.let { LevelBar(stringResource(R.string.quantum_fuel), it, format.percent(it)) }
    }
}

@Composable
private fun LampPanel(lamps: List<Lamp>) {
    val blink by rememberInfiniteTransition(label = "blink")
        .animateFloat(1f, 0.25f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "blink")
    Panel {
        lamps.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { lamp ->
                    val lit = lamp.level == WarningLevel.MINOR || lamp.level == WarningLevel.MAJOR
                    val color = if (lamp.level == WarningLevel.MAJOR) Palette.danger else Palette.caution
                    val state = stringResource(
                        when (lamp.level) {
                            WarningLevel.NOMINAL -> R.string.lamp_ok
                            WarningLevel.OFF -> R.string.lamp_off
                            WarningLevel.MINOR -> R.string.lamp_minor
                            WarningLevel.MAJOR -> R.string.lamp_major
                        },
                    )
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(SmallShape).background(Palette.raised)
                            // Reading the animation here redraws the lamp without recomposing it.
                            .drawBehind { if (lit) drawRect(color, alpha = if (lamp.flashing) blink else 1f) }
                            .border(1.dp, if (lit) color else Palette.line, SmallShape)
                            .clearAndSetSemantics { contentDescription = "${lamp.lamp.name}: $state" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            lamp.lamp.name,
                            color = when {
                                lit -> Palette.background
                                lamp.level == WarningLevel.OFF -> Palette.edge
                                else -> Palette.dim
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuantumPanel(quantum: Quantum, format: Format) = Panel(title = stringResource(R.string.quantum_drive)) {
    val state = when (quantum.state) {
        QuantumState.OFF -> R.string.quantum_off
        QuantumState.IDLE -> R.string.quantum_idle
        QuantumState.ALIGNING -> R.string.quantum_aligning
        QuantumState.TRAVELING -> R.string.quantum_traveling
        QuantumState.COOLDOWN -> R.string.quantum_cooldown
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Caps(stringResource(state), Modifier.weight(1f))
        quantum.destination?.let { Text(it, color = Palette.data, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    if (quantum.state == QuantumState.ALIGNING) {
        LevelBar("Spool", quantum.spool, format.percent(quantum.spool), color = Palette.data)
        LevelBar("Calibration", quantum.calibration, format.percent(quantum.calibration), color = Palette.data)
    }
    if (quantum.state == QuantumState.TRAVELING) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.arrival_in, format.duration(quantum.etaSeconds?.roundToLong())),
                Modifier.weight(1f), style = Numbers.copy(fontSize = 16.sp),
            )
            Text(format.distance(quantum.remainingMeters), style = Numbers.copy(fontSize = 16.sp))
        }
    }
}

/** Every system with a light and a word, so that colour is never the only signal. */
@Composable
private fun PowerPanel(systems: Map<PowerSystem, Boolean>) = Panel(title = stringResource(R.string.power_systems)) {
    systems.entries.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { (system, on) ->
                Row(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).height(14.dp).background(if (on) Palette.data else Palette.caution))
                    Text(
                        stringResource(system.label()), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (on) Palette.text else Palette.caution, style = MaterialTheme.typography.bodyMedium,
                    )
                    Caps(
                        stringResource(if (on) R.string.switch_on else R.string.switch_off),
                        color = if (on) Palette.dim else Palette.caution, style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (row.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@StringRes
private fun PowerSystem.label(): Int = when (this) {
    PowerSystem.POWER_PLANTS -> R.string.power_plants
    PowerSystem.ENGINES -> R.string.power_engines
    PowerSystem.WEAPONS -> R.string.weapons
    PowerSystem.SHIELD_GENERATORS -> R.string.shields
    PowerSystem.SHIELD_EMITTERS -> R.string.power_emitters
    PowerSystem.COOLERS -> R.string.power_coolers
    PowerSystem.SENSORS -> R.string.power_sensors
    PowerSystem.LIFE_SUPPORT -> R.string.power_life
    PowerSystem.GRAVITY -> R.string.power_gravity
}

@Composable
private fun WeaponsPanel(weapons: Weapons) = Panel(title = stringResource(R.string.weapons)) {
    if (weapons.total > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(weapons.group, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.weapons_ready, weapons.ready, weapons.total), color = Palette.dim, style = MaterialTheme.typography.bodyMedium)
        }
    }
    weapons.guns.forEach { gun ->
        Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (gun.count > 1) "${gun.count} \u00d7 ${gun.name}" else gun.name, Modifier.weight(1f), maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = if (gun.inGroup) Palette.text else Palette.dim,
                style = MaterialTheme.typography.bodyMedium,
            )
            Caps(
                stringResource(
                    when {
                        !gun.powered -> R.string.switch_off
                        !gun.ready -> R.string.gun_blocked
                        !gun.inGroup -> R.string.gun_not_in_group
                        else -> R.string.gun_ready
                    },
                ),
                color = if (gun.powered && gun.ready) Palette.dim else Palette.caution,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        weapons.decoys?.let { Reading(stringResource(R.string.decoys), "$it", Modifier.weight(1f)) }
        weapons.noise?.let { Reading(stringResource(R.string.noise), "$it", Modifier.weight(1f)) }
    }
}
