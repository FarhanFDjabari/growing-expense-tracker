package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The first Android with its new way to read pictures, a new one, and one from before. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttachmentIntakeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = AttachmentStore(File(context.filesDir, "attachments"))
    private val intake = AttachmentIntake(store, context.cacheDir)
    private fun take(bytes: ByteArray, name: String = "a") = intake.take(name) { bytes.inputStream() }
    private fun picture(width: Int, height: Int, format: Bitmap.CompressFormat, draw: Bitmap.() -> Unit = {}) =
        ByteArrayOutputStream().also { createBitmap(width, height).apply(draw).compress(format, 95, it) }.toByteArray()

    private fun look(attachment: Attachment) = BitmapFactory.decodeFile(store.file(attachment).path)
    private infix fun Int.isLike(other: Int) = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all { abs(it(this) - it(other)) < 40 }

    @Test
    fun `a photo is made smaller, turned the right way, and forgets where it was taken`() = check()

    @Test
    @Config(sdk = [26])
    fun `the same on the oldest Android`() = check()

    private fun check() {
        // Red on the left. The camera was held upright, so that is the top.
        val file = File(context.cacheDir, "photo.jpg")
        file.writeBytes(picture(4000, 3000, Bitmap.CompressFormat.JPEG) { eraseColor(Color.BLUE); for (x in 0 until 1000) for (y in 0 until 3000 step 1) setPixel(x, y, Color.RED) })
        ExifInterface(file.path).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, "${ExifInterface.ORIENTATION_ROTATE_90}")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "6/1,12/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
            saveAttributes()
        }
        val taken = assertIs<Taken.Done>(take(file.readBytes(), "IMG 1.heic")).attachment
        assertEquals(Attachment.JPEG, taken.type)
        assertEquals("IMG 1.heic", taken.name)
        val result = look(taken)
        assertEquals(1800 to 2400, result.width to result.height)
        assertTrue(result[900, 100] isLike Color.RED)
        assertTrue(result[900, 2300] isLike Color.BLUE)
        assertNull(ExifInterface(store.file(taken).path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        file.delete()
        assertEquals(emptyList(), context.cacheDir.listFiles().orEmpty().filter { it.name.startsWith("attachment") })
    }

    @Test
    fun `a small picture keeps its size, and what is transparent becomes white`() {
        val taken = assertIs<Taken.Done>(take(picture(300, 200, Bitmap.CompressFormat.PNG))).attachment
        assertEquals(300 to 200, look(taken).run { width to height })
        assertTrue(look(taken)[10, 10] isLike Color.WHITE)
    }

    @Test
    fun `a PDF stays as it is, unless it is too large`() {
        val pdf = "%PDF-1.7 salary".toByteArray()
        val taken = assertIs<Taken.Done>(take(pdf, "Slip.pdf")).attachment
        assertTrue(taken.isPdf)
        assertContentEquals(pdf, store.read(taken))
        assertEquals(Taken.TooLarge, take(pdf + ByteArray(10 * 1024 * 1024)))
    }

    @Test
    fun `anything else isn't taken`() {
        listOf("", "%PD", "<html>").forEach { assertEquals(Taken.Unreadable, take(it.toByteArray()), it) }
        assertEquals(Taken.Unreadable, take(picture(300, 200, Bitmap.CompressFormat.JPEG).take(150).toByteArray()))
        assertEquals(Taken.Unreadable, intake.take("a") { null })
        assertEquals(Taken.Unreadable, intake.take("a") { throw SecurityException() })
    }
}
