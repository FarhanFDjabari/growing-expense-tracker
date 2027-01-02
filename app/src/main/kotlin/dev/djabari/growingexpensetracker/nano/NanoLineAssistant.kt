package dev.djabari.growingexpensetracker.nano

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.entry.ExactNumber
import dev.djabari.growingexpensetracker.entry.NumberWords
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.entry.Topics
import dev.djabari.growingexpensetracker.receipts.ReceiptWords
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Asks Gemini Nano, which runs on the phone, and only takes from its answer what the line supports. */
class NanoLineAssistant(private val nano: Nano, private val today: () -> LocalDate = LocalDate::now) : LineAssistant {
    override val isOnPhone get() = true

    override suspend fun describe(line: String, currency: String?, rules: List<SpokenTransaction>): Described =
        when (val answer = nano.ask(NanoInstructions.prompt(line))) {
            is NanoAnswer.Failed -> Described.Failed(answer.reason)
            is NanoAnswer.Text -> {
                val read = NanoInstructions.parse(answer.text, today())
                if (read != null && read.isEmpty()) Described.Done(emptyList())
                else read?.let { together(line, rules, it) }?.let { Described.Done(it) } ?: Described.Failed(AiFailure.UNSURE)
            }
        }

    override suspend fun readReceipt(text: String, currency: String?): Described = when (val answer = nano.ask(NanoReceipt.prompt(text))) {
        is NanoAnswer.Failed -> Described.Failed(answer.reason)
        is NanoAnswer.Text -> NanoReceipt.parse(answer.text)?.let { Described.Done(listOf(it)) } ?: Described.Failed(AiFailure.UNSURE)
    }
}

/** What Nano is told about a receipt. The day isn't asked for, because the rules find it, and a small model counts badly. */
internal object NanoReceipt {
    @Serializable
    private class Receipt(
        @Serializable(ExactNumber::class) val total: String = "",
        val shop: String? = null,
        val about: String? = null,
        @SerialName("paid_with") val paidWith: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    fun prompt(text: String) = "$RULES## Now\nReceipt:\n${ReceiptWords.shortened(text, LONGEST)}\nJSON:"

    /** Null if it isn't what was asked for. */
    fun parse(answer: String): SpokenTransaction? {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end < start) return null
        val receipt = try {
            json.decodeFromString(Receipt.serializer(), answer.substring(start, end + 1))
        } catch (_: IllegalArgumentException) {
            return null
        }
        return SpokenTransaction(
            receipt.total, Direction.EXPENSE, categoryGuesses = Topics.guesses(receipt.about.orEmpty()), sourceGuesses = listOfNotNull(receipt.paidWith), notes = receipt.shop.orEmpty(),
        )
    }

    /** In letters. What goes in and what comes out have to fit into about 4,000 tokens, and digits take one each. */
    private const val LONGEST = 2400

    private val RULES = """
## Task
Read the text of a receipt, an invoice or a payment in an app. It is Indonesian or English, and some letters can be wrong. Answer only with one JSON object, starting with {.

## Fields
total: what was paid in the end, with tax and after discounts. Copy it from the text as a full number, "45.300" is 45300. Not the cash, the change, a balance or the number of items. Leave it out if there is none.
shop: the name of the shop, or of who was paid.
about: one or two words for what was bought, such as groceries, lunch, coffee, fuel, medicine, clothes or electricity.
paid_with: the card, bank or app, if the text says so.

## Examples
Receipt:
TOKO SEHAT JAYA
Jl. Melati 5
Paracetamol  2  12.000
Vitamin C  1  35.000
Total  47.000
Tunai  50.000
Kembali  3.000
JSON: {"total":47000,"shop":"Toko Sehat Jaya","about":"medicine","paid_with":"tunai"}
Receipt:
Payment successful
Rp25.500
To  Kopi Senja
From  OVO
Balance  Rp310.000
JSON: {"total":25500,"shop":"Kopi Senja","about":"coffee","paid_with":"OVO"}

""".trimStart()
}

/**
 * What Nano is told, and how its answer is read. One choice for each payment instead of two that have to fit, and no dates
 * to work out: a small model is good at the meaning of words, and the app is good at the rest. Short, because every word
 * takes it time.
 */
internal object NanoInstructions {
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

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    fun prompt(line: String) = "$RULES## Now\nLine: ${line.replace(Regex("\\s+"), " ").trim()}\nJSON:"

    /** Null if it isn't what was asked for. */
    fun parse(answer: String, today: LocalDate): List<SpokenTransaction>? {
        val start = answer.indexOf('[')
        val end = answer.lastIndexOf(']')
        if (start < 0 || end < start) return null
        val payments = try {
            json.decodeFromString(ListSerializer(Payment.serializer()), answer.substring(start, end + 1))
        } catch (_: IllegalArgumentException) {
            return null
        }
        return payments.map {
            val moves = it.type == Type.TRANSFER
            SpokenTransaction(
                it.amount, it.type.direction, it.type.kind, categoryGuesses = if (moves) emptyList() else Topics.guesses(it.notes),
                // Income arrives in an account, everything else leaves one.
                sourceGuesses = listOfNotNull(if (it.type == Type.INCOME) it.to ?: it.from else it.from),
                toSourceGuesses = if (moves) listOfNotNull(it.to) else emptyList(),
                person = it.person, notes = it.notes, date = if (it.daysAgo in 1..366) today.minusDays(it.daysAgo).toString() else null,
            )
        }
    }

    val RULES = """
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
 * can be worked out again from the numbers there, and otherwise this is null. The app's own [rules] are sure of the words
 * they know, so those stay.
 */
internal fun together(line: String, rules: List<SpokenTransaction>, nano: List<SpokenTransaction>): List<SpokenTransaction>? {
    if (nano.isEmpty() || nano.size > SpokenTransaction.MOST || !Sums(line).explain(rules, nano)) return null
    val day = rules.mapNotNull { it.date }.distinct().singleOrNull()
    val time = rules.mapNotNull { it.time }.distinct().singleOrNull()
    val currency = rules.mapNotNull { it.currency }.distinct().singleOrNull()
    return nano.mapIndexed { index, one ->
        val rule = rules.getOrNull(index)?.takeIf { rules.size == nano.size }
        if (rule != null && (rule.direction != Direction.EXPENSE || rule.kind != Kind.DEFAULT)) return@mapIndexed rule.copy(amount = one.amount, date = rule.date ?: one.date)
        val moved = one.direction != Direction.TRANSFER || (one.sourceGuesses.isNotEmpty() && one.toSourceGuesses.isNotEmpty())
        one.copy(
            direction = if (moved) one.direction else Direction.EXPENSE,
            // What repeats or is still to be paid has words for it, which the rules know. A wrong one would come back every month.
            kind = if (one.kind == Kind.SUBSCRIPTION || one.kind == Kind.UPCOMING) Kind.DEFAULT else one.kind,
            // The rules know the names of the user's accounts.
            sourceGuesses = rule?.sourceGuesses?.ifEmpty { null } ?: one.sourceGuesses,
            toSourceGuesses = if (moved) one.toSourceGuesses else emptyList(),
            notes = one.notes.ifBlank { rule?.notes.orEmpty() },
            categoryGuesses = one.categoryGuesses.ifEmpty { rule?.categoryGuesses.orEmpty() },
            date = rule?.date ?: one.date ?: day,
            time = rule?.time ?: time,
            currency = rule?.currency ?: currency,
        )
    }
}

/** Whether amounts follow from the numbers in a line: as they are, or times, shared by, less or plus another one. */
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
        // A share of 100,000 may be 33,333, but 3.50 isn't 4.
        val close = if (whole < THOUSAND) CENT else BigDecimal.ONE
        fun BigDecimal.isAmount() = (this - amount).abs() <= close
        val less = (numbers + written).flatMap { listOf(it, it * THOUSAND) }.filter { it < whole }
        return numbers.filter { it <= MOST_PARTS }.any { (whole * it).isAmount() || whole.divide(it, 2, RoundingMode.HALF_UP).isAmount() || (whole - whole * it.movePointLeft(2)).isAmount() || (whole + whole * it.movePointLeft(2)).isAmount() } ||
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
        val CENT = BigDecimal("0.01")
        val THOUSAND = BigDecimal(1000)
        val MOST_PARTS = BigDecimal(100)
    }
}
