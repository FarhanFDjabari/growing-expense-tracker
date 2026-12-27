package dev.djabari.growingexpensetracker.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Against a server that answers as Google documents it. The real one needs an account. */
@RunWith(RobolectricTestRunner::class)
class DriveTest {
    private class Stored(val name: String, val device: String, var text: String, var changed: Instant)

    private val files = linkedMapOf<String, Stored>()
    private val requests = mutableListOf<String>()
    private var made = 1
    private var goodToken = "token-1"
    /** Status and reason to answer with instead. */
    private var trouble: Pair<Int, String>? = null
    private var time = Instant.parse("2026-12-26T08:00:00Z")

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange -> exchange.use { answer(it) } }
        start()
    }
    private val address = "http://127.0.0.1:${server.address.port}"

    @AfterTest
    fun close() = server.stop(0)

    private fun HttpExchange.reply(status: Int, body: String = "") {
        sendResponseHeaders(status, if (body.isEmpty()) -1 else body.toByteArray().size.toLong())
        if (body.isNotEmpty()) responseBody.write(body.toByteArray())
    }

    private fun answer(exchange: HttpExchange) = with(exchange) {
        val method = requestHeaders.getFirst("X-HTTP-Method-Override") ?: requestMethod
        val path = requestURI.path
        val query = requestURI.query.orEmpty()
        val body = requestBody.readBytes().decodeToString()
        requests += "$method $path"
        if (requestHeaders.getFirst("Authorization") != "Bearer $goodToken") return@with reply(401, """{"error":{"code":401}}""")
        trouble?.let { (status, reason) -> return@with reply(status, """{"error":{"code":$status,"errors":[{"domain":"x","reason":"$reason"}]}}""") }
        val id = path.substringAfterLast('/')
        time = time.plusSeconds(60)
        when {
            path == "/drive/v3/about" -> reply(200, """{"user":{"emailAddress":"rani@example.com"}}""")
            method == "POST" && path == "/upload/drive/v3/files" -> {
                assertContains(query, "uploadType=multipart")
                val line = requestHeaders.getFirst("Content-Type").substringAfter("boundary=")
                val (about, content) = body.split("--$line").drop(1).take(2).map { it.substringAfter("\r\n\r\n").removeSuffix("\r\n") }
                val json = Json.parseToJsonElement(about).jsonObject
                assertEquals(listOf("appDataFolder"), json.getValue("parents").jsonArray.map { it.jsonPrimitive.content })
                val new = "id${made++}"
                files[new] = Stored(json.getValue("name").jsonPrimitive.content, json.getValue("appProperties").jsonObject.getValue("device").jsonPrimitive.content, content, time)
                reply(200, """{"id":"$new"}""")
            }
            path == "/drive/v3/files" -> {
                assertContains(query, "spaces=appDataFolder")
                reply(200, files.entries.joinToString(",", """{"files":[""", "]}") { (id, it) ->
                    """{"id":"$id","modifiedTime":"${it.changed}","size":"${it.text.length}","appProperties":{"device":"${it.device}"}}"""
                })
            }
            id !in files -> reply(404, """{"error":{"code":404,"errors":[{"reason":"notFound"}]}}""")
            method == "PATCH" -> {
                files.getValue(id).run {
                    text = body
                    changed = time
                }
                reply(200, """{"id":"$id"}""")
            }
            method == "DELETE" -> {
                files -= id
                reply(204)
            }
            else -> reply(200, files.getValue(id).text)
        }
    }

    private inner class Key : DriveKey {
        var token = "token-1"
        /** What Google Play services give out after [forget]. */
        var next = "token-1"
        override suspend fun token() = Answer.Good(token)
        override suspend fun forget(token: String) {
            this.token = next
        }
    }

    private val key = Key()
    private val today = LocalDate.parse("2026-12-26")
    private fun drive(device: String = "S26") = GoogleDrive(key, device, address)
    private fun cloud(phone: String) =
        CloudBackup(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("cloud_$phone", Context.MODE_PRIVATE), drive(phone))

    @Test
    fun `a day has one file in the hidden folder, and an old phone keeps its own`() = runBlocking {
        val old = cloud("Old phone")
        assertNull(old.turnOn())
        assertEquals("rani@example.com", old.state.value.folderName)
        assertNull(old.save("a,\"é\"\r\nb", today))
        assertNull(old.save("second", today))
        assertEquals(1, files.size)
        assertNull(old.state.value.problem)

        val new = cloud("S26").apply { turnOn() }
        new.save("almost nothing", today)
        assertEquals(listOf("second", "almost nothing"), files.values.map { it.text.removePrefix("\uFEFF") })
        val list = assertIs<Answer.Good<List<DriveFile>>>(new.list()).value
        assertEquals(listOf("S26", "Old phone"), list.map { it.device })
        assertEquals("second", Csv.decode(assertIs<Answer.Good<ByteArray>>(new.read(list.last())).value))
        // Three days each.
        repeat(9) { new.save("$it", today.plusDays(it + 1L)) }
        assertEquals(3, files.values.count { it.device == "S26" })
        assertEquals(1, files.values.count { it.device == "Old phone" })
    }

    @Test
    fun `a token that ran out is replaced once`() = runBlocking {
        val cloud = cloud("S26").apply { turnOn() }
        goodToken = "token-2"
        key.next = "token-2"
        requests.clear()
        assertNull(cloud.save("a", today))
        assertEquals(listOf("POST /upload/drive/v3/files", "POST /upload/drive/v3/files"), requests)
        // The user took the right away.
        goodToken = "none"
        requests.clear()
        assertEquals(BackupProblem.NOT_ALLOWED, cloud.save("b", today))
        assertEquals(2, requests.size)
        assertTrue(cloud.state.value.needsUser)
    }

    @Test
    fun `each problem has its reason, and nothing is made twice because of one`() = runBlocking {
        val cloud = cloud("S26").apply { turnOn() }
        cloud.save("a", today)
        val reasons = listOf(
            (403 to "storageQuotaExceeded") to BackupProblem.FULL, (403 to "userRateLimitExceeded") to BackupProblem.LATER, (429 to "rateLimitExceeded") to BackupProblem.LATER,
            (500 to "backendError") to BackupProblem.LATER, (403 to "accessNotConfigured") to BackupProblem.NOT_SET_UP, (403 to "insufficientPermissions") to BackupProblem.NOT_ALLOWED,
        )
        reasons.forEach { (answer, problem) ->
            trouble = answer
            requests.clear()
            assertEquals(problem, cloud.save("b", today), "$answer")
            assertEquals(1, requests.size, "$answer")
        }
        trouble = null
        assertNull(cloud.save("b", today))
        assertEquals(listOf("b"), files.values.map { it.text.removePrefix("\uFEFF") })
        // Deleted in the settings of Drive.
        files.clear()
        assertNull(cloud.save("c", today))
        assertEquals(listOf("c"), files.values.map { it.text.removePrefix("\uFEFF") })
    }

    @Test
    fun `a build that Google doesn't know isn't mistaken for a user who said no`() {
        fun reason(status: Int, text: String? = null) = PlayDriveKey.reasonOf(ApiException(Status(status, text)))
        assertEquals(BackupProblem.NOT_SET_UP, reason(CommonStatusCodes.DEVELOPER_ERROR))
        assertEquals(BackupProblem.NOT_SET_UP, reason(CommonStatusCodes.CANCELED, "[28444] Developer console is not set up correctly."))
        assertEquals(BackupProblem.NOT_ALLOWED, reason(CommonStatusCodes.CANCELED))
        assertEquals(BackupProblem.LATER, reason(CommonStatusCodes.NETWORK_ERROR))
    }

    @Test
    fun `without a connection it waits, and doesn't bother the user`() = runBlocking {
        val cloud = cloud("S26").apply { turnOn() }
        server.stop(0)
        assertEquals(BackupProblem.LATER, cloud.save("a", today))
        assertEquals(false, cloud.state.value.needsUser)
        assertEquals(Answer.Bad(BackupProblem.LATER), cloud.list())
        // Not even turned on.
        assertEquals(BackupProblem.LATER, cloud("Other").turnOn())
        assertNull(cloud("Other").state.value.folderName)
    }
}
