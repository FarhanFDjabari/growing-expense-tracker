package dev.djabari.growingexpensetracker.transfer

import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.ParsePosition
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** What a column of another app's file can hold. */
enum class ForeignField {
    DATE, AMOUNT, TYPE, CATEGORY, SOURCE, DESTINATION, TITLE, NOTES,
    // What fewer apps have.
    BUDGET, KIND, PAID, DUE_DATE, REPEAT, PERSON,
}

enum class DateOrder {
    YEAR_FIRST, DAY_FIRST, MONTH_FIRST, MONTH_NAME;

    /** A time after the date is read by [clockTime]. */
    fun read(text: String): LocalDate? {
        val clean = text.trim()
        return if (this == MONTH_NAME) named(clean) else numeric(clean)
    }

    /**
     * 2026-12-05, 5.12.2026 or 12/5/26, and 20261205 with the year first. By hand, because Android's formatters need
     * minutes for the dates of a large file.
     */
    private fun numeric(text: String): LocalDate? {
        val end = text.indexOfFirst { !it.isAsciiDigit() && it !in SEPARATORS }.let { if (it < 0) text.length else it }
        if (end < text.length && text[end] != 'T' && !isTime(text, end)) return null
        val date = text.substring(0, end)
        if (this == YEAR_FIRST && date.length == 8 && date.all { it.isAsciiDigit() }) {
            return dateOrNull(date.substring(0, 4).toInt(), date.substring(4, 6).toInt(), date.substring(6).toInt())
        }
        val separator = date.find { it in SEPARATORS } ?: return null
        val parts = date.split(separator)
        if (parts.size != 3 || parts.any { part -> part.isEmpty() || part.length > 4 || part.any { !it.isAsciiDigit() } }) return null
        val (year, month, day) = when (this) {
            YEAR_FIRST -> parts
            DAY_FIRST -> parts.reversed()
            else -> listOf(parts[2], parts[0], parts[1])
        }
        if (month.length > 2 || day.length > 2) return null
        return when {
            year.length == 4 -> dateOrNull(year.toInt(), month.toInt(), day.toInt())
            year.length == 2 && this != YEAR_FIRST -> dateOrNull(2000 + year.toInt(), month.toInt(), day.toInt())
            else -> null
        }
    }

    private fun named(text: String): LocalDate? {
        if (text.none { it.isLetter() }) return null
        val candidates = listOf(text, text.replace(TIME, "")).distinct()
        return candidates.firstNotNullOfOrNull { candidate ->
            NAMED.firstNotNullOfOrNull { format ->
                try {
                    // An exception for each format that doesn't fit would take most of the time.
                    val position = ParsePosition(0)
                    if (format.parseUnresolved(candidate, position) == null || position.index != candidate.length) null
                    else LocalDate.parse(candidate, format)
                } catch (_: DateTimeParseException) {
                    null
                }
            }
        }
    }

    private companion object {
        const val SEPARATORS = "-/."
        val TIME = Regex("[, ]+\\d{1,2}:\\d{2}.*$")
        val NAMED = listOf("d MMM uuuu", "d MMMM uuuu", "MMM d, uuuu", "MMMM d, uuuu", "d-MMM-uuuu", "d-MMM-uu").map {
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
        }

        fun Char.isAsciiDigit() = this in '0'..'9'

        /** Whether a space or comma and then 9:30 or 09:30 starts at [from]. */
        fun isTime(text: String, from: Int): Boolean {
            val start = (from until text.length).firstOrNull { text[it] != ' ' && text[it] != ',' } ?: return false
            val colon = text.indexOf(':', start)
            return start > from && colon - start in 1..2 && (start until colon).all { text[it].isAsciiDigit() } &&
                text.length >= colon + 3 && text[colon + 1].isAsciiDigit() && text[colon + 2].isAsciiDigit()
        }

        fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? =
            if (month in 1..12 && day in 1..YearMonth.of(year, month).lengthOfMonth()) LocalDate.of(year, month, day) else null
    }
}

/** 1,234.56 or 1.234,56. */
enum class NumberStyle(private val decimal: Char, private val group: Char) {
    POINT('.', ','),
    COMMA(',', '.'),
    ;

    /**
     * In minor units, or null if [text] doesn't fit this style. Currency signs around it are ignored. Groups must
     * have three digits, so 1.50 is never read as 150. With [rounded], more decimals than the currency has are rounded.
     * Otherwise they don't fit, because 1.005 could as well be a thousand and five in the other style.
     */
    fun read(text: String, decimals: Int, rounded: Boolean = false): Long? {
        val first = text.indexOfFirst { it.isDigit() }
        if (first < 0) return null
        val before = text.substring(0, first)
        val body = text.substring(first, text.indexOfLast { it.isDigit() } + 1).filterNot { it.isWhitespace() || it in SPACES }
        if (body.length > 60 || !isNumber(body)) return null
        val number = BigDecimal(body.replace("$group", "").replace(decimal, '.')).stripTrailingZeros()
        val minor = try {
            (if (rounded) number.setScale(decimals, RoundingMode.HALF_UP) else number).movePointRight(decimals).longValueExact()
        } catch (_: ArithmeticException) {
            return null
        }
        val after = text.substring(text.indexOfLast { it.isDigit() } + 1)
        val negative = before.any { it == '-' || it == '−' || it == '(' } || after.trim() == "-"
        return if (negative) -minor else minor
    }

    /** By hand, because a regular expression is slow on Android and this runs for every amount several times. */
    private fun isNumber(text: String): Boolean {
        fun digitsFrom(start: Int): Int {
            var end = start
            while (end < text.length && text[end] in '0'..'9') end++
            return end - start
        }
        var at = digitsFrom(0)
        if (at == 0) return false
        if (at <= 3) while (at < text.length && text[at] == group) {
            if (digitsFrom(at + 1) != 3) return false
            at += 4
        }
        if (at == text.length) return true
        val fraction = digitsFrom(at + 1)
        return text[at] == decimal && fraction > 0 && at + 1 + fraction == text.length
    }

    private companion object {
        const val SPACES = "\u00A0\u202F'’"
    }
}

/** What a value in the type column means. */
enum class RowType { INCOME, EXPENSE, TRANSFER, SKIP }

/**
 * How another app's file is read. A null [dateOrder] or [numberStyle] means that the file fits several, and only the
 * user can know which is right. The maps say what each value in a column means.
 */
data class ForeignMapping(
    val columns: Map<ForeignField, Int>,
    val dateOrder: DateOrder?,
    val numberStyle: NumberStyle?,
    val types: Map<String, RowType> = emptyMap(),
    /** Without a type column: whether every row is an expense. Otherwise, only negative amounts are. */
    val allExpenses: Boolean = false,
    val kinds: Map<String, Kind> = emptyMap(),
    val paid: Map<String, Boolean> = emptyMap(),
    /** Null for a value that means it doesn't repeat. */
    val repeats: Map<String, RepeatEvery?> = emptyMap(),
    /**
     * The monthly limit of each budget in the file, in minor units. A file only names budgets, and the app can't
     * have one without a limit. The expenses of a budget that isn't here stay unassigned.
     */
    val budgetLimits: Map<String, Long> = emptyMap(),
)

enum class LeftOut { NO_DATE, NO_AMOUNT, ZERO, SKIPPED, NO_DESTINATION, NOT_ACCEPTED, NO_DUE_DATE, WRONG_DIRECTION }

data class ForeignResult(
    val book: Book,
    /** Lines that will not be imported, and why. Shown before anything is replaced. */
    val leftOut: List<Pair<Int, LeftOut>>,
    /** By the name of the source, those the file has. The others start at 0. */
    val startingBalances: Map<String, Long> = emptyMap(),
)

/** Everything the screen shows about a [mapping]. Worked out at once, because it means reading the whole file. */
data class ForeignQuestions(
    val mapping: ForeignMapping,
    /** A few values of every chosen column. */
    val examples: Map<ForeignField, List<String>>,
    /** The orders that fit the dates, each with a date from the file and how it would be read. */
    val dates: List<Triple<DateOrder, String, LocalDate>>,
    /** Whether any amount can be read. */
    val hasAmounts: Boolean,
    /** Set if the amounts fit both styles and mean something else: the styles with an example and how it would be read. */
    val amounts: List<Triple<NumberStyle, String, String>>,
    /** The names in the budget column. */
    val budgets: List<String>,
    /** Columns with too many different values to ask about each. */
    val tooMany: Set<ForeignField>,
)

/**
 * Reads files of other apps and banks. The first row has to name the columns. Nearly everything here goes through
 * all rows, so none of it belongs on the main thread.
 */
class ForeignFile(private val table: CsvTable, private val settings: Settings) {
    val header: List<String> = table.rows.first().map { it.trim() }
    private val rows = table.rows.drop(1)

    // The rows never change, and both are asked for again after every choice.
    private val ordersOf = ConcurrentHashMap<Int, List<DateOrder>>()
    private val stylesOf = ConcurrentHashMap<Int, List<NumberStyle>>()

    private fun values(column: Int, most: Int): List<String> = rows.asSequence().map { it.cell(column) }.distinct().take(most).toList()

    /** A first proposal from the names of the columns, and for some also from what is in them. */
    fun guess(): ForeignMapping {
        val columns = mutableMapOf<ForeignField, Int>()
        fun find(words: List<String>, fits: (Int) -> Boolean = { true }): Int? {
            // An exact name wins over one that only contains the word.
            val free = header.indices.filter { it !in columns.values }
            return words.firstNotNullOfOrNull { word -> free.find { header[it].equals(word, ignoreCase = true) && fits(it) } }
                ?: words.firstNotNullOfOrNull { word -> free.find { header[it].contains(word, ignoreCase = true) && fits(it) } }
        }
        fun any(column: Int, known: (String) -> Boolean) = values(column, MAX_TYPES + 1).let { it.size <= MAX_TYPES && it.any(known) }

        // A column that only says whether it is income is clearer than any other.
        val yesOrNo = header.indices.find { column ->
            header[column].lowercase().removePrefix("is").trim(' ', '_') in listOf("income", "expense") && values(column, 3).all { yes(it) != null }
        }
        if (yesOrNo != null) columns[ForeignField.TYPE] = yesOrNo
        WORDS.forEach { (field, words) -> find(words)?.let { columns[field] = it } }
        if (yesOrNo == null) {
            find(TYPE_WORDS) { any(it) { text -> guessType(it, text) != RowType.SKIP } }?.let { columns[ForeignField.TYPE] = it }
        }
        // A wrong guess here would change what is imported, so the values have to agree with the name.
        find(TYPE_WORDS) { any(it) { text -> guessKind(text) != Kind.DEFAULT } }?.let { columns[ForeignField.KIND] = it }
        find(REPEAT_WORDS) { any(it) { text -> guessRepeat(text) != null } }?.let { columns[ForeignField.REPEAT] = it }
        find(PAID_WORDS) { any(it) { text -> guessPaid(it, text) != null } }?.let { columns[ForeignField.PAID] = it }
        return withColumns(columns)
    }

    /** Works everything out again that depends on the columns. Answers about columns that are the same in [before] are kept. */
    fun withColumns(columns: Map<ForeignField, Int>, before: ForeignMapping? = null): ForeignMapping {
        fun same(field: ForeignField) = before != null && before.columns[field] == columns[field]
        fun <T> meanings(field: ForeignField, kept: Map<String, T>?, guess: (Int, String) -> T): Map<String, T> {
            val column = columns[field] ?: return emptyMap()
            return if (same(field) && kept != null) kept else values(column, MAX_TYPES + 1).associateWith { guess(column, it) }
        }
        val amount = columns[ForeignField.AMOUNT]
        val sameAmount = same(ForeignField.AMOUNT)
        val styles = if (sameAmount && before?.numberStyle != null) listOf(before.numberStyle) else numberStyles(columns)
        return ForeignMapping(
            columns,
            if (same(ForeignField.DATE) && before?.dateOrder != null) before.dateOrder else dateOrders(columns).singleOrNull(),
            // If both read every amount the same, there is nothing to ask.
            if (styles.size > 1 && amount != null && unclearAmount(amount) == null) styles.first() else styles.singleOrNull(),
            meanings(ForeignField.TYPE, before?.types, ::guessType),
            if (sameAmount && before != null) before.allExpenses
            else amount != null && rows.none { row -> styles.any { (it.read(row.cell(amount), settings.decimals) ?: 0) < 0 } },
            meanings(ForeignField.KIND, before?.kinds) { _, text -> guessKind(text) },
            meanings(ForeignField.PAID, before?.paid) { column, text -> guessPaid(column, text) ?: true },
            meanings(ForeignField.REPEAT, before?.repeats) { _, text -> guessRepeat(text) },
            before?.budgetLimits.orEmpty(),
        )
    }

    fun questions(mapping: ForeignMapping): ForeignQuestions {
        val columns = mapping.columns
        val dates = columns[ForeignField.DATE]?.let { values(it, rows.size) }.orEmpty()
        val amount = columns[ForeignField.AMOUNT]
        val styles = numberStyles(columns)
        val unclear = if (amount != null && styles.size > 1) unclearAmount(amount) else null
        return ForeignQuestions(
            mapping,
            columns.mapValues { (_, column) -> values(column, 4).filter { it.isNotEmpty() }.take(3) },
            dateOrders(columns).mapNotNull { order -> dates.firstNotNullOfOrNull { text -> order.read(text)?.let { Triple(order, text, it) } } },
            hasAmounts = styles.isNotEmpty(),
            if (unclear == null) emptyList() else styles.map { Triple(it, unclear, plain(it, unclear)) },
            columns[ForeignField.BUDGET]?.let { column -> values(column, MAX_BUDGETS + 2).filter { it.isNotEmpty() }.distinctBy { it.lowercase() } }.orEmpty(),
            buildSet {
                ASKED.forEach { field -> columns[field]?.let { if (values(it, MAX_TYPES + 1).size > MAX_TYPES) add(field) } }
                columns[ForeignField.BUDGET]?.let { column -> if (values(column, MAX_BUDGETS + 2).count { it.isNotEmpty() } > MAX_BUDGETS) add(ForeignField.BUDGET) }
            },
        )
    }

    /** The orders that fit the most dates. More than one means that the user has to choose. */
    fun dateOrders(columns: Map<ForeignField, Int>): List<DateOrder> {
        val column = columns[ForeignField.DATE] ?: return emptyList()
        return ordersOf.getOrPut(column) { best(DateOrder.entries) { order -> rows.count { order.read(it.cell(column)) != null } } }
    }

    fun numberStyles(columns: Map<ForeignField, Int>): List<NumberStyle> {
        val column = columns[ForeignField.AMOUNT] ?: return emptyList()
        return stylesOf.getOrPut(column) {
            fun fitting(rounded: Boolean) = best(NumberStyle.entries) { style -> rows.count { style.read(it.cell(column), settings.decimals, rounded) != null } }
            fitting(rounded = false).ifEmpty { fitting(rounded = true) }
        }
    }

    private fun <T> best(options: List<T>, fitting: (T) -> Int): List<T> {
        val counts = options.associateWith(fitting)
        val most = counts.values.max()
        return if (most == 0) emptyList() else options.filter { counts[it] == most }
    }

    /** An amount that every style can read, but not as the same number. Null if there is none. */
    private fun unclearAmount(column: Int): String? {
        var onlyOneFits: String? = null
        rows.forEach { row ->
            val text = row.cell(column)
            val read = NumberStyle.entries.map { it.read(text, settings.decimals) }.distinct()
            if (read.size > 1) if (null in read) onlyOneFits = onlyOneFits ?: text else return text
        }
        return onlyOneFits
    }

    /** [text] written with a point as the decimal separator, to show how it would be read. */
    private fun plain(style: NumberStyle, text: String): String =
        style.read(text, settings.decimals, rounded = true)?.let { BigDecimal.valueOf(it, settings.decimals).toPlainString() }.orEmpty()

    /** Null while something still has to be chosen. [today] decides whether a series is still going on. */
    fun convert(mapping: ForeignMapping, today: LocalDate = LocalDate.now()): ForeignResult? {
        val dateColumn = mapping.columns[ForeignField.DATE] ?: return null
        val amountColumn = mapping.columns[ForeignField.AMOUNT] ?: return null
        val dateOrder = mapping.dateOrder ?: return null
        val style = mapping.numberStyle ?: return null
        fun List<String>.of(field: ForeignField) = mapping.columns[field]?.let { cell(it) }.orEmpty()

        val sources = Names()
        val categories = Names()
        val budgets = Names()
        val limits = mapping.budgetLimits.mapKeys { it.key.lowercase() }
        val transactions = mutableListOf<Transaction>()
        val details = mutableMapOf<Long, Details>()
        val repeating = mutableMapOf<Long, RepeatEvery>()
        val leftOut = mutableListOf<Pair<Int, LeftOut>>()
        fun amountOf(row: List<String>) = style.read(row.cell(amountColumn), settings.decimals, rounded = true)
        fun typeOf(row: List<String>, amount: Long?) = when {
            mapping.columns[ForeignField.TYPE] != null -> mapping.types[row.of(ForeignField.TYPE)] ?: RowType.SKIP
            mapping.allExpenses || (amount ?: 0) < 0 -> RowType.EXPENSE
            else -> RowType.INCOME
        }
        val balanceLines = balanceLines(rows.withIndex().mapNotNull { (index, row) ->
            val date = dateOrder.read(row.cell(dateColumn))
            val amount = amountOf(row)?.takeIf { kotlin.math.abs(it) in 1..Ledger.MAX_AMOUNT }
            val type = typeOf(row, amount)
            if (date == null || amount == null || type !in listOf(RowType.INCOME, RowType.EXPENSE)) return@mapNotNull null
            BalanceLine(
                index, date, row.cell(dateColumn), kotlin.math.abs(amount), type == RowType.INCOME, row.of(ForeignField.SOURCE).ifEmpty { NO_SOURCE },
                listOf(ForeignField.CATEGORY, ForeignField.TITLE, ForeignField.NOTES).map { row.of(it) },
            )
        })
        val balances = mutableMapOf<Long, Long>()
        rows.forEachIndexed { index, row ->
            balanceLines.starts[index]?.let {
                balances[sources.idOf(it.source)] = it.signed
                return@forEachIndexed
            }
            // It was imported together with the line where the money leaves.
            if (index in balanceLines.arrivals) return@forEachIndexed
            val arrival = balanceLines.transfers[index]
            val isCorrection = index in balanceLines.corrections
            val line = table.lines[index + 1]
            val date = dateOrder.read(row.cell(dateColumn))
            val amount = amountOf(row)
            val type = if (arrival != null) RowType.TRANSFER else typeOf(row, amount)
            val every = mapping.repeats[row.of(ForeignField.REPEAT)].takeIf { arrival == null && !isCorrection }
            val kind = if (isCorrection) Kind.CORRECTION else if (arrival != null) Kind.DEFAULT else kindOf(mapping.kinds[row.of(ForeignField.KIND)] ?: Kind.DEFAULT, every, mapping.paid[row.of(ForeignField.PAID)] ?: true)
            val isBill = kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION
            val dueText = row.of(ForeignField.DUE_DATE)
            // Without a due date, the date of the bill is the best there is.
            val due = if (dueText.isEmpty()) date else dateOrder.read(dueText)
            val destination = arrival?.source ?: row.of(ForeignField.DESTINATION)
            val sourceName = row.of(ForeignField.SOURCE).ifEmpty { NO_SOURCE }
            val problem = when {
                type == RowType.SKIP -> LeftOut.SKIPPED
                date == null -> LeftOut.NO_DATE
                amount == null -> LeftOut.NO_AMOUNT
                amount == 0L -> LeftOut.ZERO
                kotlin.math.abs(amount) > Ledger.MAX_AMOUNT -> LeftOut.NOT_ACCEPTED
                type == RowType.TRANSFER && (destination.isEmpty() || destination.equals(sourceName, ignoreCase = true)) -> LeftOut.NO_DESTINATION
                isBill && due == null -> LeftOut.NO_DUE_DATE
                kind == Kind.LENT && type != RowType.EXPENSE || kind == Kind.BORROWED && type != RowType.INCOME ||
                    kind == Kind.CORRECTION && type == RowType.TRANSFER -> LeftOut.WRONG_DIRECTION
                else -> null
            }
            if (problem != null) {
                leftOut += line to problem
                return@forEachIndexed
            }
            val id = transactions.size + 1L
            val budget = row.of(ForeignField.BUDGET)
            transactions += Transaction(
                id, kotlin.math.abs(amount!!),
                when (type) {
                    RowType.INCOME -> Direction.INCOME
                    RowType.TRANSFER -> Direction.TRANSFER
                    else -> Direction.EXPENSE
                },
                sources.idOf(sourceName), date!!, kind,
                // The category of these only says that they are about a balance.
                categoryId = row.of(ForeignField.CATEGORY).takeIf { it.isNotEmpty() && arrival == null && !isCorrection }?.let(categories::idOf),
                toSourceId = if (type == RowType.TRANSFER) sources.idOf(destination) else null,
                budgetPostId = if (type == RowType.EXPENSE && kind != Kind.CORRECTION && budget.lowercase() in limits) budgets.idOf(budget) else null,
                dueDate = if (isBill) due else null,
                paid = !isBill || mapping.paid[row.of(ForeignField.PAID)] ?: true,
            )
            details[id] = Details(
                notes = listOf(row.of(ForeignField.TITLE), row.of(ForeignField.NOTES)).filter { it.isNotEmpty() }.distinct().joinToString(" · "),
                person = row.of(ForeignField.PERSON).takeIf { it.isNotEmpty() && (kind == Kind.LENT || kind == Kind.BORROWED) },
                time = if (transactions.last().paid) clockTime(row.of(ForeignField.DATE))?.unlessMidnight() else null,
            )
            if (every != null && (kind == Kind.SUBSCRIPTION || kind == Kind.REPEATING)) repeating[id] = every
        }
        addSeries(transactions.filter { it.id in repeating }, repeating, details, today)
        val posts = budgets.names.map { (id, name) ->
            val start = transactions.filter { it.budgetPostId == id }.minOf { it.date }.withDayOfMonth(1)
            BudgetPost(id, limits.getValue(name.lowercase()), start, rule = ruleOf(id, start, transactions), currency = settings.currency)
        }
        val counting = posts.filter { it.rule != CategoryRule.Chosen }.map { it.id }.toSet()
        transactions.replaceAll { if (it.budgetPostId in counting) it.copy(budgetPostId = null) else it }
        val change = Ledger.load(sources.ids.map { Source(it, balances[it] ?: 0, settings.currency) }, categories.ids, posts, transactions)
        // Everything the Ledger checks was checked above.
        val ledger = (change as? Change.Accepted)?.ledger ?: error("Converted rows were refused: $change")
        return ForeignResult(
            Book(ledger, sources.names, categories.names, budgets.names, details, settings), leftOut, balances.mapKeys { sources.names.getValue(it.key) },
        )
    }

    /**
     * The file only says which expenses are in a budget. If they are all there are, or all of some categories, the budget
     * can go on counting new ones by itself. Otherwise someone picked them, and only they are counted.
     */
    private fun ruleOf(budget: Long, start: LocalDate, transactions: List<Transaction>): CategoryRule {
        val expenses = transactions.filter { it.direction == Direction.EXPENSE && it.kind != Kind.CORRECTION && it.date >= start }
        val (own, others) = expenses.partition { it.budgetPostId == budget }
        val categories = own.map { it.categoryId }.toSet()
        return when {
            others.isEmpty() -> CategoryRule.Every
            null in categories || others.any { it.categoryId in categories } -> CategoryRule.Chosen
            else -> CategoryRule.Only(categories.filterNotNull().toSet())
        }
    }

    /** A line that is about what is in an account, or could be. */
    private class BalanceLine(
        val index: Int, val date: LocalDate, val time: String, val amount: Long, val income: Boolean, val source: String, val texts: List<String>,
    ) {
        val signed get() = if (income) amount else -amount
    }

    /** All by the position of their line. */
    private class BalanceLines(
        /** The first one of each source. */
        val starts: Map<Int, BalanceLine>,
        val corrections: Set<Int>,
        /** From the line where money leaves to the one where it arrives. */
        val transfers: Map<Int, BalanceLine>,
    ) {
        val arrivals = transfers.values.map { it.index }.toSet()
    }

    /**
     * Some apps write everything that isn't spending as a correction: what was in an account at first, later
     * corrections, and both sides of a transfer. As ordinary lines, all of them would count as income and spending.
     */
    private fun balanceLines(all: List<BalanceLine>): BalanceLines {
        val about = all.filter { line -> line.texts.any { text -> BALANCE_WORDS.any { text.contains(it, ignoreCase = true) } } }
        val (halves, own) = about.partition { line -> line.texts.any { it.has("transfer", "→", "←") } }
        val transfers = mutableMapOf<Int, BalanceLine>()
        halves.groupBy { listOf(it.date, it.amount, it.texts.last()) }.values.forEach { same ->
            val arriving = same.filter { it.income }.toMutableList()
            same.filter { !it.income }.forEach { leaving ->
                arriving.find { !it.source.equals(leaving.source, ignoreCase = true) }?.let {
                    arriving -= it
                    transfers[leaving.index] = it
                }
            }
        }
        val paired = transfers.keys + transfers.values.map { it.index }
        val starts = own.groupBy { it.source.lowercase() }.values.map { lines -> lines.minWith(compareBy({ it.date }, { it.time })) }.associateBy { it.index }
        return BalanceLines(starts, (about.map { it.index } - starts.keys - paired).toSet(), transfers)
    }

    /** Only a bill can be unpaid, so anything else that still has to be paid becomes one. */
    private fun kindOf(kind: Kind, every: RepeatEvery?, paid: Boolean): Kind = when {
        kind == Kind.LENT || kind == Kind.BORROWED || kind == Kind.CORRECTION -> kind
        kind == Kind.SUBSCRIPTION -> kind
        kind == Kind.REPEATING || every != null -> if (paid) Kind.REPEATING else Kind.SUBSCRIPTION
        !paid -> Kind.UPCOMING
        else -> kind
    }

    /**
     * A file has a line for every time something was paid. Only the last one of each series gets the schedule,
     * otherwise every line would go on repeating. A series that should have come back before [today] has ended:
     * going on with it would make up transactions the file doesn't have.
     */
    private fun addSeries(all: List<Transaction>, repeating: Map<Long, RepeatEvery>, details: MutableMap<Long, Details>, today: LocalDate) {
        fun Transaction.day() = dueDate ?: date
        all.groupBy { listOf(it.direction, it.sourceId, it.toSourceId, it.categoryId, details.getValue(it.id).notes.lowercase()) }.values.forEach { series ->
            // An unpaid bill holds the schedule itself. Paying it adds the next one.
            val last = series.filter { !it.paid }.maxByOrNull { it.day() }
                ?: series.filter { it.kind == Kind.REPEATING }.maxByOrNull { it.day() } ?: return@forEach
            val repeat = Repeat.startingOn(last.day(), repeating.getValue(last.id))
            if (last.paid && repeat.next < today) return@forEach
            val first = series.minBy { it.day() }.id
            series.forEach { details[it.id] = details.getValue(it.id).copy(series = first.takeIf { id -> id != it.id }) }
            details[last.id] = details.getValue(last.id).copy(repeat = repeat)
        }
    }

    /** Gives every name an ID. Food and food are the same. */
    private class Names {
        private val byKey = linkedMapOf<String, Long>()
        val names = linkedMapOf<Long, String>()
        val ids get() = names.keys.toList()

        fun idOf(name: String): Long = byKey.getOrPut(name.lowercase()) { (names.size + 1L).also { names[it] = name } }
    }

    private fun List<String>.cell(index: Int) = getOrNull(index)?.trim().orEmpty()

    private fun String.has(vararg words: String) = words.any { contains(it, ignoreCase = true) }

    private fun yes(text: String): Boolean? = when (text.lowercase()) {
        "true", "yes", "y", "1" -> true
        "false", "no", "n", "0" -> false
        else -> null
    }

    private fun guessType(column: Int, text: String): RowType {
        val answer = yes(text)
        return when {
            answer != null && header[column].has("income") -> if (answer) RowType.INCOME else RowType.EXPENSE
            answer != null && header[column].has("expense") -> if (answer) RowType.EXPENSE else RowType.INCOME
            text.has("transfer") -> RowType.TRANSFER
            text.has("income", "credit", "deposit", "earning") || text == "+" -> RowType.INCOME
            text.has("expense", "debit", "spend", "spent", "payment", "withdraw", "purchase") || text == "-" -> RowType.EXPENSE
            else -> RowType.SKIP
        }
    }

    private fun guessKind(text: String): Kind = when {
        text.has("correction") -> Kind.CORRECTION
        text.has("subscription") -> Kind.SUBSCRIPTION
        text.has("repeat", "repetitive", "recurring") -> Kind.REPEATING
        text.has("upcoming", "bill") -> Kind.UPCOMING
        text.has("lent", "lend", "credit") -> Kind.LENT
        text.has("borrow", "debt") -> Kind.BORROWED
        else -> Kind.DEFAULT
    }

    private fun guessPaid(column: Int, text: String): Boolean? {
        val answer = yes(text)
        return when {
            answer != null -> answer != header[column].has("unpaid")
            text.has("unpaid", "not paid", "pending", "overdue", "upcoming", "open", "skipped") -> false
            text.has("paid", "cleared", "completed", "done") -> true
            else -> null
        }
    }

    private fun guessRepeat(text: String): RepeatEvery? = when {
        text.has("day", "daily") -> RepeatEvery.DAY
        text.has("week") -> RepeatEvery.WEEK
        text.has("month") -> RepeatEvery.MONTH
        text.has("year", "annual") -> RepeatEvery.YEAR
        else -> null
    }

    companion object {
        const val MAX_TYPES = 12
        const val MAX_BUDGETS = 30

        /** Where money goes if the file doesn't say. */
        const val NO_SOURCE = "Imported"

        /** The fields whose values the user is asked about, one by one. */
        val ASKED = listOf(ForeignField.TYPE, ForeignField.KIND, ForeignField.PAID, ForeignField.REPEAT)

        private val TYPE_WORDS = listOf("type", "direction", "kind", "income/expense")
        private val REPEAT_WORDS = listOf("repeat", "recurrence", "recurring", "frequency", "interval")
        private val PAID_WORDS = listOf("paid", "status")

        /** The last ones are from an app that has them in English and Indonesian. It writes the first balance of an account as a correction. */
        private val BALANCE_WORDS = listOf(
            "starting balance", "opening balance", "initial balance", "saldo awal",
            "balance correction", "updated total balance", "koreksi keseimbangan", "saldo total yang diperbarui",
            "transferred balance", "saldo yang ditransfer",
        )

        private val WORDS = linkedMapOf(
            // Before the date, which would take it otherwise.
            ForeignField.DUE_DATE to listOf("due date", "date due", "due"),
            ForeignField.DATE to listOf("date", "day", "time"),
            ForeignField.AMOUNT to listOf("amount", "value", "sum", "total", "price"),
            ForeignField.DESTINATION to listOf("to account", "to wallet", "destination", "transfer to"),
            ForeignField.SOURCE to listOf("account", "wallet", "source", "bank", "paid from"),
            ForeignField.CATEGORY to listOf("category"),
            ForeignField.BUDGET to listOf("budget"),
            ForeignField.TITLE to listOf("title"),
            ForeignField.NOTES to listOf("note", "notes", "description", "memo", "comment", "details", "payee"),
            ForeignField.PERSON to listOf("person", "lender", "borrower"),
        )
    }
}
