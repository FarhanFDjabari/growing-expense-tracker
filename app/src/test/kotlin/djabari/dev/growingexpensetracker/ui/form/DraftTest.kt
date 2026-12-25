package djabari.dev.growingexpensetracker.ui.form

import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Details
import djabari.dev.growingexpensetracker.data.Repeat
import djabari.dev.growingexpensetracker.data.RepeatEvery
import djabari.dev.growingexpensetracker.data.RuleType
import djabari.dev.growingexpensetracker.data.Settings
import djabari.dev.growingexpensetracker.ui.Money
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

    /** Sources 1 and 2, categories 1 and 2, post 1 only takes category 1. */
    private val book = Book(
        ledger = (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0)),
                listOf(1, 2),
                listOf(BudgetPost(1, 100, day, rule = CategoryRule.Only(setOf(1))), BudgetPost(2, 100, day)),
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
                    3 -> draft.withCategory(listOf(null, 1L, 2L).random(random), book)
                    // The picker only offers posts that accept the category.
                    4 -> draft.copy(
                        budgetPostId = book.ledger.budgets.filter { it.rule.accepts(draft.categoryId) }.random(random).id,
                    )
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
        assertEquals(listed, draft.visible(listed))
        assertEquals(
            inputs(Field.AMOUNT, Field.KIND, Field.DUE_DATE, Field.BUDGET),
            draft.withKind(Kind.UPCOMING, book).visible(listed),
        )
        assertEquals(
            inputs(Field.AMOUNT, Field.KIND, Field.PERSON),
            draft.withKind(Kind.BORROWED, book).visible(listed),
        )
        val withHeader = listOf(FormItem.Header("More")) + inputs(Field.REPEAT, Field.DESTINATION)
        assertEquals(listOf(FormItem.Header("More")), draft.visible(withHeader))
    }

    @Test
    fun `changing the category lets go of a post that doesn't accept it`() {
        val draft = TransactionDraft(day, categoryId = 1, budgetPostId = 1)
        assertNull(draft.withCategory(2, book).budgetPostId)
        assertEquals(2, draft.copy(budgetPostId = 2).withCategory(2, book).budgetPostId)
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
            draft.visible(emptyList()).map { (it as FormItem.Input).field },
        )
        assertNull(draft.withKind(Kind.UPCOMING, book).ready().second.repeat)
    }

    @Test
    fun `source and budget forms`() {
        assertEquals(Built.Ready("Bank" to 0L), SourceDraft(" Bank ").build(money))
        assertEquals(Built.Ready("Card" to -550L), SourceDraft("Card", "-5.50").build(money))
        assertEquals(Built.Incomplete(setOf(Field.NAME, Field.STARTING_BALANCE)), SourceDraft("", "x").build(money))

        assertEquals(
            Built.Incomplete(setOf(Field.NAME, Field.SPENDING_LIMIT, Field.DATE_RANGE, Field.CATEGORY_RULES)),
            BudgetDraft(day, limit = "0", end = day.minusDays(1), rule = RuleType.ONLY).build(money),
        )
        book.ledger.budgets.forEach {
            val built = assertIs<Built.Ready<Pair<String, BudgetPost>>>(BudgetDraft.of(it.id, book, money).build(money))
            assertEquals(it, built.item.second)
        }
    }
}
