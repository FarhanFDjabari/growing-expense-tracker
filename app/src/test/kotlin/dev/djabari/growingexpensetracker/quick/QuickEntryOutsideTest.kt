package dev.djabari.growingexpensetracker.quick

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.R
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Opening the quick entry from outside the app. */
@RunWith(RobolectricTestRunner::class)
class QuickEntryOutsideTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `the widget opens it, and its microphone listens right away`() {
        val widget = QuickEntryWidget.views(context).apply(context, FrameLayout(context))
        assertEquals("Write or say a transaction", widget.findViewById<TextView>(R.id.quick_text).text)
        fun opens(view: View): String? {
            view.performClick()
            return shadowOf(context as android.app.Application).nextStartedActivity?.let { "${it.component?.shortClassName} ${it.action}" }
        }
        assertEquals(".quick.QuickEntryActivity ${QuickEntryActivity.WRITE}", opens(widget.findViewById(android.R.id.background))?.replace("dev.djabari.growingexpensetracker.quick", ".quick"))
        assertEquals(QuickEntryActivity.LISTEN, opens(widget.findViewById(R.id.quick_speak))?.substringAfter(' '))
    }

    @Test
    fun `an entry is handed over once`() {
        assertNull(HandedOver.take())
        val draft = dev.djabari.growingexpensetracker.ui.form.TransactionDraft(java.time.LocalDate.parse("2026-12-27"))
        HandedOver.entry = dev.djabari.growingexpensetracker.ui.form.Filled(draft, "lunch", listOf(draft), draft)
        assertEquals("lunch", HandedOver.take()?.line)
        assertNull(HandedOver.take())
    }

    @Test
    fun `only a file of another app can be shared with it`() {
        fun shared(uri: String?, action: String = Intent.ACTION_SEND) =
            SharedReceiptActivity.sharedFile(Intent(action).setType("image/jpeg").apply { if (uri != null) putExtra(Intent.EXTRA_STREAM, uri.toUri()) }, context.packageName)?.toString()
        assertEquals("content://media/external/images/1", shared("content://media/external/images/1"))
        assertNull(shared(null))
        assertNull(shared("content://media/external/images/1", Intent.ACTION_VIEW))
        // Another app could name a file that only this one may read.
        assertNull(shared("file://${context.filesDir}/datastore/key"))
        assertNull(shared("content://${context.packageName}.files/shared/slip.pdf"))
        val offered = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType("application/pdf").setPackage(context.packageName), 0)
        assertEquals(listOf("Add from receipt"), offered.map { it.loadLabel(context.packageManager).toString() })
    }

    /** Android can't put the package name into this file by itself. With a wrong one, holding the app icon offers what opens nothing. */
    @Test
    fun `the shortcuts of the app icon open this app`() {
        val released = context.packageName.removeSuffix(".dev")
        mapOf("main" to released, "debug" to "$released.dev").forEach { (build, name) ->
            val targets = Regex("targetPackage=\"([^\"]*)\"").findAll(File("src/$build/res/xml/shortcuts.xml").readText()).map { it.groupValues[1] }.toList()
            assertEquals(listOf(name, name), targets, build)
        }
    }
}
