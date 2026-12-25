package app.wingpad.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wingpad.R
import app.wingpad.core.SplitLayout

/** A small key on something that is being edited. */
@Composable
fun EditKey(sign: String, description: String, color: Color, onClick: () -> Unit) = Box(
    Modifier.width(30.dp).height(44.dp).combinedClickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
) { Text(sign, color = color, fontSize = 24.sp) }

/** Tools for one kind of item: its size, adding one, and the way back to the default. */
@Composable
fun EditTools(
    @StringRes smaller: Int,
    @StringRes larger: Int,
    canShrink: Boolean,
    canGrow: Boolean,
    onResize: (Int) -> Unit,
    @StringRes reset: Int,
    onReset: () -> Unit,
    more: @Composable () -> Unit = {},
) = Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
    Text(stringResource(R.string.drag_hint), color = Palette.dim, style = MaterialTheme.typography.bodySmall)
    FlowRow(verticalArrangement = Arrangement.Center) {
        SizeKey("A\u2212", smaller, canShrink) { onResize(-1) }
        SizeKey("A+", larger, canGrow) { onResize(1) }
        more()
        TextButton(onReset) { Caps(stringResource(reset)) }
    }
}

@Composable
private fun SizeKey(sign: String, @StringRes description: Int, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(description)
    TextButton(onClick, Modifier.semantics { contentDescription = label }, enabled = enabled) { Text(sign, fontSize = 18.sp) }
}

/** Begins and ends editing. It stays in the same place, below the content. */
@Composable
fun EditBar(editing: Boolean, onEdit: () -> Unit, onDiscard: () -> Unit, onDone: () -> Unit, more: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.End,
) {
    if (editing) {
        more()
        TextButton(onDiscard) { Caps(stringResource(R.string.discard)) }
        HudButton(stringResource(R.string.done), onDone)
    } else {
        TextButton(onEdit) { Caps(stringResource(R.string.edit)) }
    }
}

/**
 * Cockpit and deck at once, on a tablet: next to each other, or above each other when it stands
 * upright. While [editing], a bar between them changes how they share the screen.
 */
@Composable
fun SplitScreen(
    sideBySide: Boolean,
    layout: SplitLayout,
    editing: Boolean,
    onChange: (SplitLayout) -> Unit,
    cockpit: @Composable () -> Unit,
    deck: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val length = with(LocalDensity.current) { (if (sideBySide) maxWidth else maxHeight).toPx() }
    // Follows the finger at once; saved when the finger lifts.
    var ratio by remember(layout) { mutableStateOf(layout.ratio) }
    val first = if (layout.deckFirst) deck else cockpit
    val second = if (layout.deckFirst) cockpit else deck
    val save by rememberUpdatedState { onChange(layout.resized(ratio)) }
    val handle = @Composable {
        val label = stringResource(R.string.split_handle)
        Box(
            Modifier.semantics { contentDescription = label }
                .draggable(
                    rememberDraggableState { by -> ratio = layout.resized(ratio + by / length).ratio },
                    if (sideBySide) Orientation.Horizontal else Orientation.Vertical,
                    onDragStopped = { save() },
                )
                .then(if (sideBySide) Modifier.fillMaxHeight().width(28.dp) else Modifier.fillMaxWidth().height(28.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.then(if (sideBySide) Modifier.size(5.dp, 72.dp) else Modifier.size(72.dp, 5.dp)).background(Palette.data))
        }
    }
    if (sideBySide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(ratio)) { first() }
            if (editing) handle()
            Box(Modifier.weight(1 - ratio)) { second() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(ratio)) { first() }
            if (editing) handle()
            Box(Modifier.weight(1 - ratio)) { second() }
        }
    }
}
