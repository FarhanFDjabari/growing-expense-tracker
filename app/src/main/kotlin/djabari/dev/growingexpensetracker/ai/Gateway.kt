package djabari.dev.growingexpensetracker.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * OpenRouter, or any other service with the same "chat completions" format, as documented on 2026-12-25:
 * https://openrouter.ai/docs/api_reference/overview and https://openrouter.ai/docs/guides/features/structured-outputs
 *
 * The models behind it differ in what they accept. So the first request asks for the strictest form, and if that is
 * refused, for less. What worked is remembered.
 */
class Gateway(private val setup: AiSetup, private val onTokenUse: (TokenUse) -> Unit = {}, private val address: String = setup.endpoint()) {
    /** From the strictest to the most tolerant. */
    private enum class Form(val strict: Boolean, val schema: Boolean, val withoutThinking: Boolean) {
        STRICT(true, true, true),
        /** Some models can't stop thinking. */
        THINKING(true, true, false),
        /** Some only take the schema as a hint, or refuse optional fields in strict mode. */
        LOOSE(false, true, false),
        /** The schema is part of the instructions. The app checks the answer anyway. */
        TEXT(false, false, false),
    }

    private val forms = if (setup.service == AiService.OPENROUTER) Form.entries else Form.entries - Form.STRICT
    private var form = forms.first()

    suspend fun generate(request: AiRequest, key: String): AiResult {
        while (true) {
            val used = form
            val next = forms.getOrNull(forms.indexOf(used) + 1)
            var refused = false
            val result = postJson(address, mapOf("Authorization" to "Bearer $key"), body(request, used)) { answer ->
                refused = answer.status in REFUSED
                read(answer)
            }
            if (!refused) return result
            if (next == null) {
                // Even the plainest request was refused, so the reason isn't the form. The next request starts again.
                form = forms.first()
                return AiResult.Failure(AiFailure.NO_MODEL)
            }
            form = next
        }
    }

    private fun body(request: AiRequest, form: Form): JsonObject = buildJsonObject {
        put("model", setup.model)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", if (form.schema && setup.service == AiService.OPENROUTER) request.instructions else request.instructions + "\n\n" + schemaAsText(request))
            }
            addJsonObject {
                put("role", "user")
                put("content", request.message)
            }
        }
        if (form.schema) {
            putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "answer")
                    put("strict", form.strict)
                    put("schema", request.responseSchema)
                }
            }
        }
        if (setup.service == AiService.OPENROUTER) {
            putJsonObject("provider") {
                // Never a company that stores the messages or trains on them.
                put("data_collection", "deny")
                if (form.schema) put("require_parameters", true)
            }
            if (form.withoutThinking) putJsonObject("reasoning") { put("effort", "none") }
            // The credit has to cover the longest answer allowed, so the limit keeps small balances usable.
            put("max_tokens", if (form.withoutThinking) MAX_TOKENS else 2 * MAX_TOKENS)
        }
    }

    /**
     * Only OpenRouter promises to refuse a schema it can't use. Another gateway may ignore it silently, so there the
     * instructions always hold it too.
     */
    private fun schemaAsText(request: AiRequest) =
        "# Format of the answer\nAnswer with one JSON object and nothing else. It must fit this JSON Schema:\n${request.responseSchema}"

    private fun read(answer: HttpAnswer): AiResult {
        val json = answer.json
        val choice = (json?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject
        // A problem while answering comes with status 200.
        val error = json?.get("error") as? JsonObject ?: choice?.get("error") as? JsonObject
        if (error != null || !answer.isSuccess) {
            val code = (error?.get("code") as? JsonPrimitive)?.intOrNull ?: answer.status
            return AiResult.Failure(failure(code, error?.get("metadata") as? JsonObject, error?.text("message").orEmpty()))
        }
        if (json == null) return AiResult.Failure(AiFailure.UNAVAILABLE)
        (json["usage"] as? JsonObject)?.let { usage ->
            fun JsonObject?.count(name: String) = (this?.get(name) as? JsonPrimitive)?.intOrNull ?: 0
            val thinking = (usage["completion_tokens_details"] as? JsonObject).count("reasoning_tokens")
            onTokenUse(
                TokenUse(
                    usage.count("prompt_tokens"), usage.count("completion_tokens") - thinking, thinking,
                    (usage["prompt_tokens_details"] as? JsonObject).count("cached_tokens"),
                ),
            )
        }
        if (choice?.text("finish_reason") == "content_filter") return AiResult.Failure(AiFailure.BLOCKED)
        // An unfinished or missing answer isn't complete JSON, so it is refused like any other invalid answer.
        return AiResult.Success((choice?.get("message") as? JsonObject)?.text("content").orEmpty().withoutFence())
    }

    private fun failure(code: Int, details: JsonObject?, message: String): AiFailure = when (code) {
        401 -> AiFailure.INVALID_KEY
        // Not the balance, but too many requests at the same time.
        402 -> if (details?.text("limit_source") == "openrouter_in_flight_budget") AiFailure.RATE_LIMITED else AiFailure.NO_CREDIT
        403 -> when {
            details?.containsKey("reasons") == true -> AiFailure.BLOCKED
            // The user set a limit for this key, and it is spent.
            details?.containsKey("limit_source") == true -> AiFailure.NO_CREDIT
            else -> AiFailure.NO_ACCESS
        }
        408, 503 -> AiFailure.UNAVAILABLE
        // Orvix has a monthly limit per key. Waiting a moment doesn't help there.
        429 -> if ("spend limit" in message) AiFailure.NO_CREDIT else AiFailure.RATE_LIMITED
        in 300..499 -> AiFailure.REJECTED
        else -> AiFailure.UNAVAILABLE
    }

    private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

    /** Models without a schema like to put their JSON into a code block. */
    private fun String.withoutFence() = trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

    companion object {
        const val OPENROUTER = "https://openrouter.ai/api/v1/chat/completions"
        const val KEY_PAGE = "https://openrouter.ai/settings/keys"
        const val MODELS_PAGE = "https://openrouter.ai/models?order=pricing-low-to-high&supported_parameters=structured_outputs"

        /** Cheap models that did well in the test requests of AI_FLOW.md, the best first. */
        val SUGGESTED = listOf("deepseek/deepseek-v4.1-flash-1214", "openai/gpt-6-luna", "qwen/qwen4-35b-a3b")

        /** More than twice the largest ready-made layout. Thinking counts too, so models that must think get double. */
        private const val MAX_TOKENS = 5_000

        /** 400: a parameter isn't accepted. 404: no provider supports all of them. 422: used by some other gateways. */
        private val REFUSED = setOf(400, 404, 422)

        private fun AiSetup.endpoint() = if (service == AiService.OPENROUTER) OPENROUTER else address
    }
}
