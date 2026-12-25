package dev.djabari.growingexpensetracker.transfer

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.djabari.growingexpensetracker.data.Book
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A folder the user chose. An interface, because a test can't use Android's folder picker. */
interface BackupFolder {
    /** Returns the ID of the new file, or null if that isn't possible. An existing file is never replaced. */
    suspend fun create(folder: String, name: String): String?
    suspend fun write(file: String, bytes: ByteArray): Boolean
    suspend fun delete(file: String)
    /** What the user calls this folder. */
    fun nameOf(folder: String): String
    /** The app may no longer use this folder. */
    fun release(folder: String)
}

/**
 * Keeps one file per day in a folder of the user's choice, for the last [KEEP] days on which something changed.
 *
 * There is no timer: data only changes while the app runs, so each change updates the file of that day. The app
 * only ever overwrites or deletes files it created itself since it was installed. So choosing the same folder again
 * after reinstalling can't replace an old backup with an empty one.
 */
class AutoBackup(private val stored: SharedPreferences, private val folder: BackupFolder) {
    data class State(
        val folderName: String?,
        val last: LocalDate? = null,
        /** The last try failed, for example because the folder is gone. */
        val failed: Boolean = false,
    )

    private data class DayFile(val day: LocalDate, val id: String)

    private val oneAtATime = Mutex()
    private val current = MutableStateFlow(read())
    val state: StateFlow<State> = current.asStateFlow()

    suspend fun useFolder(id: String) = oneAtATime.withLock {
        stored.getString(FOLDER, null)?.takeIf { it != id }?.let(folder::release)
        // The files in another folder stay there, but are no longer looked after.
        stored.edit(commit = true) { clear().putString(FOLDER, id) }
        current.value = read()
    }

    /** The files stay where they are. */
    suspend fun turnOff() = oneAtATime.withLock {
        stored.getString(FOLDER, null)?.let(folder::release)
        stored.edit(commit = true) { clear() }
        current.value = read()
    }

    /** Saves [csv] as the file of [today], unless the same content was saved before. */
    suspend fun save(csv: String, today: LocalDate) = oneAtATime.withLock {
        val into = stored.getString(FOLDER, null) ?: return@withLock
        val content = MessageDigest.getInstance("SHA-256").digest(csv.toByteArray()).joinToString("") { "%02x".format(it) }
        if (stored.getString(CONTENT, null) == content && !current.value.failed) return@withLock

        val bytes = Csv.encode(csv)
        var files = files()
        val existing = files.find { it.day == today }
        if (existing == null || !folder.write(existing.id, bytes)) {
            // The user may have deleted today's file.
            val id = folder.create(into, "$PREFIX$today.csv")
            if (id == null || !folder.write(id, bytes)) {
                stored.edit(commit = true) { putBoolean(FAILED, true) }
                current.value = read()
                return@withLock
            }
            files = files - setOfNotNull(existing) + DayFile(today, id)
        }
        val old = files.sortedBy { it.day }.dropLast(KEEP)
        old.forEach { folder.delete(it.id) }
        stored.edit(commit = true) {
            putString(FILES, (files - old.toSet()).joinToString("\n") { "${it.day} ${it.id}" })
            putString(LAST, today.toString()).putString(CONTENT, content).putBoolean(FAILED, false)
        }
        current.value = read()
    }

    private fun files(): List<DayFile> = stored.getString(FILES, null).orEmpty().lines().filter { it.isNotEmpty() }
        .map { DayFile(LocalDate.parse(it.substringBefore(' ')), it.substringAfter(' ')) }

    private fun read() = State(
        stored.getString(FOLDER, null)?.let(folder::nameOf),
        stored.getString(LAST, null)?.let(LocalDate::parse),
        stored.getBoolean(FAILED, false),
    )

    companion object {
        const val KEEP = 7
        /** Different from the name of an export, so the user can tell them apart. */
        const val PREFIX = "expense-tracker-backup-"
        const val STORE = "backup"
        private const val FOLDER = "folder"
        private const val FILES = "files"
        private const val LAST = "last"
        private const val CONTENT = "content"
        private const val FAILED = "failed"

        /** Nothing recorded yet, so there is nothing to lose. */
        fun isWorthSaving(book: Book): Boolean = book.settings != null && book.ledger.sources.isNotEmpty()
    }
}

/** A folder from Android's own picker. The app can use only this one, and needs no permission for it. */
class ChosenFolder(private val context: Context) : BackupFolder {
    private val files: ContentResolver get() = context.contentResolver

    override suspend fun create(folder: String, name: String): String? = trying {
        val tree = folder.toUri()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        DocumentsContract.createDocument(files, parent, "text/csv", name)?.toString()
    }

    override suspend fun write(file: String, bytes: ByteArray): Boolean = trying {
        files.openOutputStream(file.toUri(), "wt")?.use { it.write(bytes) }
    } != null

    override suspend fun delete(file: String) {
        trying { DocumentsContract.deleteDocument(files, file.toUri()) }
    }

    /** "primary:Documents/Money" becomes "Documents/Money". */
    override fun nameOf(folder: String): String =
        DocumentsContract.getTreeDocumentId(folder.toUri()).let { id -> id.substringAfter(':').ifEmpty { id.substringBefore(':') } }

    override fun release(folder: String) {
        try {
            files.releasePersistableUriPermission(folder.toUri(), ACCESS)
        } catch (_: SecurityException) {
            // The user already took it back.
        }
    }

    /** Null if the folder or file is gone, full or no longer allowed. Providers throw all of these. */
    private suspend fun <T : Any> trying(use: () -> T?): T? = withContext(Dispatchers.IO) {
        try {
            use()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    companion object {
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** Without this, the folder could only be used until the phone restarts. */
        fun keepAccess(context: Context, folder: Uri) = context.contentResolver.takePersistableUriPermission(folder, ACCESS)
    }
}
