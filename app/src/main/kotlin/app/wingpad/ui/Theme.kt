package app.wingpad.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.wingpad.R

/** Dark only: the device sits next to a game screen, often in a dim room. */
object Palette {
    val background = Color(0xFF040912)
    val glow = Color(0xFF0E2947)
    val panel = Color(0xFF081322)
    val raised = Color(0xFF10233A)
    val line = Color(0xFF1D3552)
    val edge = Color(0xFF3B6A9A)
    val text = Color(0xFFEAF4FF)
    val dim = Color(0xFF8FB3D9)
    val data = Color(0xFF52B4FF)
    val onData = Color(0xFF03101F)
    val lit = Color(0xFF17528A)
    val litLow = Color(0xFF0D3157)
    val caution = Color(0xFFF0AC3C)
    val danger = Color(0xFFFF5A4D)
}

private val scheme = darkColorScheme(
    primary = Palette.data,
    onPrimary = Palette.onData,
    primaryContainer = Palette.litLow,
    onPrimaryContainer = Palette.text,
    secondary = Palette.data,
    onSecondary = Palette.onData,
    secondaryContainer = Palette.litLow,
    onSecondaryContainer = Palette.text,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.background,
    onSurface = Palette.text,
    surfaceVariant = Palette.panel,
    onSurfaceVariant = Palette.dim,
    surfaceContainerLowest = Palette.background,
    surfaceContainerLow = Palette.panel,
    surfaceContainer = Palette.panel,
    surfaceContainerHigh = Palette.raised,
    surfaceContainerHighest = Palette.raised,
    outline = Palette.edge,
    outlineVariant = Palette.line,
    error = Palette.danger,
    onError = Color(0xFF3B0805),
)

/** Saira, slightly narrowed: technical and wide enough to read at arm's length. */
@OptIn(ExperimentalTextApi::class)
private fun saira(weight: FontWeight) = Font(
    R.font.saira, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(88f)),
)

private val Saira = FontFamily(
    saira(FontWeight.Normal), saira(FontWeight.Medium), saira(FontWeight.SemiBold), saira(FontWeight.Bold),
)

/** Digits of equal width, so that running values do not jitter. */
val Numbers = TextStyle(
    fontFamily = Saira, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium, color = Palette.text,
    // Saira brings a lot of space above and below, which would tear a reading from its label.
    lineHeight = 1.15.em, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

private fun TextStyle.hud(weight: FontWeight? = fontWeight, spacing: TextUnit = 0.2.sp) =
    copy(fontFamily = Saira, fontWeight = weight, letterSpacing = spacing)

private val typography = Typography().run {
    copy(
        titleLarge = titleLarge.hud(FontWeight.Medium),
        titleMedium = titleMedium.hud(FontWeight.SemiBold, 1.2.sp).copy(fontSize = 15.sp),
        bodyLarge = bodyLarge.hud(),
        bodyMedium = bodyMedium.hud(),
        bodySmall = bodySmall.hud(),
        labelLarge = labelLarge.hud(FontWeight.SemiBold, 0.8.sp),
        labelMedium = labelMedium.hud(FontWeight.Medium, 0.6.sp).copy(fontSize = 13.sp),
        labelSmall = labelSmall.hud(FontWeight.Medium, 0.6.sp),
    )
}

@Composable
fun WingPadTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = scheme,
    typography = typography,
    shapes = Shapes(
        extraSmall = SmallShape,
        small = SmallShape,
        medium = KeyShape,
        large = PanelShape,
        extraLarge = PanelShape,
    ),
    content = content,
)
