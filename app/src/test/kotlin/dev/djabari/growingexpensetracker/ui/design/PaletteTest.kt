package dev.djabari.growingexpensetracker.ui.design

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** WCAG AA: 4.5 for text, 3 for shapes that carry meaning. */
@RunWith(RobolectricTestRunner::class)
class PaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `text is readable and bars can be seen in light and dark`() {
        mapOf("light" to LightPalette, "dark" to DarkPalette).forEach { (name, p) ->
            val text = buildMap {
                put("ink on background", p.ink to p.background)
                put("ink on panel", p.ink to p.panel)
                put("ink on quiet", p.ink to p.quiet)
                put("muted on background", p.mutedInk to p.background)
                put("muted on panel", p.mutedInk to p.panel)
                put("muted on quiet", p.mutedInk to p.quiet)
                put("link on panel", p.primary to p.panel)
                put("link on background", p.primary to p.background)
                put("button", p.onPrimary to p.primary)
                put("hero", p.onHero to p.hero)
                put("muted on hero", p.mutedOnHero to p.hero)
                put("link on hero", p.accent to p.hero)
                put("problem on hero", DarkPalette.danger.content to p.hero)
                put("income on panel", p.income.content to p.panel)
                put("expense on panel", p.expense to p.panel)
                put("expense on background", p.expense to p.background)
                // Behind a row that is picked.
                put("expense on selected", p.expense to p.selected.container)
                put("danger on panel", p.danger.content to p.panel)
                put("danger on background", p.danger.content to p.background)
                (p.tints + listOf(p.selected, p.income, p.warning, p.danger)).forEachIndexed { i, tint ->
                    put("tint $i", tint.content to tint.container)
                }
            }
            text.forEach { (use, pair) ->
                val value = contrast(pair.first, pair.second)
                assertTrue(value >= 4.5f, "$name: $use is $value")
            }
            listOf(p.primary, p.warning.content, p.danger.content, p.income.content).forEach {
                val value = contrast(it, p.quiet)
                assertTrue(value >= 3f, "$name: bar on its track is $value")
            }
        }
    }

    /** The widget can only use color resources. */
    @Test
    @Config(qualifiers = "notnight")
    fun `the widget has the same light colors`() = assertWidgetColors(LightPalette)

    @Test
    @Config(qualifiers = "night")
    fun `the widget has the same dark colors`() = assertWidgetColors(DarkPalette)

    private fun assertWidgetColors(palette: Palette) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun color(id: Int) = Color(context.getColor(id))
        assertTrue(contrast(color(R.color.widget_accent), color(R.color.widget_quiet)) >= 4.5f, "The text on the quiet button")
        mapOf(
            R.color.widget_panel to palette.hero, R.color.widget_ink to palette.onHero, R.color.widget_muted to palette.mutedOnHero,
            R.color.widget_accent to palette.accent, R.color.widget_on_accent to palette.hero,
            // The panel is dark in both modes, so a problem always has the color for dark.
            R.color.widget_danger to DarkPalette.danger.content,
        ).forEach { (resource, color) -> assertEquals(color, Color(context.getColor(resource)), context.resources.getResourceName(resource)) }
    }
}
