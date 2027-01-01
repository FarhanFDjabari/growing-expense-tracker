package calculation

import calculation.Refusal.*
import java.time.LocalDate

/**
 * Every source, category, budget post and transaction, and every number worked out from them. Nothing is stored:
 * balances, totals and budgets are always recomputed from the transactions.
 *
 * A Ledger is always valid. Each change returns a new Ledger or the reason it was refused.
 * The rules are stated and proven in verification/, and LedgerMatchesModelTest compares
 * this class against them.
 *
 * Amounts in different currencies are never added up: with several of them, sums only exist in each [byCurrency].
 *
 * Sums that don't fit in a Long throw ArithmeticException instead of giving a wrong number.
 */
public class Ledger private constructor(
    public val sources: List<Source>,
    /** Only the ids; names are not needed for calculations. */
    public val categories: List<Long>,
    public val budgets: List<BudgetPost>,
    public val transactions: List<Transaction>,
) {
    // ---------- Currencies ----------

    private val currencyOf: Map<Long, String> = sources.associate { it.id to it.currency }

    /**
     * What is in each currency, as a valid ledger of its own. Money that was exchanged leaves or arrives there like a
     * correction, because it is neither income nor spending. With a single currency, that is this whole ledger.
     */
    public val byCurrency: Map<String, Ledger> by lazy {
        val all = currencyOf.values.distinct()
        all.associateWith { if (all.size == 1) this else onlyIn(it) }
    }

    private fun onlyIn(currency: String) = Ledger(
        sources.filter { it.currency == currency }, categories, budgets, transactions.mapNotNull { it.seenIn(currency) },
    )

    private fun Transaction.seenIn(currency: String): Transaction? = when {
        !crosses() -> takeIf { currencyOf[sourceId] == currency }
        !paid -> null
        currencyOf[sourceId] == currency ->
            copy(direction = Direction.EXPENSE, kind = Kind.CORRECTION, toSourceId = null, arrived = null, dueDate = null)
        currencyOf[toSourceId] == currency -> copy(
            amount = arrived!!, direction = Direction.INCOME, kind = Kind.CORRECTION, sourceId = toSourceId!!,
            toSourceId = null, arrived = null, dueDate = null,
        )
        else -> null
    }

    private fun Transaction.crosses() = toSourceId != null && currencyOf[sourceId] != currencyOf[toSourceId]

    private fun oneCurrency() = check(byCurrency.size <= 1) { "Amounts in different currencies can't be added up" }

    // ---------- Numbers ----------

    public fun balance(sourceId: Long): Long {
        val source = requireNotNull(sources.find { it.id == sourceId }) { "No source $sourceId" }
        return transactions.fold(source.openingBalance) { sum, t -> Math.addExact(sum, t.effectOn(sourceId)) }
    }

    /** The balance at the end of [date], for a chart. */
    public fun balanceOn(sourceId: Long, date: LocalDate): Long {
        val source = requireNotNull(sources.find { it.id == sourceId }) { "No source $sourceId" }
        return transactions.filter { it.date <= date }.fold(source.openingBalance) { sum, t -> Math.addExact(sum, t.effectOn(sourceId)) }
    }

    /**
     * Money in all sources, plus what others still owe the user, minus what the user still owes.
     * So lending, borrowing and repaying never change it.
     */
    public fun netWorth(): Long {
        oneCurrency()
        val owed = transactions.sumExact {
            when (it.kind) {
                Kind.LENT -> outstanding(it.id)
                Kind.BORROWED -> -outstanding(it.id)
                else -> 0
            }
        }
        return Math.addExact(sources.sumExact { balance(it.id) }, owed)
    }

    /** Net worth at the end of [date], for the chart. */
    public fun netWorthOn(date: LocalDate): Long {
        oneCurrency()
        val opening = sources.sumExact { it.openingBalance }
        val change = transactions.filter { it.date <= date }.sumExact {
            it.countedAs(Direction.INCOME, false) - it.countedAs(Direction.EXPENSE, false) + it.correction()
        }
        return Math.addExact(opening, change)
    }

    /** Income or spending in [range], or over all time. Transfers are neither, so they give 0. */
    public fun total(direction: Direction, range: DateRange? = null, includeLoans: Boolean = false): Long {
        oneCurrency()
        return dated(range).sumExact { it.inTotal(direction, includeLoans) }
    }

    /** Whether [total] counts this transaction as income or spending. */
    public fun counts(transaction: Transaction, includeLoans: Boolean = false): Boolean =
        transaction.inTotal(transaction.direction, includeLoans) != 0L

    /** Income or spending per category. The null key is Uncategorized. Adds up to [total]. */
    public fun totalByCategory(
        direction: Direction,
        range: DateRange? = null,
        includeLoans: Boolean = false,
    ): Map<Long?, Long> {
        oneCurrency()
        return grouped(direction, range, includeLoans) { it.categoryId }
    }

    /** Everything in [period] that the post takes, also what was recorded before the post was made. [period] normally comes from [BudgetPost.periodOn]. */
    public fun budgetSpent(postId: Long, period: DateRange, includeLoans: Boolean = false): Long {
        oneCurrency()
        val post = budgets.find { it.id == postId } ?: return 0
        return dated(period).filter(post::takes).sumExact { it.countedAs(Direction.EXPENSE, includeLoans) }
    }

    /** What is still owed on a lent or borrowed transaction. */
    public fun outstanding(loanId: Long): Long {
        val loan = requireNotNull(transactions.find { it.id == loanId && it.isLoan }) { "No loan $loanId" }
        return loan.amount - repaid(loanId)
    }

    /**
     * What was still owed at the end of [date]. Like [balanceOn], it only knows dates: a repayment dated before its loan
     * counts before it, so the numbers of a day always add up to [netWorthOn].
     */
    public fun outstandingOn(loanId: Long, date: LocalDate): Long {
        val loan = requireNotNull(transactions.find { it.id == loanId && it.isLoan }) { "No loan $loanId" }
        return (if (loan.date <= date) loan.amount else 0) - transactions.filter { it.loanId == loanId && it.date <= date }.sumExact { it.amount }
    }

    /** What [transaction] adds to or takes from the balance of a source. */
    public fun effect(transaction: Transaction, sourceId: Long): Long = transaction.effectOn(sourceId)

    /** The direction a repayment of this loan must have. */
    public fun repaymentDirection(loanId: Long): Direction? =
        transactions.find { it.id == loanId }?.repaidAs()

    private fun dated(range: DateRange?) = if (range == null) transactions else transactions.filter { it.date in range }

    private fun grouped(
        direction: Direction,
        range: DateRange?,
        includeLoans: Boolean,
        key: (Transaction) -> Long?,
    ): Map<Long?, Long> = dated(range)
        .filter { it.inTotal(direction, includeLoans) != 0L }
        .groupBy(key)
        .mapValues { (_, group) -> group.sumExact { it.amount } }

    private fun repaid(loanId: Long): Long = transactions.filter { it.loanId == loanId }.sumExact { it.amount }

    // ---------- Changes ----------

    public fun addSource(source: Source): Change = when {
        sources.any { it.id == source.id } -> refuse(DUPLICATE_ID)
        source.openingBalance !in -MAX_AMOUNT..MAX_AMOUNT -> refuse(AMOUNT_TOO_LARGE)
        else -> accept(sources = sources + source)
    }

    /** Replaces the source with the same id. */
    public fun updateSource(source: Source): Change = when {
        sources.none { it.id == source.id } -> refuse(NOT_FOUND)
        source.openingBalance !in -MAX_AMOUNT..MAX_AMOUNT -> refuse(AMOUNT_TOO_LARGE)
        else -> withSources(sources.map { if (it.id == source.id) source else it })
    }

    /** The amounts stay as they are, so a changed currency only corrects what they are in. */
    private fun withSources(sources: List<Source>): Change {
        val changed = accept(sources = sources)
        val fits = currencyOf == changed.ledger.currencyOf || transactions.all { changed.ledger.currenciesFit(it, transactions) }
        return if (fits) changed else refuse(CURRENCY_MISMATCH)
    }

    public fun deleteSource(id: Long): Change = when {
        sources.none { it.id == id } -> refuse(NOT_FOUND)
        transactions.any { it.sourceId == id || it.toSourceId == id } -> refuse(SOURCE_IN_USE)
        else -> accept(sources = sources.filter { it.id != id })
    }

    public fun addCategory(id: Long): Change =
        if (id in categories) refuse(DUPLICATE_ID) else accept(categories = categories + id)

    public fun deleteCategory(id: Long): Change = when {
        id !in categories -> refuse(NOT_FOUND)
        transactions.any { it.categoryId == id } || budgets.any { id in it.rule.mentioned } -> refuse(CATEGORY_IN_USE)
        else -> accept(categories = categories - id)
    }

    public fun addBudget(post: BudgetPost): Change {
        if (budgets.any { it.id == post.id }) return refuse(DUPLICATE_ID)
        problemWith(post)?.let { return refuse(it) }
        return accept(budgets = budgets + post)
    }

    /** Replaces the post with the same id. While expenses are chosen for it, it has to go on counting chosen ones. */
    public fun updateBudget(post: BudgetPost): Change {
        if (budgets.none { it.id == post.id }) return refuse(NOT_FOUND)
        problemWith(post)?.let { return refuse(it) }
        if (post.rule != CategoryRule.Chosen && transactions.any { it.budgetPostId == post.id }) return refuse(BUDGET_NOT_CHOSEN)
        return accept(budgets = budgets.map { if (it.id == post.id) post else it })
    }

    public fun deleteBudget(id: Long): Change = when {
        budgets.none { it.id == id } -> refuse(NOT_FOUND)
        transactions.any { it.budgetPostId == id } -> refuse(BUDGET_IN_USE)
        else -> accept(budgets = budgets.filter { it.id != id })
    }

    private fun problemWith(post: BudgetPost): Refusal? = when {
        post.limit <= 0 || (post.end != null && post.end < post.start) ||
            (post.cycle == BudgetCycle.ONCE && post.end == null) -> INVALID_FIELDS
        post.limit > MAX_AMOUNT -> AMOUNT_TOO_LARGE
        !categories.containsAll(post.rule.mentioned) -> UNKNOWN_CATEGORY
        else -> null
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
            // Its repayments are all in the currency it had.
            if (currencyOf[transaction.sourceId] != currencyOf[current.sourceId]) return refuse(CURRENCY_MISMATCH)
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
        if (maxOf(t.amount, t.arrived ?: 0) > MAX_AMOUNT) return AMOUNT_TOO_LARGE
        if (listOfNotNull(t.sourceId, t.toSourceId).any { id -> sources.none { it.id == id } }) return UNKNOWN_SOURCE
        if (t.categoryId != null && t.categoryId !in categories) return UNKNOWN_CATEGORY
        if (t.budgetPostId != null) {
            val post = budgets.find { it.id == t.budgetPostId } ?: return UNKNOWN_BUDGET
            if (post.rule != CategoryRule.Chosen) return BUDGET_NOT_CHOSEN
        }
        if (t.loanId != null) {
            val loan = others.find { it.id == t.loanId } ?: return INVALID_LOAN_LINK
            if (t.direction != loan.repaidAs()) return INVALID_LOAN_LINK
            val alreadyRepaid = others.filter { it.loanId == loan.id }.sumExact { it.amount }
            if (alreadyRepaid + t.amount > loan.amount) return MORE_THAN_LOAN
        }
        return if (currenciesFit(t, others)) null else CURRENCY_MISMATCH
    }

    private fun currenciesFit(t: Transaction, others: List<Transaction>): Boolean =
        t.crosses() == (t.arrived != null) &&
            (t.loanId == null || currencyOf[others.find { it.id == t.loanId }?.sourceId] == currencyOf[t.sourceId])

    private fun accept(
        sources: List<Source> = this.sources,
        categories: List<Long> = this.categories,
        budgets: List<BudgetPost> = this.budgets,
        transactions: List<Transaction> = this.transactions,
    ) = Change.Accepted(Ledger(sources, categories, budgets, transactions))

    private fun refuse(reason: Refusal) = Change.Refused(reason)

    public companion object {
        /**
         * Largest single amount, in minor units. This is a limit of the app, not of the proven
         * rules. It leaves room for thousands of maximum-size transactions before a sum overflows.
         */
        public const val MAX_AMOUNT: Long = 1_000_000_000_000_000

        public val EMPTY: Ledger = Ledger(emptyList(), emptyList(), emptyList(), emptyList())

        /** Builds a ledger from storage, checking every rule. Transactions can be in any order. */
        public fun load(
            sources: List<Source>,
            categories: List<Long>,
            budgets: List<BudgetPost>,
            transactions: List<Transaction>,
        ): Change {
            var ledger = EMPTY
            val steps = sources.map { s -> { l: Ledger -> l.addSource(s) } } +
                categories.map { c -> { l: Ledger -> l.addCategory(c) } } +
                budgets.map { b -> { l: Ledger -> l.addBudget(b) } }
            for (step in steps) {
                when (val change = step(ledger)) {
                    is Change.Accepted -> ledger = change.ledger
                    is Change.Refused -> return change
                }
            }
            // The same checks as add, but a new Ledger for each one would make a long history slow.
            val ids = HashSet<Long>()
            val checked = ArrayList<Transaction>(transactions.size)
            // Loans go first so that their repayments can find them.
            for (transaction in transactions.sortedBy { it.loanId != null }) {
                if (!ids.add(transaction.id)) return Change.Refused(DUPLICATE_ID)
                ledger.problemWith(transaction, others = checked)?.let { return Change.Refused(it) }
                checked += transaction
            }
            return Change.Accepted(Ledger(sources.toList(), categories.toList(), budgets.toList(), transactions.toList()))
        }
    }
}

private fun Transaction.fieldsFit(): Boolean =
    amount > 0 &&
        (arrived == null || (arrived > 0 && toSourceId != null)) &&
        (paid || isBill) &&
        isBill == (dueDate != null) &&
        (direction == Direction.TRANSFER) == (toSourceId != null) &&
        toSourceId != sourceId &&
        (kind == Kind.REPAYMENT) == (loanId != null) &&
        (budgetPostId == null || direction == Direction.EXPENSE) &&
        when (kind) {
            Kind.LENT -> direction == Direction.EXPENSE
            Kind.BORROWED -> direction == Direction.INCOME
            Kind.REPAYMENT -> direction != Direction.TRANSFER
            Kind.CORRECTION -> direction != Direction.TRANSFER && budgetPostId == null
            else -> true
        }

private fun Transaction.effectOn(id: Long): Long = when {
    !paid -> 0
    direction == Direction.INCOME && sourceId == id -> amount
    direction != Direction.INCOME && sourceId == id -> -amount
    toSourceId == id -> arrived ?: amount
    else -> 0
}

private fun Transaction.repaidAs(): Direction? = when (kind) {
    Kind.LENT -> Direction.INCOME
    Kind.BORROWED -> Direction.EXPENSE
    else -> null
}

// A transfer is neither income nor spending.
private fun Transaction.inTotal(wanted: Direction, includeLoans: Boolean): Long =
    if (wanted == Direction.TRANSFER) 0 else countedAs(wanted, includeLoans)

private fun Transaction.countedAs(wanted: Direction, includeLoans: Boolean): Long =
    if (paid && direction == wanted && kind != Kind.CORRECTION && (includeLoans || !isLoanRelated)) amount else 0

private fun Transaction.correction(): Long = when {
    !paid || kind != Kind.CORRECTION -> 0
    direction == Direction.INCOME -> amount
    else -> -amount
}

private inline fun <T> Iterable<T>.sumExact(value: (T) -> Long): Long =
    fold(0L) { sum, item -> Math.addExact(sum, value(item)) }
