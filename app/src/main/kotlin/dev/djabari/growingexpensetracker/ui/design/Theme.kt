package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.djabari.growingexpensetracker.R

/** IBM Plex Sans: every digit has the same width, so amounts line up, and it has every currency symbol. */
private val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) =
    TextStyle(fontFamily = Plex, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.em)

private val AppTypography = Typography(
    // Amounts, from the hero down
    displayMedium = style(44, 52, FontWeight.Medium, -0.03),
    displaySmall = style(34, 42, FontWeight.Medium, -0.025),
    headlineMedium = style(28, 36, FontWeight.SemiBold, -0.02),
    headlineSmall = style(22, 30, FontWeight.SemiBold, -0.015),
    // Titles
    titleLarge = style(20, 28, FontWeight.SemiBold, -0.01),
    titleMedium = style(16, 24, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    // Text
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.Medium),
)

object Radius {
    val panel = 24.dp
    val control = 16.dp
    val tile = 12.dp
}

object Space {
    /** Between the edge of the screen and a panel, and inside a panel. */
    val edge = 16.dp
    /** Between two panels. */
    val gap = 12.dp
}

private val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The app's own colors. Text styles and shapes come from [MaterialTheme]. */
val palette: Palette
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current

@Composable
fun ExpenseTrackerTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkPalette else LightPalette
    // Without a Scaffold or Surface around it, such as in the quick entry over another app, everything would be black, in dark mode too.
    CompositionLocalProvider(LocalPalette provides colors, LocalContentColor provides colors.ink) {
        MaterialTheme(
            colorScheme = colors.toMaterial(dark),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(Radius.tile),
                small = RoundedCornerShape(Radius.tile),
                medium = RoundedCornerShape(Radius.control),
                large = RoundedCornerShape(Radius.panel),
                extraLarge = RoundedCornerShape(28.dp),
            ),
            typography = AppTypography,
            content = content,
        )
    }
}
