package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.RuleType
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DraftTest {
    private val day = LocalDate.parse("2027-01-31")
    private val money = Money(Settings("USD", 2), Locale.US)
    private val monthly = Repeat.startingOn(day, RepeatEvery.MONTH)

    /** Sources 1 and 2, categories 1 and 2, post 1 counts category 1, post 2 what the user picks. */
    private val book = Book(
        ledger = (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0)),
                listOf(1, 2),
                listOf(BudgetPost(1, 100, day, rule = CategoryRule.Only(setOf(1))), BudgetPost(2, 100, day, rule = CategoryRule.Chosen)),
                listOf(
                    Transaction(1, 100_000, Direction.EXPENSE, 1, day, Kind.LENT),
                    Transaction(2, 100_000, Direction.INCOME, 1, day, Kind.BORROWED),
                    Transaction(3, 100, Direction.INCOME, 1, day, Kind.REPEATING),
                    Transaction(4, 100, Direction.EXPENSE, 1, day, Kind.UPCOMING, dueDate = day, paid = false),
                    Transaction(5, 100, Direction.INCOME, 1, day, Kind.REPEATING),
                ),
            ) as Change.Accepted
            ).ledger,
        sourceNames = mapOf(1L to "Bank", 2L to "Cash"),
        budgetPostNames = mapOf(1L to "One", 2L to "Two"),
        details = mapOf(
            1L to Details("Trip", "Sam"), 2L to Details("", "Kim"),
            3L to Details(repeat = monthly), 5L to Details(series = 3),
        ),
    )

    private fun TransactionDraft.ready() =
        assertIs<Built.Ready<Pair<Transaction, Details>>>(build(book, money)).item

    @Test
    fun `a new transaction starts from the source used last, but not by a repeat`() {
        val before = book.ledger.transactions
        assertEquals(1, TransactionDraft.startingWith(book, day).sourceId)
        fun adding(details: Map<Long, Details>) = book.copy(
            ledger = (Ledger.load(book.ledger.sources, book.ledger.categories, book.ledger.budgets, before + Transaction(9, 5, Direction.EXPENSE, 2, day)) as Change.Accepted).ledger,
            details = book.details + details,
        )
        assertEquals(2, TransactionDraft.startingWith(adding(emptyMap()), day).sourceId)
        assertEquals(1, TransactionDraft.startingWith(adding(mapOf(9L to Details(series = 3))), day).sourceId)
        // Several sources and nothing entered yet: the app can't know.
        val empty = Book(ledger = (Ledger.load(book.ledger.sources, emptyList(), emptyList(), emptyList()) as Change.Accepted).ledger)
        assertNull(TransactionDraft.startingWith(empty, day).sourceId)
    }

    @Test
    fun `a balance correction goes up or down, without a category or budget`() {
        val expense = TransactionDraft.startingWith(book, day).copy(amount = "5", categoryId = 1, budgetPostId = 1)
        val correction = expense.withKind(Kind.CORRECTION, book)
        val shown = correction.visible(listOf(Field.AMOUNT, Field.KIND, Field.CATEGORY, Field.BUDGET).map { FormItem.Input(it) }, book)
        assertEquals(listOf(Field.AMOUNT, Field.KIND, Field.DIRECTION), shown.map { (it as FormItem.Input).field })
        val (transaction, _) = correction.withDirection(Direction.INCOME).ready()
        assertEquals(Kind.CORRECTION, transaction.kind)
        assertNull(transaction.categoryId)
        assertIs<Change.Accepted>(book.ledger.add(transaction.copy(id = 99)))
        assertIs<Change.Accepted>(book.ledger.add(correction.ready().first.copy(id = 99)))
        // A transfer changes two balances, so the two don't go together.
        assertEquals(Kind.DEFAULT, correction.withDirection(Direction.TRANSFER).kind)
        assertEquals(Direction.EXPENSE, expense.withDirection(Direction.TRANSFER).withKind(Kind.CORRECTION, book).direction)
    }

    @Test
    fun `a budget is only asked for if there is one to pick or to leave out`() {
        val listed = listOf(FormItem.Input(Field.AMOUNT), FormItem.Input(Field.BUDGET))
        assertEquals(listed, TransactionDraft(day).visible(listed, book))
        val automatic = (Ledger.load(emptyList(), emptyList(), listOf(BudgetPost(1, 100, day)), emptyList()) as Change.Accepted).ledger
        assertEquals(listed, TransactionDraft(day).visible(listed, Book(automatic)))
        // It doesn't count then, or never.
        assertEquals(listed.take(1), TransactionDraft(day.minusDays(1)).visible(listed, Book(automatic)))
        assertEquals(listed.take(1), TransactionDraft(day, direction = Direction.INCOME).visible(listed, Book(automatic)))
        assertEquals(listed.take(1), TransactionDraft(day).visible(listed, Book()))
    }

    @Test
    fun `an expense shows the budgets that count it, and can be taken out of them`() {
        val lunch = TransactionDraft(day, amount = "12", sourceId = 1, categoryId = 1)
        fun counting(draft: TransactionDraft, book: Book = this.book) = draft.countingBudgets(book).map { it.id }
        assertEquals(listOf(1L), counting(lunch))
        // Also one it was taken out of, so it can be put back.
        assertEquals(listOf(1L), counting(lunch.copy(outsideBudgets = setOf(1))))
        assertEquals(emptyList(), counting(lunch.copy(categoryId = 2)))
        assertEquals(setOf(1L), lunch.copy(outsideBudgets = setOf(1)).ready().first.outsideBudgets)
        assertEquals(emptySet(), lunch.copy(outsideBudgets = setOf(1), direction = Direction.INCOME).ready().first.outsideBudgets)
        // A budget for certain accounts, and loans, which only count if the user wants that.
        val cashOnly = book.copy(ledger = (book.ledger.updateBudget(book.ledger.budgets.first().copy(sourceIds = setOf(2))) as Change.Accepted).ledger)
        assertEquals(listOf(0, 1), listOf(lunch, lunch.copy(sourceId = 2)).map { counting(it, cashOnly).size })
        val lent = lunch.copy(kind = Kind.LENT)
        assertEquals(listOf(0, 1), listOf(false, true).map { counting(lent, book.copy(settings = Settings("USD", 2, countLoansInTotals = it))).size })
    }

    @Test
    fun `a new budget starts with its month or year, and one with its own dates needs an end`() {
        val new = BudgetDraft.startingWith(day, "USD").copy(name = "Trip", limit = "5")
        fun start(draft: BudgetDraft) = draft.start.toString()
        assertEquals("2027-01-01", start(new))
        val march = LocalDate.parse("2027-03-15")
        assertEquals("2027-01-01", start(new.withCycle(BudgetCycle.YEARLY, march)))
        assertEquals("2027-03-01", start(new.withCycle(BudgetCycle.YEARLY, march).withCycle(BudgetCycle.MONTHLY, march)))
        val once = new.withCycle(BudgetCycle.ONCE, march)
        assertEquals("2027-03-15", start(once))
        // What the user chose stays.
        assertEquals("2027-02-02", start(new.copy(start = LocalDate.parse("2027-02-02"), startChosen = true).withCycle(BudgetCycle.YEARLY, march)))
        assertEquals(setOf(Field.DATE_RANGE), assertIs<Built.Incomplete>(once.build(money)).fields)
        val post = assertIs<Built.Ready<Pair<String, BudgetPost>>>(once.copy(end = march.plusDays(9)).build(money)).item.second
        assertEquals(DateRange(march, march.plusDays(10)), post.periodOn(march))
    }

    @Test
    fun `a short form can show the rest, and keeps its own labels`() {
        val short = listOf(FormItem.Header("Spent"), FormItem.Input(Field.AMOUNT), FormItem.Input(Field.SOURCE, "Paid from"))
        assertTrue(short.hidesSomething())
        val all = short.withEverything()
        assertEquals(TRANSACTION_ITEMS.map { (it as FormItem.Input).field }, all.map { (it as FormItem.Input).field })
        assertTrue(FormItem.Input(Field.SOURCE, "Paid from") in all)
        assertTrue(!all.hidesSomething())
        // A form for expenses stays one.
        val expense = short.withEverything(Direction.EXPENSE)
        assertTrue(FormItem.Input(Field.DIRECTION) !in expense)
        assertTrue(!expense.hidesSomething(Direction.EXPENSE))
        // A budget isn't asked for anyway, unless there is one to pick.
        assertTrue(!(TRANSACTION_ITEMS - FormItem.Input(Field.BUDGET)).hidesSomething())
    }

    @Test
    fun `where a transfer goes to is right below where it comes from`() {
        fun fields(draft: TransactionDraft) = draft.visible(TRANSACTION_ITEMS, book).map { (it as FormItem.Input).field }
        val transfer = fields(TransactionDraft(day).withDirection(Direction.TRANSFER).withKind(Kind.UPCOMING, book))
        assertEquals(Field.DESTINATION, transfer[transfer.indexOf(Field.SOURCE) + 1])
        assertEquals(Field.DUE_DATE, transfer[transfer.indexOf(Field.KIND) + 1])
    }

    /** Fills a form in with random choices: whatever it calls ready, the Ledger must accept. */
    @Test
    fun `a finished form is always accepted`() {
        val random = Random(1)
        var ready = 0
        repeat(20_000) {
            var draft = TransactionDraft(day, amount = "1.50", sourceId = 1, person = "Sam")
            repeat(random.nextInt(1, 10)) {
                draft = when (random.nextInt(7)) {
                    0 -> draft.withDirection(Direction.entries.random(random))
                    1 -> draft.withKind(Kind.entries.random(random), book)
                    2 -> draft.withLoan(random.nextLong(1, 3), book)
                    3 -> draft.copy(categoryId = listOf(null, 1L, 2L).random(random))
                    4 -> draft.copy(budgetPostId = book.chosenBudgets.random(random).id)
                    5 -> draft.copy(toSourceId = random.nextLong(1, 3))
                    else -> draft.copy(sourceId = random.nextLong(1, 3), paid = random.nextBoolean())
                }
            }
            val built = draft.build(book, money)
            if (built is Built.Ready) {
                ready++
                val change = book.ledger.add(built.item.first.copy(id = 99))
                assertTrue(change is Change.Accepted, "$draft: $change")
            }
        }
        assertTrue(ready > 10_000, "$ready")
    }

    @Test
    fun `opening and saving without a change keeps everything`() {
        book.ledger.transactions.forEach {
            val (transaction, details) = TransactionDraft.of(it.id, book, money).ready()
            assertEquals(it, transaction)
            val stored = book.details[it.id] ?: Details()
            assertEquals(stored.copy(person = stored.person.orEmpty()), details)
        }
    }

    @Test
    fun `missing fields are named`() {
        fun missing(draft: TransactionDraft) = assertIs<Built.Incomplete>(draft.build(book, money)).fields
        assertEquals(setOf(Field.AMOUNT, Field.SOURCE), missing(TransactionDraft(day)))
        val filled = TransactionDraft(day, amount = "1", sourceId = 1)
        assertEquals(setOf(Field.DESTINATION), missing(filled.withDirection(Direction.TRANSFER).copy(toSourceId = 1)))
        assertEquals(setOf(Field.LOAN), missing(filled.withKind(Kind.REPAYMENT, book)))
        assertEquals(setOf(Field.PERSON), missing(filled.withKind(Kind.LENT, book)))
    }

    @Test
    fun `a short form shows the extra field a choice needs`() {
        fun inputs(vararg fields: Field) = fields.map { FormItem.Input(it) }
        val listed = inputs(Field.AMOUNT, Field.KIND, Field.BUDGET)
        val draft = TransactionDraft(day)
        assertEquals(listed, draft.visible(listed, book))
        assertEquals(
            inputs(Field.AMOUNT, Field.KIND, Field.DUE_DATE, Field.BUDGET),
            draft.withKind(Kind.UPCOMING, book).visible(listed, book),
        )
        assertEquals(
            inputs(Field.AMOUNT, Field.KIND, Field.PERSON),
            draft.withKind(Kind.BORROWED, book).visible(listed, book),
        )
        val withHeader = listOf(FormItem.Header("More")) + inputs(Field.REPEAT, Field.DESTINATION)
        assertEquals(listOf(FormItem.Header("More")), draft.visible(withHeader, book))
    }

    @Test
    fun `a schedule restarts only when its first date or interval changes`() {
        val draft = TransactionDraft.of(3, book, money)
        assertEquals(monthly, draft.copy(amount = "9").ready().second.repeat)
        assertEquals(
            Repeat.startingOn(day.plusDays(1), RepeatEvery.MONTH),
            draft.copy(date = day.plusDays(1)).ready().second.repeat,
        )
        assertEquals(
            Repeat.startingOn(day, RepeatEvery.WEEK),
            draft.copy(repeatEvery = RepeatEvery.WEEK).ready().second.repeat,
        )
        assertNull(draft.copy(repeatEvery = null).ready().second.repeat)
    }

    @Test
    fun `a subscription repeats by its due date`() {
        val due = day.plusDays(3)
        val draft = TransactionDraft(day, amount = "9", sourceId = 1, dueDate = due).withKind(Kind.SUBSCRIPTION, book)
        assertEquals(Repeat.startingOn(due, RepeatEvery.MONTH), draft.ready().second.repeat)
        assertEquals(
            listOf(Field.DUE_DATE, Field.REPEAT),
            draft.visible(emptyList(), book).map { (it as FormItem.Input).field },
        )
        assertNull(draft.withKind(Kind.UPCOMING, book).ready().second.repeat)
    }

    @Test
    fun `source and budget forms`() {
        assertEquals(Built.Ready(Triple("Bank", 0L, "USD")), SourceDraft("USD", " Bank ").build(money))
        assertEquals(Built.Ready(Triple("Card", -550L, "JPY")), SourceDraft("JPY", "Card", "-5.50").build(money))
        assertEquals(Built.Incomplete(setOf(Field.NAME, Field.STARTING_BALANCE)), SourceDraft("USD", "", "x").build(money))

        assertEquals(
            Built.Incomplete(setOf(Field.NAME, Field.SPENDING_LIMIT, Field.DATE_RANGE, Field.CATEGORY_RULES)),
            BudgetDraft(day, "USD", limit = "0", end = day.minusDays(1), rule = RuleType.ONLY).build(money),
        )
        book.ledger.budgets.forEach {
            val built = assertIs<Built.Ready<Pair<String, BudgetPost>>>(BudgetDraft.of(it.id, book, money).build(money))
            assertEquals(it, built.item.second)
        }
    }
}
