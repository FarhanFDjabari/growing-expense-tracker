package djabari.dev.growingexpensetracker.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import djabari.dev.growingexpensetracker.R
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android 11 and older show a picture in the widget list, not the layout. This draws that picture from the layout:
 *
 *     WIDGET_PREVIEW=1 ./gradlew :app:testDebugUnitTest --tests '*WidgetPreviewTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPreviewTest {
    @Test
    @Config(sdk = [30], qualifiers = "en-xxhdpi")
    fun `draws the preview`() {
        assumeTrue("Set WIDGET_PREVIEW to draw it again", System.getenv("WIDGET_PREVIEW") != null)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = LayoutInflater.from(context).inflate(R.layout.budget_widget_full, FrameLayout(context), false)
        val (width, height) = 300 * 3 to 205 * 3
        fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        // Twice, because text that fits itself is only sized after the first layout.
        repeat(2) {
            view.measure(exactly(width), exactly(height))
            view.layout(0, 0, width, height)
        }
        assertTrue(view.findViewById<ImageView>(R.id.widget_bar).drawable != null)
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        assertEquals(0, picture.getPixel(0, 0), "The corners are transparent")
        val file = File("src/main/res/drawable-xxhdpi/widget_preview.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
