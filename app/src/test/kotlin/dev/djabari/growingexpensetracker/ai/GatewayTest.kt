package dev.djabari.growingexpensetracker.ai

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Against a small local server that answers like the documentation says. */
class GatewayTest {
    private val server = ServerSocket(0)
    private val address = "http://127.0.0.1:${server.localPort}/v1/chat/completions"
    private val request = AiRequest("Instructions", "Message", Prompt.responseSchema)
    private val openRouter = AiSetup(AiService.OPENROUTER, "some/model")
    private val headers = mutableListOf<String>()
    private val bodies = mutableListOf<JsonObject>()

    @AfterTest
    fun close() = server.close()

    /** Answers one request after another. */
    private fun serve(vararg answers: Pair<Int, String>) = thread(isDaemon = true) {
        answers.forEach { (status, body) ->
            server.accept().use { socket ->
                val input = socket.getInputStream()
                val head = StringBuilder()
                while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                val length = Regex("(?i)content-length: (\\d+)").find(head)!!.groupValues[1].toInt()
                headers += "$head"
                bodies += Json.parseToJsonElement(input.readNBytes(length).decodeToString()).jsonObject
                val bytes = body.toByteArray()
                socket.getOutputStream().write(
                    "HTTP/1.1 $status X\r\nLocation: http://127.0.0.1:1/\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes,
                )
            }
        }
    }

    private fun answer(text: String, finish: String = "stop") = 200 to
        """{"choices":[{"finish_reason":"$finish","message":{"role":"assistant","content":${Json.encodeToString(text)}}}],
            "usage":{"prompt_tokens":70,"completion_tokens":30,"total_tokens":100,
            "prompt_tokens_details":{"cached_tokens":5},"completion_tokens_details":{"reasoning_tokens":10}}}"""

    private fun error(code: Int, metadata: String = "{}") = code to """{"error":{"code":$code,"message":"No","metadata":$metadata}}"""

    private fun ask(vararg answers: Pair<Int, String>, setup: AiSetup = openRouter, onTokenUse: (TokenUse) -> Unit = {}) = runBlocking {
        serve(*answers)
        Gateway(setup, onTokenUse, address).generate(request, "secret-key")
    }

    private fun JsonObject.at(vararg path: String) = path.fold(this as kotlinx.serialization.json.JsonElement?) { at, name -> (at as? JsonObject)?.get(name) }

    @Test
    fun `sends the documented request and reads the answer`() {
        var use: TokenUse? = null
        assertEquals(AiResult.Success("""{"a":1}"""), ask(answer("""{"a":1}""")) { use = it })
        assertEquals(TokenUse(70, 20, 10, 5), use)
        assertContains(headers.single(), "Authorization: Bearer secret-key")
        val body = bodies.single()
        assertEquals("some/model", body.at("model")!!.jsonPrimitive.content)
        assertEquals(listOf("system" to "Instructions", "user" to "Message"), body.getValue("messages").jsonArray.map { it.jsonObject }
            .map { it.getValue("role").jsonPrimitive.content to it.getValue("content").jsonPrimitive.content })
        assertEquals(Prompt.responseSchema, body.at("response_format", "json_schema", "schema"))
        assertEquals("true", body.at("response_format", "json_schema", "strict").toString())
        assertEquals("true", body.at("provider", "require_parameters").toString())
        assertEquals("\"none\"", body.at("reasoning", "effort").toString())
        assertFalse("secret-key" in body.toString())
    }

    @Test
    fun `messages may never be stored, whatever form is used`() {
        ask(error(400), error(404), error(400), answer("{}"))
        assertEquals(4, bodies.size)
        bodies.forEach { assertEquals("\"deny\"", it.at("provider", "data_collection").toString()) }
    }

    @Test
    fun `asks for less until the model accepts it, and remembers that`() = runBlocking {
        serve(error(400), error(404), answer("{}"), answer("{}"))
        val gateway = Gateway(openRouter, address = address)
        repeat(2) { assertEquals(AiResult.Success("{}"), gateway.generate(request, "secret-key")) }
        assertEquals(listOf("true", "true", "false", "false"), bodies.map { it.at("response_format", "json_schema", "strict").toString() })
        assertEquals(listOf(true, false, false, false), bodies.map { "reasoning" in it })
    }

    @Test
    fun `a model without schemas gets it in the instructions`() {
        val fenced = "```json\n{\"a\":1}\n```"
        assertEquals(AiResult.Success("""{"a":1}"""), ask(error(400), error(400), error(400), answer(fenced)))
        val last = bodies.last()
        assertNull(last["response_format"])
        assertNull(last.at("provider", "require_parameters"))
        assertContains(last.toString(), "It must fit this JSON Schema")
    }

    @Test
    fun `if even that is refused, the model is the problem`() {
        assertEquals(AiResult.Failure(AiFailure.NO_MODEL), ask(error(404), error(404), error(404), error(404)))
    }

    @Test
    fun `another gateway gets nothing that only OpenRouter knows`() {
        val setup = AiSetup(AiService.OTHER, "small", address)
        assertEquals(AiResult.Success("{}"), ask(answer("{}"), setup = setup))
        assertEquals(setOf("model", "messages", "response_format"), bodies.single().keys)
        // It may ignore response_format without saying so.
        assertContains(bodies.single().getValue("messages").toString(), "It must fit this JSON Schema")
    }

    @Test
    fun `every documented error has its reason`() {
        mapOf(
            error(401) to AiFailure.INVALID_KEY,
            error(402) to AiFailure.NO_CREDIT,
            error(402, """{"limit_source":"openrouter_key_limit"}""") to AiFailure.NO_CREDIT,
            error(402, """{"limit_source":"openrouter_in_flight_budget"}""") to AiFailure.RATE_LIMITED,
            error(403) to AiFailure.NO_ACCESS,
            error(403, """{"reasons":["violence"],"flagged_input":"x"}""") to AiFailure.BLOCKED,
            error(403, """{"limit_source":"openrouter_key_limit"}""") to AiFailure.NO_CREDIT,
            error(408) to AiFailure.UNAVAILABLE,
            error(429) to AiFailure.RATE_LIMITED,
            (429 to """{"error":{"message":"monthly spend limit of $50.00 reached ($50.12 used this month)","type":"rate_limit_error"}}""") to
                AiFailure.NO_CREDIT,
            (429 to """{"error":{"message":"rate limit of 60 requests per minute exceeded","type":"rate_limit_error"}}""") to AiFailure.RATE_LIMITED,
            error(502) to AiFailure.UNAVAILABLE,
            error(503) to AiFailure.UNAVAILABLE,
            (500 to "<html>") to AiFailure.UNAVAILABLE,
            (200 to "<html>") to AiFailure.UNAVAILABLE,
            // Never followed, because the key would go along.
            (302 to "") to AiFailure.REJECTED,
            // Problems while answering come with status 200.
            (200 to """{"error":{"code":429,"message":"Slow down"}}""") to AiFailure.RATE_LIMITED,
            (200 to """{"choices":[{"finish_reason":"error","error":{"code":502,"message":"Gone"},"message":{"content":"{"}}]}""") to AiFailure.UNAVAILABLE,
            answer("", finish = "content_filter") to AiFailure.BLOCKED,
        ).forEach { (response, reason) -> assertEquals(AiResult.Failure(reason), ask(response), "$response") }
    }

    @Test
    fun `an answer that never ends is given up`() {
        assertEquals(AiResult.Failure(AiFailure.OFFLINE), ask(200 to " ".repeat(5 * 1024 * 1024)))
    }

    @Test
    fun `a base URL is enough`() {
        val full = "https://api.example.com/v1/chat/completions"
        listOf("https://api.example.com/v1", " https://api.example.com/v1/ ", full, "$full/").forEach { assertEquals(full, AiSetup.chatAddress(it), it) }
        assertEquals("", AiSetup.chatAddress(" "))
    }

    @Test
    fun `the key only goes to a safe address`() {
        assertTrue(AiSetup.looksLikeAddress("https://example.com/v1/chat/completions"))
        listOf("", "example.com", "http://example.com/v1", "https://", "https:// example.com", "https://user@example.com/v1", "ftp://example.com")
            .forEach { assertFalse(AiSetup.looksLikeAddress(it), it) }
        assertTrue(AiSetup.looksLikeModel("a/b-1:free"))
        listOf("", "a b", "a\nb").forEach { assertFalse(AiSetup.looksLikeModel(it), it) }
    }
}
