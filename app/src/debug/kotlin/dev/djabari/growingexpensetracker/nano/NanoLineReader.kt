package dev.djabari.growingexpensetracker.nano

import com.google.mlkit.genai.common.ExperimentalGenAiApi
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.PromptPrefix
import com.google.mlkit.genai.prompt.TextPart
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Asks Gemini Nano, which runs on the phone, to read a line about payments. Short, because every word takes it time. */
internal class NanoLineReader(private val model: GenerativeModel) {
    @OptIn(ExperimentalGenAiApi::class) // Keeping the rules.
    suspend fun read(line: String, today: LocalDate): String {
        val question = question(line, today)
        // The rules are the same each time, so the phone can keep what it made of them.
        val cached = Feature.PREFIX_CACHING in model.getAvailableFeatures()
        val request = GenerateContentRequest.Builder(TextPart(if (cached) question else RULES + question)).apply {
            if (cached) promptPrefix = PromptPrefix(RULES)
            // The same line should always be read the same way.
            temperature = 0f
            topK = 1
            maxOutputTokens = 256
        }.build()
        return model.generateContent(request).candidates.firstOrNull()?.text.orEmpty()
    }

    companion object {
        fun question(line: String, today: LocalDate) =
            "## Now\nToday: ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} $today\nLine: $line\nJSON:"

        private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        /** Null if it isn't what was asked for. */
        fun parse(answer: String): List<SpokenTransaction>? {
            val start = answer.indexOf('[')
            val end = answer.lastIndexOf(']')
            if (start < 0 || end < start) return null
            return try {
                json.decodeFromString(ListSerializer(SpokenTransaction.serializer()), answer.substring(start, end + 1))
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        val RULES = """
## Task
Read the payments in a line from an expense tracker. The line is Indonesian, English or another language. The currency is IDR. Answer only with a JSON list, one object for each payment.

## Fields
amount: the full number the user paid or received. "k", "rb" and "ribu" are thousands, "jt" and "juta" are millions. "45.000" is 45000. Work out sums.
direction: expense, income, or transfer between the user's own accounts.
kind: default, upcoming for a bill to pay later, subscription if it repeats, lent, or borrowed.
source_guesses: the account it was paid with, if named.
to_source_guesses: only for a transfer.
person: only if lent or borrowed.
notes: what it was for, in the user's words.
date: like 2026-12-31, only if the user named a day.
Leave out what isn't there.

## Examples
Line: gorengan 10rb sama es teh 5rb
JSON: [{"amount":10000,"direction":"expense","notes":"gorengan"},{"amount":5000,"direction":"expense","notes":"es teh"}]
Line: 4 tiket bioskop @50rb pake ovo
JSON: [{"amount":200000,"direction":"expense","source_guesses":["ovo"],"notes":"tiket bioskop"}]
Line: Andi borrowed 75k from me
JSON: [{"amount":75000,"direction":"expense","kind":"lent","person":"Andi"}]
Line: sent 1jt from mandiri to dana
JSON: [{"amount":1000000,"direction":"transfer","source_guesses":["mandiri"],"to_source_guesses":["dana"]}]

""".trimStart()
    }
}
