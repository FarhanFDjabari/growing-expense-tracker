package dev.djabari.growingexpensetracker.transfer

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.djabari.growingexpensetracker.data.Attachment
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
class BackupContent(
    val text: String, val attachments: List<Attachment> = emptyList(),
    /** Null if this phone doesn't have the file. */
    val read: (Attachment) -> ByteArray? = { null },
    val file: () -> ByteArray,
)

/** A place the user chose. An interface, because a test can't use Android's folder picker or an account. */
interface BackupFolder {
    /** A new file with this content. An existing one is never replaced. */
    suspend fun create(folder: String, name: String, bytes: ByteArray): Written
    /** Replaces the content of a file. */
    suspend fun write(file: String, bytes: ByteArray): Written
    suspend fun delete(file: String)
    /** A new file for an attachment, kept apart from the backups. */
    suspend fun createAttachment(folder: String, attachment: Attachment, bytes: ByteArray): Written = create(folder, attachment.fileName, bytes)
    /** Those of [files] that the user deleted. Null if only a failure would show it. */
    suspend fun lostAttachments(folder: String, files: Set<String>): Set<String>? = null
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
 *
 * Attachments are files of their own, saved once and before the backup that names them. They are deleted when none of the
 * kept backups names them any more.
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
    private data class SavedFile(val day: LocalDate, val id: String, val period: String, /** Up to version 3.1 it was a CSV. */ val isDatabase: Boolean, /** The [Attachment.key] of each it names. */ val needs: Set<String> = emptySet())

    private val oneAtATime = Mutex()
    private val current = MutableStateFlow(read())
    val state: StateFlow<State> = current.asStateFlow()

    suspend fun useFolder(id: String) = oneAtATime.withLock {
        val before = stored.getString(FOLDER, null)
        before?.takeIf { it != id }?.let(folder::release)
        // The files in another folder stay there, but are no longer looked after.
        val every = current.value.every
        // Allowed again, it goes on with the files it has.
        val kept = if (before == id) listOf(FILES, ATTACHMENTS).associateWith { stored.getString(it, null) } else emptyMap()
        stored.edit(commit = true) {
            clear().putString(FOLDER, id).putString(EVERY, every.name)
            kept.forEach { (key, value) -> if (value != null) putString(key, value) }
        }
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

        val trouble = saveAttachments(into, content)
        // Without a connection, the backup can't be saved either. Any other reason may be about large files only.
        if (trouble == BackupProblem.LATER) return@withLock failed(trouble)
        // Stopped halfway, there would be a file that nobody remembers and deletes.
        withContext(NonCancellable) { replaceFile(into, content, hash, today) } ?: trouble?.let(::failed)
    }

    /** The content is the same next time, but it is tried again as long as there is a problem. */
    private fun failed(why: BackupProblem): BackupProblem {
        stored.edit(commit = true) { putString(PROBLEM, why.name) }
        current.value = read()
        return why
    }

    /** Where each attachment is, by its key. */
    private fun savedAttachments(): Map<String, String> =
        stored.getString(ATTACHMENTS, null).orEmpty().lines().filter { it.isNotEmpty() }.associate { it.substringBefore(' ') to it.substringAfter(' ') }

    private fun remember(attachments: Map<String, String>) =
        stored.edit(commit = true) { putString(ATTACHMENTS, attachments.entries.joinToString("\n") { (key, file) -> "$key $file" }) }

    /** Saves those that aren't there yet. Each is remembered right away, so being stopped in between loses nothing. */
    private suspend fun saveAttachments(into: String, content: BackupContent): BackupProblem? {
        var saved = savedAttachments()
        if (saved.isNotEmpty()) folder.lostAttachments(into, saved.values.toSet())?.takeIf { it.isNotEmpty() }?.let { lost ->
            saved = saved.filterValues { it !in lost }
            remember(saved)
        }
        content.attachments.forEach { attachment ->
            if (attachment.key in saved) return@forEach
            currentCoroutineContext().ensureActive()
            // Such as after moving to a new phone with Android's own backup, which leaves them out.
            val bytes = withContext(Dispatchers.IO) { content.read(attachment) } ?: return@forEach
            val written = withContext(NonCancellable) {
                folder.createAttachment(into, attachment, bytes).also {
                    if (it is Written.Done) {
                        saved = saved + (attachment.key to it.file)
                        remember(saved)
                    }
                }
            }
            if (written is Written.Failed) return written.why
        }
        return null
    }

    private suspend fun replaceFile(into: String, content: BackupContent, hash: String, today: LocalDate): BackupProblem? {
        val bytes = content.file()
        var files = files()
        val period = periodOf(today, current.value.every)
        val existing = files.find { it.period == period && it.isDatabase }
        var written = existing?.let { folder.write(it.id, bytes) }
        // The user may have deleted it.
        if (written == null || (written as? Written.Failed)?.why == BackupProblem.GONE) {
            // Then the attachments are probably gone as well, if nobody can say.
            if (written != null && savedAttachments().isNotEmpty() && folder.lostAttachments(into, emptySet()) == null) {
                remember(emptyMap())
                saveAttachments(into, content)?.let { return failed(it) }
            }
            written = folder.create(into, "$PREFIX$period$ENDING", bytes)
        }
        when (written) {
            is Written.Failed -> return failed(written.why)
            is Written.Done -> files = files - setOfNotNull(existing) + SavedFile(today, written.file, period, isDatabase = true, content.attachments.map { it.key }.toSet())
        }
        // A CSV of the same period says nothing more than the new file.
        val replaced = files.filter { it.period == period && !it.isDatabase }
        val old = replaced + (files - replaced.toSet()).sortedBy { it.day }.dropLast(KEEP)
        old.forEach { folder.delete(it.id) }
        val kept = files - old.toSet()
        stored.edit(commit = true) {
            putString(FILES, kept.joinToString("\n") { "${it.day} ${it.id} ${it.period}" + if (it.isDatabase) " $ENDING ${it.needs.joinToString(",")}".trimEnd() else "" })
            putString(LAST, today.toString()).putString(CONTENT, hash).remove(PROBLEM)
        }
        val needed = kept.flatMap { it.needs }.toSet()
        val (stay, go) = savedAttachments().entries.partition { it.key in needed }
        if (go.isNotEmpty()) {
            go.forEach { folder.delete(it.value) }
            remember(stay.associate { it.toPair() })
        }
        current.value = read()
        return null
    }

    private fun files(): List<SavedFile> = stored.getString(FILES, null).orEmpty().lines().filter { it.isNotEmpty() }.map { it.split(' ') }
        // Until there was a choice, a file was for one day.
        .map { SavedFile(LocalDate.parse(it[0]), it[1], it.getOrElse(2) { _ -> it[0] }, isDatabase = it.getOrNull(3) == ENDING, it.getOrNull(4)?.split(',').orEmpty().toSet()) }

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
        private const val ATTACHMENTS = "attachments"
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
        return if (file == null) Written.Failed(BackupProblem.GONE) else writeNew(file, bytes)
    }

    /** Without room for it, half a file would stay, and another one with every try. */
    private suspend fun writeNew(file: String, bytes: ByteArray): Written = write(file, bytes).also { if (it is Written.Failed) delete(file) }

    override suspend fun createAttachment(folder: String, attachment: Attachment, bytes: ByteArray): Written {
        val file = trying {
            val tree = folder.toUri()
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val parent = files.children(tree, root).find { it.isFolder && it.name == ATTACHMENTS }?.uri
                ?: DocumentsContract.createDocument(files, root, DocumentsContract.Document.MIME_TYPE_DIR, ATTACHMENTS)
            parent?.let { DocumentsContract.createDocument(files, it, attachment.type, attachment.fileName)?.toString() }
        }
        return if (file == null) Written.Failed(BackupProblem.GONE) else writeNew(file, bytes)
    }

    override suspend fun lostAttachments(folder: String, files: Set<String>): Set<String> = trying {
        val tree = folder.toUri()
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val there = this.files.children(tree, root).filter { it.isFolder && it.name == ATTACHMENTS }.flatMap { this.files.children(tree, it.uri) }
            .map { DocumentsContract.getDocumentId(it.uri) }.toSet()
        files.filter { DocumentsContract.getDocumentId(it.toUri()) !in there }.toSet()
    }.orEmpty()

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

    companion object {
        /** The folder for attachments, inside the one the user chose. */
        const val ATTACHMENTS = "expense-tracker-attachments"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** Without this, the folder could only be used until the phone restarts. */
        fun keepAccess(context: Context, folder: Uri) = context.contentResolver.takePersistableUriPermission(folder, ACCESS)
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

private class Child(val uri: Uri, val name: String, val isFolder: Boolean)

/**
 * What is directly in [parent], a folder inside [tree].
 *
 * @throws IOException if nobody can say, because an empty folder means that the user deleted everything.
 */
private fun ContentResolver.children(tree: Uri, parent: Uri): List<Child> {
    val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
    return query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent)), columns, null, null, null)?.use { row ->
        buildList {
            while (row.moveToNext()) add(Child(DocumentsContract.buildDocumentUriUsingTree(tree, row.getString(0)), row.getString(1).orEmpty(), row.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR))
        }
    } ?: throw IOException("The folder can't be read")
}

/** The attachments in a [folder] with backups, on this phone or synced to it. Choosing a backup doesn't let the app see what is next to it. */
class FolderAttachments(private val context: Context, private val folder: Uri) : AttachmentSource {
    private var files = emptyMap<String, Uri>()

    override suspend fun find(wanted: List<Attachment>): Answer<Set<String>> {
        val resolver = context.contentResolver
        val there = trying {
            val root = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
            val children = resolver.children(folder, root)
            // Someone may choose the inner folder itself. A synced one can exist twice.
            children.filter { !it.isFolder } + children.filter { it.isFolder && it.name.startsWith(ChosenFolder.ATTACHMENTS) }.flatMap { resolver.children(folder, it.uri) }
        } ?: return Answer.Bad(BackupProblem.GONE)
        val byKey = there.mapNotNull { file -> KEY.find(file.name)?.let { it.value to file.uri } }.toMap()
        files = wanted.mapNotNull { attachment -> byKey[attachment.key]?.let { attachment.hash to it } }.toMap()
        return Answer.Good(files.keys)
    }

    override suspend fun read(attachment: Attachment): Answer<ByteArray> {
        val file = files[attachment.hash] ?: return Answer.Bad(BackupProblem.GONE)
        return trying { context.contentResolver.openInputStream(file)?.use { it.readUpTo(MOST_BYTES) } }?.let { Answer.Good(it) } ?: Answer.Bad(BackupProblem.GONE)
    }

    private companion object {
        val KEY = Regex("(?<![0-9a-f])[0-9a-f]{${Attachment.KEY_LENGTH}}(?![0-9a-f])")
        const val MOST_BYTES = 32 * 1024 * 1024
    }
}
