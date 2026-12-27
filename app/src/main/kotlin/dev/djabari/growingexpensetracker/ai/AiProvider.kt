package dev.djabari.growingexpensetracker.ai

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

/** One AI service. It turns a request into text or a known failure, and knows nothing about interfaces. */
interface AiProvider {
    suspend fun generate(request: AiRequest): AiResult
}

/** Tries again by itself when waiting is likely to help. */
internal suspend fun AiProvider.patiently(request: AiRequest): AiResult {
    WAITS.forEach { wait ->
        val result = generate(request)
        if (result !is AiResult.Failure || result.reason !in WORTH_RETRYING) return result
        delay(wait)
    }
    return generate(request)
}

private val WAITS = listOf(2.seconds, 6.seconds)
private val WORTH_RETRYING = setOf(AiFailure.RATE_LIMITED, AiFailure.UNAVAILABLE)

/**
 * Everything the provider is told. The earlier conversation is part of [message], not separate turns: Gemini
 * wants its own hidden steps sent back with real turns, and the app has no use for them.
 */
data class AiRequest(val instructions: String, val message: String, val responseSchema: JsonObject)

sealed interface AiResult {
    data class Success(val json: String) : AiResult
    data class Failure(val reason: AiFailure) : AiResult
}

enum class AiFailure {
    /** No key was saved. Nothing was sent. */
    NO_KEY,
    OFFLINE,
    INVALID_KEY,
    NO_ACCESS,
    NO_CREDIT,
    RATE_LIMITED,
    QUOTA_REACHED,
    UNAVAILABLE,
    /** The provider's safety rules stopped the answer. */
    BLOCKED,
    /** The provider doesn't accept what the app sends. Only an app update can fix it. */
    REJECTED,
    /** The service has no such model, or nobody who offers it under the app's conditions. */
    NO_MODEL,
    /** Two answers in a row broke the rules of SPEC_FORMAT.md. */
    INVALID_ANSWER,
    /** What the AI on the phone read doesn't follow from the line, so nothing was filled in. */
    UNSURE,
    /** Android pauses the AI on the phone for a while, to save the battery. */
    PHONE_RESTS,
    /** Android has to download or update the AI on the phone first. */
    PHONE_NOT_READY,
    PHONE_FAILED,
}
