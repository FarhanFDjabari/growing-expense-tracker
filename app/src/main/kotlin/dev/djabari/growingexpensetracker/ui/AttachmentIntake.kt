package dev.djabari.growingexpensetracker.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.receipts.Originals
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** What became of a file the user chose. */
sealed interface Taken {
    data class Done(val attachment: Attachment) : Taken
    /** Neither a picture nor a PDF, or damaged. */
    data object Unreadable : Taken
    data object TooLarge : Taken
    data object NoRoom : Taken
}

/**
 * Puts a copy of what the user chose into [store]. A picture becomes a JPEG that is large enough to read a receipt, and
 * without what the camera wrote into it, such as the place. A PDF stays exactly as it is. [folder] is where the
 * original is for a moment.
 */
class AttachmentIntake(
    private val store: AttachmentStore, private val folder: File,
    /** Where the photo of a receipt also stays as it is, until it was read. */
    private val originals: Originals? = null,
) {
    fun take(name: String, open: () -> InputStream?): Taken {
        val original = try {
            File.createTempFile("attachment", null, folder)
        } catch (_: IOException) {
            return Taken.NoRoom
        }
        try {
            val size = open()?.use { input -> original.outputStream().use { input.copyUpTo(MOST_ORIGINAL, it) } } ?: return Taken.Unreadable
            if (size > MOST_ORIGINAL) return Taken.TooLarge
            val isPdf = original.inputStream().use { input -> ByteArray(PDF_START.length).also { input.read(it) } }.decodeToString() == PDF_START
            if (isPdf && size > MOST_PDF) return Taken.TooLarge
            val bytes = if (isPdf) original.readBytes() else jpeg(original) ?: return Taken.Unreadable
            val attachment = store.add(name, if (isPdf) Attachment.PDF else Attachment.JPEG, bytes) ?: return Taken.NoRoom
            if (!isPdf) originals?.keep(attachment, original)
            return Taken.Done(attachment)
        } catch (_: IOException) {
            return Taken.Unreadable
        } catch (_: SecurityException) {
            return Taken.Unreadable
        } finally {
            original.delete()
        }
    }

    private fun jpeg(file: File): ByteArray? {
        val picture = Pictures.read(file, LONGEST_SIDE) ?: return null
        // A JPEG has no transparency, and would make it black.
        val solid = if (!picture.hasAlpha()) picture else createBitmap(picture.width, picture.height).also {
            Canvas(it).run {
                drawColor(Color.WHITE)
                drawBitmap(picture, 0f, 0f, null)
            }
        }
        return ByteArrayOutputStream().also { solid.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
    }

    companion object {
        /** In megabytes, also written in a text. */
        const val MOST_PDF_MB = 10
        private const val MOST_PDF = MOST_PDF_MB * 1024L * 1024
        /** Before it is made smaller. The largest cameras make about 50 MB. */
        private const val MOST_ORIGINAL = 100L * 1024 * 1024
        /** A long receipt can still be read. */
        const val LONGEST_SIDE = 2400
        private const val QUALITY = 85
        private const val PDF_START = "%PDF-"

        /** Returns how much there was, or more than [most] if it stopped there. */
        private fun InputStream.copyUpTo(most: Long, to: java.io.OutputStream): Long {
            val part = ByteArray(64 * 1024)
            var size = 0L
            while (size <= most) {
                val count = read(part)
                if (count < 0) break
                to.write(part, 0, count)
                size += count
            }
            return size
        }
    }
}

/** Pictures the right way up and no larger than needed, because a photo as it is can fill the phone's memory. */
object Pictures {
    /** Null if it isn't a picture this phone can read. */
    fun read(file: File, longestSide: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(file, longestSide) else decodeOlder(file, longestSide)
    } catch (_: IOException) {
        null
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decode(file: File, longestSide: Int): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        // To draw on it, and to save it.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = longestSide.toFloat() / max(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
    }

    private fun decodeOlder(file: File, longestSide: Int): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }
        val longest = max(size.outWidth, size.outHeight)
        if (longest <= 0) return null
        var step = 1
        while (longest / (step * 2) >= longestSide) step *= 2
        val rough = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = step }) ?: return null
        val change = Matrix()
        val scale = longestSide.toFloat() / max(rough.width, rough.height)
        if (scale < 1) change.postScale(scale, scale)
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> change.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> change.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> change.postRotate(270f)
        }
        return if (change.isIdentity) rough else Bitmap.createBitmap(rough, 0, 0, rough.width, rough.height, change, true)
    }
}
