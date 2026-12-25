package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetPost
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.ai.SpokenTransaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class GuessedDraftTest {
    private val today = LocalDate.parse("2026-12-25")
    private val money = Money(Settings("IDR", 2), Locale.US)
    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0), Source(3, 0)), listOf(1, 2, 3),
                listOf(BudgetPost(1, 100, today.minusMonths(2))),
                listOf(
                    Transaction(1, 5, Direction.EXPENSE, 1, today, categoryId = 2, budgetPostId = 1),
                    Transaction(2, 5, Direction.EXPENSE, 2, today, categoryId = 1),
                ),
            ) as Change.Accepted
            ).ledger,
        sourceNames = mapOf(1L to "Bank BCA", 2L to "GoPay", 3L to "Dompet"),
        categoryNames = mapOf(1L to "Makan & minum", 2L to "Transport", 3L to "Café"),
        budgetPostNames = mapOf(1L to "Life"),
        details = mapOf(1L to Details("Gojek"), 2L to Details("Warung")),
        settings = Settings("IDR", 2),
    )

    private fun draft(spoken: SpokenTransaction) = TransactionDraft.of(spoken, book, money, today)
    private fun expense(amount: String = "45000", categories: List<String> = emptyList(), sources: List<String> = emptyList(), notes: String = "", date: String? = null) =
        SpokenTransaction(amount, Direction.EXPENSE, categoryGuesses = categories, sourceGuesses = sources, notes = notes, date = date)

    @Test
    fun `guesses find the user's own items`() {
        val lunch = draft(expense(categories = listOf("Food", "Makan", "Eating out"), sources = listOf("BCA"), notes = "lunch", date = "2026-12-24"))
        assertEquals("45000", lunch.amount)
        assertEquals(1, lunch.categoryId)
        assertEquals(1, lunch.sourceId)
        assertEquals(LocalDate.parse("2026-12-24"), lunch.date)
        assertIs<Built.Ready<*>>(lunch.build(book, money))
        assertEquals(3, draft(expense(categories = listOf("Coffee", "cafe"))).categoryId)
    }

    @Test
    fun `what was said but not found stays open`() {
        // Not said: the source used last. Said, but unknown: the user has to choose.
        assertEquals(2, draft(expense()).sourceId)
        val unknown = draft(expense(sources = listOf("PayPal")))
        assertNull(unknown.sourceId)
        assertEquals(setOf(Field.SOURCE), assertIs<Built.Incomplete>(unknown.build(book, money)).fields)
        assertNull(draft(expense(categories = listOf("Rent"))).categoryId)
    }

    @Test
    fun `the same words as before get the same category and budget`() {
        val ride = draft(expense(categories = listOf("Makan"), notes = "gojek"))
        assertEquals(2, ride.categoryId)
        assertEquals(1, ride.budgetPostId)
    }

    @Test
    fun `an exact name wins, and short words don't count`() {
        val names = mapOf(1L to "Cash card", 2L to "Cash", 3L to "Out of town")
        assertEquals(2, bestMatch(listOf("cash"), names))
        assertEquals(1, bestMatch(listOf("bank card"), mapOf(1L to "Cash card")))
        assertNull(bestMatch(listOf("Eating out"), names))
        assertNull(bestMatch(listOf("", "?"), names))
    }

    @Test
    fun `transfers, loans and bills`() {
        val transfer = draft(SpokenTransaction("5", Direction.TRANSFER, sourceGuesses = listOf("bca"), toSourceGuesses = listOf("gopay")))
        assertEquals(1L to 2L, transfer.sourceId to transfer.toSourceId)
        assertIs<Built.Ready<*>>(transfer.build(book, money))
        val same = draft(SpokenTransaction("5", Direction.TRANSFER, sourceGuesses = listOf("bca"), toSourceGuesses = listOf("bank bca")))
        assertNull(same.toSourceId)

        val lent = draft(SpokenTransaction("5", Direction.EXPENSE, Kind.LENT, person = "Rani"))
        assertEquals("Rani", assertIs<Built.Ready<Pair<Transaction, Details>>>(lent.build(book, money)).item.second.person)

        val bill = draft(SpokenTransaction("5", Direction.EXPENSE, Kind.UPCOMING, date = "2027-01-03"))
        assertEquals(today, bill.date)
        assertEquals(LocalDate.parse("2027-01-03"), bill.dueDate)
    }

    @Test
    fun `amounts are rounded to the currency and never too large`() {
        assertEquals("12.35", draft(expense("12.345")).amount)
        assertEquals("999999999999999", draft(expense("9".repeat(15))).amount)
        assertEquals("", draft(expense("nonsense")).amount)
    }
}
