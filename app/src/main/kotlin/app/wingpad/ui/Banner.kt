package app.wingpad.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import app.wingpad.R
import kotlin.random.Random

/**
 * The strip at the top: a planet seen from orbit, drawn from scratch, or the player's own [picture].
 * A picture with transparent parts, such as a logo, is shown whole; any other one fills the strip.
 */
@Composable
fun Banner(picture: Bitmap?, height: Dp) = Box(Modifier.fillMaxWidth().height(height).clipToBounds().orbit()) {
    if (picture != null) {
        Image(
            remember(picture) { picture.asImageBitmap() }, stringResource(R.string.banner_picture), Modifier.fillMaxSize(),
            contentScale = if (picture.hasAlpha()) ContentScale.Fit else ContentScale.Crop,
        )
        return@Box
    }
    Column(Modifier.align(Alignment.CenterStart).padding(horizontal = height / 4)) {
        Caps(
            stringResource(R.string.app_name), color = Palette.text,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.32.em),
        )
        Caps(
            stringResource(R.string.banner_subtitle), color = Palette.data,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.14.em),
        )
    }
}

private fun Modifier.orbit(): Modifier = drawWithCache {
    val h = size.height
    val random = Random(42)
    // None behind the writing on the left.
    val clear = h * 5
    val stars = List(60) { Triple(Offset(clear + random.nextFloat() * (size.width - clear), random.nextFloat() * h), random.nextFloat(), random.nextFloat()) }

    // On a narrow screen the planet moves aside and the writing gets a dark ground.
    val narrow = size.width < h * 12
    val veil = Brush.horizontalGradient(0.35f to Palette.panel, 0.9f to Color.Transparent)

    // Only the upper edge of the planet is in view.
    val radius = h * 5.5f
    val centre = Offset(size.width - h * (if (narrow) 1.2f else 3.6f), h * 0.42f + radius)
    val haze = radius * 1.14f
    val ground = Brush.radialGradient(
        0.9f to Palette.background, 0.985f to Palette.litLow, 1f to Palette.data,
        center = centre, radius = radius,
    )
    val air = Brush.radialGradient(
        radius / haze to Palette.data.copy(alpha = 0.55f), (radius / haze + 1f) / 2 to Palette.data.copy(alpha = 0.12f), 1f to Color.Transparent,
        center = centre, radius = haze,
    )
    val sun = centre + Offset(h * (if (narrow) 0.35f else 1.15f), -radius * (if (narrow) 1f else 0.985f))
    val dawn = Brush.radialGradient(
        0f to Color.White, 0.06f to Color.White.copy(alpha = 0.75f), 0.3f to Palette.data.copy(alpha = 0.35f), 1f to Color.Transparent,
        center = sun, radius = h * 0.9f,
    )
    val flare = Brush.horizontalGradient(
        listOf(Color.Transparent, Color.White.copy(alpha = 0.8f), Color.Transparent), sun.x - h * 2.2f, sun.x + h * 2.2f,
    )

    // A ship leaves the planet, with a trail behind it.
    val ship = Offset(size.width - h * 5.6f, h * 0.36f)
    val s = h * 0.13f
    val hull = Path().apply {
        moveTo(ship.x - s * 1.6f, ship.y - s * 0.75f)
        lineTo(ship.x + s, ship.y + s * 0.1f)
        lineTo(ship.x + s * 0.2f, ship.y + s * 0.85f)
        lineTo(ship.x + s * 0.1f, ship.y + s * 0.3f)
        close()
    }
    val tail = Offset(ship.x + h * 2.4f, ship.y + h * 0.62f)
    val trail = Brush.linearGradient(listOf(Palette.data, Color.Transparent), ship, tail)
    val edge = Brush.horizontalGradient(listOf(Palette.data, Palette.line, Palette.line, Palette.data))

    onDrawBehind {
        drawRect(Palette.panel)
        for ((at, light, extent) in stars) drawCircle(Color.White, h * (0.006f + 0.012f * extent), at, alpha = 0.2f + 0.6f * light)
        drawCircle(air, haze, centre)
        drawCircle(ground, radius, centre)
        drawCircle(Palette.data, radius, centre, style = Stroke(h * 0.012f))
        drawCircle(dawn, h * 0.9f, sun)
        drawLine(flare, Offset(sun.x - h * 2.2f, sun.y), Offset(sun.x + h * 2.2f, sun.y), h * 0.015f)
        if (narrow) {
            drawRect(veil)
        } else {
            drawLine(trail, ship + Offset(s * 0.4f, s * 0.35f), tail, h * 0.022f)
            drawPath(hull, Palette.text)
        }
        drawLine(edge, Offset(0f, h - 1f), Offset(size.width, h - 1f), 2f)
    }
}
