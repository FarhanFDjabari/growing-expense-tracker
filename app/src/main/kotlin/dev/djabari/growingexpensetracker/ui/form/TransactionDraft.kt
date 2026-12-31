package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.repeats
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.fits
import dev.djabari.growingexpensetracker.ui.Money
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime

/**
 * What a transaction form holds while the user fills it in. Changing one field also corrects the fields
 * that depend on it, so a form never offers a combination the Ledger would refuse.
 *
 * Serializable, so Android can keep it while the app is in the background.
 */
data class TransactionDraft(
    val date: LocalDate,
    /** 0 for a new transaction. */
    val id: Long = 0,
    val amount: String = "",
    val direction: Direction = Direction.EXPENSE,
    val kind: Kind = Kind.DEFAULT,
    val categoryId: Long? = null,
    val sourceId: Long? = null,
    val toSourceId: Long? = null,
    /** What a transfer brings to a source in another currency. Empty means what it is worth. */
    val arrived: String = "",
    val loanId: Long? = null,
    val budgetPostId: Long? = null,
    /** The budgets it was taken out of. */
    val outsideBudgets: Set<Long> = emptySet(),
    val dueDate: LocalDate = date,
    val paid: Boolean = false,
    val repeatEvery: RepeatEvery? = RepeatEvery.MONTH,
    val person: String = "",
    val notes: String = "",
    /** Only what was entered. A new transaction from today gets the time at which it is saved. */
    val time: LocalTime? = null,
    /** Their files are stored already. */
    val attachments: List<Attachment> = emptyList(),
) : Serializable {
    val isBill get() = kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION

    /** The budgets that count it by themselves, also those it was taken out of. */
    fun countingBudgets(book: Book): List<BudgetPost> {
        val isLoan = kind == Kind.LENT || kind == Kind.REPAYMENT
        if (direction != Direction.EXPENSE || kind == Kind.CORRECTION || (isLoan && book.settings?.countLoansInTotals != true)) return emptyList()
        val expense = Transaction(0, 1, direction, sourceId ?: 0, date, categoryId = categoryId)
        return book.ledger.budgets.filter { it.rule != CategoryRule.Chosen && it.periodOn(date) != null && it.takes(expense) }
    }

    /** For a new one, added while looking at what [filter] shows. */
    fun about(filter: TransactionFilter, book: Book): TransactionDraft = withDirection(filter.direction ?: direction).copy(
        sourceId = filter.sourceId ?: sourceId,
        categoryId = filter.categoryId?.takeIf { it != TransactionFilter.UNCATEGORIZED },
        budgetPostId = filter.budgetPostId?.takeIf { id -> book.chosenBudgets.any { it.id == id } },
    )

    fun withDirection(new: Direction) = copy(
        direction = new,
        // Moving money between sources is about none.
        categoryId = categoryId.takeIf { new != Direction.TRANSFER },
        // These kinds only exist in one direction.
        kind = if (new != direction && kind in listOf(Kind.LENT, Kind.BORROWED, Kind.REPAYMENT) || !kind.fits(new)) Kind.DEFAULT else kind,
    )

    fun withKind(new: Kind, book: Book) = copy(
        kind = new,
        direction = when (new) {
            Kind.LENT -> Direction.EXPENSE
            Kind.BORROWED -> Direction.INCOME
            Kind.REPAYMENT -> loanId?.let { book.ledger.repaymentDirection(it) } ?: Direction.INCOME
            // Up or down, but a transfer changes two balances.
            Kind.CORRECTION -> if (direction == Direction.TRANSFER) Direction.EXPENSE else direction
            else -> direction
        },
    )

    /** The loan being repaid decides the direction. */
    fun withLoan(new: Long, book: Book): TransactionDraft {
        // It can only be repaid in its own currency.
        val from = book.ledger.transactions.find { it.id == new }?.sourceId
        return copy(loanId = new, sourceId = if (from == null || book.currencyOf(sourceId) == book.currencyOf(from)) sourceId else from).withKind(Kind.REPAYMENT, book)
    }

    /** Whether money is exchanged on the way. */
    fun exchanges(book: Book): Boolean =
        direction == Direction.TRANSFER && sourceId != null && toSourceId != null && book.currencyOf(sourceId) != book.currencyOf(toSourceId)

    /** What arrives after an exchange: what was entered, or else what it is worth. Null without a rate. */
    fun arrival(book: Book, money: Money): Long? = if (arrived.isNotEmpty()) money.parse(arrived)?.takeIf { it > 0 }
    else money.parse(amount)?.let { book.rates.convert(it, book.currencyOf(sourceId), book.currencyOf(toSourceId)) }?.takeIf { it > 0 }

    /**
     * The lines to show, given the ones a form lists: without fields that don't apply now, and with the ones
     * the chosen direction and kind need. Those appear where they belong: where a transfer goes to below where it comes
     * from, and the rest below the kind.
     */
    fun visible(listed: List<FormItem>, book: Book): List<FormItem> {
        val needed = buildList {
            if (kind == Kind.CORRECTION) add(Field.DIRECTION)
            if (direction == Direction.TRANSFER) add(Field.DESTINATION)
            if (exchanges(book)) add(Field.ARRIVED)
            if (isBill) add(Field.DUE_DATE)
            if (kind.repeats) add(Field.REPEAT)
            if (kind == Kind.LENT || kind == Kind.BORROWED) add(Field.PERSON)
            if (kind == Kind.REPAYMENT) add(Field.LOAN)
        }
        val fields = listed.filterIsInstance<FormItem.Input>().map { it.field }
        val dependent = setOf(Field.DESTINATION, Field.ARRIVED, Field.DUE_DATE, Field.REPEAT, Field.PERSON, Field.LOAN)
        val shown = listed.filter {
            when ((it as? FormItem.Input)?.field) {
                in dependent -> (it as FormItem.Input).field in needed
                Field.BUDGET -> direction == Direction.EXPENSE && kind != Kind.CORRECTION && (book.chosenBudgets.isNotEmpty() || countingBudgets(book).isNotEmpty())
                Field.CATEGORY -> kind != Kind.CORRECTION && (direction != Direction.TRANSFER || categoryId != null)
                else -> true
            }
        }
        fun List<FormItem>.with(added: List<Field>, vararg below: Field): List<FormItem> {
            val at = below.firstNotNullOfOrNull { field -> indexOfFirst { (it as? FormItem.Input)?.field == field }.takeIf { it >= 0 } }?.plus(1) ?: size
            return take(at) + added.map { FormItem.Input(it) } + drop(at)
        }
        val (destination, others) = (needed - fields.toSet()).partition { it == Field.DESTINATION }
        val (exchange, rest) = others.partition { it == Field.ARRIVED }
        return shown.with(rest, Field.KIND, Field.DIRECTION, Field.DATE).with(destination, Field.SOURCE).with(exchange, Field.DESTINATION)
    }

    fun build(book: Book, money: Money): Built<Pair<Transaction, Details>> {
        val minor = money.parse(amount)?.takeIf { it > 0 }
        val transfer = direction == Direction.TRANSFER
        val missing = buildSet {
            if (minor == null) add(Field.AMOUNT)
            if (sourceId == null) add(Field.SOURCE)
            if (transfer && (toSourceId == null || toSourceId == sourceId)) add(Field.DESTINATION)
            else if (exchanges(book) && minor != null && arrival(book, money) == null) add(Field.ARRIVED)
            if (kind == Kind.REPAYMENT && loanId == null) add(Field.LOAN)
            if ((kind == Kind.LENT || kind == Kind.BORROWED) && person.isBlank()) add(Field.PERSON)
        }
        if (missing.isNotEmpty()) return Built.Incomplete(missing)
        val transaction = Transaction(
            id = id,
            amount = minor!!,
            direction = direction,
            sourceId = sourceId!!,
            date = date,
            kind = kind,
            categoryId = categoryId.takeIf { kind != Kind.CORRECTION },
            toSourceId = toSourceId.takeIf { transfer },
            arrived = if (exchanges(book)) arrival(book, money) else null,
            loanId = loanId.takeIf { kind == Kind.REPAYMENT },
            budgetPostId = budgetPostId.takeIf { direction == Direction.EXPENSE && kind != Kind.CORRECTION },
            dueDate = dueDate.takeIf { isBill },
            paid = !isBill || paid,
            outsideBudgets = if (direction == Direction.EXPENSE && kind != Kind.CORRECTION) outsideBudgets else emptySet(),
        )
        val stored = book.details[id]
        return Built.Ready(
            transaction to Details(notes.trim(), person.trim(), repeat(book), stored?.series, time, stored?.skipped == true, attachments),
        )
    }

    /** Keeps the schedule already saved, unless the user changed what it depends on. */
    private fun repeat(book: Book): Repeat? {
        if (!kind.repeats || repeatEvery == null) return null
        // A subscription repeats by when it has to be paid, not by when it was entered.
        val day = if (kind == Kind.SUBSCRIPTION) dueDate else date
        val restarted = Repeat.startingOn(day, repeatEvery)
        val saved = book.details[id]?.repeat ?: return restarted
        val before = book.ledger.transactions.first { it.id == id }
        val dayBefore = if (before.kind == Kind.SUBSCRIPTION) before.dueDate else before.date
        val firstMoved = day != dayBefore && dayBefore == saved.start
        val keep = before.kind == kind && saved.every == repeatEvery && !firstMoved && day < saved.next
        return if (keep) saved else restarted
    }

    companion object {
        /** A new transaction, from the source the user used last. */
        fun startingWith(book: Book, today: LocalDate) = TransactionDraft(today, sourceId = book.usualSource())

        fun of(id: Long, book: Book, money: Money): TransactionDraft {
            val transaction = book.ledger.transactions.first { it.id == id }
            val details = book.details[id] ?: Details()
            return TransactionDraft(
                date = transaction.date,
                id = id,
                amount = money.toInput(transaction.amount),
                direction = transaction.direction,
                kind = transaction.kind,
                categoryId = transaction.categoryId,
                sourceId = transaction.sourceId,
                toSourceId = transaction.toSourceId,
                arrived = transaction.arrived?.let(money::toInput).orEmpty(),
                loanId = transaction.loanId,
                budgetPostId = transaction.budgetPostId,
                outsideBudgets = transaction.outsideBudgets,
                dueDate = transaction.dueDate ?: transaction.date,
                paid = transaction.paid && transaction.dueDate != null,
                // An older transaction of a series has no schedule, and saving it must not start one.
                repeatEvery = if (transaction.kind.repeats) details.repeat?.every else RepeatEvery.MONTH,
                person = details.person.orEmpty(),
                notes = details.notes,
                time = details.time,
                attachments = details.attachments,
            )
        }
    }
}
