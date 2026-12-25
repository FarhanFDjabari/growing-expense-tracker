package djabari.dev.growingexpensetracker.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Token counts of one request. Never its content. */
data class TokenUse(val input: Int, val output: Int, val thinking: Int, val cached: Int)

/**
 * Gemini's Interactions API, as documented on 2026-12-25:
 * https://aistudio.google.com/api-reference/interactions-api and https://aistudio.google.com/docs/api-errors
 */
class Gemini(
    /** Asked for each request, so the key isn't kept in memory longer than needed. */
    private val key: suspend () -> String?,
    private val address: String = "https://generativelanguage.googleapis.com/v1beta/interactions",
    private val onTokenUse: (TokenUse) -> Unit = {},
) : AiProvider {

    override suspend fun generate(request: AiRequest): AiResult {
        val key = key() ?: return AiResult.Failure(AiFailure.NO_KEY)
        return try {
            val (status, body) = post(key, body(request).toString())
            if (status in 200..299) read(body) else AiResult.Failure(failure(status, body))
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(AiFailure.UNAVAILABLE)
        } catch (_: IOException) {
            AiResult.Failure(AiFailure.OFFLINE)
        }
    }

    private fun body(request: AiRequest): JsonObject = buildJsonObject {
        put("model", MODEL)
        // Google keeps requests by default.
        put("store", false)
        put("system_instruction", request.instructions)
        put("input", request.message)
        putJsonObject("generation_config") { put("thinking_level", "minimal") }
        putJsonObject("response_format") {
            put("type", "text")
            put("mime_type", "application/json")
            put("schema", request.responseSchema)
        }
    }

    private suspend fun post(key: String, body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val connection = URL(address).openConnection() as HttpURLConnection
        // Reading blocks and doesn't notice a cancel, so closing the connection has to end it.
        val closeOnCancel = launch {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Api-Revision", "2026-05-20")
            connection.setRequestProperty("x-goog-api-key", key)
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            status to stream?.use { it.readBytes().decodeToString() }.orEmpty()
        } catch (e: IOException) {
            ensureActive() // Closed because of a cancel, not a problem.
            throw e
        } finally {
            closeOnCancel.cancel()
        }
    }

    private fun read(body: String): AiResult {
        val answer = parse(body) ?: return AiResult.Failure(AiFailure.UNAVAILABLE)
        (answer["usage"] as? JsonObject)?.let { usage ->
            fun count(name: String) = usage[name]?.jsonPrimitive?.intOrNull ?: 0
            onTokenUse(
                TokenUse(
                    count("total_input_tokens"), count("total_output_tokens"), count("total_thought_tokens"),
                    count("total_cached_tokens"),
                ),
            )
        }
        if (answer["status"]?.jsonPrimitive?.contentOrNull == "failed") return AiResult.Failure(failure(200, body))
        val text = (answer["steps"] as? JsonArray).orEmpty().map { it.jsonObject }
            .filter { it["type"]?.jsonPrimitive?.contentOrNull == "model_output" }
            .flatMap { (it["content"] as? JsonArray).orEmpty() }.map { it.jsonObject }
            .filter { it["type"]?.jsonPrimitive?.contentOrNull == "text" }
            .joinToString("") { it["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        // An unfinished answer isn't complete JSON, so it is refused like any other invalid answer.
        return AiResult.Success(text)
    }

    private fun failure(status: Int, body: String): AiFailure {
        val error = parse(body)?.get("error") as? JsonObject
        val code = error?.get("code")?.jsonPrimitive?.contentOrNull
        return when {
            code == "quota_exceeded" -> AiFailure.QUOTA_REACHED
            code in BLOCKED -> AiFailure.BLOCKED
            code == "failed_precondition" -> AiFailure.NO_ACCESS // Such as billing that is turned off.
            status == 401 -> AiFailure.INVALID_KEY
            status == 402 -> AiFailure.NO_CREDIT
            status == 403 -> AiFailure.NO_ACCESS
            status == 429 -> AiFailure.RATE_LIMITED
            status in 400..499 -> AiFailure.REJECTED
            else -> AiFailure.UNAVAILABLE
        }
    }

    private fun parse(text: String): JsonObject? = try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

    companion object {
        /** Chosen as described in AI_FLOW.md. */
        const val MODEL = "gemini-3.5-flash-lite"
        const val KEY_PAGE = "https://aistudio.google.com/apikey"

        private val BLOCKED = setOf(
            "safety", "recitation", "language", "prohibited_content", "spii", "blocklist", "content_blocked",
        )

        /** A key is sent in a header, which can't hold spaces or special characters. */
        fun looksLikeKey(text: String): Boolean = text.length >= 20 && text.all { it in '!'..'~' }
    }
}
