package app.wingpad.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wingpad.core.Format
import kotlin.math.floor

@Composable
fun rememberFormat(): Format {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { Format(locale) }
}

@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().frame(PanelShape, PaneFill, Palette.line, Palette.edge).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title != null) PanelTitle(title)
        content()
    }
}

@Composable
fun Reading(label: String, value: String, modifier: Modifier = Modifier, unit: String = "", size: TextUnit = 24.sp, color: Color = Palette.text) {
    Column(modifier) {
        Caps(label, style = MaterialTheme.typography.labelMedium, color = Palette.dim)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, Modifier.alignByBaseline(), style = Numbers.copy(fontSize = size, color = color), maxLines = 1)
            if (unit.isNotEmpty()) {
                Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelMedium, color = Palette.dim)
            }
        }
    }
}

/** A labelled bar. The value stands next to it, so colour is never the only signal. */
@Composable
fun LevelBar(label: String, ratio: Float?, value: String, modifier: Modifier = Modifier, color: Color = levelColor(ratio)) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Caps(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Palette.dim)
            Text(value, style = Numbers.copy(fontSize = 14.sp))
        }
        Box(Modifier.fillMaxWidth().height(9.dp).segments((ratio ?: 0f).coerceIn(0f, 1f), color))
    }
}

/** A compass strip that slides under a fixed marker. */
@Composable
fun HeadingTape(heading: Float, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = Numbers.copy(fontSize = 13.sp, color = Palette.dim)
    Canvas(modifier.fillMaxWidth().height(44.dp).clearAndSetSemantics { contentDescription = description }) {
        val perDegree = size.width / 90f
        val first = floor((heading - 50) / 10).toInt() * 10
        for (degree in first..first + 110 step 5) {
            val x = size.width / 2 + (degree - heading) * perDegree
            if (x < 0 || x > size.width) continue
            val major = degree % 10 == 0
            drawLine(
                if (major) Palette.dim else Palette.line,
                Offset(x, size.height),
                Offset(x, size.height - (if (major) 12.dp else 7.dp).toPx()),
                strokeWidth = 1.5.dp.toPx(),
            )
            if (degree % 30 != 0) continue
            val text = when (val shown = Math.floorMod(degree, 360)) {
                0 -> "N"
                90 -> "E"
                180 -> "S"
                270 -> "W"
                else -> "%03d".format(shown)
            }
            val laid = measurer.measure(text, style)
            val left = x - laid.size.width / 2
            if (left >= 0 && left + laid.size.width <= size.width) drawText(laid, topLeft = Offset(left, 6.dp.toPx()))
        }
        val middle = size.width / 2
        val half = 6.dp.toPx()
        drawPath(
            Path().apply {
                moveTo(middle - half, size.height)
                lineTo(middle + half, size.height)
                lineTo(middle, size.height - half * 1.6f)
                close()
            },
            Palette.data,
        )
    }
}

/** The shield faces as arcs around a simple hull: front on top, then back, left, right. */
@Composable
fun ShieldRing(faces: List<Float>, description: String, modifier: Modifier = Modifier) {
    Canvas(modifier.clearAndSetSemantics { contentDescription = description }) {
        val stroke = 9.dp.toPx()
        val side = size.minDimension - stroke
        val corner = Offset((size.width - side) / 2, (size.height - side) / 2)
        val spans = when (faces.size) {
            1 -> listOf(-90f to 360f)
            2 -> listOf(-174f to 168f, 6f to 168f)
            4 -> listOf(-129f to 78f, 51f to 78f, 141f to 78f, -39f to 78f)
            else -> emptyList()
        }
        spans.forEachIndexed { index, (start, sweep) ->
            fun arc(color: Color, part: Float) = drawArc(
                color, start + sweep * (1 - part) / 2, sweep * part, false, corner, Size(side, side),
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
            arc(Palette.line, 1f)
            if (faces[index] > 0f) arc(levelColor(faces[index]), faces[index])
        }
        val unit = side / 100
        val center = Offset(size.width / 2, size.height / 2)
        drawPath(
            Path().apply {
                moveTo(center.x, center.y - 26 * unit)
                lineTo(center.x + 6 * unit, center.y - 2 * unit)
                lineTo(center.x + 24 * unit, center.y + 14 * unit)
                lineTo(center.x + 24 * unit, center.y + 19 * unit)
                lineTo(center.x, center.y + 13 * unit)
                lineTo(center.x - 24 * unit, center.y + 19 * unit)
                lineTo(center.x - 24 * unit, center.y + 14 * unit)
                lineTo(center.x - 6 * unit, center.y - 2 * unit)
                close()
            },
            Palette.dim,
        )
    }
}

@Composable
fun Tag(text: String, color: Color = Palette.dim) = Caps(
    text,
    Modifier.background(color.copy(alpha = 0.14f), SmallShape).border(1.dp, color, SmallShape).padding(horizontal = 8.dp, vertical = 3.dp),
    color = color,
    style = MaterialTheme.typography.labelMedium,
)
