package calculation

import calculation.Refusal.*

/**
 * Every source and transaction, and every number worked out from them. Nothing is stored:
 * balances, totals and budgets are always recomputed from the transactions.
 *
 * A Ledger is always valid. Each change returns a new Ledger or the reason it was refused.
 * The rules are stated and proven in verification/, and LedgerMatchesModelTest compares
 * this class against them.
 *
 * Sums that don't fit in a Long throw ArithmeticException instead of giving a wrong number.
 */
public class Ledger private constructor(
    public val sources: List<Source>,
    public val transactions: List<Transaction>,
) {
    // ---------- Numbers ----------

    public fun balance(sourceId: Long): Long {
        val source = requireNotNull(sources.find { it.id == sourceId }) { "No source $sourceId" }
        return transactions.fold(source.openingBalance) { sum, t -> Math.addExact(sum, t.effectOn(sourceId)) }
    }

    /**
     * Money in all sources, plus what others still owe the user, minus what the user still owes.
     * So lending, borrowing and repaying never change it.
     */
    public fun netWorth(): Long {
        val owed = transactions.sumExact {
            when (it.kind) {
                Kind.LENT -> outstanding(it.id)
                Kind.BORROWED -> -outstanding(it.id)
                else -> 0
            }
        }
        return Math.addExact(sources.sumExact { balance(it.id) }, owed)
    }

    public fun incomeTotal(includeLoans: Boolean = false): Long = total(Direction.INCOME, includeLoans)

    public fun spendingTotal(includeLoans: Boolean = false): Long = total(Direction.EXPENSE, includeLoans)

    public fun budgetSpent(postId: Long, period: BudgetPeriod, includeLoans: Boolean = false): Long =
        transactions
            .filter { it.budgetPostId == postId && it.date in period }
            .sumExact { it.countedAs(Direction.EXPENSE, includeLoans) }

    /** What is still owed on a lent or borrowed transaction. */
    public fun outstanding(loanId: Long): Long {
        val loan = requireNotNull(transactions.find { it.id == loanId && it.isLoan }) { "No loan $loanId" }
        return loan.amount - repaid(loanId)
    }

    private fun total(direction: Direction, includeLoans: Boolean) =
        transactions.sumExact { it.countedAs(direction, includeLoans) }

    private fun repaid(loanId: Long): Long = transactions.filter { it.loanId == loanId }.sumExact { it.amount }

    // ---------- Changes ----------

    public fun addSource(source: Source): Change = when {
        sources.any { it.id == source.id } -> refuse(DUPLICATE_ID)
        source.openingBalance !in -MAX_AMOUNT..MAX_AMOUNT -> refuse(AMOUNT_TOO_LARGE)
        else -> accept(sources = sources + source)
    }

    public fun deleteSource(id: Long): Change = when {
        sources.none { it.id == id } -> refuse(NOT_FOUND)
        transactions.any { it.sourceId == id || it.toSourceId == id } -> refuse(SOURCE_IN_USE)
        else -> accept(sources = sources.filter { it.id != id })
    }

    public fun add(transaction: Transaction): Change {
        if (transactions.any { it.id == transaction.id }) return refuse(DUPLICATE_ID)
        problemWith(transaction, others = transactions)?.let { return refuse(it) }
        return accept(transactions = transactions + transaction)
    }

    /** Replaces the transaction with the same id. */
    public fun update(transaction: Transaction): Change {
        val current = transactions.find { it.id == transaction.id } ?: return refuse(NOT_FOUND)
        problemWith(transaction, others = transactions - current)?.let { return refuse(it) }
        if (hasRepayments(current.id)) {
            if (transaction.kind != current.kind) return refuse(LOAN_HAS_REPAYMENTS)
            if (transaction.amount < repaid(current.id)) return refuse(MORE_THAN_LOAN)
        }
        return accept(transactions = transactions.map { if (it.id == transaction.id) transaction else it })
    }

    public fun delete(transactionId: Long): Change = when {
        transactions.none { it.id == transactionId } -> refuse(NOT_FOUND)
        hasRepayments(transactionId) -> refuse(LOAN_HAS_REPAYMENTS)
        else -> accept(transactions = transactions.filter { it.id != transactionId })
    }

    private fun hasRepayments(id: Long) = transactions.any { it.loanId == id }

    private fun problemWith(t: Transaction, others: List<Transaction>): Refusal? {
        if (!t.fieldsFit()) return INVALID_FIELDS
        if (t.amount > MAX_AMOUNT) return AMOUNT_TOO_LARGE
        if (listOfNotNull(t.sourceId, t.toSourceId).any { id -> sources.none { it.id == id } }) return UNKNOWN_SOURCE
        if (t.loanId != null) {
            val loan = others.find { it.id == t.loanId } ?: return INVALID_LOAN_LINK
            val comesBackAs = when (loan.kind) {
                Kind.LENT -> Direction.INCOME
                Kind.BORROWED -> Direction.EXPENSE
                else -> return INVALID_LOAN_LINK
            }
            if (t.direction != comesBackAs) return INVALID_LOAN_LINK
            val alreadyRepaid = others.filter { it.loanId == loan.id }.sumExact { it.amount }
            if (alreadyRepaid + t.amount > loan.amount) return MORE_THAN_LOAN
        }
        return null
    }

    private fun accept(
        sources: List<Source> = this.sources,
        transactions: List<Transaction> = this.transactions,
    ) = Change.Accepted(Ledger(sources, transactions))

    private fun refuse(reason: Refusal) = Change.Refused(reason)

    public companion object {
        /**
         * Largest single amount, in minor units. This is a limit of the app, not of the proven
         * rules. It leaves room for thousands of maximum-size transactions before a sum overflows.
         */
        public const val MAX_AMOUNT: Long = 1_000_000_000_000_000

        public val EMPTY: Ledger = Ledger(emptyList(), emptyList())

        /** Builds a ledger from storage, checking every rule. Transactions can be in any order. */
        public fun load(sources: List<Source>, transactions: List<Transaction>): Change {
            var ledger = EMPTY
            // Loans go first so that their repayments can find them.
            val steps = sources.map { s -> { l: Ledger -> l.addSource(s) } } +
                transactions.sortedBy { it.loanId != null }.map { t -> { l: Ledger -> l.add(t) } }
            for (step in steps) {
                when (val change = step(ledger)) {
                    is Change.Accepted -> ledger = change.ledger
                    is Change.Refused -> return change
                }
            }
            return Change.Accepted(Ledger(sources.toList(), transactions.toList()))
        }
    }
}

private fun Transaction.fieldsFit(): Boolean =
    amount > 0 &&
        (paid || kind == Kind.UPCOMING) &&
        (direction == Direction.TRANSFER) == (toSourceId != null) &&
        toSourceId != sourceId &&
        (kind == Kind.REPAYMENT) == (loanId != null) &&
        (budgetPostId == null || direction == Direction.EXPENSE) &&
        when (kind) {
            Kind.LENT -> direction == Direction.EXPENSE
            Kind.BORROWED -> direction == Direction.INCOME
            Kind.REPAYMENT -> direction != Direction.TRANSFER
            else -> true
        }

private fun Transaction.effectOn(id: Long): Long = when {
    !paid -> 0
    direction == Direction.INCOME && sourceId == id -> amount
    direction != Direction.INCOME && sourceId == id -> -amount
    toSourceId == id -> amount
    else -> 0
}

private fun Transaction.countedAs(wanted: Direction, includeLoans: Boolean): Long =
    if (paid && direction == wanted && (includeLoans || !isLoanRelated)) amount else 0

private inline fun <T> Iterable<T>.sumExact(value: (T) -> Long): Long =
    fold(0L) { sum, item -> Math.addExact(sum, value(item)) }
