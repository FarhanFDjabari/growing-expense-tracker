package dev.djabari.growingexpensetracker.quick

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.MainActivity
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/** A receipt from another app, up to the form that opens with it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedReceiptTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun share(name: String, bytes: ByteArray): SharedReceiptActivity {
        val uri = "content://other.app/$name".toUri()
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { bytes.inputStream() }
        val activity = Robolectric.buildActivity(SharedReceiptActivity::class.java, Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)).create().get()
        val end = System.currentTimeMillis() + 20_000
        while (!activity.isFinishing && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(activity.isFinishing)
        return activity
    }

    @Test
    fun `it opens the form with what was shared`() {
        val picture = ByteArrayOutputStream().also { createBitmap(300, 400).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        // Before the first start of the app, there is no currency to enter anything in.
        val first = share("a.png", picture)
        shadowOf(first).nextStartedActivity.run { assertEquals(MainActivity::class.java.name to null, component!!.className to action) }
        assertNull(HandedOver.take())

        runBlocking { first.store.chooseCurrency("IDR", 2) }
        val second = share("a.png", picture)
        shadowOf(second).nextStartedActivity.run { assertEquals(MainActivity::class.java.name to MainActivity.ADD, component!!.className to action) }
        val entry = HandedOver.take()!!
        assertEquals(entry.receipt!!.attachment, entry.draft.attachments.single())
        assertFalse(entry.receipt.isRead)
        assertTrue(second.attachments.has(entry.receipt.attachment))

        // Something else opens nothing, and says why.
        val third = share("b.png", "<html>".toByteArray())
        assertNull(shadowOf(third).nextStartedActivity)
        assertEquals("This file can't be read. Choose a picture or a PDF.", ShadowToast.getTextOfLatestToast())
        assertNull(HandedOver.take())
    }
}
