package calculation

import java.time.LocalDate

public enum class Direction { INCOME, EXPENSE, TRANSFER }

public enum class Kind {
    DEFAULT, UPCOMING, SUBSCRIPTION, REPEATING, LENT, BORROWED, REPAYMENT,
    /** Makes the balance of a source right, up or down. It is neither income nor spending. */
    CORRECTION,
}

/** Where money is kept: a bank account, cash, a wallet. */
public data class Source(
    val id: Long,
    val openingBalance: Long,
    /** Of everything in this source. Any text works, the Ledger only compares it. */
    val currency: String = "",
)

/** All amounts are whole numbers in minor units (cents), in the currency of [sourceId]. */
public data class Transaction(
    val id: Long,
    val amount: Long,
    val direction: Direction,
    /** Where money leaves (expense, transfer) or arrives (income). */
    val sourceId: Long,
    val date: LocalDate,
    val kind: Kind = Kind.DEFAULT,
    /** Null means Uncategorized. */
    val categoryId: Long? = null,
    /** Transfers only. */
    val toSourceId: Long? = null,
    /** Transfers to a source in another currency only, and required for them: what arrived there. */
    val arrived: Long? = null,
    /** Repayments only: the lent or borrowed transaction being repaid. */
    val loanId: Long? = null,
    /** Expenses only. Null means unassigned. */
    val budgetPostId: Long? = null,
    /** Bills only (upcoming and subscription), and required for them. */
    val dueDate: LocalDate? = null,
    /** Only a bill can be unpaid. Unpaid bills change no number. */
    val paid: Boolean = true,
    /** The budget posts that don't count it, although they otherwise would. */
    val outsideBudgets: Set<Long> = emptySet(),
) {
    public fun isOverdue(today: LocalDate): Boolean = !paid && dueDate != null && dueDate < today

    internal val isBill: Boolean get() = kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION
    internal val isLoan: Boolean get() = kind == Kind.LENT || kind == Kind.BORROWED
    internal val isLoanRelated: Boolean get() = isLoan || kind == Kind.REPAYMENT
}

public enum class Refusal {
    DUPLICATE_ID,
    NOT_FOUND,
    /** Fields that don't fit together, e.g. a transfer with no destination or an amount of 0. */
    INVALID_FIELDS,
    AMOUNT_TOO_LARGE,
    UNKNOWN_SOURCE,
    UNKNOWN_CATEGORY,
    UNKNOWN_BUDGET,
    /** An expense is assigned to a budget post that counts by category on its own. */
    BUDGET_NOT_CHOSEN,
    /** The repaid loan is missing, is not a loan, or runs the wrong way. */
    INVALID_LOAN_LINK,
    /** Repayments would add up to more than the loan. */
    MORE_THAN_LOAN,
    /** A loan with repayments can't be deleted or turned into something else. */
    LOAN_HAS_REPAYMENTS,
    /** What belongs together is in different currencies, such as a loan and its repayment. */
    CURRENCY_MISMATCH,
    SOURCE_IN_USE,
    CATEGORY_IN_USE,
    BUDGET_IN_USE,
}

public sealed interface Change {
    public data class Accepted(val ledger: Ledger) : Change
    public data class Refused(val reason: Refusal) : Change
}
