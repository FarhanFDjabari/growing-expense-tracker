package dev.djabari.growingexpensetracker.data

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * A picture or PDF the user added to a transaction. The database only has this, and the file itself is in an
 * [AttachmentStore]. Also java.io.Serializable, so Android can keep an unsaved form.
 */
@Serializable
data class Attachment(
    /** What the user sees. */
    val name: String,
    val type: String,
    /** SHA-256 of the content, in lowercase hex. The same content is the same file, wherever it is. */
    val hash: String,
    /** In bytes. */
    val size: Long,
) : java.io.Serializable {
    val isPdf get() = type == PDF

    /** Enough to tell files apart, and short enough for a name. */
    val key get() = hash.take(KEY_LENGTH)

    /** The name for a copy that is sent to someone. A picture is a JPEG, whatever it was before. */
    val sharedName get() = "$title.$ending"

    /** The name for a copy that has to be found again. It still says which file it is: "Salary slip 3f2a….pdf". */
    val fileName get() = "$title $key.$ending"

    private val title get() = name.substringBeforeLast('.')
    private val ending get() = if (isPdf) "pdf" else "jpg"

    /** Whether the app itself could have made it. A file for an import may have been changed, and the hash is part of a path. */
    private val isValid get() = HASH.matches(hash) && size >= 0 && (type == JPEG || type == PDF) && name == cleanName(name)

    companion object {
        const val JPEG = "image/jpeg"
        const val PDF = "application/pdf"
        /** For one transaction. */
        const val MOST = 10
        const val KEY_LENGTH = 16
        private val READER = Json { ignoreUnknownKeys = true }
        private val HASH = Regex("[0-9a-f]{64}")

        fun hashOf(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        /** Without what a file system or a line of text can't hold. */
        fun cleanName(name: String): String = name.map { if (it.isISOControl() || it.isSurrogate() || it in "/\\:*?\"<>|") ' ' else it }.joinToString("")
            .trimStart { it == '.' || it.isWhitespace() }.take(100).trimEnd().ifEmpty { "file" }

        fun toText(all: List<Attachment>): String = if (all.isEmpty()) "" else Json.encodeToString(all)

        /** Null if it isn't a list of attachments, or one that the app didn't write. */
        fun fromText(text: String): List<Attachment>? = if (text.isBlank()) emptyList() else try {
            READER.decodeFromString<List<Attachment>>(text).takeIf { all -> all.all { it.isValid } }
        } catch (_: SerializationException) {
            null
        }
    }
}

/** All attachments, each file once. */
val Book.attachments: List<Attachment> get() = details.values.flatMap { it.attachments }.distinctBy { it.hash }

/** The files of all attachments, named by their content. [folder] belongs to this app, so no other app can read them. */
class AttachmentStore(private val folder: File) {
    fun file(attachment: Attachment) = File(folder, attachment.hash)

    /** An empty or cut off file isn't it, such as after the phone lost its power. */
    fun has(attachment: Attachment) = file(attachment).run { isFile && length() == attachment.size }

    fun read(attachment: Attachment): ByteArray? = try {
        if (has(attachment)) file(attachment).readBytes() else null
    } catch (_: IOException) {
        null
    }

    /** Null if there is no room for it. */
    fun add(name: String, type: String, bytes: ByteArray): Attachment? {
        val attachment = Attachment(Attachment.cleanName(name), type, Attachment.hashOf(bytes), bytes.size.toLong())
        return attachment.takeIf { put(it, bytes) }
    }

    /** False if [bytes] aren't what belongs to it, or if there is no room. */
    fun put(attachment: Attachment, bytes: ByteArray): Boolean {
        if (bytes.size.toLong() != attachment.size || Attachment.hashOf(bytes) != attachment.hash) return false
        val file = file(attachment)
        // Not swept away while a form with it is open.
        if (has(attachment)) return true.also { file.setLastModified(System.currentTimeMillis()) }
        folder.mkdirs()
        // Under its own name only when it is complete.
        val part = File(folder, "${attachment.hash}$UNFINISHED")
        return try {
            // Really on the disk before anything relies on it. Android would keep it in memory for a while.
            part.outputStream().use {
                it.write(bytes)
                it.fd.sync()
            }
            part.renameTo(file)
        } catch (_: IOException) {
            false
        } finally {
            part.delete()
        }
    }

    fun delete(hashes: Set<String>) = hashes.forEach { File(folder, it).delete() }

    /** Deletes what no transaction has: from a form that was never saved. One may still be open, so only after a day. */
    fun sweep(used: Set<String>, now: Long) = folder.listFiles().orEmpty().filter { it.name !in used && it.lastModified() < now - DAY }.forEach { it.delete() }

    companion object {
        /** Also in the rules for Android's own backup. */
        const val FOLDER = "attachments"
        private const val UNFINISHED = ".part"
        private const val DAY = 24 * 60 * 60 * 1000L
    }
}
