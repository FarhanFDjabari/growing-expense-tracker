package com.farhanfdjabari.growingexpensetracker.ui.form

import calculation.Direction
import calculation.Kind
import calculation.Transaction
import com.farhanfdjabari.growingexpensetracker.data.Book
import com.farhanfdjabari.growingexpensetracker.data.Details
import com.farhanfdjabari.growingexpensetracker.data.Repeat
import com.farhanfdjabari.growingexpensetracker.data.RepeatEvery
import com.farhanfdjabari.growingexpensetracker.ui.Money
import java.io.Serializable
import java.time.LocalDate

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
    val loanId: Long? = null,
    val budgetPostId: Long? = null,
    val dueDate: LocalDate = date,
    val paid: Boolean = false,
    val repeatEvery: RepeatEvery? = RepeatEvery.MONTH,
    val person: String = "",
    val notes: String = "",
) : Serializable {
    private val isBill get() = kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION

    fun withDirection(new: Direction) = copy(
        direction = new,
        // These kinds only exist in one direction.
        kind = if (new != direction && kind in listOf(Kind.LENT, Kind.BORROWED, Kind.REPAYMENT)) Kind.DEFAULT else kind,
    )

    fun withKind(new: Kind, book: Book) = copy(
        kind = new,
        direction = when (new) {
            Kind.LENT -> Direction.EXPENSE
            Kind.BORROWED -> Direction.INCOME
            Kind.REPAYMENT -> loanId?.let { book.ledger.repaymentDirection(it) } ?: Direction.INCOME
            else -> direction
        },
    )

    /** The loan being repaid decides the direction. */
    fun withLoan(new: Long, book: Book) = copy(loanId = new).withKind(Kind.REPAYMENT, book)

    fun withCategory(new: Long?, book: Book): TransactionDraft {
        val post = book.ledger.budgets.find { it.id == budgetPostId }
        return copy(categoryId = new, budgetPostId = post?.takeIf { it.rule.accepts(new) }?.id)
    }

    /**
     * The fields to show, given the ones a form lists: without those that don't apply now, and with the
     * ones the chosen direction and kind need.
     */
    fun visible(listed: List<Field>): List<Field> {
        val needed = buildList {
            if (direction == Direction.TRANSFER) add(Field.DESTINATION)
            if (isBill) add(Field.DUE_DATE)
            if (kind == Kind.REPEATING) add(Field.REPEAT)
            if (kind == Kind.LENT || kind == Kind.BORROWED) add(Field.PERSON)
            if (kind == Kind.REPAYMENT) add(Field.LOAN)
        }
        val dependent = setOf(Field.DESTINATION, Field.DUE_DATE, Field.REPEAT, Field.PERSON, Field.LOAN)
        return (listed + (needed - listed.toSet())).filter {
            when (it) {
                in dependent -> it in needed
                Field.BUDGET -> direction == Direction.EXPENSE
                else -> true
            }
        }
    }

    fun build(book: Book, money: Money): Built<Pair<Transaction, Details>> {
        val minor = money.parse(amount)?.takeIf { it > 0 }
        val transfer = direction == Direction.TRANSFER
        val missing = buildSet {
            if (minor == null) add(Field.AMOUNT)
            if (sourceId == null) add(Field.SOURCE)
            if (transfer && (toSourceId == null || toSourceId == sourceId)) add(Field.DESTINATION)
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
            categoryId = categoryId,
            toSourceId = toSourceId.takeIf { transfer },
            loanId = loanId.takeIf { kind == Kind.REPAYMENT },
            budgetPostId = budgetPostId.takeIf { direction == Direction.EXPENSE },
            dueDate = dueDate.takeIf { isBill },
            paid = !isBill || paid,
        )
        val stored = book.details[id]
        return Built.Ready(
            transaction to Details(notes.trim(), person.trim(), repeat(book), stored?.series),
        )
    }

    /** Keeps the schedule already saved, unless the user changed what it depends on. */
    private fun repeat(book: Book): Repeat? {
        if (kind != Kind.REPEATING || repeatEvery == null) return null
        val saved = book.details[id]?.repeat ?: return Repeat.startingOn(date, repeatEvery)
        val savedDate = book.ledger.transactions.first { it.id == id }.date
        val firstMoved = date != savedDate && savedDate == saved.start
        val keep = saved.every == repeatEvery && !firstMoved && date < saved.next
        return if (keep) saved else Repeat.startingOn(date, repeatEvery)
    }

    companion object {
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
                loanId = transaction.loanId,
                budgetPostId = transaction.budgetPostId,
                dueDate = transaction.dueDate ?: transaction.date,
                paid = transaction.paid && transaction.dueDate != null,
                // An older transaction of a series has no schedule, and saving it must not start one.
                repeatEvery = if (transaction.kind == Kind.REPEATING) details.repeat?.every else RepeatEvery.MONTH,
                person = details.person.orEmpty(),
                notes = details.notes,
            )
        }
    }
}
