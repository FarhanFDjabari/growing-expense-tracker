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
import dev.djabari.growingexpensetracker.data.RepeatEvery
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.IsoFields
import java.util.Locale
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

/** What a backup saves. [text] says the same as the [file], so it can be compared without making one. */
class BackupContent(val text: String, val file: () -> ByteArray)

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
 * Keeps the last [KEEP] backups in a folder of the user's choice: one for each day, week, month or year in which something
 * changed.
 *
 * There is no timer: data only changes while the app runs, so each change updates the newest file. How often a new one
 * starts decides how far back the older ones go, never how much could be lost. The app
 * only ever overwrites or deletes files it created itself since it was installed. So choosing the same folder again
 * after reinstalling can't replace an old backup with an empty one.
 */
class AutoBackup(private val stored: SharedPreferences, private val folder: BackupFolder) {
    data class State(
        val folderName: String?,
        val last: LocalDate? = null,
        /** Why the last try failed. */
        val problem: BackupProblem? = null,
        /** How often a new file starts. */
        val every: RepeatEvery = RepeatEvery.DAY,
    ) {
        val needsUser: Boolean get() = problem?.needsUser == true
    }

    /** [period] is the day, week, month or year it is for, as in its name. [day] is when it was last saved. */
    private data class SavedFile(val day: LocalDate, val id: String, val period: String, /** Up to version 3.1 it was a CSV. */ val isDatabase: Boolean)

    private val oneAtATime = Mutex()
    private val current = MutableStateFlow(read())
    val state: StateFlow<State> = current.asStateFlow()

    suspend fun useFolder(id: String) = oneAtATime.withLock {
        stored.getString(FOLDER, null)?.takeIf { it != id }?.let(folder::release)
        // The files in another folder stay there, but are no longer looked after.
        val every = current.value.every
        stored.edit(commit = true) { clear().putString(FOLDER, id).putString(EVERY, every.name) }
        current.value = read()
    }

    /** The files that are there already count as well, until newer ones take their place. */
    suspend fun startNew(every: RepeatEvery) = oneAtATime.withLock {
        stored.edit(commit = true) { putString(EVERY, every.name) }
        current.value = read()
    }

    /** The files stay where they are. */
    suspend fun turnOff() = oneAtATime.withLock {
        stored.getString(FOLDER, null)?.let(folder::release)
        stored.edit(commit = true) { clear() }
        current.value = read()
    }

    /** Saves [content] in the file for [today], unless the same content was saved before. Returns what went wrong. */
    suspend fun save(content: BackupContent, today: LocalDate): BackupProblem? = oneAtATime.withLock {
        val into = stored.getString(FOLDER, null) ?: return@withLock null
        // With the kind of file, so the first backup after the CSVs is made at once.
        val hash = MessageDigest.getInstance("SHA-256").digest((ENDING + content.text).toByteArray()).joinToString("") { "%02x".format(it) }
        if (stored.getString(CONTENT, null) == hash && current.value.problem == null) return@withLock null

        // Stopped halfway, there would be a file that nobody remembers and deletes.
        withContext(NonCancellable) { replaceFile(into, content.file(), hash, today) }
    }

    private suspend fun replaceFile(into: String, bytes: ByteArray, hash: String, today: LocalDate): BackupProblem? {
        var files = files()
        val period = periodOf(today, current.value.every)
        val existing = files.find { it.period == period && it.isDatabase }
        var written = existing?.let { folder.write(it.id, bytes) }
        // The user may have deleted it.
        if (written == null || (written as? Written.Failed)?.why == BackupProblem.GONE) written = folder.create(into, "$PREFIX$period$ENDING", bytes)
        when (written) {
            is Written.Failed -> {
                stored.edit(commit = true) { putString(PROBLEM, written.why.name) }
                current.value = read()
                return written.why
            }
            is Written.Done -> files = files - setOfNotNull(existing) + SavedFile(today, written.file, period, isDatabase = true)
        }
        // A CSV of the same period says nothing more than the new file.
        val replaced = files.filter { it.period == period && !it.isDatabase }
        val old = replaced + (files - replaced.toSet()).sortedBy { it.day }.dropLast(KEEP)
        old.forEach { folder.delete(it.id) }
        stored.edit(commit = true) {
            putString(FILES, (files - old.toSet()).joinToString("\n") { "${it.day} ${it.id} ${it.period}" + if (it.isDatabase) " $ENDING" else "" })
            putString(LAST, today.toString()).putString(CONTENT, hash).remove(PROBLEM)
        }
        current.value = read()
        return null
    }

    private fun files(): List<SavedFile> = stored.getString(FILES, null).orEmpty().lines().filter { it.isNotEmpty() }.map { it.split(' ') }
        // Until there was a choice, a file was for one day.
        .map { SavedFile(LocalDate.parse(it[0]), it[1], it.getOrElse(2) { _ -> it[0] }, isDatabase = it.getOrNull(3) == ENDING) }

    private fun read() = State(
        stored.getString(FOLDER, null)?.let(folder::nameOf),
        stored.getString(LAST, null)?.let(LocalDate::parse),
        stored.getString(PROBLEM, null)?.let { name -> BackupProblem.entries.find { it.name == name } },
        stored.getString(EVERY, null)?.let { name -> RepeatEvery.entries.find { it.name == name } } ?: RepeatEvery.DAY,
    )

    companion object {
        /** Also written in the texts. */
        const val KEEP = 3
        /** Different from the name of an export, so the user can tell them apart. */
        const val PREFIX = "expense-tracker-backup-"
        private const val ENDING = ".sqlite"
        const val STORE = "backup"
        private const val FOLDER = "folder"
        private const val FILES = "files"
        private const val LAST = "last"
        private const val CONTENT = "content"
        private const val PROBLEM = "problem"
        private const val EVERY = "every"

        /** Such as 2026-12-27, 2026-W52, 2026-12 or 2026. A week starts on Monday. */
        private fun periodOf(day: LocalDate, every: RepeatEvery): String = when (every) {
            RepeatEvery.DAY -> day.toString()
            RepeatEvery.WEEK -> "%d-W%02d".format(Locale.ROOT, day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
            RepeatEvery.MONTH -> YearMonth.from(day).toString()
            RepeatEvery.YEAR -> day.year.toString()
        }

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
            // Android has no type for it, and would add the ending of another one.
            DocumentsContract.createDocument(files, parent, "application/octet-stream", name)?.toString()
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
