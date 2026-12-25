package djabari.dev.growingexpensetracker.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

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
        val headers = mapOf("Api-Revision" to "2026-05-20", "x-goog-api-key" to key)
        return postJson(address, headers, body(request)) { if (it.isSuccess) read(it) else AiResult.Failure(failure(it)) }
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

    private fun read(response: HttpAnswer): AiResult {
        val answer = response.json ?: return AiResult.Failure(AiFailure.UNAVAILABLE)
        (answer["usage"] as? JsonObject)?.let { usage ->
            fun count(name: String) = usage[name]?.jsonPrimitive?.intOrNull ?: 0
            onTokenUse(
                TokenUse(
                    count("total_input_tokens"), count("total_output_tokens"), count("total_thought_tokens"),
                    count("total_cached_tokens"),
                ),
            )
        }
        if (answer["status"]?.jsonPrimitive?.contentOrNull == "failed") return AiResult.Failure(failure(response))
        val text = (answer["steps"] as? JsonArray).orEmpty().map { it.jsonObject }
            .filter { it["type"]?.jsonPrimitive?.contentOrNull == "model_output" }
            .flatMap { (it["content"] as? JsonArray).orEmpty() }.map { it.jsonObject }
            .filter { it["type"]?.jsonPrimitive?.contentOrNull == "text" }
            .joinToString("") { it["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        // An unfinished answer isn't complete JSON, so it is refused like any other invalid answer.
        return AiResult.Success(text)
    }

    private fun failure(response: HttpAnswer): AiFailure {
        val status = response.status
        val error = response.json?.get("error") as? JsonObject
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

    companion object {
        /** Chosen as described in AI_FLOW.md. */
        const val MODEL = "gemini-3.5-flash-lite"
        const val KEY_PAGE = "https://aistudio.google.com/apikey"

        private val BLOCKED = setOf(
            "safety", "recitation", "language", "prohibited_content", "spii", "blocklist", "content_blocked",
        )
    }
}
