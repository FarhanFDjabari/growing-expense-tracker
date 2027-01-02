package dev.djabari.growingexpensetracker.receipts

import android.content.Context
import android.graphics.Bitmap
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.ui.Pages
import dev.djabari.growingexpensetracker.ui.Pictures
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Why a receipt couldn't be read. It is attached all the same. */
enum class ReceiptProblem { OFFLINE, NOT_YET, NOT_HERE, FAILED, NO_TEXT, LOCKED, NO_AMOUNT }

sealed interface Scanned {
    data class Text(val rows: List<ReceiptRow>) : Scanned
    data class Failed(val reason: ReceiptProblem) : Scanned
}

/** Gets the text out of an attachment, all on the phone. */
class ReceiptScanner(private val store: AttachmentStore, private val reader: TextReader, private val originals: Originals) {
    suspend fun scan(attachment: Attachment, onDownload: () -> Unit): Scanned {
        when (reader.prepare(onDownload)) {
            ReaderState.READY -> Unit
            ReaderState.OFFLINE -> return Scanned.Failed(ReceiptProblem.OFFLINE)
            ReaderState.NOT_YET -> return Scanned.Failed(ReceiptProblem.NOT_YET)
            ReaderState.NOT_HERE -> return Scanned.Failed(ReceiptProblem.NOT_HERE)
        }
        val rows = mutableListOf<ReceiptRow>()
        /** False if it failed. */
        suspend fun add(picture: Bitmap): Boolean = reader.read(picture)?.let { rows += withContext(Dispatchers.Default) { rowsOf(it) } } != null
        if (attachment.isPdf) {
            val pages = withContext(Dispatchers.IO) { Pages.open(store.file(attachment)) } ?: return Scanned.Failed(ReceiptProblem.LOCKED)
            try {
                for (page in 0 until minOf(pages.count, MOST_PAGES)) if (pages.draw(page, PAGE_WIDTH)?.let { add(it) } != true) return Scanned.Failed(ReceiptProblem.FAILED)
            } finally {
                pages.close()
            }
        } else {
            val picture = withContext(Dispatchers.IO) { Pictures.read(originals.file(attachment) ?: store.file(attachment), LONGEST_SIDE) }
            if (picture == null || !add(picture)) return Scanned.Failed(ReceiptProblem.FAILED)
        }
        originals.forget(attachment)
        return if (rows.isEmpty()) Scanned.Failed(ReceiptProblem.NO_TEXT) else Scanned.Text(rows)
    }

    private companion object {
        /** An invoice has its total on the first pages. The rest are terms. */
        const val MOST_PAGES = 4
        const val PAGE_WIDTH = 1600
        /** On a long receipt the letters are small, and a letter needs about 16 pixels. */
        const val LONGEST_SIDE = 4000
    }
}

/**
 * Photos as the camera made them, until they were read. What is kept as an attachment is smaller, and too small for a
 * long receipt. Without one, such as after Android closed the app, the smaller one is read.
 */
class Originals(private val folder: File) {
    constructor(context: Context) : this(File(context.cacheDir, FOLDER))

    fun file(attachment: Attachment): File? = File(folder, attachment.hash).takeIf { it.isFile }

    fun keep(attachment: Attachment, original: File) {
        folder.mkdirs()
        try {
            original.copyTo(File(folder, attachment.hash), overwrite = true)
        } catch (_: IOException) {
            forget(attachment) // Half of it is worse than none.
        }
    }

    fun forget(attachment: Attachment) {
        File(folder, attachment.hash).delete()
    }

    /** What was never read. One that is being read is newer. */
    fun clear(now: Long = System.currentTimeMillis()) = folder.listFiles().orEmpty().filter { it.lastModified() < now - HOUR }.forEach { it.delete() }

    private companion object {
        const val FOLDER = "receipts"
        const val HOUR = 60 * 60 * 1000L
    }
}
