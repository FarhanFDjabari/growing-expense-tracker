package dev.djabari.growingexpensetracker.transfer

import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.attachments
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A backup only names its attachments. Their files are next to it, each once, so a small change never saves all of them again.

/** Where the files of a backup are. */
interface AttachmentSource {
    /** The hashes of those of [wanted] that are there. */
    suspend fun find(wanted: List<Attachment>): Answer<Set<String>>
    suspend fun read(attachment: Attachment): Answer<ByteArray>
}

/** Puts the files of [wanted] into [store]. Returns the first that couldn't be fetched, and why. [onDone] is told how many are there. */
suspend fun AttachmentSource.fetch(wanted: List<Attachment>, store: AttachmentStore, onDone: (Int) -> Unit): Pair<Attachment, BackupProblem>? {
    wanted.forEachIndexed { index, attachment ->
        if (!store.has(attachment)) {
            val bytes = when (val answer = read(attachment)) {
                is Answer.Good -> answer.value
                is Answer.Bad -> return attachment to answer.why
            }
            withContext(Dispatchers.IO) {
                when {
                    // What was found is something else, or was damaged.
                    Attachment.hashOf(bytes) != attachment.hash -> BackupProblem.GONE
                    !store.put(attachment, bytes) -> BackupProblem.FULL
                    else -> null
                }
            }?.let { return attachment to it }
        }
        onDone(index + 1)
    }
    return null
}

/** The book as it is without the files of [missing]. */
fun Book.withoutAttachments(missing: Set<String>): Book = if (missing.isEmpty()) this else copy(
    details = details.mapValues { (_, it) -> if (it.attachments.none { file -> file.hash in missing }) it else it.copy(attachments = it.attachments.filter { file -> file.hash !in missing }) },
)

/**
 * One ZIP file with the database of an export and all attachments. In it, their names are for people. Which one is which
 * is known from the content.
 */
class Archive private constructor(private val file: File, private val names: Map<String, String>, val database: ByteArray) : AttachmentSource {
    override suspend fun find(wanted: List<Attachment>): Answer<Set<String>> = Answer.Good(wanted.map { it.hash }.filter { it in names }.toSet())

    override suspend fun read(attachment: Attachment): Answer<ByteArray> = withContext(Dispatchers.IO) {
        val name = names[attachment.hash]
        val bytes = try {
            name?.let { ZipFile(file).use { zip -> zip.getInputStream(zip.getEntry(it)).use { input -> input.readUpTo(MOST_BYTES) } } }
        } catch (_: IOException) {
            null
        }
        if (bytes == null) Answer.Bad(BackupProblem.GONE) else Answer.Good(bytes)
    }

    companion object {
        const val TYPE = "application/zip"
        private const val DATABASE = "expense-tracker.sqlite"
        private const val FOLDER = "attachments/"
        /** Of one file. Far more than any of them has, but not whatever a prepared file claims. */
        private const val MOST_BYTES = 32 * 1024 * 1024

        fun write(database: ByteArray, book: Book, store: AttachmentStore, into: OutputStream) = ZipOutputStream(into).use { zip ->
            zip.putNextEntry(ZipEntry(DATABASE))
            zip.write(database)
            zip.closeEntry()
            book.attachments.forEach { attachment ->
                val bytes = store.read(attachment) ?: return@forEach
                // As they are, because pictures and PDFs are compressed already. Not with another level for the same ZIP:
                // Android then writes files that no program can read.
                zip.putNextEntry(ZipEntry(FOLDER + attachment.fileName).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                })
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        /** Null if it isn't such a file. Then it may still be another ZIP, such as from Excel. */
        fun open(file: File): Archive? = try {
            ZipFile(file).use { zip ->
                val database = zip.getEntry(DATABASE)?.let { entry -> zip.getInputStream(entry).use { it.readUpTo(MOST_BYTES) } }
                if (database == null) null else {
                    val names = zip.entries().asSequence().filter { !it.isDirectory && it.name.startsWith(FOLDER) }.toList()
                        .associate { entry -> Attachment.hashOf(zip.getInputStream(entry).use { it.readUpTo(MOST_BYTES) }) to entry.name }
                    Archive(file, names, database)
                }
            }
        } catch (_: IOException) {
            null
        }
    }
}

/** @throws IOException if there is more than [most]. */
internal fun InputStream.readUpTo(most: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val part = ByteArray(64 * 1024)
    while (true) {
        val count = read(part)
        if (count < 0) return bytes.toByteArray()
        bytes.write(part, 0, count)
        if (bytes.size() > most) throw IOException("More than there can be")
    }
}
