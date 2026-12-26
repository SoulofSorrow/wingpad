package app.wingpad.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wingpad.AppViewModel
import app.wingpad.R
import app.wingpad.Settings
import app.wingpad.core.ActionCatalog
import app.wingpad.core.ActionGroup
import app.wingpad.core.ActionInfo
import app.wingpad.core.DeckLayout
import app.wingpad.core.DeckPage
import app.wingpad.core.LinkState
import app.wingpad.core.OwnKey
import app.wingpad.core.PageKey
import app.wingpad.core.Telemetry
import app.wingpad.core.cleanPageName
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.launch

@Composable
fun DeckScreen(
    model: AppViewModel,
    settings: Settings,
    telemetry: Telemetry?,
    state: LinkState,
    fillScreen: Boolean,
    editing: Boolean,
    onEdit: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val page by model.page.collectAsStateWithLifecycle()
    val offered by model.actions.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val holdable = remember(offered) { offered.orEmpty().filter { it.holdable }.map { it.name }.toSet() }
    val known = remember(offered) { offered?.map { it.name }?.toSet() }
    val live = state is LinkState.Online
    val buttons = settings.layout.buttons(page)
    val own = page as? OwnKey

    // The tools above the buttons are left out, so that the size does not change when they appear.
    val width = maxWidth - 24.dp
    val fitting = if (fillScreen) deckColumns(width, maxHeight - PAGE_ROW_HEIGHT - 16.dp, buttons.size) else columnsOf(width, TILE_MIN_WIDTH)
    val most = columnsOf(width, SMALLEST_TILE).coerceAtLeast(fitting)
    val fewest = min(2, fitting)
    val columns = (fitting - settings.buttonSize).coerceIn(fewest, most)

    fun edit(change: (DeckLayout) -> DeckLayout) = model.change { it.copy(layout = change(it.layout)) }

    Column(Modifier.fillMaxSize()) {
        PageRow(settings.layout, page, model::openPage) { adding = true }
        if (known != null && known.isEmpty()) {
            Text(stringResource(R.string.actions_off), Modifier.padding(16.dp, 4.dp), color = Palette.caution)
        }
        if (editing) {
            EditTools(
                smaller = R.string.buttons_smaller,
                larger = R.string.buttons_larger,
                canShrink = columns < most,
                canGrow = columns > fewest,
                // Counted from what is on screen, so that every press shows an effect.
                onResize = { steps -> model.change { it.copy(buttonSize = fitting - columns + steps) } },
                reset = if (own == null) R.string.reset_page else R.string.delete_page,
                onReset = {
                    if (own != null) edit { it.delete(own) }
                    else model.change { it.copy(layout = it.layout.reset(page), buttonSize = 0) }
                },
            ) {
                TextButton({ picking = true }) { Caps("+ " + stringResource(R.string.add_button)) }
                if (own != null) TextButton({ renaming = true }) { Caps(stringResource(R.string.rename_page)) }
            }
        }
        val grid = rememberLazyGridState()
        val reorder = rememberReorder(grid)
        if (buttons.isEmpty() && !editing) {
            Text(stringResource(R.string.empty_page), Modifier.padding(16.dp), color = Palette.dim)
        }
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.weight(1f).padding(start = 12.dp, top = 4.dp, end = 12.dp)
                .reorders(reorder, editing, movable = { it in buttons }) { from, to -> edit { it.moveTo(page, "$from", "$to") } },
            state = grid,
            // Otherwise the grid takes the finger away from the drag.
            userScrollEnabled = reorder.dragged == null,
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
            verticalArrangement = Arrangement.spacedBy(TILE_GAP),
        ) {
            items(buttons, key = { it }) { action ->
                val info = ActionCatalog.info(action)
                Box(if (reorder.dragged == action) Modifier.lifted(reorder) else Modifier.animateItem()) {
                    if (editing) {
                        EditTile(
                            info,
                            onMove = { offset -> edit { it.move(page, action, offset) } },
                            onRemove = { edit { it.remove(page, action) } },
                        )
                    } else {
                        // Labels grow and shrink with the buttons the player has resized.
                        LabelScale(fitting.toFloat() / columns) {
                            ActionTile(
                                info = info,
                                on = telemetry?.toggles?.get(action),
                                available = live && (known == null || action in known),
                                holdable = action in holdable,
                            ) { long ->
                                if (settings.vibrate) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                model.press(action, if (long) settings.holdMs else null)
                            }
                        }
                    }
                }
            }
        }
    }
    if (picking) {
        ActionPicker(
            candidates = remember(offered, page, settings.layout) {
                val names = offered?.map { it.name }?.takeIf { it.isNotEmpty() } ?: ActionCatalog.all.map { it.name }
                (names - settings.layout.buttons(page).toSet()).map(ActionCatalog::info).sortedBy { it.group }
            },
            onPick = { action -> edit { it.add(page, action) } },
            onClose = { picking = false },
        )
    }
    if (adding) {
        NameDialog(R.string.new_page, "", onClose = { adding = false }) { name ->
            // Editing starts first, so that "discard" removes the new page again.
            onEdit()
            model.addPage(name)
        }
    }
    if (renaming && own != null) {
        NameDialog(R.string.rename_page, own.label(settings.layout), onClose = { renaming = false }) { name -> edit { it.rename(own, name) } }
    }
}

@Composable
private fun LabelScale(factor: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * factor.coerceIn(0.75f, 1.6f), density.fontScale),
        content = content,
    )
}

private val PAGE_ROW_HEIGHT = 48.dp
private const val TILE_RATIO = 1.15f
private val TILE_GAP = 8.dp
private val TILE_MIN_WIDTH = 104.dp
private val TILE_MAX_WIDTH = 170.dp

/** The smallest a player can make a button; below that a finger misses it. */
private val SMALLEST_TILE = 76.dp

private fun columnsOf(width: Dp, tile: Dp): Int = ((width + TILE_GAP) / (tile + TILE_GAP)).toInt().coerceAtLeast(1)

/** The fewest columns, hence the largest tiles, that show [count] tiles without scrolling. */
internal fun deckColumns(width: Dp, height: Dp, count: Int): Int {
    fun columnsFor(tile: Dp) = (width + TILE_GAP) / (tile + TILE_GAP)
    val most = columnsOf(width, TILE_MIN_WIDTH)
    val fewest = ceil(columnsFor(TILE_MAX_WIDTH)).toInt().coerceIn(1, most)
    return (fewest..most).firstOrNull { columns ->
        val tile = (width - TILE_GAP * (columns - 1)) / columns / TILE_RATIO
        val rows = (count + columns - 1) / columns
        tile * rows + TILE_GAP * (rows - 1) <= height
    } ?: most
}

@Composable
private fun PageRow(layout: DeckLayout, selected: PageKey, onSelect: (PageKey) -> Unit, onAdd: () -> Unit) {
    val list = rememberLazyListState()
    val pages = layout.keys
    LaunchedEffect(selected) { list.animateScrollToItem((pages.indexOf(selected) - 1).coerceAtLeast(0)) }
    // The key for a new page stays in sight, however many pages there are.
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(Modifier.weight(1f, fill = false), list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(pages) { page -> PageChip(page.label(layout), page == selected) { onSelect(page) } }
        }
        val description = stringResource(R.string.new_page)
        PageChip("+", false, Modifier.semantics { contentDescription = description }, MaterialTheme.typography.titleLarge, onAdd)
    }
}

@Composable
private fun PageChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    onClick: () -> Unit,
) = FilterChip(
    selected, onClick,
    { Caps(label, style = style) },
    modifier,
    shape = SmallShape,
    colors = FilterChipDefaults.filterChipColors(
        containerColor = Palette.panel, labelColor = Palette.dim,
        selectedContainerColor = Palette.data, selectedLabelColor = Palette.onData,
    ),
    border = FilterChipDefaults.filterChipBorder(true, selected, borderColor = Palette.line),
)

/** Asks for the name of an own page. */
@Composable
private fun NameDialog(@StringRes title: Int, old: String, onClose: () -> Unit, onName: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf(old) }
    val name = cleanPageName(typed)
    fun save() {
        if (name.isEmpty()) return
        onName(name)
        onClose()
    }
    AlertDialog(
        onClose,
        confirmButton = { TextButton(::save, enabled = name.isNotEmpty()) { Caps(stringResource(R.string.save_name)) } },
        dismissButton = { TextButton(onClose) { Caps(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(title), style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                typed, { typed = it }, label = { Text(stringResource(R.string.page_name)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
        },
        containerColor = Palette.panel,
    )
}

@Composable
private fun Tile(
    modifier: Modifier = Modifier,
    fillBrush: Brush = PaneFill,
    border: Color = Palette.line,
    bracket: Color = Palette.edge,
    fill: () -> Float = { 0f },
    content: @Composable BoxScope.() -> Unit,
) = Box(
    Modifier.fillMaxWidth().aspectRatio(TILE_RATIO).frame(KeyShape, fillBrush, border, bracket).then(modifier)
        .drawBehind {
            val part = fill()
            if (part > 0f) drawRect(Palette.danger, size = Size(size.width * part, size.height), alpha = 0.45f)
        }
        .padding(horizontal = 5.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
    content = content,
)

/** One button of the deck. [on] is the state reported by the game, never a guess from the last press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionTile(info: ActionInfo, on: Boolean?, available: Boolean, holdable: Boolean, onPress: (long: Boolean) -> Unit) {
    val press by rememberUpdatedState(onPress)
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val label = info.label(LocalConfiguration.current.locales[0])
    val stateText = when {
        !available -> stringResource(R.string.not_offered)
        on == true -> stringResource(R.string.switch_on)
        on == false -> stringResource(R.string.switch_off)
        else -> ""
    }
    val holdText = stringResource(R.string.long_press)

    val input = when {
        info.confirm -> Modifier
            .pointerInput(info.name) {
                detectTapGestures(
                    onPress = {
                        val filling = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(CONFIRM_MS, easing = LinearEasing))
                            press(false)
                        }
                        tryAwaitRelease()
                        filling.cancel()
                        scope.launch { progress.animateTo(0f, tween(150)) }
                    },
                )
            }
            .semantics {
                role = Role.Button
                onLongClick(holdText) {
                    press(false)
                    true
                }
            }
        holdable -> Modifier.combinedClickable(
            role = Role.Button,
            onLongClickLabel = holdText,
            onLongClick = { press(true) },
        ) { press(false) }
        else -> Modifier.combinedClickable(role = Role.Button) { press(false) }
    }
    Tile(
        Modifier.alpha(if (available) 1f else 0.4f).semantics(mergeDescendants = true) {
            contentDescription = label
            if (stateText.isNotEmpty()) stateDescription = stateText
        }.then(input),
        fill = { progress.value },
        fillBrush = if (on == true) LitFill else PaneFill,
        border = when {
            info.confirm -> Palette.danger.copy(alpha = 0.55f)
            on == true -> Palette.data
            else -> Palette.line
        },
        bracket = when {
            info.confirm -> Palette.danger
            on == true -> Palette.data
            else -> Palette.edge
        },
    ) {
        val hint = if (info.confirm) R.string.hold_to_confirm else R.string.long_press
        Column(Modifier.fillMaxSize().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ActionIcon(
                info,
                when {
                    info.confirm -> Palette.danger
                    on == true -> Palette.text
                    on == false -> Palette.dim
                    else -> Palette.data
                },
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    label.uppercase(LocalConfiguration.current.locales[0]), Modifier.clearAndSetSemantics {},
                    textAlign = TextAlign.Center, fontSize = 13.sp, lineHeight = 15.sp,
                    color = if (on == false) Palette.dim else Palette.text,
                    fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto),
                )
            }
            if (info.confirm || holdable) {
                Text(
                    stringResource(hint), fontSize = 11.sp, lineHeight = 12.sp,
                    color = if (info.confirm) Palette.danger else Palette.dim, maxLines = 1,
                )
            }
        }
        if (on != null) {
            Box(
                Modifier.align(Alignment.TopCenter).width(32.dp).height(4.dp)
                    .lightBar(if (on) Palette.data else Palette.line, on),
            )
        }
    }
}

/** Takes a fixed part of the height of a button, so that it grows and shrinks with it. */
@Composable
private fun ActionIcon(info: ActionInfo, color: Color) = Icon(
    painterResource(actionIcon(info.name) ?: R.drawable.nav_deck), contentDescription = null,
    Modifier.fillMaxHeight(0.4f).aspectRatio(1f), tint = color,
)

/** A button while the page is being arranged. It is dragged to move it; screen readers get actions instead. */
@Composable
private fun EditTile(info: ActionInfo, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    val label = info.label(LocalConfiguration.current.locales[0])
    val before = stringResource(R.string.move_left)
    val after = stringResource(R.string.move_right)
    Tile(
        Modifier.semantics {
            contentDescription = label
            customActions = listOf(
                CustomAccessibilityAction(before) { onMove(-1); true },
                CustomAccessibilityAction(after) { onMove(1); true },
            )
        },
        border = Palette.data,
    ) {
        Column(Modifier.fillMaxSize().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ActionIcon(info, Palette.dim)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    label, Modifier.clearAndSetSemantics {}, textAlign = TextAlign.Center, fontSize = 13.sp, lineHeight = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.align(Alignment.TopEnd)) {
            EditKey("\u00d7", "$label: ${stringResource(R.string.remove)}", Palette.danger, onRemove)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionPicker(candidates: List<ActionInfo>, onPick: (String) -> Unit, onClose: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(candidates, query, locale) {
        candidates.filter { it.label(locale).contains(query.trim(), true) || it.english.contains(query.trim(), true) }
    }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.panel) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            label = { Text(stringResource(R.string.search_actions)) }, singleLine = true,
        )
        if (matches.isEmpty()) Text(stringResource(R.string.no_matches), Modifier.padding(16.dp), color = Palette.dim)
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 240.dp)) {
            matches.groupBy { it.group }.forEach { (group, actions) ->
                item(key = group) {
                    Text(
                        stringResource(group.label()), Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp),
                        style = MaterialTheme.typography.titleMedium, color = Palette.data,
                    )
                }
                items(actions, key = { it.name }) { info ->
                    ListItem(
                        headlineContent = { Text(info.label(locale)) },
                        leadingContent = {
                            Icon(painterResource(actionIcon(info.name) ?: R.drawable.nav_deck), contentDescription = null, tint = Palette.data)
                        },
                        modifier = Modifier.combinedClickable(role = Role.Button) { onPick(info.name) },
                        colors = ListItemDefaults.colors(containerColor = Palette.panel),
                    )
                }
            }
        }
    }
}

@StringRes
private fun DeckPage.label(): Int = when (this) {
    DeckPage.FLIGHT -> R.string.page_flight
    DeckPage.ASSIST -> R.string.page_assist
    DeckPage.COMBAT -> R.string.page_combat
    DeckPage.SHIP -> R.string.page_ship
    DeckPage.MINING -> R.string.page_mining
    DeckPage.SALVAGE -> R.string.page_salvage
    DeckPage.SCAN -> R.string.page_scan
    DeckPage.ON_FOOT -> R.string.page_on_foot
    DeckPage.EMOTES -> R.string.page_emotes
}

@Composable
private fun PageKey.label(layout: DeckLayout): String = when (this) {
    is DeckPage -> stringResource(label())
    is OwnKey -> layout.own.find { it.id == id }?.name.orEmpty().ifEmpty { stringResource(R.string.page_own) }
}

@StringRes
private fun ActionGroup.label(): Int = when (this) {
    ActionGroup.SHIP -> R.string.group_ship
    ActionGroup.DOORS -> R.string.group_doors
    ActionGroup.MODES -> R.string.group_modes
    ActionGroup.FLIGHT -> R.string.group_flight
    ActionGroup.IFCS -> R.string.group_ifcs
    ActionGroup.POWER -> R.string.group_power
    ActionGroup.WEAPONS -> R.string.group_weapons
    ActionGroup.MINING -> R.string.group_mining
    ActionGroup.SALVAGE -> R.string.group_salvage
    ActionGroup.SCAN -> R.string.group_scan
    ActionGroup.PLAYER -> R.string.group_player
    ActionGroup.COMMS -> R.string.group_comms
    ActionGroup.EMOTES -> R.string.group_emotes
    ActionGroup.OTHER -> R.string.group_other
}

private const val CONFIRM_MS = 1_500
