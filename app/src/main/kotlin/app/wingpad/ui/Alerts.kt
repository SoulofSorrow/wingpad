package app.wingpad.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.wingpad.R
import app.wingpad.core.Alert

@StringRes
private fun Alert.label(): Int = when (this) {
    Alert.MISSILE -> R.string.alert_missile
    Alert.HIT -> R.string.alert_hit
    Alert.DOWNED -> R.string.alert_downed
    Alert.FUEL_LOW -> R.string.alert_fuel
    Alert.SHIELDS_LOW -> R.string.alert_shields
    Alert.ARRIVAL -> R.string.alert_arrival
}

private fun Alert.color(): Color = when (this) {
    Alert.MISSILE, Alert.HIT, Alert.DOWNED -> Palette.danger
    Alert.SHIELDS_LOW, Alert.FUEL_LOW -> Palette.caution
    Alert.ARRIVAL -> Palette.data
}

/** The names of the active alerts, read out by screen readers as soon as they appear. */
@Composable
fun AlertTags(alerts: Set<Alert>, modifier: Modifier = Modifier) = Row(
    modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    alerts.sorted().forEach { Tag(stringResource(it.label()), it.color()) }
}

/** A pulsing frame around the whole screen in the colour of the most urgent alert. It takes no touches. */
@Composable
fun AlertFrame(alerts: Set<Alert>) {
    val color = alerts.minOrNull()?.color() ?: return
    // About one pulse per second. Three or more flashes per second can trigger seizures.
    val strength by rememberInfiniteTransition(label = "alert")
        .animateFloat(1f, 0.25f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "alert")
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val depth = 36.dp.toPx()
            val line = 4.dp.toPx()
            val shades = listOf(color.copy(alpha = 0.55f), Color.Transparent)
            val top = Brush.verticalGradient(shades, 0f, depth)
            val bottom = Brush.verticalGradient(shades, size.height, size.height - depth)
            val left = Brush.horizontalGradient(shades, 0f, depth)
            val right = Brush.horizontalGradient(shades, size.width, size.width - depth)
            val flat = Size(size.width, depth)
            val tall = Size(depth, size.height)
            onDrawBehind {
                drawRect(top, size = flat, alpha = strength)
                drawRect(bottom, Offset(0f, size.height - depth), flat, alpha = strength)
                drawRect(left, size = tall, alpha = strength)
                drawRect(right, Offset(size.width - depth, 0f), tall, alpha = strength)
                drawRect(color, size = Size(size.width, line), alpha = strength)
                drawRect(color, Offset(0f, size.height - line), Size(size.width, line), alpha = strength)
                drawRect(color, size = Size(line, size.height), alpha = strength)
                drawRect(color, Offset(size.width - line, 0f), Size(line, size.height), alpha = strength)
            }
        },
    )
}
