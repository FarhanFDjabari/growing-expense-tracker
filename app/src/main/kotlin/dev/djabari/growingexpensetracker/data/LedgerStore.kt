package dev.djabari.growingexpensetracker.data

import androidx.room3.withWriteTransaction
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Refusal
import calculation.Source
import calculation.Transaction
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface SaveResult {
    /** [id] is the saved item, or the deleted one. */
    data class Saved(val id: Long) : SaveResult
    data class Refused(val reason: Refusal) : SaveResult
}

/**
 * The only way to read or change stored data. Every change goes through [Ledger], and is saved only
 * if the Ledger accepts it. A change made of several steps is saved completely or not at all.
 *
 * Ids are chosen by the database and never used again after a delete, so a saved layout can't end up
 * pointing at a different item. Functions that add something ignore the id they are given.
 */
class LedgerStore(private val database: AppDatabase) {
    private val dao = database.ledgerDao()
    private val oneAtATime = Mutex()
    private val current = MutableStateFlow<Book?>(null)

    /** Null until [load] has finished. */
    val book: StateFlow<Book?> = current.asStateFlow()

    suspend fun load() {
        oneAtATime.withLock { loaded() }
    }

    // ---------- Settings ----------

    /** [decimals] is what the phone says about the currency. Works once. Returns false, and changes nothing, if a currency was already chosen. */
    suspend fun chooseCurrency(code: String, decimals: Int): Boolean = settings { current ->
        if (current != null) return@settings null
        Settings(code, maxOf(decimals, Settings.LEAST_DECIMALS)).also { dao.insert(it.toRow()) }
    }.also { chosen ->
        // Only for a source from before the first version that asked for a currency.
        if (chosen && currencyMissing()) replaceCurrency(code)
    }

    private fun currencyMissing() = book.value?.ledger?.run { sources.any { it.currency.isEmpty() } || budgets.any { it.currency.isEmpty() } } == true

    private suspend fun replaceCurrency(code: String) = withContext(NonCancellable + Dispatchers.Default) {
        oneAtATime.withLock {
            database.withWriteTransaction {
                dao.nameSourceCurrency(code)
                dao.nameBudgetCurrency(code)
            }
            current.value = readBook()
        }
    }

    /**
     * Adds everything up in [code] from now on. What was recorded stays as it is, and so do the currencies of sources and
     * budgets. Returns false if no currency was chosen yet.
     */
    suspend fun showIn(code: String): Boolean = settings { current ->
        current?.copy(currency = code)?.also { dao.update(it.toRow()) }
    }

    /** Returns false if no currency was chosen yet. */
    suspend fun setCountLoansInTotals(count: Boolean): Boolean = settings { current ->
        current?.copy(countLoansInTotals = count)?.also { dao.update(it.toRow()) }
    }

    /**
     * Stores every amount with [decimals] from now on. Nothing is ever rounded: returns false, and changes nothing, if
     * an amount needs more decimals than that or would become too large.
     */
    suspend fun setDecimals(decimals: Int): Boolean = withContext(NonCancellable + Dispatchers.Default) {
        oneAtATime.withLock {
            val book = loaded()
            val settings = book.settings ?: return@withLock false
            if (decimals == settings.decimals) return@withLock true
            val up = BigDecimal.TEN.pow((decimals - settings.decimals).coerceAtLeast(0)).toLong()
            val down = BigDecimal.TEN.pow((settings.decimals - decimals).coerceAtLeast(0)).toLong()
            val amounts = book.ledger.run { sources.map { it.openingBalance } + budgets.map { it.limit } + transactions.flatMap { listOfNotNull(it.amount, it.arrived) } }
            if (amounts.any { it % down != 0L || abs(it) > Ledger.MAX_AMOUNT / up }) return@withLock false
            database.withWriteTransaction {
                dao.scaleSources(up, down)
                dao.scaleBudgetPosts(up, down)
                dao.scaleTransactions(up, down)
                dao.update(settings.copy(decimals = decimals).toRow())
            }
            current.value = readBook()
            true
        }
    }

    // Settings aren't money, so the Ledger has nothing to check.
    private suspend fun settings(change: suspend (Settings?) -> Settings?): Boolean = withContext(NonCancellable) {
        oneAtATime.withLock {
            val book = loaded()
            val changed = change(book.settings)
            if (changed != null) current.value = book.copy(settings = changed)
            changed != null
        }
    }

    // ---------- Exchange rates ----------

    /** Replaces the table. The user's own rates stay. */
    suspend fun saveRates(perDollar: Map<String, BigDecimal>, date: LocalDate) = rates { it.copy(perDollar = perDollar, date = date) }

    /** 1 [from] is [rate] [to] from now on, whatever the table says. Without a [rate], the table counts again. */
    suspend fun setOwnRate(from: String, to: String, rate: BigDecimal?) = rates { old ->
        val others = old.own.filter { setOf(it.from, it.to) != setOf(from, to) }
        old.copy(own = if (rate == null) others else others + OwnRate(from, to, rate))
    }

    private suspend fun rates(change: (Rates) -> Rates) = withContext(NonCancellable + Dispatchers.Default) {
        oneAtATime.withLock {
            val book = loaded()
            val changed = change(book.rates)
            if (changed == book.rates) return@withLock
            database.withWriteTransaction { save(changed) }
            current.value = book.copy(rates = changed)
        }
    }

    private suspend fun save(rates: Rates) {
        dao.deleteRates()
        dao.deleteOwnRates()
        dao.insertRates(rates.perDollar.map { (code, rate) -> RateRow(code, rate.toPlainString(), rates.date ?: Rates.LONG_AGO) })
        dao.insertOwnRates(rates.own.map { OwnRateRow(it.from, it.to, it.rate.toPlainString()) })
    }

    // ---------- Import ----------

    /**
     * Replaces everything with [new], whose ledger can only exist if every rule holds. [also] runs in the same
     * database transaction, so the data and what belongs to it are replaced together or not at all.
     *
     * The newer table of exchange rates stays, wherever it comes from. The user's own rates are data like the rest.
     */
    suspend fun replaceEverything(new: Book, also: suspend () -> Unit) = withContext(NonCancellable + Dispatchers.Default) {
        oneAtATime.withLock {
            val rates = loaded().rates.let { old ->
                val table = if ((new.rates.date ?: LocalDate.MIN) > (old.date ?: LocalDate.MIN)) new.rates else old
                table.copy(own = new.rates.own)
            }
            database.withWriteTransaction {
                save(rates)
                dao.deleteSettings()
                dao.deleteTransactions()
                dao.deleteBudgetPostCategories()
                dao.deleteBudgetPosts()
                dao.deleteCategories()
                dao.deleteSources()
                new.settings?.let { dao.insert(it.toRow()) }
                new.ledger.sources.forEach { dao.insert(SourceRow(it.id, new.sourceNames.getValue(it.id), it.openingBalance, it.currency)) }
                new.ledger.categories.forEach { dao.insert(CategoryRow(it, new.categoryNames.getValue(it))) }
                new.ledger.budgets.forEach { post ->
                    dao.insert(post.toRow(new.budgetPostNames.getValue(post.id)))
                    dao.insert(post.rule.mentioned.map { BudgetPostCategoryRow(post.id, it) })
                }
                dao.insertTransactions(new.ledger.transactions.map { it.toRow(new.details[it.id] ?: Details()) })
                also()
            }
            // Read back, so what is shown is what was really saved.
            current.value = readBook()
        }
    }

    // ---------- Sources ----------

    /** In the main currency, unless there is another one. */
    suspend fun addSource(name: String, openingBalance: Long = 0, currency: String? = null): SaveResult = change {
        val own = currency ?: book.main
        val id = dao.insert(SourceRow(0, name, openingBalance, own))
        apply(ledger.addSource(Source(id, openingBalance, own)))
        book = book.copy(sourceNames = book.sourceNames + (id to name))
        id
    }

    /** Another [currency] only corrects what the amounts are in. None of them changes. */
    suspend fun updateSource(id: Long, name: String, openingBalance: Long, currency: String? = null): SaveResult = change {
        val own = currency ?: book.currencyOf(id)
        apply(ledger.updateSource(Source(id, openingBalance, own)))
        dao.update(SourceRow(id, name, openingBalance, own))
        book = book.copy(sourceNames = book.sourceNames + (id to name))
        id
    }

    /** Budgets that counted it count one less. If it was their only one, they count nothing any more, instead of suddenly everything. */
    suspend fun deleteSource(id: Long): SaveResult = change {
        replaceInBudgets(id, null)
        apply(ledger.deleteSource(id))
        dao.deleteSource(id)
        book = book.copy(sourceNames = book.sourceNames - id)
        id
    }

    /**
     * Moves everything of [from] into [into] and deletes [from], so [into] then has what was in both. Transfers between
     * them are deleted, because they would go from a source to itself.
     */
    suspend fun mergeSource(from: Long, into: Long): SaveResult = change {
        val moving = ledger.sources.find { it.id == from } ?: throw RefusedException(Refusal.NOT_FOUND)
        val target = ledger.sources.find { it.id == into && it.id != from } ?: throw RefusedException(Refusal.NOT_FOUND)
        if (moving.currency != target.currency) throw RefusedException(Refusal.CURRENCY_MISMATCH)
        val both = target.copy(openingBalance = Math.addExact(moving.openingBalance, target.openingBalance))
        fun Long.moved() = if (this == from) into else this
        val moved = ledger.transactions.map { it.copy(sourceId = it.sourceId.moved(), toSourceId = it.toSourceId?.moved()) }
        val (pointless, kept) = moved.partition { it.sourceId == it.toSourceId }
        val changed = kept.toSet() - ledger.transactions.toSet()
        val sources = ledger.sources.filter { it.id != from }.map { if (it.id == into) both else it }
        // All at once, because checking them one by one would take long with a long history.
        replaceInBudgets(from, into)
        apply(Ledger.load(sources, ledger.categories, ledger.budgets, kept))
        changed.forEach { dao.update(it.toRow(book.details[it.id] ?: Details())) }
        pointless.forEach { dao.deleteTransaction(it.id) }
        dao.update(SourceRow(into, book.sourceNames.getValue(into), both.openingBalance, both.currency))
        dao.deleteSource(from)
        book = book.copy(sourceNames = book.sourceNames - from, details = book.details - pointless.map { it.id }.toSet())
        into
    }

    private suspend fun Edit.replaceInBudgets(from: Long, into: Long?) = ledger.budgets.filter { from in it.sourceIds.orEmpty() }.forEach {
        val post = it.copy(sourceIds = it.sourceIds.orEmpty() - from + setOfNotNull(into))
        apply(ledger.updateBudget(post))
        dao.update(post.toRow(book.budgetPostNames.getValue(post.id)))
    }

    /** Records the difference to what is really in the source, if there is one. */
    suspend fun correctBalance(source: Long, actual: Long, today: LocalDate): SaveResult {
        val difference = actual - (book.value ?: return SaveResult.Refused(Refusal.NOT_FOUND)).ledger.balance(source)
        if (difference == 0L) return SaveResult.Saved(source)
        val direction = if (difference > 0) Direction.INCOME else Direction.EXPENSE
        return addTransaction(Transaction(0, abs(difference), direction, source, today, Kind.CORRECTION))
    }

    // ---------- Categories ----------

    suspend fun addCategory(name: String): SaveResult = change {
        val id = dao.insert(CategoryRow(0, name))
        apply(ledger.addCategory(id))
        book = book.copy(categoryNames = book.categoryNames + (id to name))
        id
    }

    suspend fun renameCategory(id: Long, name: String): SaveResult = change {
        // The ledger doesn't know names, so there is only the id to check.
        if (id !in ledger.categories) throw RefusedException(Refusal.NOT_FOUND)
        dao.update(CategoryRow(id, name))
        book = book.copy(categoryNames = book.categoryNames + (id to name))
        id
    }

    /**
     * With [moveTransactions], transactions in this category become Uncategorized first. Without it,
     * a category in use is refused. A category named in a budget post's rule is always refused.
     */
    suspend fun deleteCategory(id: Long, moveTransactions: Boolean = false): SaveResult = change {
        if (moveTransactions) {
            ledger.transactions.filter { it.categoryId == id }.forEach { save(it.copy(categoryId = null)) }
        }
        apply(ledger.deleteCategory(id))
        dao.deleteCategory(id)
        book = book.copy(categoryNames = book.categoryNames - id)
        id
    }

    // ---------- Budget posts ----------

    /** In the main currency, unless it has another one. */
    suspend fun addBudgetPost(name: String, new: BudgetPost): SaveResult = change {
        val post = if (new.currency.isEmpty()) new.copy(currency = book.main) else new
        val id = dao.insert(post.toRow(name).copy(id = 0))
        dao.insert(post.rule.mentioned.map { BudgetPostCategoryRow(id, it) })
        apply(ledger.addBudget(post.copy(id = id)))
        book = book.copy(budgetPostNames = book.budgetPostNames + (id to name))
        id
    }

    /** If the post now counts by category, no expense stays assigned to it. */
    suspend fun updateBudgetPost(name: String, post: BudgetPost): SaveResult = change {
        if (post.rule != CategoryRule.Chosen) unassign(post.id)
        apply(ledger.updateBudget(post))
        dao.update(post.toRow(name))
        dao.deleteBudgetPostCategories(post.id)
        dao.insert(post.rule.mentioned.map { BudgetPostCategoryRow(post.id, it) })
        book = book.copy(budgetPostNames = book.budgetPostNames + (post.id to name))
        post.id
    }

    /**
     * With [moveTransactions], expenses assigned to this post become unassigned first. Without it,
     * a post in use is refused.
     */
    suspend fun deleteBudgetPost(id: Long, moveTransactions: Boolean = false): SaveResult = change {
        if (moveTransactions) unassign(id)
        ledger.transactions.filter { id in it.outsideBudgets }.forEach { save(it.copy(outsideBudgets = it.outsideBudgets - id)) }
        apply(ledger.deleteBudget(id))
        dao.deleteBudgetPost(id)
        dao.deleteBudgetPostCategories(id)
        book = book.copy(budgetPostNames = book.budgetPostNames - id)
        id
    }

    private suspend fun Edit.unassign(post: Long) =
        ledger.transactions.filter { it.budgetPostId == post }.forEach { save(it.copy(budgetPostId = null)) }

    // ---------- Transactions ----------

    suspend fun addTransaction(transaction: Transaction, details: Details = Details()): SaveResult =
        change { add(transaction, details).also { renewIfPaid(it) } }

    suspend fun updateTransaction(transaction: Transaction, details: Details): SaveResult = change {
        save(transaction, details)
        renewIfPaid(transaction.id)
        transaction.id
    }

    /**
     * Marks a bill as paid. Its date becomes [today], so it counts in the month and budget period it was paid in.
     * Paying a subscription also adds its next bill.
     */
    suspend fun payBill(id: Long, today: LocalDate, time: LocalTime = timeNow()): SaveResult = change {
        val bill = ledger.transactions.find { it.id == id } ?: throw RefusedException(Refusal.NOT_FOUND)
        save(bill.copy(paid = true, date = today), (book.details[id] ?: Details()).copy(time = time))
        renewIfPaid(id)
        id
    }

    /**
     * Leaves out what is due on [date]. It stays in the history as a skipped bill, which counts nowhere, and the series of
     * [id] goes on after that. Refused if that isn't what comes next any more, so asking twice doesn't skip two.
     */
    suspend fun skip(id: Long, date: LocalDate): SaveResult = change {
        if (book.skip(id)?.date != date) throw RefusedException(Refusal.NOT_FOUND)
        val transaction = ledger.transactions.first { it.id == id }
        if (transaction.kind == Kind.SUBSCRIPTION) {
            val next = addNextOf(id)
            // Listed on the day it was due, not when it was entered.
            save(transaction.copy(date = date), book.details.getValue(id).copy(skipped = true))
            next
        } else {
            val details = book.details.getValue(id)
            save(transaction, details.copy(repeat = details.repeat!!.afterNext()))
            // It would have added itself, and only a bill can be unpaid.
            add(transaction.copy(date = date, kind = Kind.UPCOMING, dueDate = date, paid = false), details.copy(skipped = true, attachments = emptyList()))
            id
        }
    }

    /** What was skipped has to be paid after all. The rest of its series stays as it is. */
    suspend fun reopen(id: Long): SaveResult = change {
        val bill = ledger.transactions.find { it.id == id && book.isSkipped(it) } ?: throw RefusedException(Refusal.NOT_FOUND)
        save(bill, book.details.getValue(id).copy(skipped = false))
        id
    }

    /**
     * The newest transaction of a repeating series holds its schedule. Deleting it ends the series, unless
     * [keepRepeating] passes the schedule on to [Book.successorOf]. The deleted one isn't added again. For a
     * subscription, [keepRepeating] skips this bill and adds the next one.
     */
    suspend fun deleteTransaction(id: Long, keepRepeating: Boolean = false): SaveResult = change {
        val subscription = ledger.transactions.any { it.id == id && it.kind == Kind.SUBSCRIPTION }
        if (keepRepeating && subscription && book.details[id]?.repeat != null) addNextOf(id)
        val successor = if (keepRepeating) book.successorOf(id) else null
        if (successor != null) {
            save(
                ledger.transactions.first { it.id == successor },
                book.details.getValue(successor).copy(repeat = book.details.getValue(id).repeat),
            )
        }
        remove(id)
        id
    }

    /** All of them or, if one is refused, none. A loan can go together with its repayments. A series that loses its newest one ends. */
    suspend fun deleteTransactions(ids: Set<Long>): SaveResult = change {
        val (repayments, others) = ledger.transactions.filter { it.id in ids }.partition { it.loanId != null }
        (repayments + others).forEach { remove(it.id) }
        0
    }

    /**
     * Adds every repeating transaction that has come due by [today], including ones missed while the
     * app was closed. Each copies the newest one of its series, so a changed amount or category carries
     * forward. The schedule then moves to the new copy, so calling this again adds nothing twice.
     */
    suspend fun addDueRepeats(today: LocalDate) {
        if (oneAtATime.withLock { loaded() }.dueRepeats(today).isEmpty()) return
        val result = change {
            book.dueRepeats(today).forEach { firstId ->
                var newest = firstId
                while (book.details.getValue(newest).repeat!!.next <= today) newest = addNextOf(newest)
            }
            0
        }
        // A copy of a valid repeating transaction is valid, so this would be a bug.
        check(result is SaveResult.Saved) { "Repeating transactions could not be added: $result" }
    }

    private suspend fun Edit.remove(id: Long) {
        apply(ledger.delete(id))
        dao.deleteTransaction(id)
        book = book.copy(details = book.details - id)
    }

    /** Not subscriptions: those wait until the user has paid. */
    private fun Book.dueRepeats(today: LocalDate): List<Long> = ledger.transactions
        .filter { it.kind == Kind.REPEATING && details[it.id]?.repeat?.let { repeat -> repeat.next <= today } == true }
        .map { it.id }

    /** Only an unpaid subscription keeps its schedule, so paying it twice can't add two bills. */
    private suspend fun Edit.renewIfPaid(id: Long) {
        val paid = ledger.transactions.any { it.id == id && it.kind == Kind.SUBSCRIPTION && it.paid }
        if (paid && book.details[id]?.repeat != null) addNextOf(id)
    }

    private suspend fun Edit.addNextOf(id: Long): Long {
        val previous = ledger.transactions.first { it.id == id }
        val details = book.details.getValue(id)
        val repeat = details.repeat!!
        save(previous, details.copy(repeat = null))
        val next = if (previous.kind == Kind.SUBSCRIPTION) previous.copy(dueDate = repeat.next, paid = false)
        else previous.copy(date = repeat.next)
        return add(next, details.copy(repeat = repeat.afterNext(), series = details.series ?: id, time = null, attachments = emptyList()))
    }

    // ---------- Saving ----------

    /** A change in progress. Nothing is kept if a step is refused. */
    private inner class Edit(var book: Book) {
        val ledger: Ledger get() = book.ledger

        fun apply(change: Change) {
            when (change) {
                is Change.Accepted -> book = book.copy(ledger = change.ledger)
                is Change.Refused -> throw RefusedException(change.reason)
            }
        }

        suspend fun add(transaction: Transaction, details: Details): Long {
            val fitting = details.fittingTo(transaction)
            val id = dao.insert(transaction.toRow(fitting).copy(id = 0))
            apply(ledger.add(transaction.copy(id = id)))
            book = book.copy(details = book.details + (id to fitting))
            return id
        }

        suspend fun save(
            transaction: Transaction,
            details: Details = book.details[transaction.id] ?: Details(),
        ) {
            val fitting = details.fittingTo(transaction)
            apply(ledger.update(transaction))
            dao.update(transaction.toRow(fitting))
            book = book.copy(details = book.details + (transaction.id to fitting))
        }
    }

    private class RefusedException(val reason: Refusal) : Exception()

    // Not cancellable: closing a screen between saving and showing a change would leave the two different.
    // Not on the main thread: checking a long history takes time.
    private suspend fun change(
        steps: suspend Edit.() -> Long,
    ): SaveResult = withContext(NonCancellable + Dispatchers.Default) {
        oneAtATime.withLock {
            val edit = Edit(loaded())
            try {
                // An exception rolls the database back, and `current` hasn't changed yet.
                val id = database.withWriteTransaction { edit.steps() }
                current.value = edit.book
                SaveResult.Saved(id)
            } catch (refused: RefusedException) {
                SaveResult.Refused(refused.reason)
            }
        }
    }

    private suspend fun loaded(): Book =
        current.value ?: withContext(Dispatchers.Default) { readBook() }.also { current.value = it }

    private suspend fun readBook(): Book {
        val sources = dao.sources()
        val categories = dao.categories()
        val posts = dao.budgetPosts()
        val postCategories = dao.budgetPostCategories().groupBy({ it.budgetPostId }, { it.categoryId })
        val transactions = dao.transactions()
        val change = Ledger.load(
            sources.map { Source(it.id, it.openingBalance, it.currency) },
            categories.map { it.id },
            posts.map { it.toBudgetPost(postCategories[it.id].orEmpty().toSet()) },
            transactions.map { it.toTransaction() },
        )
        return when (change) {
            is Change.Accepted -> Book(
                change.ledger,
                sources.associate { it.id to it.name },
                categories.associate { it.id to it.name },
                posts.associate { it.id to it.name },
                transactions.associate { it.id to it.toDetails() },
                dao.settings()?.toSettings(),
                dao.rates().let { table ->
                    Rates(
                        table.associate { it.currency to it.perDollar.toBigDecimal() }, table.firstOrNull()?.date,
                        dao.ownRates().map { OwnRate(it.currency, it.other, it.rate.toBigDecimal()) },
                    )
                },
            )
            is Change.Refused -> error("The stored data breaks a rule: ${change.reason}")
        }
    }
}
