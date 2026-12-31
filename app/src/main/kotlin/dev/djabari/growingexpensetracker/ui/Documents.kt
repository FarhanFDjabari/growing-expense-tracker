package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dev.djabari.growingexpensetracker.transfer.Archive
import dev.djabari.growingexpensetracker.transfer.AttachmentSource
import dev.djabari.growingexpensetracker.transfer.ChosenFolder
import dev.djabari.growingexpensetracker.transfer.FolderAttachments
import dev.djabari.growingexpensetracker.transfer.Workbook
import dev.djabari.growingexpensetracker.transfer.readUpTo
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the user opened. [bytes] is null if it can't be read. [files] are the attachments that came with it. */
class OpenedFile(val bytes: ByteArray?, val files: AttachmentSource? = null)

/** Opens and saves files. An interface, because a test can't use Android's file picker. */
interface Documents {
    /** Returns what starts choosing a file. */
    @Composable
    fun opener(onRead: (OpenedFile) -> Unit): () -> Unit

    /** Returns what starts saving a file of the [type] under a suggested name. [content] is asked for once the user has chosen a place. */
    @Composable
    fun saver(type: String, content: () -> ByteArray, onSaved: (Boolean) -> Unit): (name: String) -> Unit = largeSaver(type, { it.write(content()) }, onSaved)

    /** The same for one that may not fit in the phone's memory, so it is written piece by piece. */
    @Composable
    fun largeSaver(type: String, write: (OutputStream) -> Unit, onSaved: (Boolean) -> Unit): (name: String) -> Unit

    /** Returns what starts choosing a folder the app may use from then on. */
    @Composable
    fun folder(onChosen: (folder: String) -> Unit): () -> Unit

    /** Returns what starts choosing the folder of a backup, to get its attachments. The app may only use it now. */
    @Composable
    fun attachments(onChosen: (AttachmentSource) -> Unit): () -> Unit
}

/**
 * Many file managers don't know a CSV or a database when they see one, so every type is offered. It starts in the
 * downloads, because Android would start with recent files, and what counts as one differs between phones.
 */
internal object OpenAnyFile : ActivityResultContracts.OpenDocument() {
    val TYPES = arrayOf("*/*")
    private val DOWNLOADS = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")

    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, DOWNLOADS)
}

/** The user chooses the file in Android's own picker, so the app needs no permission. */
object AndroidDocuments : Documents {
    /** Far more than years of transactions, and still safe for the phone's memory. */
    private const val MAX_BYTES = 32 * 1024 * 1024

    @Composable
    override fun opener(onRead: (OpenedFile) -> Unit): () -> Unit {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(OpenAnyFile) { uri ->
            if (uri != null) scope.launch { onRead(read(context, uri)) }
        }
        return { launcher.launch(OpenAnyFile.TYPES) }
    }

    @Composable
    override fun largeSaver(type: String, write: (OutputStream) -> Unit, onSaved: (Boolean) -> Unit): (String) -> Unit {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri ->
            if (uri != null) scope.launch { onSaved(write(context, uri, write)) }
        }
        return { launcher.launch(it) }
    }

    @Composable
    override fun folder(onChosen: (String) -> Unit): () -> Unit {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                ChosenFolder.keepAccess(context, uri)
                onChosen(uri.toString())
            }
        }
        return { launcher.launch(null) }
    }

    @Composable
    override fun attachments(onChosen: (AttachmentSource) -> Unit): () -> Unit {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) onChosen(FolderAttachments(context, uri))
        }
        return { launcher.launch(null) }
    }

    private suspend fun read(context: Context, uri: Uri): OpenedFile = withContext(Dispatchers.IO) {
        try {
            // The start of a ZIP says that it is one. Those with attachments are too large for the phone's memory.
            val isZip = context.contentResolver.openInputStream(uri)?.use { input -> Workbook.isOne(ByteArray(5).also { input.read(it) }) } == true
            if (isZip) archive(context, uri)?.let { return@withContext it }
            OpenedFile(context.contentResolver.openInputStream(uri)?.use { it.readUpTo(MAX_BYTES) })
        } catch (_: IOException) {
            OpenedFile(null)
        } catch (_: SecurityException) {
            OpenedFile(null)
        }
    }

    /** Null if it is another kind of ZIP, such as an Excel file. */
    private fun archive(context: Context, uri: Uri): OpenedFile? {
        // One at a time, and gone with the next start of the app at the latest.
        val copy = File(File(context.cacheDir, SharedFiles.OPENED).also { it.mkdirs() }, "opened.zip")
        context.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } } ?: return null
        val archive = Archive.open(copy) ?: return null.also { copy.delete() }
        return OpenedFile(archive.database, archive)
    }

    private suspend fun write(context: Context, uri: Uri, write: (OutputStream) -> Unit): Boolean = withContext(Dispatchers.IO) {
        try {
            // "t" empties a file that is overwritten. Otherwise the end of a longer old one would stay.
            context.contentResolver.openOutputStream(uri, "wt")?.use { write(it) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
