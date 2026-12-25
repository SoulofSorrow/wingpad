package app.wingpad.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The look of a ship display, drawn from scratch: no artwork of the game is used.

val PanelCut = 14.dp
val PanelShape = CutCornerShape(topEnd = PanelCut, bottomStart = PanelCut)
val KeyCut = 10.dp
val KeyShape = CutCornerShape(topEnd = KeyCut, bottomStart = KeyCut)
val SmallShape = CutCornerShape(topEnd = 5.dp, bottomStart = 5.dp)

/** Capital letters on screen only. Screen readers and tests get the text as it was written. */
@Composable
fun Caps(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
) = Text(
    text.uppercase(LocalConfiguration.current.locales[0]),
    modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
    color = color,
    style = style,
    textAlign = textAlign,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** Dark glass with light falling in from above and a faint grid of measuring points. */
fun Modifier.backdrop(): Modifier = drawWithCache {
    val step = 32.dp.toPx()
    val arm = 2.dp.toPx()
    val glow = Brush.radialGradient(
        listOf(Palette.glow, Color.Transparent),
        Offset(size.width / 2, -size.height * 0.1f), size.maxDimension * 0.75f,
    )
    val marks = Path().apply {
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) {
                moveTo(x - arm, y)
                lineTo(x + arm, y)
                moveTo(x, y - arm)
                lineTo(x, y + arm)
                x += step
            }
            y += step
        }
    }
    onDrawBehind {
        drawRect(Palette.background)
        drawRect(glow)
        drawPath(marks, Palette.line, alpha = 0.45f, style = Stroke(1f))
    }
}

/** A pane with two cut corners, a hairline around it and bright brackets at the corners that stay square. */
fun Modifier.frame(shape: CutCornerShape, fill: Brush, line: Color, bracket: Color, bracketLength: Dp = 14.dp): Modifier =
    clip(shape).background(fill).border(1.dp, line, shape).drawWithContent {
        drawContent()
        val length = bracketLength.toPx()
        val width = 2.dp.toPx()
        val edge = width / 2
        fun stroke(from: Offset, to: Offset) = drawLine(bracket, from, to, width, StrokeCap.Square)
        stroke(Offset(edge, edge), Offset(length, edge))
        stroke(Offset(edge, edge), Offset(edge, length))
        stroke(Offset(size.width - edge, size.height - edge), Offset(size.width - length, size.height - edge))
        stroke(Offset(size.width - edge, size.height - edge), Offset(size.width - edge, size.height - length))
    }

val PaneFill = Brush.verticalGradient(listOf(Palette.raised.copy(alpha = 0.85f), Palette.panel.copy(alpha = 0.92f)))
val LitFill = Brush.verticalGradient(listOf(Palette.lit, Palette.litLow))

/** The title of a panel with a marker in front and a rule that runs to the edge. */
@Composable
fun PanelTitle(title: String) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.width(4.dp).height(14.dp).background(Palette.data))
    Caps(title, color = Palette.data, style = MaterialTheme.typography.titleMedium)
    Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Palette.line, Color.Transparent))))
}

/** Slanted segments, lit up to [ratio]. The last one is lit in part, so small changes stay visible. */
fun Modifier.segments(ratio: Float, color: Color): Modifier = drawWithCache {
    val slant = size.height * 0.6f
    val gap = 3.dp.toPx()
    val count = ((size.width - slant) / 11.dp.toPx()).toInt().coerceAtLeast(1)
    val step = (size.width - slant + gap) / count
    fun part(from: Float, width: Float) = Path().apply {
        moveTo(from + slant, 0f)
        lineTo(from + slant + width, 0f)
        lineTo(from + width, size.height)
        lineTo(from, size.height)
        close()
    }
    val whole = step - gap
    val off = Path()
    val on = Path()
    repeat(count) { index ->
        off.addPath(part(index * step, whole))
        val lit = (ratio * count - index).coerceIn(0f, 1f)
        if (lit > 0f) on.addPath(part(index * step, whole * lit))
    }
    onDrawBehind {
        drawPath(off, Palette.line)
        drawPath(on, color)
    }
}

@Composable
fun HudButton(label: String, onClick: () -> Unit) =
    Button(onClick, shape = KeyShape) { Caps(label, style = MaterialTheme.typography.labelLarge) }

@Composable
fun HudOutlinedButton(label: String, onClick: () -> Unit) =
    OutlinedButton(onClick, shape = KeyShape, border = BorderStroke(1.dp, Palette.edge)) {
        Caps(label, style = MaterialTheme.typography.labelLarge)
    }

/** A bar of light with a soft halo, as on a lit switch. */
fun Modifier.lightBar(color: Color, lit: Boolean): Modifier = drawWithCache {
    val middle = Offset(size.width / 2, size.height / 2)
    val halo = Brush.radialGradient(listOf(color.copy(alpha = 0.5f), Color.Transparent), middle, size.width)
    onDrawBehind {
        if (lit) drawCircle(halo, size.width, middle)
        drawRect(color)
    }
}
