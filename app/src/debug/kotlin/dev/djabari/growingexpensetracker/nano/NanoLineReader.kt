package dev.djabari.growingexpensetracker.nano

import calculation.Direction
import calculation.Kind
import com.google.mlkit.genai.common.ExperimentalGenAiApi
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.PromptPrefix
import com.google.mlkit.genai.prompt.TextPart
import dev.djabari.growingexpensetracker.entry.ExactNumber
import dev.djabari.growingexpensetracker.entry.NumberWords
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Asks Gemini Nano, which runs on the phone, to read a line about payments. Short, because every word takes it time. */
internal class NanoLineReader(private val model: GenerativeModel, private val instructions: Instructions, private val thinks: Boolean = false) {
    @OptIn(ExperimentalGenAiApi::class) // Keeping the rules.
    suspend fun read(line: String, today: LocalDate): String {
        val question = instructions.question(line, today)
        // The rules are the same each time, so the phone can keep what it made of them. Thinking is tried without that.
        val cached = !thinks && Feature.PREFIX_CACHING in model.getAvailableFeatures()
        val request = GenerateContentRequest.Builder(TextPart(if (cached) question else instructions.rules + question)).apply {
            if (cached) promptPrefix = PromptPrefix(instructions.rules)
            // The same line should always be read the same way.
            temperature = 0f
            topK = 1
            enableThinking = thinks
            maxOutputTokens = if (thinks) 2048 else 256
        }.build()
        return model.generateContent(request).candidates.firstOrNull()?.text.orEmpty()
    }
}

/** What Nano is told, and how its answer is read. */
internal sealed interface Instructions {
    val rules: String
    fun question(line: String, today: LocalDate): String

    /** Null if it isn't what was asked for. */
    fun parse(answer: String, today: LocalDate): List<SpokenTransaction>?
}

private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

private fun <T> list(answer: String, one: KSerializer<T>): List<T>? {
    val start = answer.indexOf('[')
    val end = answer.lastIndexOf(']')
    if (start < 0 || end < start) return null
    return try {
        json.decodeFromString(ListSerializer(one), answer.substring(start, end + 1))
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** The first ones, to see whether the new ones are better. */
internal object FirstInstructions : Instructions {
    override fun question(line: String, today: LocalDate) =
        "## Now\nToday: ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} $today\nLine: $line\nJSON:"

    override fun parse(answer: String, today: LocalDate) = list(answer, SpokenTransaction.serializer())

    override val rules = """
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

/**
 * One choice for each payment instead of two that have to fit, and no dates to work out: a small model is good at the
 * meaning of words, and the app is good at the rest.
 */
internal object BetterInstructions : Instructions {
    @Serializable
    private class Payment(
        @Serializable(ExactNumber::class) val amount: String,
        val type: Type,
        @SerialName("days_ago") val daysAgo: Long = 0,
        val from: String? = null,
        val to: String? = null,
        val person: String? = null,
        val notes: String = "",
    )

    @Serializable
    private enum class Type(val direction: Direction, val kind: Kind = Kind.DEFAULT) {
        @SerialName("expense") EXPENSE(Direction.EXPENSE),
        @SerialName("income") INCOME(Direction.INCOME),
        @SerialName("transfer") TRANSFER(Direction.TRANSFER),
        @SerialName("lent") LENT(Direction.EXPENSE, Kind.LENT),
        @SerialName("borrowed") BORROWED(Direction.INCOME, Kind.BORROWED),
        @SerialName("subscription") SUBSCRIPTION(Direction.EXPENSE, Kind.SUBSCRIPTION),
        @SerialName("bill") BILL(Direction.EXPENSE, Kind.UPCOMING),
    }

    override fun question(line: String, today: LocalDate) = "## Now\nLine: $line\nJSON:"

    override fun parse(answer: String, today: LocalDate) = list(answer, Payment.serializer())?.map {
        SpokenTransaction(
            it.amount, it.type.direction, it.type.kind, sourceGuesses = listOfNotNull(it.from), toSourceGuesses = listOfNotNull(it.to),
            person = it.person, notes = it.notes, date = if (it.daysAgo in 1..366) today.minusDays(it.daysAgo).toString() else null,
        )
    }

    override val rules = """
## Task
List the payments in a line from an expense tracker. The line is Indonesian, English or another language. Answer only with a JSON list, starting with [.

## Fields
amount: what the user paid or got in the end, as a full number. "k", "rb" and "ribu" are thousands, "jt" and "juta" are millions, "45.000" is 45000. Multiply, split or take off a discount if the line says so.
type: one of
- expense: the user paid
- income: the user got money
- transfer: between the user's own accounts, also a top-up
- lent: someone else has to give it back to the user
- borrowed: the user has to give it back
- subscription: paid again every week, month or year
- bill: still to be paid
days_ago: 1 for yesterday, 2 for the day before. Leave it out for today.
from, to: the accounts, if named.
person: who lent or borrowed.
notes: what it was for, in the user's words.

## Examples
Line: gorengan 10rb sama es teh 5rb
JSON: [{"amount":10000,"type":"expense","notes":"gorengan"},{"amount":5000,"type":"expense","notes":"es teh"}]
Line: kemarin 4 tiket konser @50rb pake ovo
JSON: [{"amount":200000,"type":"expense","days_ago":1,"from":"ovo","notes":"tiket konser"}]
Line: haircut 90k five days ago
JSON: [{"amount":90000,"type":"expense","days_ago":5,"notes":"haircut"}]
Line: isi saldo dana 200rb dari mandiri
JSON: [{"amount":200000,"type":"transfer","from":"mandiri","to":"dana"}]
Line: Andi borrowed 75k from me
JSON: [{"amount":75000,"type":"lent","person":"Andi"}]
Line: ngutang 30rb ke Tono 2 hari yang lalu
JSON: [{"amount":30000,"type":"borrowed","days_ago":2,"person":"Tono"}]
Line: bonus kantor 2jt masuk mandiri
JSON: [{"amount":2000000,"type":"income","to":"mandiri","notes":"bonus kantor"}]
Line: tas 500rb potongan 100rb
JSON: [{"amount":400000,"type":"expense","notes":"tas"}]
Line: pizza 180k shared by 3, only my part
JSON: [{"amount":60000,"type":"expense","notes":"pizza"}]
Line: netflix 65rb per bulan
JSON: [{"amount":65000,"type":"subscription","notes":"netflix"}]

""".trimStart()
}

/**
 * Nano knows what is meant, but now and then it writes an amount that isn't in the line at all. So it only counts what
 * can be worked out again from the numbers there. The app's own rules are sure of the words they know, so those stay.
 */
internal fun together(line: String, rules: List<SpokenTransaction>, nano: List<SpokenTransaction>?): List<SpokenTransaction> {
    if (nano.isNullOrEmpty() || !Sums(line).explain(rules, nano)) return rules
    val day = rules.mapNotNull { it.date }.distinct().singleOrNull()
    return nano.mapIndexed { index, one ->
        val rule = rules.getOrNull(index)?.takeIf { rules.size == nano.size }
        val moved = one.direction == Direction.TRANSFER && one.sourceGuesses.isNotEmpty() && one.toSourceGuesses.isNotEmpty()
        when {
            rule != null && (rule.direction != Direction.EXPENSE || rule.kind != Kind.DEFAULT) -> rule.copy(amount = one.amount, date = rule.date ?: one.date)
            one.direction == Direction.TRANSFER && !moved -> one.copy(direction = Direction.EXPENSE, date = rule?.date ?: one.date ?: day)
            // What repeats or is still to be paid has words for it, which the rules know. A wrong one would come back every month.
            one.kind == Kind.SUBSCRIPTION || one.kind == Kind.UPCOMING -> one.copy(kind = Kind.DEFAULT, date = rule?.date ?: one.date ?: day)
            else -> one.copy(date = rule?.date ?: one.date ?: day)
        }
    }
}

/** Whether amounts follow from the numbers in a line: as they are, or times, shared by or less another one. */
private class Sums(line: String) {
    private val numbers = NUMBER.findAll(NumberWords.toDigits(line)).map { it.value.toBigDecimal() }.filter { it.signum() > 0 }.toSet() +
        WORD.findAll(line.lowercase()).mapNotNull { word -> COUNTS.indexOfFirst { word.value in it }.takeIf { it >= 0 }?.let { BigDecimal(it + 2) } }

    fun explain(rules: List<SpokenTransaction>, nano: List<SpokenTransaction>): Boolean {
        val written = rules.mapNotNull { it.amountOrNull() }
        // One for several is only right if the others are a part of the sum, such as a discount.
        if (nano.size < rules.size && nano.size > 1) return false
        return nano.withIndex().all { (index, one) ->
            val amount = one.amountOrNull() ?: return false
            // The rules don't know every word for a thousand.
            if (written.isEmpty() && numbers.any { number -> SIZES.any { (number * it).compareTo(amount) == 0 } }) return@all true
            val from = if (rules.size == nano.size) listOfNotNull(rules[index].amountOrNull()) else written
            from.any { it.compareTo(amount) == 0 && nano.size >= rules.size } || from.any { whole -> follows(amount, whole, written) }
        }
    }

    private fun follows(amount: BigDecimal, whole: BigDecimal, written: List<BigDecimal>): Boolean {
        fun BigDecimal.isAmount() = (this - amount).abs() < BigDecimal.ONE
        val less = (numbers + written).flatMap { listOf(it, it * THOUSAND) }.filter { it < whole }
        return numbers.filter { it <= MOST_PARTS }.any { (whole * it).isAmount() || whole.divide(it, 2, RoundingMode.HALF_UP).isAmount() || (whole - whole * it.movePointLeft(2)).isAmount() } ||
            less.any { (whole - it).isAmount() }
    }

    private companion object {
        val NUMBER = Regex("[0-9]+")
        val WORD = Regex("\\p{L}+")
        /** From two on, in the languages of the app. */
        val COUNTS = listOf(
            setOf("two", "half", "dua", "berdua", "setengah", "separuh"), setOf("three", "tiga", "bertiga"), setOf("four", "empat", "berempat"), setOf("five", "lima", "berlima"),
            setOf("six", "enam", "berenam"), setOf("seven", "tujuh"), setOf("eight", "delapan"), setOf("nine", "sembilan"), setOf("ten", "sepuluh"),
        )
        val SIZES = listOf(1L, 1_000L, 1_000_000L).map(::BigDecimal)
        val THOUSAND = BigDecimal(1000)
        val MOST_PARTS = BigDecimal(100)
    }
}
