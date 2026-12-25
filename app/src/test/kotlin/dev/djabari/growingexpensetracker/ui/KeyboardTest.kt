package dev.djabari.growingexpensetracker.ui

import android.content.ComponentName
import android.content.Context
import android.view.WindowManager.LayoutParams
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.widget.WidgetSetupActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyboardTest {
    /** The screens make room for the keyboard themselves. If Android also moved the window, the room would be there twice. */
    @Test
    @Suppress("DEPRECATION")
    fun `android doesn't move the window for the keyboard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf(MainActivity::class.java, WidgetSetupActivity::class.java).forEach {
            val mode = context.packageManager.getActivityInfo(ComponentName(context, it), 0).softInputMode
            assertEquals(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, mode and LayoutParams.SOFT_INPUT_MASK_ADJUST, it.simpleName)
        }
    }
}
