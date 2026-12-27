package dev.djabari.growingexpensetracker.ui.design

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemeTest {
    /** The quick entry has nothing around it that sets a color, so its icons were black, in dark mode too. */
    @Test
    fun `what has no color of its own can be read in both themes`() {
        listOf(false to LightPalette, true to DarkPalette).forEach { (dark, colors) ->
            var usual = Color.Unspecified
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
                ExpenseTrackerTheme(dark) { usual = LocalContentColor.current }
            }
            assertEquals(colors.ink, usual)
        }
    }
}
