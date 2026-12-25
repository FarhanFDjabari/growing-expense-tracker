package dev.djabari.growingexpensetracker.ai

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Against a small local server that answers like the documentation says. */
class GeminiTest {
    private val server = ServerSocket(0)
    private val address = "http://127.0.0.1:${server.localPort}/v1beta/interactions"
    private val request = AiRequest("Instructions", "Message", Prompt.responseSchema)
    private var received = ""

    @AfterTest
    fun close() = server.close()

    private fun serve(status: Int, body: String, wait: Long = 0) = thread(isDaemon = true) {
        server.accept().use { socket ->
            val input = socket.getInputStream()
            val text = StringBuilder()
            while (!text.endsWith("\r\n\r\n")) text.append(input.read().toChar())
            val length = Regex("(?i)content-length: (\\d+)").find(text)!!.groupValues[1].toInt()
            received = "$text" + input.readNBytes(length).decodeToString()
            Thread.sleep(wait)
            val bytes = body.toByteArray()
            socket.getOutputStream().write(
                "HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes,
            )
        }
    }

    private fun ask(status: Int, body: String, key: String? = "secret-key", onTokenUse: (TokenUse) -> Unit = {}) = runBlocking {
        serve(status, body)
        Gemini({ key }, address, onTokenUse).generate(request)
    }

    @Test
    fun `reads the text of a finished answer and counts tokens`() {
        var use: TokenUse? = null
        val result = ask(
            200,
            """{"status":"completed","steps":[{"type":"thought","signature":"x"},
                {"type":"model_output","content":[{"type":"text","text":"{\"a\":"},{"type":"text","text":"1}"}]}],
                "usage":{"total_input_tokens":7,"total_output_tokens":23,"total_thought_tokens":4,"total_cached_tokens":0}}""",
        ) { use = it }
        assertEquals(AiResult.Success("""{"a":1}"""), result)
        assertEquals(TokenUse(7, 23, 4, 0), use)
    }

    @Test
    fun `sends the documented request, without storing it at Google`() {
        ask(200, """{"status":"completed","steps":[]}""")
        assertContains(received, "POST /v1beta/interactions")
        assertContains(received, "x-goog-api-key: secret-key")
        val body = Json.parseToJsonElement(received.substringAfter("\r\n\r\n")).jsonObject
        assertEquals("false", body.getValue("store").jsonPrimitive.content)
        assertEquals("gemini-3.5-flash-lite", body.getValue("model").jsonPrimitive.content)
        assertEquals("Instructions", body.getValue("system_instruction").jsonPrimitive.content)
        assertEquals("Message", body.getValue("input").jsonPrimitive.content)
        assertEquals(Prompt.responseSchema, body.getValue("response_format").jsonObject["schema"])
        assertFalse("secret-key" in body.toString())
    }

    @Test
    fun `every documented error has its reason`() {
        fun error(status: Int, code: String) =
            (ask(status, """{"error":{"code":"$code","message":"m"}}""") as AiResult.Failure).reason
        assertEquals(AiFailure.INVALID_KEY, error(401, "authentication"))
        assertEquals(AiFailure.NO_CREDIT, error(402, "payment_required"))
        assertEquals(AiFailure.NO_ACCESS, error(403, "permission_denied"))
        assertEquals(AiFailure.NO_ACCESS, error(400, "failed_precondition"))
        assertEquals(AiFailure.RATE_LIMITED, error(429, "rate_limit_exceeded"))
        assertEquals(AiFailure.RATE_LIMITED, error(429, "too_many_requests"))
        assertEquals(AiFailure.QUOTA_REACHED, error(429, "quota_exceeded"))
        assertEquals(AiFailure.REJECTED, error(400, "invalid_request"))
        assertEquals(AiFailure.REJECTED, error(404, "model_not_found"))
        assertEquals(AiFailure.BLOCKED, error(400, "safety"))
        assertEquals(AiFailure.UNAVAILABLE, error(500, "api_error"))
        assertEquals(AiFailure.UNAVAILABLE, error(503, "service_unavailable"))
        assertEquals(AiResult.Failure(AiFailure.UNAVAILABLE), ask(502, "<html>"))
        assertEquals(AiResult.Failure(AiFailure.UNAVAILABLE), ask(200, "<html>"))
    }

    @Test
    fun `no key and no connection`() = runBlocking {
        assertEquals(AiResult.Failure(AiFailure.NO_KEY), Gemini({ null }, address).generate(request))
        server.close()
        assertEquals(AiResult.Failure(AiFailure.OFFLINE), Gemini({ "k" }, address).generate(request))
    }

    @Test
    fun `cancelling doesn't wait for the answer`() = runBlocking {
        serve(200, "{}", wait = 20_000)
        val start = System.nanoTime()
        val job = async(Dispatchers.Default) { Gemini({ "k" }, address).generate(request) }
        delay(500)
        job.cancel()
        job.join()
        assertTrue(System.nanoTime() - start < 5_000_000_000)
    }

    @Test
    fun `recognizes what can't be a key`() {
        assertTrue(AiSetup.looksLikeKey("AQ.Ab8RN6J_example-key-0123456789"))
        listOf("", "short", "has a space in the middle of it", "line\nbreak-0123456789012345", "ключ-0123456789-0123456789")
            .forEach { assertFalse(AiSetup.looksLikeKey(it), it) }
    }
}
