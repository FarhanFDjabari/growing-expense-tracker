package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.LowercaseSerializer
import dev.djabari.growingexpensetracker.spec.validate
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

enum class ResultType { INTERFACE, TRANSACTION, NOT_POSSIBLE, ANSWER }

internal object ResultTypeSerializer : LowercaseSerializer<ResultType>(ResultType.entries)

/** The response format of SPEC_FORMAT.md. */
@Serializable
data class AiAnswer(
    /** Not used by the app. Naming it first makes the AI stay in the user's language. */
    val language: String,
    /** What the AI is going to change, in its own words. Only used to notice a contradiction. */
    val plan: String,
    @Serializable(ResultTypeSerializer::class) val result: ResultType,
    val message: String,
    val spec: InterfaceSpec?,
    val transactions: List<SpokenTransaction>? = null,
)

sealed interface Design {
    /** [spec] is valid. It is null if the interface stays as it is. [transactions] are for the user to check and save. */
    data class Done(val message: String, val spec: InterfaceSpec?, val transactions: List<SpokenTransaction> = emptyList()) : Design
    data class Failed(val reason: AiFailure) : Design
}

/** Turns what the user said into a valid interface, or into transactions to check. The same for every provider. */
class InterfaceDesigner(
    private val provider: AiProvider, private val example: InterfaceSpec, private val today: () -> LocalDate = LocalDate::now,
) {

    suspend fun design(text: String, current: InterfaceSpec?, conversation: List<Turn>, book: Book): Design {
        val message = Prompt.message(text, current, conversation, today(), book.settings?.currency)
        val first = when (val result = send(message)) {
            is AiResult.Failure -> return Design.Failed(result.reason)
            is AiResult.Success -> result.json
        }
        val errors = when (val checked = check(first, current, book)) {
            is Checked.Good -> return checked.design
            is Checked.Bad -> checked.errors
        }
        // One chance to correct it. A second invalid answer rarely leads to a good third one, and it costs tokens.
        return when (val result = send(Prompt.correction(message, first, errors))) {
            is AiResult.Failure -> Design.Failed(result.reason)
            is AiResult.Success -> (check(result.json, current, book) as? Checked.Good)?.design ?: Design.Failed(AiFailure.INVALID_ANSWER)
        }
    }

    /** Tries again by itself when waiting is likely to help. */
    private suspend fun send(message: String): AiResult {
        val request = AiRequest(Prompt.instructions(example), message, Prompt.responseSchema)
        WAITS.forEach { wait ->
            val result = provider.generate(request)
            if (result !is AiResult.Failure || result.reason !in WORTH_RETRYING) return result
            delay(wait)
        }
        return provider.generate(request)
    }

    private sealed interface Checked {
        data class Good(val design: Design.Done) : Checked
        data class Bad(val errors: List<String>) : Checked
    }

    private fun check(json: String, current: InterfaceSpec?, book: Book): Checked {
        val answer = try {
            Json.decodeFromString(AiAnswer.serializer(), json)
        } catch (e: SerializationException) {
            // The first line says what is wrong. The rest repeats the answer.
            return Checked.Bad(listOf(e.message?.lineSequence()?.first() ?: "The answer isn't valid JSON"))
        }
        val transactions = answer.transactions.orEmpty()
        val errors = when {
            answer.message.isBlank() -> listOf("message is empty")
            answer.result != ResultType.TRANSACTION && transactions.isNotEmpty() -> listOf("transactions must be null unless result is transaction")
            answer.result == ResultType.TRANSACTION -> when {
                // Without one, there is no form to check it in and no source to pay from.
                current == null -> listOf("There is no interface yet. Use the result interface and build a simple one to record transactions")
                transactions.isEmpty() -> listOf("transactions is empty, but result is transaction")
                transactions.size > SpokenTransaction.MOST -> listOf("At most ${SpokenTransaction.MOST} transactions fit in one answer")
                answer.spec != null -> listOf("spec must be null unless result is interface")
                else -> transactions.flatMapIndexed { i, it -> it.problems(i) }
            }
            answer.result == ResultType.INTERFACE -> answer.spec?.validate(book) ?: listOf("spec is null, but result is interface")
            answer.result == ResultType.NOT_POSSIBLE && answer.plan.isNotBlank() ->
                listOf(
                    "plan isn't empty, but result is not_possible. If something in plan can be built, build it and use the result " +
                        "interface. If nothing can, plan must be an empty text",
                )
            answer.spec != null -> listOf("spec must be null unless result is interface")
            else -> emptyList()
        }
        return if (errors.isEmpty()) {
            // Repairing it costs nothing, and asking again would. It stays as it was if that made it invalid.
            val spec = answer.spec?.let { spec -> spec.corrected(current).takeIf { it.validate(book).isEmpty() } ?: spec }
            Checked.Good(Design.Done(answer.message.trim(), spec, transactions))
        } else Checked.Bad(errors)
    }

    private companion object {
        val WAITS = listOf(2.seconds, 6.seconds)
        val WORTH_RETRYING = setOf(AiFailure.RATE_LIMITED, AiFailure.UNAVAILABLE)
    }
}
