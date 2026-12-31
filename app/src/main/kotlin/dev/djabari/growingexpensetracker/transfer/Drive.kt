package dev.djabari.growingexpensetracker.transfer

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import dev.djabari.growingexpensetracker.data.Attachment
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Either what was asked for, or why there is none. */
sealed interface Answer<out T> {
    data class Good<T>(val value: T) : Answer<T>
    data class Bad(val why: BackupProblem) : Answer<Nothing>
}

/** The right to use the user's Drive. */
interface DriveKey {
    /** Good for about an hour. Never stored by this app: Google Play services keep it. */
    /** For the [account] with this email address, or without one for whichever Google thinks of first. */
    suspend fun token(account: String?): Answer<String>
    /** Google doesn't accept [token] any more. */
    suspend fun forget(token: String)
}

/** What is asked of Google Play services, which know this app by its name and signature. There is no key or secret in the app. */
class PlayDriveKey(private val context: Context) : DriveKey {
    private val client get() = Identity.getAuthorizationClient(context)

    /** For this [account], or else for one the user chooses. The result has either what asks them, or the token already. */
    suspend fun ask(account: String?): Answer<AuthorizationResult> = authorize(request(account, choose = account == null))

    override suspend fun token(account: String?): Answer<String> = when (val result = authorize(request(account, choose = false))) {
        is Answer.Good -> result.value.accessToken?.takeIf { !result.value.hasResolution() }?.let { Answer.Good(it) } ?: Answer.Bad(BackupProblem.NOT_ALLOWED)
        is Answer.Bad -> result
    }

    override suspend fun forget(token: String) {
        try {
            client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
        } catch (_: ApiException) {
            // Then the next try fails as well, and says so.
        }
    }

    private suspend fun authorize(request: AuthorizationRequest): Answer<AuthorizationResult> {
        if (!isAvailable(context)) return Answer.Bad(BackupProblem.NOT_SET_UP)
        return try {
            Answer.Good(client.authorize(request).await())
        } catch (problem: ApiException) {
            Answer.Bad(reasonOf(problem))
        }
    }

    companion object {
        /** Only the hidden folder of this app. It can't see anything else in the user's Drive. */
        private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

        /** Google's code for an app that isn't registered. It comes in the text, next to a status that says less. */
        private const val UNKNOWN_APP = "[28444]"

        /**
         * Google remembers which account was allowed, and silently takes it again, also after the backup was turned off. So
         * whoever connects a Drive is asked for the account every time. Taking the right away would be another way, but
         * Google may then delete the backups with it.
         */
        internal fun request(account: String?, choose: Boolean): AuthorizationRequest = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
            .apply { if (choose) setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT) else if (account != null) setAccount(Account(account, "com.google")) }.build()

        fun reasonOf(problem: ApiException): BackupProblem = when (problem.statusCode) {
            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT, CommonStatusCodes.INTERNAL_ERROR, CommonStatusCodes.INTERRUPTED -> BackupProblem.LATER
            CommonStatusCodes.DEVELOPER_ERROR -> BackupProblem.NOT_SET_UP
            else -> if (UNKNOWN_APP in problem.message.orEmpty()) BackupProblem.NOT_SET_UP else BackupProblem.NOT_ALLOWED
        }

        /** Not every phone has Google Play services. */
        fun isAvailable(context: Context): Boolean = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }
}

/** A backup in the Drive, from this phone or another one. */
data class DriveFile(val id: String, val device: String, val saved: Instant, val bytes: Long)

/** A place for backups that can also be read again. An interface, because a test has no Google account. */
interface Drive : BackupFolder {
    /** The email address of the Drive that is used. Null if none was chosen. */
    var owner: String?
    /** The email address that [token] is for, or else that of the [owner]. */
    suspend fun account(token: String?): Answer<String>
    /** The newest first, also those of other phones. */
    suspend fun files(): Answer<List<DriveFile>>
    suspend fun read(file: String): Answer<ByteArray>
    /** The files that belong to the backups of any phone. */
    val attachments: AttachmentSource
}

/**
 * The app's own folder in the user's Google Drive. The user can't see it among their files, but can delete it in the
 * settings of Drive. Each installation writes files of its own, so a new phone never replaces those of the old one.
 */
class GoogleDrive(
    private val key: DriveKey, private val device: String, private val address: String = "https://www.googleapis.com",
) : Drive {
    @Volatile
    override var owner: String? = null

    override suspend fun account(token: String?): Answer<String> = json("GET", "/drive/v3/about?fields=user(emailAddress)", token = token) { about ->
        ((about["user"] as? JsonObject)?.get("emailAddress") as? JsonPrimitive)?.contentOrNull
    }

    /**
     * For the Drive of the [owner], and never for another one. The phone may write the address of the account in another
     * way than the Drive. Then the usual account is used, but only if it has the same Drive.
     */
    private suspend fun token(): Answer<String> {
        val wanted = owner ?: return key.token(null)
        val answer = key.token(wanted)
        if (answer is Answer.Good) return answer
        val usual = key.token(null) as? Answer.Good ?: return answer
        return if (account(usual.value) == Answer.Good(wanted)) usual else answer
    }

    override suspend fun files(): Answer<List<DriveFile>> {
        val fields = URLEncoder.encode("files(id,modifiedTime,size,appProperties)", "UTF-8")
        return json("GET", "/drive/v3/files?spaces=appDataFolder&pageSize=100&orderBy=modifiedTime%20desc&q=${query("mimeType != '$ATTACHMENT'")}&fields=$fields") { page ->
            (page["files"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toFile() }?.sortedByDescending { it.saved }
        }
    }

    override suspend fun read(file: String): Answer<ByteArray> = request("GET", "/drive/v3/files/$file?alt=media")

    override suspend fun create(folder: String, name: String, bytes: ByteArray): Written = create(name, bytes, TYPE)
    override suspend fun createAttachment(folder: String, attachment: Attachment, bytes: ByteArray): Written = create(attachment.key, bytes, ATTACHMENT)

    private suspend fun create(name: String, bytes: ByteArray, type: String): Written {
        val about = buildJsonObject {
            put("name", name)
            put("mimeType", type)
            putJsonArray("parents") { add("appDataFolder") }
            putJsonObject("appProperties") { put(DEVICE, device) }
        }
        val line = "part-${UUID.randomUUID()}"
        val body = ByteArrayOutputStream().apply {
            write("--$line\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$about\r\n--$line\r\nContent-Type: $type\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$line--\r\n".toByteArray())
        }.toByteArray()
        return json("POST", "/upload/drive/v3/files?uploadType=multipart&fields=id", body, "multipart/related; boundary=$line") { (it["id"] as? JsonPrimitive)?.contentOrNull }.written()
    }

    override suspend fun write(file: String, bytes: ByteArray): Written =
        json("PATCH", "/upload/drive/v3/files/$file?uploadType=media&fields=id", bytes, TYPE) { (it["id"] as? JsonPrimitive)?.contentOrNull }.written()

    override suspend fun delete(file: String) {
        request("DELETE", "/drive/v3/files/$file")
    }

    override val attachments = object : AttachmentSource {
        /** The ID of each file by [Attachment.key]. */
        private var ids = emptyMap<String, String>()

        override suspend fun find(wanted: List<Attachment>): Answer<Set<String>> {
            val found = mutableMapOf<String, String>()
            val fields = URLEncoder.encode("nextPageToken,files(id,name)", "UTF-8")
            var next = ""
            do {
                val page = json("GET", "/drive/v3/files?spaces=appDataFolder&pageSize=1000&q=${query("mimeType = '$ATTACHMENT'")}&fields=$fields$next") { it }
                if (page is Answer.Bad) return page
                val content = (page as Answer.Good).value
                (content["files"] as? JsonArray).orEmpty().forEach { file ->
                    val id = file.text("id") ?: return@forEach
                    file.text("name")?.let { found[it] = id }
                }
                next = content.text("nextPageToken")?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
            } while (next.isNotEmpty())
            ids = found
            return Answer.Good(wanted.filter { it.key in found }.map { it.hash }.toSet())
        }

        override suspend fun read(attachment: Attachment): Answer<ByteArray> = ids[attachment.key]?.let { read(it) } ?: Answer.Bad(BackupProblem.GONE)
    }

    /** A plus sign for a space is only sure to be understood in a form. */
    private fun query(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    private fun JsonElement.text(name: String): String? = ((this as? JsonObject)?.get(name) as? JsonPrimitive)?.contentOrNull

    override fun nameOf(folder: String): String = folder

    /** The user can take the right away in their Google account. */
    override fun release(folder: String) = Unit

    private fun Answer<String>.written() = when (this) {
        is Answer.Good -> Written.Done(value)
        is Answer.Bad -> Written.Failed(why)
    }

    private fun JsonObject.toFile(): DriveFile? {
        fun text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull
        return DriveFile(
            text("id") ?: return null, ((this["appProperties"] as? JsonObject)?.get(DEVICE) as? JsonPrimitive)?.contentOrNull.orEmpty(),
            text("modifiedTime")?.let(Instant::parse) ?: return null, text("size")?.toLongOrNull() ?: 0,
        )
    }

    /** An answer that isn't what it should be is a problem of the service, so it is worth trying later. */
    private suspend fun <T : Any> json(method: String, path: String, body: ByteArray? = null, type: String? = null, token: String? = null, read: (JsonObject) -> T?): Answer<T> =
        when (val answer = request(method, path, body, type, token)) {
            is Answer.Bad -> answer
            is Answer.Good -> parse(answer.value)?.let(read)?.let { Answer.Good(it) } ?: Answer.Bad(BackupProblem.LATER)
        }

    private fun parse(bytes: ByteArray): JsonObject? = try {
        Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

    private suspend fun request(method: String, path: String, body: ByteArray? = null, type: String? = null, /** Used instead of one for the [owner]. */ given: String? = null): Answer<ByteArray> {
        // A token that has just run out is worth a second try with a new one.
        repeat(2) { attempt ->
            val token = given ?: when (val answer = token()) {
                is Answer.Good -> answer.value
                is Answer.Bad -> return answer
            }
            val (status, content) = withContext(Dispatchers.IO) { send(method, path, body, type, token) } ?: return Answer.Bad(BackupProblem.LATER)
            when {
                status in 200..299 -> return Answer.Good(content)
                status == HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    key.forget(token)
                    if (attempt == 1 || given != null) return Answer.Bad(BackupProblem.NOT_ALLOWED)
                }
                else -> return Answer.Bad(problem(status, content))
            }
        }
        error("Not reached")
    }

    /** See developers.google.com/workspace/drive/api/guides/handle-errors. */
    private fun problem(status: Int, content: ByteArray): BackupProblem {
        val error = parse(content)?.get("error") as? JsonObject
        val reasons = (error?.get("errors") as? JsonArray).orEmpty().mapNotNull { ((it as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull }
        return when {
            status == HttpURLConnection.HTTP_NOT_FOUND -> BackupProblem.GONE
            status != HttpURLConnection.HTTP_FORBIDDEN -> BackupProblem.LATER
            "storageQuotaExceeded" in reasons -> BackupProblem.FULL
            "accessNotConfigured" in reasons -> BackupProblem.NOT_SET_UP
            reasons.any { "imit" in it || "xceeded" in it } -> BackupProblem.LATER
            else -> BackupProblem.NOT_ALLOWED
        }
    }

    /** Null without a connection. */
    private fun send(method: String, path: String, body: ByteArray?, type: String?, token: String): Pair<Int, ByteArray>? = try {
        val connection = URL(address + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            // A redirect could lead the token to another server.
            connection.instanceFollowRedirects = false
            // Java knows no PATCH. Google accepts this instead.
            connection.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") connection.setRequestProperty("X-HTTP-Method-Override", method)
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            stream?.use { it.readUpTo(MOST_BYTES) }.let { status to (it ?: ByteArray(0)) }
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val TYPE = "application/vnd.sqlite3"
        const val DEVICE = "device"
        /** The type tells attachments from backups. Up to version 3.3 there were only backups. */
        const val ATTACHMENT = "application/octet-stream"
        const val MOST_BYTES = 32 * 1024 * 1024
    }
}
