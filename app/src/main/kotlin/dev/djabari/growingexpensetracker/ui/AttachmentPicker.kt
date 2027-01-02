package dev.djabari.growingexpensetracker.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.receipts.Originals
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate

/** What a form needs for attachments. */
class AttachmentTools(
    val store: AttachmentStore, val picker: AttachmentPicker,
    /** Whether they would survive the loss of the phone. */
    val isBackedUp: Boolean,
)

/** Null where nothing can be attached, such as in a test of something else. */
val LocalAttachments = staticCompositionLocalOf<AttachmentTools?> { null }

/** A file the user chose, which isn't in the app yet. */
class Picked(val name: String, /** Called once it isn't needed any more. */ val done: () -> Unit = {}, val open: () -> InputStream?)

/** Lets the user choose files. An interface, because a test can't use the camera or Android's pickers. */
interface AttachmentPicker {
    /** Returns what starts it. Null if the phone has no camera. */
    @Composable
    fun camera(onPicked: (List<Picked>) -> Unit): (() -> Unit)?

    /** As many as fit, or only [one]. */
    @Composable
    fun pictures(one: Boolean, onPicked: (List<Picked>) -> Unit): () -> Unit

    /** PDFs, and pictures that aren't in the gallery. */
    @Composable
    fun files(one: Boolean, onPicked: (List<Picked>) -> Unit): () -> Unit
}

/** With the camera app and Android's own pickers, which only hand over what the user chose. So the app needs no permission for any of it. */
object AndroidAttachmentPicker : AttachmentPicker {
    @Composable
    override fun camera(onPicked: (List<Picked>) -> Unit): (() -> Unit)? {
        val context = LocalContext.current
        val name = stringResource(R.string.photo_of, LocalDate.now().formatted())
        // Always the same file, so it is found again if Android closed the app in the meantime.
        val photo = remember(context) { File(File(context.cacheDir, SharedFiles.CAMERA), "photo.jpg") }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            if (taken) onPicked(listOf(Picked("$name.jpg", { photo.delete() }) { photo.inputStream() })) else photo.delete()
        }
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return null
        return {
            photo.parentFile?.mkdirs()
            photo.delete()
            launcher.start(context, SharedFiles.uriOf(context, photo))
        }
    }

    @Composable
    override fun pictures(one: Boolean, onPicked: (List<Picked>) -> Unit): () -> Unit {
        val context = LocalContext.current
        val single = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> onPicked(listOfNotNull(uri?.let(context::picked))) }
        val several = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Attachment.MOST)) { onPicked(it.map(context::picked)) }
        return { (if (one) single else several).start(context, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    @Composable
    override fun files(one: Boolean, onPicked: (List<Picked>) -> Unit): () -> Unit {
        val context = LocalContext.current
        val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onPicked(listOfNotNull(uri?.let(context::picked))) }
        val several = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { onPicked(it.map(context::picked)) }
        return { (if (one) single else several).start(context, arrayOf(Attachment.PDF, "image/*")) }
    }

    private fun <T> ManagedActivityResultLauncher<T, *>.start(context: Context, input: T) = try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_app_for_it, Toast.LENGTH_SHORT).show()
    }
}

internal fun Context.picked(uri: Uri) = Picked(nameOf(uri)) { contentResolver.openInputStream(uri) }

private fun Context.nameOf(uri: Uri): String = try {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}.orEmpty()

/** Copies of attachments for another app, which can only read the one it is given. */
object SharedFiles {
    /** Folders in the cache, also in shared_files.xml. */
    const val CAMERA = "camera"
    private const val SHARED = "shared"
    /** An export that is being imported. */
    const val OPENED = "opened"

    fun uriOf(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** Lets the user [send] it somewhere, or open it in another app. False if there is no such app or no room. */
    fun hand(context: Context, attachment: Attachment, store: AttachmentStore, send: Boolean): Boolean {
        val bytes = store.read(attachment) ?: return false
        return try {
            val file = File(File(context.cacheDir, SHARED).also { it.mkdirs() }, attachment.sharedName)
            file.writeBytes(bytes)
            val uri = uriOf(context, file)
            val intent = if (send) Intent(Intent.ACTION_SEND).setType(attachment.type).putExtra(Intent.EXTRA_STREAM, uri) else Intent(Intent.ACTION_VIEW).setDataAndType(uri, attachment.type)
            // The list of apps shows a preview, and needs the same right for it.
            intent.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
            true
        } catch (_: IOException) {
            false
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** At the start of the app. Nobody reads them any more by then. A photo that is being taken stays. */
    fun clear(context: Context) {
        File(context.cacheDir, SHARED).deleteRecursively()
        Originals(context).clear()
        clearOpened(context)
    }

    /** After an import, because it is a copy of everything. */
    fun clearOpened(context: Context) {
        File(context.cacheDir, OPENED).deleteRecursively()
    }
}
