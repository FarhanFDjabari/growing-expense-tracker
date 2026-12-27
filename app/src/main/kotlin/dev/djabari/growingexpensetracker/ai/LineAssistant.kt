package dev.djabari.growingexpensetracker.ai

import calculation.Direction
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface Described {
    /** To check and save. Empty if the line has no amount. */
    data class Done(val transactions: List<SpokenTransaction>) : Described
    data class Failed(val reason: AiFailure) : Described
}

/** Understands a line about payments that the phone's own rules don't: an AI the user connected, or the one on the phone. */
interface LineAssistant {
    /** Whether the line stays on the phone. Then it may be read without asking the user each time. */
    val isOnPhone: Boolean get() = false

    /** [currency] is the main one, to read "45.000", and [rules] is what the phone's own rules read. */
    suspend fun describe(line: String, currency: String?, rules: List<SpokenTransaction> = emptyList()): Described
}

/** Asks the AI the user connected. It gets the line, the date and the currency, and nothing about the user's records. */
class ConnectedLineAssistant(private val provider: AiProvider, private val today: () -> LocalDate = LocalDate::now) : LineAssistant {
    @Serializable
    private data class Answer(val transactions: List<SpokenTransaction>)

    override suspend fun describe(line: String, currency: String?, rules: List<SpokenTransaction>): Described {
        val day = today()
        val message = "# Today\n${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} $day" +
            (if (currency == null) "" else ". The currency is $currency") + "\n\n# What the user wrote\n$line"
        var asked = message
        // One chance to correct an answer the app can't use.
        repeat(2) {
            val json = when (val result = provider.patiently(AiRequest(INSTRUCTIONS, asked, responseSchema))) {
                is AiResult.Failure -> return Described.Failed(result.reason)
                is AiResult.Success -> result.json
            }
            val problems = try {
                val found = Json.decodeFromString(Answer.serializer(), json).transactions
                val problems = if (found.size > SpokenTransaction.MOST) listOf("At most ${SpokenTransaction.MOST} transactions fit in one answer")
                else found.flatMapIndexed { i, one -> one.problems(i) }
                if (problems.isEmpty()) return Described.Done(found)
                problems
            } catch (e: SerializationException) {
                // The first line says what is wrong. The rest repeats the answer.
                listOf(e.message?.lineSequence()?.first() ?: "The answer isn't valid JSON")
            }
            asked = Prompt.correction(message, json, problems)
        }
        return Described.Failed(AiFailure.INVALID_ANSWER)
    }

    companion object {
        /** Nothing here may contain the user's data. */
        val INSTRUCTIONS = """
You fill in the form of a personal expense tracker from what the user wrote about their payments. The user checks and saves it. You cannot see their financial data.

- One entry for each payment. "Coffee 3 and bus 2.50" is two entries. If there is no payment or no amount, transactions is empty.
- amount: a number, such as 45000 or 12.50. Write out short forms of the user's language: "45k" and "45rb" are 45000, "1.5jt" is 1500000. Use the currency to read separators: "45.000" is forty-five thousand in IDR. Work out simple sums, such as "3 coffees at 4 each". Never guess an amount.
- currency: the code of the currency, such as USD, only if the user named one. Otherwise null.
- direction: expense for money going out, income for money coming in, transfer between the user's own sources.
- kind: default, unless it is a bill to pay later (upcoming), a bill that repeats (subscription), or money lent or borrowed (lent goes with expense, borrowed with income). A repayment of a loan is default.
- category_guesses: you don't know the names of the user's categories, so give up to 6 names a person could have used, the most likely first, in the user's language and in English. For lunch: "Food", "Makan", "Eating out", "Restaurant". For a transfer: empty.
- source_guesses: what the user said they paid with or received it in, and up to 3 other names for it, such as "cash", "tunai", "wallet". Empty if they didn't say. For a transfer, this is where the money comes from.
- to_source_guesses: only for a transfer, where the money goes. Otherwise empty.
- person: who the user lent to or borrowed from. Otherwise null.
- notes: what it was for, in a few of the user's own words, such as "lunch with Ana". Without the amount.
- date: the day it happened, or for a bill the day it is due, as 2026-12-31. Work it out from today's date. Null if the user didn't say.
- time: the time of day it happened, as 19:30, only if the user said one. Otherwise null.
""".trim()

        val responseSchema: JsonObject by lazy {
            objectOf(
                "transactions" to itemsOf(
                    objectOf(
                        "amount" to buildJsonObject {
                            put("type", "number")
                            describe("Such as 45000 or 12.50")
                        },
                        "currency" to orNull(text("Such as USD. Null if the user didn't name one")),
                        "direction" to enumOf(Direction.entries),
                        "kind" to enumOf(SpokenTransaction.KINDS),
                        "category_guesses" to itemsOf(text()),
                        "source_guesses" to itemsOf(text()),
                        "to_source_guesses" to itemsOf(text()),
                        "person" to orNull(text()),
                        "notes" to text(),
                        "date" to orNull(text("Such as 2026-12-31. Null for today")),
                        "time" to orNull(text("Such as 19:30. Null if the user didn't say")),
                    ),
                ),
            )
        }
    }
}
