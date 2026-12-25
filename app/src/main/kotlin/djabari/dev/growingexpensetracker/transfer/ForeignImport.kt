package djabari.dev.growingexpensetracker.transfer

import calculation.Change
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Details
import djabari.dev.growingexpensetracker.data.Settings
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

/** What a column of another app's file can hold. */
enum class ForeignField { DATE, AMOUNT, TYPE, CATEGORY, SOURCE, DESTINATION, NOTES }

enum class DateOrder(vararg patterns: String) {
    YEAR_FIRST("uuuu-M-d", "uuuu/M/d", "uuuu.M.d", "uuuuMMdd"),
    DAY_FIRST("d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "d/M/uu", "d-M-uu", "d.M.uu"),
    MONTH_FIRST("M/d/uuuu", "M-d-uuuu", "M.d.uuuu", "M/d/uu", "M-d-uu", "M.d.uu"),
    MONTH_NAME("d MMM uuuu", "d MMMM uuuu", "MMM d, uuuu", "MMMM d, uuuu", "d-MMM-uuuu", "d-MMM-uu"),
    ;

    private val formats = patterns.map {
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
    }

    /** A time after the date is ignored. */
    fun read(text: String): LocalDate? {
        val clean = text.trim()
        val candidates = listOf(clean, clean.substringBefore('T'), clean.replace(Regex("[, ]+\\d{1,2}:\\d{2}.*$"), ""))
        return candidates.firstNotNullOfOrNull { candidate -> formats.firstNotNullOfOrNull { candidate.dateOrNull(it) } }
    }

    private fun String.dateOrNull(format: DateTimeFormatter): LocalDate? = try {
        LocalDate.parse(this, format)
    } catch (_: DateTimeParseException) {
        null
    }
}

/** 1,234.56 or 1.234,56. */
enum class NumberStyle(private val decimal: Char, private val group: Char) {
    POINT('.', ','),
    COMMA(',', '.'),
    ;

    /**
     * In minor units, or null if [text] doesn't fit this style. Currency signs around it are ignored. Groups must
     * have three digits, so 1.50 is never read as 150.
     */
    fun read(text: String, decimals: Int): Long? {
        val first = text.indexOfFirst { it.isDigit() }
        if (first < 0) return null
        val before = text.substring(0, first)
        val body = text.substring(first, text.indexOfLast { it.isDigit() } + 1).replace(Regex("[\\s\\u00A0\\u202F'’]"), "")
        val g = Regex.escape("$group")
        val d = Regex.escape("$decimal")
        if (!Regex("([0-9]+|[0-9]{1,3}($g[0-9]{3})+)($d[0-9]+)?").matches(body)) return null
        val number = BigDecimal(body.replace("$group", "").replace(decimal, '.')).stripTrailingZeros()
        val minor = try {
            number.movePointRight(decimals).longValueExact()
        } catch (_: ArithmeticException) {
            return null
        }
        val after = text.substring(text.indexOfLast { it.isDigit() } + 1)
        val negative = before.any { it == '-' || it == '−' || it == '(' } || after.trim() == "-"
        return if (negative) -minor else minor
    }
}

/** What a value in the type column means. */
enum class RowType { INCOME, EXPENSE, TRANSFER, SKIP }

/**
 * How another app's file is read. A null [dateOrder] or [numberStyle] means that the file fits several, and only the
 * user can know which is right.
 */
data class ForeignMapping(
    val columns: Map<ForeignField, Int>,
    val dateOrder: DateOrder?,
    val numberStyle: NumberStyle?,
    /** For every value in the type column. */
    val types: Map<String, RowType> = emptyMap(),
    /** Without a type column: whether every row is an expense. Otherwise, only negative amounts are. */
    val allExpenses: Boolean = false,
)

enum class LeftOut { NO_DATE, NO_AMOUNT, ZERO, SKIPPED, NO_DESTINATION, NOT_ACCEPTED }

data class ForeignResult(
    val book: Book,
    /** Lines that will not be imported, and why. Shown before anything is replaced. */
    val leftOut: List<Pair<Int, LeftOut>>,
)

/** Reads files of other apps and banks. The first row has to name the columns. */
class ForeignFile(private val table: CsvTable, private val settings: Settings) {
    val header: List<String> = table.rows.first().map { it.trim() }
    private val rows = table.rows.drop(1)

    fun examples(column: Int): List<String> = rows.asSequence().map { it.cell(column) }.filter { it.isNotEmpty() }.distinct().take(3).toList()

    fun typesIn(column: Int): List<String> = rows.map { it.cell(column) }.distinct().take(MAX_TYPES + 1)

    /** A first proposal from the names of the columns. */
    fun guess(): ForeignMapping {
        val columns = mutableMapOf<ForeignField, Int>()
        WORDS.forEach { (field, words) ->
            // An exact name wins over one that only contains the word.
            val free = header.indices.filter { it !in columns.values }
            val found = words.firstNotNullOfOrNull { word -> free.find { header[it].equals(word, ignoreCase = true) } }
                ?: words.firstNotNullOfOrNull { word -> free.find { header[it].contains(word, ignoreCase = true) } }
            if (found != null) columns[field] = found
        }
        return withColumns(columns)
    }

    /** Works everything out again that depends on the columns. */
    fun withColumns(columns: Map<ForeignField, Int>): ForeignMapping {
        val amount = columns[ForeignField.AMOUNT]
        val type = columns[ForeignField.TYPE]
        val styles = numberStyles(columns)
        return ForeignMapping(
            columns,
            dateOrders(columns).singleOrNull(),
            // If both read every amount the same, there is nothing to ask.
            if (styles.size > 1 && amount != null && rows.all { row -> styles.map { it.read(row.cell(amount), settings.decimals) }.distinct().size == 1 }) {
                styles.first()
            } else {
                styles.singleOrNull()
            },
            if (type == null) emptyMap() else typesIn(type).associateWith(::guessType),
            allExpenses = amount != null && rows.none { row -> styles.any { (it.read(row.cell(amount), settings.decimals) ?: 0) < 0 } },
        )
    }

    /** The orders that fit the most dates. More than one means that the user has to choose. */
    fun dateOrders(columns: Map<ForeignField, Int>): List<DateOrder> {
        val column = columns[ForeignField.DATE] ?: return emptyList()
        return best(DateOrder.entries) { order -> rows.count { order.read(it.cell(column)) != null } }
    }

    fun numberStyles(columns: Map<ForeignField, Int>): List<NumberStyle> {
        val column = columns[ForeignField.AMOUNT] ?: return emptyList()
        return best(NumberStyle.entries) { style -> rows.count { style.read(it.cell(column), settings.decimals) != null } }
    }

    private fun <T> best(options: List<T>, fitting: (T) -> Int): List<T> {
        val counts = options.associateWith(fitting)
        val most = counts.values.max()
        return if (most == 0) emptyList() else options.filter { counts[it] == most }
    }

    /** An amount that means something else in each style, or null if they all agree. */
    fun unclearAmount(column: Int): String? = rows.map { it.cell(column) }
        .find { text -> NumberStyle.entries.map { it.read(text, settings.decimals) }.distinct().size > 1 && numberStyles(mapOf(ForeignField.AMOUNT to column)).all { it.read(text, settings.decimals) != null } }

    /** [text] written with a point as the decimal separator, to show how it would be read. */
    fun format(style: NumberStyle, text: String): String =
        style.read(text, settings.decimals)?.let { BigDecimal.valueOf(it, settings.decimals).toPlainString() }.orEmpty()

    /** Null while something still has to be chosen. */
    fun convert(mapping: ForeignMapping): ForeignResult? {
        val dateColumn = mapping.columns[ForeignField.DATE] ?: return null
        val amountColumn = mapping.columns[ForeignField.AMOUNT] ?: return null
        val dateOrder = mapping.dateOrder ?: return null
        val style = mapping.numberStyle ?: return null
        fun List<String>.of(field: ForeignField) = mapping.columns[field]?.let { cell(it) }.orEmpty()

        val sources = Names()
        val categories = Names()
        val transactions = mutableListOf<Transaction>()
        val details = mutableMapOf<Long, Details>()
        val leftOut = mutableListOf<Pair<Int, LeftOut>>()
        rows.forEachIndexed { index, row ->
            val line = table.lines[index + 1]
            val date = dateOrder.read(row.cell(dateColumn))
            val amount = style.read(row.cell(amountColumn), settings.decimals)
            val type = when {
                mapping.columns[ForeignField.TYPE] != null -> mapping.types[row.of(ForeignField.TYPE)] ?: RowType.SKIP
                mapping.allExpenses || (amount ?: 0) < 0 -> RowType.EXPENSE
                else -> RowType.INCOME
            }
            val destination = row.of(ForeignField.DESTINATION)
            val sourceName = row.of(ForeignField.SOURCE).ifEmpty { NO_SOURCE }
            val problem = when {
                type == RowType.SKIP -> LeftOut.SKIPPED
                date == null -> LeftOut.NO_DATE
                amount == null -> LeftOut.NO_AMOUNT
                amount == 0L -> LeftOut.ZERO
                kotlin.math.abs(amount) > Ledger.MAX_AMOUNT -> LeftOut.NOT_ACCEPTED
                type == RowType.TRANSFER && (destination.isEmpty() || destination.equals(sourceName, ignoreCase = true)) -> LeftOut.NO_DESTINATION
                else -> null
            }
            if (problem != null) {
                leftOut += line to problem
                return@forEachIndexed
            }
            val id = transactions.size + 1L
            transactions += Transaction(
                id, kotlin.math.abs(amount!!),
                when (type) {
                    RowType.INCOME -> Direction.INCOME
                    RowType.TRANSFER -> Direction.TRANSFER
                    else -> Direction.EXPENSE
                },
                sources.idOf(sourceName), date!!,
                categoryId = row.of(ForeignField.CATEGORY).takeIf { it.isNotEmpty() }?.let(categories::idOf),
                toSourceId = if (type == RowType.TRANSFER) sources.idOf(destination) else null,
            )
            details[id] = Details(notes = row.of(ForeignField.NOTES))
        }
        val change = Ledger.load(sources.ids.map { Source(it, 0) }, categories.ids, emptyList(), transactions)
        // Everything the Ledger checks was checked above.
        val ledger = (change as? Change.Accepted)?.ledger ?: error("Converted rows were refused: $change")
        return ForeignResult(Book(ledger, sources.names, categories.names, emptyMap(), details, settings), leftOut)
    }

    /** Gives every name an ID. Food and food are the same. */
    private class Names {
        private val byKey = linkedMapOf<String, Long>()
        val names = linkedMapOf<Long, String>()
        val ids get() = names.keys.toList()

        fun idOf(name: String): Long = byKey.getOrPut(name.lowercase()) { (names.size + 1L).also { names[it] = name } }
    }

    private fun List<String>.cell(index: Int) = getOrNull(index)?.trim().orEmpty()

    private fun guessType(text: String): RowType {
        fun has(vararg words: String) = words.any { text.contains(it, ignoreCase = true) }
        return when {
            has("transfer") -> RowType.TRANSFER
            has("income", "credit", "deposit", "earning") || text == "+" -> RowType.INCOME
            has("expense", "debit", "spend", "spent", "payment", "withdraw", "purchase") || text == "-" -> RowType.EXPENSE
            else -> RowType.SKIP
        }
    }

    companion object {
        const val MAX_TYPES = 12

        /** Where money goes if the file doesn't say. */
        const val NO_SOURCE = "Imported"

        private val WORDS = linkedMapOf(
            ForeignField.DATE to listOf("date", "day", "time"),
            ForeignField.AMOUNT to listOf("amount", "value", "sum", "total", "price"),
            ForeignField.DESTINATION to listOf("to account", "to wallet", "destination", "transfer to"),
            ForeignField.SOURCE to listOf("account", "wallet", "source", "bank", "paid from"),
            ForeignField.CATEGORY to listOf("category"),
            ForeignField.TYPE to listOf("type", "direction", "kind", "income/expense"),
            ForeignField.NOTES to listOf("note", "notes", "description", "memo", "comment", "details", "payee"),
        )
    }
}
