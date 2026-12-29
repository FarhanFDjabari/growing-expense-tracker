package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** A soft background and the text or icon color that is readable on it. */
data class Tint(val container: Color, val content: Color)

/**
 * Every color of the app, by what it means. Components never name a color value themselves.
 * PaletteTest checks that every pair used for text is readable.
 */
data class Palette(
    /** Behind everything. */
    val background: Color,
    /** Panels, on top of the background. */
    val panel: Color,
    /** Tracks of bars, and other quiet areas inside a panel. */
    val quiet: Color,
    val line: Color,
    val ink: Color,
    /** Secondary text. */
    val mutedInk: Color,
    /** Actions, links and bars. */
    val primary: Color,
    val onPrimary: Color,
    /** The one dark panel that stands out. */
    val hero: Color,
    val onHero: Color,
    val mutedOnHero: Color,
    /** Marigold. Only small, for what should catch the eye. */
    val accent: Color,
    /** The selected filter or choice. */
    val selected: Tint,
    val income: Tint,
    /** The amount of an expense in a list, and what a transfer takes out of an account. Clearly another red than [danger], which says that something is wrong. */
    val expense: Color,
    /** Close to a limit. */
    val warning: Tint,
    /** Only for a real problem: overdue, over the limit, below zero, an error. Spending itself is not one, see [expense]. */
    val danger: Tint,
    /** Tell sources, categories and people apart, together with their first letter. */
    val tints: List<Tint>,
    /**
     * The same six colors for large areas, such as the slices of a chart. Any two of them can be next to each other, so
     * they were chosen to stay apart for people who see colors differently as well.
     */
    val slices: List<Color>,
) {
    fun tintFor(id: Long): Tint = tints[(id % tints.size).toInt()]

    /** The slice of an item, in the color of its [tintFor]. The next six get another shade, so a chart rarely has the same twice. */
    fun sliceFor(id: Long): Color {
        val color = slices[(id % slices.size).toInt()]
        return if (id / slices.size % 2 == 0L) color else lerp(color, ink, 0.45f)
    }
}

val LightPalette = Palette(
    background = Color(0xFFEFF3F2),
    panel = Color(0xFFFFFFFF),
    quiet = Color(0xFFE3EAE8),
    line = Color(0xFFC5D0CD),
    ink = Color(0xFF10211F),
    mutedInk = Color(0xFF50625E),
    primary = Color(0xFF0E5257),
    onPrimary = Color(0xFFFFFFFF),
    hero = Color(0xFF0C3B40),
    onHero = Color(0xFFF3F9F7),
    mutedOnHero = Color(0xFFA9C8C5),
    accent = Color(0xFFFFB938),
    selected = Tint(Color(0xFFFFE2A6), Color(0xFF402A00)),
    income = Tint(Color(0xFFD3F0E2), Color(0xFF07674A)),
    expense = Color(0xFFBF1B38),
    warning = Tint(Color(0xFFFFE9BF), Color(0xFF7A4E00)),
    danger = Tint(Color(0xFFFBE0DA), Color(0xFFA32A18)),
    tints = listOf(
        Tint(Color(0xFFCFEAE8), Color(0xFF0E4A4F)),
        Tint(Color(0xFFFFE6B5), Color(0xFF664200)),
        Tint(Color(0xFFFFD9CC), Color(0xFF872B12)),
        Tint(Color(0xFFE3DCFA), Color(0xFF47318F)),
        Tint(Color(0xFFD3E4FC), Color(0xFF1D4785)),
        Tint(Color(0xFFDDEFC3), Color(0xFF38560F)),
    ),
    slices = listOf(Color(0xFF16BFCD), Color(0xFFE1A13A), Color(0xFF843B1A), Color(0xFFAF65D6), Color(0xFF0055A6), Color(0xFF3F8A1F)),
)

val DarkPalette = Palette(
    background = Color(0xFF0B1413),
    panel = Color(0xFF14201F),
    quiet = Color(0xFF243432),
    line = Color(0xFF3C4E4B),
    ink = Color(0xFFE6EFED),
    mutedInk = Color(0xFFA0B4B0),
    primary = Color(0xFF8CD3D0),
    onPrimary = Color(0xFF00363A),
    hero = Color(0xFF12464B),
    onHero = Color(0xFFF3F9F7),
    mutedOnHero = Color(0xFFB0CFCC),
    accent = Color(0xFFFFB938),
    selected = Tint(Color(0xFF5A4000), Color(0xFFFFE2A6)),
    income = Tint(Color(0xFF0F3F2F), Color(0xFF7CDDB4)),
    expense = Color(0xFFFF93A6),
    warning = Tint(Color(0xFF4A3300), Color(0xFFFFCE73)),
    danger = Tint(Color(0xFF5C1B0F), Color(0xFFFFB4A5)),
    tints = listOf(
        Tint(Color(0xFF1B4347), Color(0xFFA8E0DD)),
        Tint(Color(0xFF4D3708), Color(0xFFFFD98A)),
        Tint(Color(0xFF57291B), Color(0xFFFFBFA8)),
        Tint(Color(0xFF3A2F66), Color(0xFFCFC2FF)),
        Tint(Color(0xFF1F3B62), Color(0xFFB5D2FF)),
        Tint(Color(0xFF33470F), Color(0xFFCBE59B)),
    ),
    slices = listOf(Color(0xFF0FB0B4), Color(0xFF8F5F07), Color(0xFFD57B72), Color(0xFFAE7EEA), Color(0xFF4B70B0), Color(0xFF589908)),
)

/** The same palette for Material's own components: menus, dialogs, date pickers and text fields. */
internal fun Palette.toMaterial(dark: Boolean): ColorScheme =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = tints[0].container,
        onPrimaryContainer = tints[0].content,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = selected.container,
        onSecondaryContainer = selected.content,
        tertiary = income.content,
        onTertiary = income.container,
        tertiaryContainer = income.container,
        onTertiaryContainer = income.content,
        error = danger.content,
        onError = danger.container,
        errorContainer = danger.container,
        onErrorContainer = danger.content,
        background = background,
        onBackground = ink,
        surface = background,
        onSurface = ink,
        surfaceVariant = quiet,
        onSurfaceVariant = mutedInk,
        surfaceTint = primary,
        surfaceBright = panel,
        surfaceDim = quiet,
        surfaceContainerLowest = panel,
        surfaceContainerLow = panel,
        surfaceContainer = panel,
        surfaceContainerHigh = panel,
        surfaceContainerHighest = quiet,
        outline = mutedInk,
        outlineVariant = line,
    )
