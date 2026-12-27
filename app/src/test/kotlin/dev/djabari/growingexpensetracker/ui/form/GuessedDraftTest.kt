package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetPost
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GuessedDraftTest {
    private val today = LocalDate.parse("2026-12-25")
    private val money = Money(Settings("IDR", 2), Locale.US)
    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 0), Source(2, 0), Source(3, 0)), listOf(1, 2, 3),
                listOf(BudgetPost(1, 100, today.minusMonths(2))),
                listOf(
                    Transaction(1, 5, Direction.EXPENSE, 1, today, categoryId = 2),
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
    fun `the same words as before get the same category`() {
        val ride = draft(expense(categories = listOf("Makan"), notes = "gojek"))
        assertEquals(2, ride.categoryId)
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
    fun `a word used before, or an everyday one, finds the category`() {
        fun category(line: String, of: Book = book) = TransactionDraft.of(LineReader.of(of, today, Locale.US).read(line).single(), of, money, today).categoryId
        assertEquals(1, category("lunch 45k"))
        assertEquals(1, category("bakso 15rb"))
        assertEquals(3, category("kopi 20rb"))
        assertEquals(2, category("bensin 50rb"))
        assertNull(category("haircut 50k"))
        // This user keeps their haircuts under Transport, whatever others do.
        val own = book.copy(details = mapOf(1L to Details("Haircut at Budi's")))
        assertEquals(2, category("haircut 50k", own))
        assertNull(category("transfer 5 from bca to gopay"))
    }

    @Test
    fun `money in another currency comes from a source that has it`() {
        val some = book.copy(ledger = (Ledger.load(listOf(Source(1, 0), Source(2, 0, "USD"), Source(3, 0)), listOf(1, 2, 3), emptyList(), emptyList()) as Change.Accepted).ledger)
        fun source(currency: String?, vararg said: String) = TransactionDraft.of(expense(sources = said.toList()).copy(currency = currency), some, money, today, TransactionDraft(today, sourceId = 1)).sourceId
        assertEquals(1, source(null))
        assertEquals(2, source("USD"))
        assertNull(source("USD", "bca"))
        assertNull(source("SGD"))
    }

    /** Whatever order the sources are in. */
    @Test
    fun `a dollar sign means the currency the app shows it for`() {
        val some = book.copy(ledger = (Ledger.load(listOf(Source(1, 0, "IDR"), Source(2, 0, "SGD"), Source(3, 0, "USD")), listOf(1, 2, 3), emptyList(), emptyList()) as Change.Accepted).ledger)
        fun currency(line: String, tag: String, of: Book = some) = LineReader.of(of, today, Locale.forLanguageTag(tag)).read(line).single().currency
        for (tag in listOf("en-US", "en-ID", "id-ID")) assertEquals(listOf("USD", "USD", "SGD"), listOf("hotel $120", "hotel US$120", "hotel 120 sgd").map { currency(it, tag) }, tag)
        assertEquals(listOf("SGD", "USD"), listOf("hotel $120", "hotel 120 usd").map { currency(it, "en-SG") })
    }

    @Test
    fun `the form follows the words, and keeps what was chosen by hand`() {
        val reader = LineReader.of(book, today, Locale.US)
        val empty = TransactionDraft.startingWith(book, today)
        fun read(line: String) = reader.read(line).firstOrNull()?.let { TransactionDraft.of(it, book, money, today, empty) } ?: empty
        val lunch = empty.following(empty, read("lunch 4"))
        assertEquals(listOf("4", 1L, 2L), listOf(lunch.amount, lunch.categoryId, lunch.sourceId))
        val chosen = lunch.copy(categoryId = 3, sourceId = 3)
        val longer = chosen.following(read("lunch 4"), read("lunch 45k yesterday"))
        assertEquals(listOf("45000", 3L, 3L, today.minusDays(1)), listOf(longer.amount, longer.categoryId, longer.sourceId, longer.date))
        // Said after all, so it counts.
        assertEquals(1, longer.following(read("lunch 45k yesterday"), read("lunch 45k yesterday from bca")).sourceId)
        // Deleted again, and nothing of it stays.
        assertEquals(empty, lunch.following(read("lunch 4"), read("")))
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
