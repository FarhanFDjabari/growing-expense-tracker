package dev.djabari.growingexpensetracker.summary

import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Span
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Everything that happened from [first] to [last], both included, the way a bank sums up a period: what each account had at
 * the start, what came in and went out, and what it had at the end. [SummaryPage] and [SummaryPdf] only show it.
 *
 * Unpaid bills are left out, because they change no number.
 */
class Summary(private val book: Book, val first: LocalDate, val last: LocalDate, private val text: (id: Int) -> String) {
    private val range = DateRange(first, last.plusDays(1))
    private val dayBefore = first.minusDays(1)
    private val countLoans = book.settings?.countLoansInTotals == true

    /** An amount in the main currency, and the [parts] it was converted from. */
    class Total(val parts: Map<String, Long>, val amount: Long)

    /** An income or expense, money that only moved, or anything else that changes a balance but counts as neither. */
    enum class Type { INCOME, EXPENSE, TRANSFER, OTHER }

    class Line(
        /** Of the transaction. A transfer is in two accounts. */
        val id: Long,
        val date: LocalDate, val time: LocalTime?, val type: Type,
        /** Only if it counts for one. [UNCATEGORIZED] is what has none. */
        val category: Long?,
        val title: String, val about: String, val amount: Long,
        /** Of the account, after this. */
        val balance: Long,
    )

    class Account(
        val id: Long, val name: String, val currency: String, val opening: Long, val moneyIn: Long, val moneyOut: Long, val closing: Long, val lines: List<Line>,
    )

    class Category(val id: Long, val name: String, val total: Total)

    /** A day, month or year of the period, as far as it is in it. */
    class Part(val first: LocalDate, val last: LocalDate, val income: Total, val expenses: Total)
    enum class Parts { DAYS, MONTHS, YEARS }

    /** What is [left] to pay back at the end, of the [amount] that was lent or borrowed. */
    class Loan(val isLent: Boolean, val name: String, val about: String, val date: LocalDate, val amount: Long, val left: Long, val currency: String)

    val main: String = book.main
    val atStart: Total by lazy { total { it.netWorthOn(dayBefore) } }
    val atEnd: Total by lazy { total { it.netWorthOn(last) } }
    val income: Total by lazy { total { it.total(Direction.INCOME, range, countLoans) } }
    val expenses: Total by lazy { total { it.total(Direction.EXPENSE, range, countLoans) } }

    /** What else changed the net worth, such as a corrected balance, so that all of it adds up. */
    val otherChanges: Total by lazy {
        val parts = atEnd.parts.mapValues { (currency, end) -> end - atStart.parts.getValue(currency) - income.parts.getValue(currency) + expenses.parts.getValue(currency) }
        Total(parts, atEnd.amount - atStart.amount - income.amount + expenses.amount)
    }

    val accounts: List<Account> by lazy {
        book.ledger.sources.map { source ->
            val opening = book.ledger.balanceOn(source.id, dayBefore)
            var balance = opening
            val lines = happened.mapNotNull { transaction ->
                val effect = book.ledger.effect(transaction, source.id)
                if (effect == 0L) return@mapNotNull null
                balance += effect
                line(transaction, source.id, effect, balance)
            }
            val moneyIn = lines.sumOf { maxOf(it.amount, 0) }
            Account(source.id, book.sourceNames[source.id].orEmpty(), source.currency.ifEmpty { main }, opening, moneyIn, moneyIn - (balance - opening), balance, lines)
        }
    }

    /** The oldest first. What has no time could have been at any, so it comes before the rest of its day. */
    private val happened by lazy { book.ledger.transactions.filter { it.paid && it.date in range }.sortedWith(compareBy({ it.date }, { book.details[it.id]?.time }, { it.id })) }

    /** The largest first. */
    fun categories(direction: Direction): List<Category> {
        val parts = mutableMapOf<Long?, MutableMap<String, Long>>()
        book.ledger.byCurrency.forEach { (currency, ledger) ->
            ledger.totalByCategory(direction, range, countLoans).forEach { (category, sum) -> parts.getOrPut(category, ::mutableMapOf)[currency.ifEmpty { main }] = sum }
        }
        return parts.map { (category, sums) -> Category(category ?: UNCATEGORIZED, book.categoryNames[category] ?: text(R.string.uncategorized), total(sums)) }
            .filter { category -> category.total.parts.any { it.value != 0L } }.sortedByDescending { it.total.amount }
    }

    val dividedInto: Parts = when {
        ChronoUnit.DAYS.between(first, last) < 31 -> Parts.DAYS
        ChronoUnit.MONTHS.between(first, last) < 36 -> Parts.MONTHS
        else -> Parts.YEARS
    }

    val parts: List<Part> by lazy {
        val next: (LocalDate) -> LocalDate = when (dividedInto) {
            Parts.DAYS -> { day -> day.plusDays(1) }
            Parts.MONTHS -> { day -> day.withDayOfMonth(1).plusMonths(1) }
            Parts.YEARS -> { day -> day.withDayOfYear(1).plusYears(1) }
        }
        // One wrong date from long ago, such as from an import, would otherwise add centuries without anything.
        val years = happened.mapTo(mutableSetOf()) { it.date.year }
        generateSequence(first, next).takeWhile { it <= last }.filter { dividedInto != Parts.YEARS || it.year in years }.map { start ->
            val part = DateRange(start, minOf(next(start), last.plusDays(1)))
            Part(start, part.endExclusive.minusDays(1), total { it.total(Direction.INCOME, part, countLoans) }, total { it.total(Direction.EXPENSE, part, countLoans) })
        }.toList()
    }

    /** Everything not paid back by the end, whenever it was lent or borrowed. */
    val loans: List<Loan> by lazy {
        book.ledger.transactions.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.sortedWith(compareBy({ it.date }, { it.id })).mapNotNull { loan ->
            val left = book.ledger.outstandingOn(loan.id, last)
            if (left <= 0) return@mapNotNull null
            val person = book.details[loan.id]?.person.orEmpty().inOneLine()
            val notes = notes(loan)
            val isLent = loan.kind == Kind.LENT
            Loan(isLent, person.ifEmpty { notes }.ifEmpty { text(if (isLent) R.string.lent else R.string.borrowed) }, if (person.isEmpty()) "" else notes, loan.date, loan.amount, left, book.currencyOf(loan).ifEmpty { main })
        }
    }

    /** What 1 of every other currency is in the main one. Null if nobody knows. */
    val rates: Map<String, BigDecimal?> = book.ledger.sources.map { it.currency.ifEmpty { main } }.distinct().filter { it != main }.associateWith { book.rates.rate(it, main) }
    val ratesFrom: LocalDate? = book.rates.date
    val countsLoans: Boolean get() = countLoans

    private fun total(number: (Ledger) -> Long) = total(book.ledger.byCurrency.entries.associate { (currency, ledger) -> currency.ifEmpty { main } to number(ledger) })
    private fun total(parts: Map<String, Long>) = Total(parts, parts.entries.sumOf { (currency, amount) -> book.rates.convert(amount, currency, main) ?: 0 })

    private fun line(transaction: Transaction, account: Long, effect: Long, balance: Long): Line {
        val isCounted = book.ledger.counts(transaction, countLoans)
        val isTransfer = transaction.direction == Direction.TRANSFER
        val other = when {
            !isTransfer -> book.details[transaction.id]?.person.orEmpty().inOneLine()
            transaction.sourceId == account -> "→ " + book.sourceNames[transaction.toSourceId].orEmpty()
            else -> "← " + book.sourceNames[transaction.sourceId].orEmpty()
        }
        return Line(
            transaction.id, transaction.date, book.details[transaction.id]?.time,
            when {
                isTransfer -> Type.TRANSFER
                !isCounted -> Type.OTHER
                transaction.direction == Direction.INCOME -> Type.INCOME
                else -> Type.EXPENSE
            },
            if (isCounted) transaction.categoryId ?: UNCATEGORIZED else null,
            title(transaction), listOf(other, notes(transaction)).filter { it.isNotEmpty() }.joinToString(" · "), effect, balance,
        )
    }

    /** The same as in the lists of the app. */
    private fun title(transaction: Transaction): String = book.categoryNames[transaction.categoryId] ?: text(
        when {
            transaction.direction == Direction.TRANSFER -> R.string.transfer
            transaction.kind == Kind.LENT -> R.string.lent
            transaction.kind == Kind.BORROWED -> R.string.borrowed
            transaction.kind == Kind.REPAYMENT -> R.string.repayment
            transaction.kind == Kind.CORRECTION -> R.string.correction
            else -> R.string.uncategorized
        },
    )

    private fun notes(transaction: Transaction) = book.details[transaction.id]?.notes.orEmpty().inOneLine()
    private fun String.inOneLine() = if (isEmpty()) this else trim().replace(SPACES, " ")

    companion object {
        private val SPACES = Regex("\\s+")

        /** Real IDs start at 1. */
        const val UNCATEGORIZED = 0L

        /**
         * The first and last day of [span] for a summary. It ends today at the latest, because nobody knows a balance of tomorrow, and
         * all time starts with the first transaction. Null if it hasn't started.
         */
        fun days(book: Book, span: Span, today: LocalDate): Pair<LocalDate, LocalDate>? {
            val passed = span.passed(today) ?: if (span.isAllTime) return minOf(book.ledger.transactions.minOfOrNull { it.date } ?: today, today) to today else return null
            return passed.start to passed.endExclusive.minusDays(1)
        }
    }
}
