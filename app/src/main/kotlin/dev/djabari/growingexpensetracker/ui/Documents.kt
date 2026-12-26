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
import dev.djabari.growingexpensetracker.transfer.ChosenFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens and saves files. An interface, because a test can't use Android's file picker. */
interface Documents {
    /** Returns what starts choosing a file. [onRead] gets its content, or null if it can't be read. */
    @Composable
    fun opener(onRead: (ByteArray?) -> Unit): () -> Unit

    /** Returns what starts saving a file of the [type] under a suggested name. [content] is asked for once the user has chosen a place. */
    @Composable
    fun saver(type: String, content: () -> ByteArray, onSaved: (Boolean) -> Unit): (name: String) -> Unit

    /** Returns what starts choosing a folder the app may use from then on. */
    @Composable
    fun folder(onChosen: (folder: String) -> Unit): () -> Unit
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
    override fun opener(onRead: (ByteArray?) -> Unit): () -> Unit {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(OpenAnyFile) { uri ->
            if (uri != null) scope.launch { onRead(read(context, uri)) }
        }
        return { launcher.launch(OpenAnyFile.TYPES) }
    }

    @Composable
    override fun saver(type: String, content: () -> ByteArray, onSaved: (Boolean) -> Unit): (String) -> Unit {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri ->
            if (uri != null) scope.launch { onSaved(write(context, uri, withContext(Dispatchers.Default) { content() })) }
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

    private suspend fun read(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    bytes.write(buffer, 0, count)
                    if (bytes.size() > MAX_BYTES) return@withContext null
                }
                bytes.toByteArray()
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private suspend fun write(context: Context, uri: Uri, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        try {
            // "t" empties a file that is overwritten. Otherwise the end of a longer old one would stay.
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
