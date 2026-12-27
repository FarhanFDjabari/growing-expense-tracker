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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Why a backup wasn't saved. */
enum class BackupProblem {
    /** The file or the folder isn't there any more, or the app may not use it now. */
    GONE,

    /** No connection, or the service is busy. It goes on by itself later. */
    LATER,

    /** The user has to allow it again. */
    NOT_ALLOWED,
    FULL,

    /** The service doesn't know this app, so the user can't do anything about it. */
    NOT_SET_UP,
    ;

    /** Whether nothing will happen until the user does something. */
    val needsUser: Boolean get() = this != LATER
}

sealed interface Written {
    data class Done(val file: String) : Written
    data class Failed(val why: BackupProblem) : Written
}

/** A place the user chose. An interface, because a test can't use Android's folder picker or an account. */
interface BackupFolder {
    /** A new file with this content. An existing one is never replaced. */
    suspend fun create(folder: String, name: String, bytes: ByteArray): Written
    /** Replaces the content of a file. */
    suspend fun write(file: String, bytes: ByteArray): Written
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
        /** Why the last try failed. */
        val problem: BackupProblem? = null,
    ) {
        val needsUser: Boolean get() = problem?.needsUser == true
    }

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

    /** Saves [csv] as the file of [today], unless the same content was saved before. Returns what went wrong. */
    suspend fun save(csv: String, today: LocalDate): BackupProblem? = oneAtATime.withLock {
        val into = stored.getString(FOLDER, null) ?: return@withLock null
        val content = MessageDigest.getInstance("SHA-256").digest(csv.toByteArray()).joinToString("") { "%02x".format(it) }
        if (stored.getString(CONTENT, null) == content && current.value.problem == null) return@withLock null

        // Stopped halfway, there would be a file that nobody remembers and deletes.
        withContext(NonCancellable) { replaceFile(into, csv, content, today) }
    }

    private suspend fun replaceFile(into: String, csv: String, content: String, today: LocalDate): BackupProblem? {
        val bytes = Csv.encode(csv)
        var files = files()
        val existing = files.find { it.day == today }
        var written = existing?.let { folder.write(it.id, bytes) }
        // The user may have deleted today's file.
        if (written == null || (written as? Written.Failed)?.why == BackupProblem.GONE) written = folder.create(into, "$PREFIX$today.csv", bytes)
        when (written) {
            is Written.Failed -> {
                stored.edit(commit = true) { putString(PROBLEM, written.why.name) }
                current.value = read()
                return written.why
            }
            is Written.Done -> files = files - setOfNotNull(existing) + DayFile(today, written.file)
        }
        val old = files.sortedBy { it.day }.dropLast(KEEP)
        old.forEach { folder.delete(it.id) }
        stored.edit(commit = true) {
            putString(FILES, (files - old.toSet()).joinToString("\n") { "${it.day} ${it.id}" })
            putString(LAST, today.toString()).putString(CONTENT, content).remove(PROBLEM)
        }
        current.value = read()
        return null
    }

    private fun files(): List<DayFile> = stored.getString(FILES, null).orEmpty().lines().filter { it.isNotEmpty() }
        .map { DayFile(LocalDate.parse(it.substringBefore(' ')), it.substringAfter(' ')) }

    private fun read() = State(
        stored.getString(FOLDER, null)?.let(folder::nameOf),
        stored.getString(LAST, null)?.let(LocalDate::parse),
        stored.getString(PROBLEM, null)?.let { name -> BackupProblem.entries.find { it.name == name } },
    )

    companion object {
        const val KEEP = 3
        /** Different from the name of an export, so the user can tell them apart. */
        const val PREFIX = "expense-tracker-backup-"
        const val STORE = "backup"
        private const val FOLDER = "folder"
        private const val FILES = "files"
        private const val LAST = "last"
        private const val CONTENT = "content"
        private const val PROBLEM = "problem"

        /** Nothing recorded yet, so there is nothing to lose. */
        fun isWorthSaving(book: Book): Boolean = book.settings != null && book.ledger.sources.isNotEmpty()
    }
}

/** A folder from Android's own picker. The app can use only this one, and needs no permission for it. */
class ChosenFolder(private val context: Context) : BackupFolder {
    private val files: ContentResolver get() = context.contentResolver

    override suspend fun create(folder: String, name: String, bytes: ByteArray): Written {
        val file = trying {
            val tree = folder.toUri()
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            DocumentsContract.createDocument(files, parent, "text/csv", name)?.toString()
        }
        return if (file == null) Written.Failed(BackupProblem.GONE) else write(file, bytes)
    }

    override suspend fun write(file: String, bytes: ByteArray): Written {
        val done = trying { files.openOutputStream(file.toUri(), "wt")?.use { it.write(bytes) } }
        return if (done == null) Written.Failed(BackupProblem.GONE) else Written.Done(file)
    }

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
