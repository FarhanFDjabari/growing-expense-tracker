package dev.djabari.growingexpensetracker.entry

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.spec.DirectionSerializer
import dev.djabari.growingexpensetracker.spec.KindSerializer
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * A transaction the user described in their own words, as [LineReader] or the AI understood it. It is only a suggestion:
 * nothing is recorded until the user saves it.
 *
 * The AI doesn't know the user's categories and sources, so it guesses what they could be called. The app matches
 * the guesses with the real ones on the phone.
 */
@Serializable
data class SpokenTransaction(
    /** Exactly the digits the AI wrote, or empty while there is none. A number in the answer, because some models write stray characters into a text. */
    @Serializable(ExactNumber::class) val amount: String,
    @Serializable(DirectionSerializer::class) val direction: Direction,
    @Serializable(KindSerializer::class) val kind: Kind = Kind.DEFAULT,
    @SerialName("category_guesses") val categoryGuesses: List<String> = emptyList(),
    @SerialName("source_guesses") val sourceGuesses: List<String> = emptyList(),
    /** Only for a transfer. */
    @SerialName("to_source_guesses") val toSourceGuesses: List<String> = emptyList(),
    val person: String? = null,
    val notes: String = "",
    /** Null for today. For a bill, the day it has to be paid. */
    val date: String? = null,
    /** Such as 19:30, if it was said. */
    val time: String? = null,
    /** The code of the currency, if it was said. */
    val currency: String? = null,
) {
    fun amountOrNull(): BigDecimal? =
        amount.trim().takeIf { AMOUNT.matches(it) }?.toBigDecimal()?.takeIf { it.signum() > 0 }

    fun dateOrNull(): LocalDate? = try {
        date?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }

    fun timeOrNull(): LocalTime? = try {
        time?.let(LocalTime::parse)?.truncatedTo(ChronoUnit.MINUTES)
    } catch (_: DateTimeParseException) {
        null
    }

    /** What is wrong with it, in words for the AI. */
    fun problems(position: Int): List<String> {
        val name = "transactions[$position]"
        return listOfNotNull(
            "$name: amount '$amount' is not a plain number above zero, such as 45000 or 12.50".takeIf { amountOrNull() == null },
            "$name: date '$date' is not written like 2026-12-31".takeIf { date != null && dateOrNull() == null },
            "$name: time '$time' is not written like 19:30".takeIf { time != null && timeOrNull() == null },
            "$name: kind must be one of ${KINDS.joinToString { it.name.lowercase() }}".takeIf { kind !in KINDS },
            "$name: lent goes with direction expense and borrowed with income".takeIf {
                (kind == Kind.LENT && direction != Direction.EXPENSE) || (kind == Kind.BORROWED && direction != Direction.INCOME)
            },
            "$name: a transfer has kind default".takeIf { direction == Direction.TRANSFER && kind != Kind.DEFAULT },
        )
    }

    companion object {
        private val AMOUNT = Regex("[0-9]{1,15}(\\.[0-9]+)?")

        /** A repayment needs a loan, which the AI can't know. The other kinds need no more than one sentence. */
        val KINDS = Kind.entries - Kind.REPAYMENT - Kind.REPEATING - Kind.CORRECTION

        /** More than that in one message is a list to import, not something to check one by one. */
        const val MOST = 10
    }
}

/** Reads a JSON number, or a text with one, without passing through Double. */
internal object ExactNumber : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("ExactNumber", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
    override fun deserialize(decoder: Decoder): String = (decoder as JsonDecoder).decodeJsonElement().let { json ->
        (json as? JsonPrimitive)?.content ?: throw SerializationException("amount must be a number")
    }
}
