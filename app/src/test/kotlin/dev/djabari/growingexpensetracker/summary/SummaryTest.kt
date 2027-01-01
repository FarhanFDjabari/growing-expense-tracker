package dev.djabari.growingexpensetracker.summary

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.summary.Summary.Type
import dev.djabari.growingexpensetracker.summary.SummaryPage.Companion.safe
import dev.djabari.growingexpensetracker.ui.Money
import java.io.File
import java.io.StringWriter
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.util.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SummaryTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun inLanguage(language: Language): Context =
        app.createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(language.tag)) })

    private fun day(text: String) = LocalDate.parse(text)
    private val today = day("2027-01-02")

    private fun book(transactions: List<Transaction>, details: Map<Long, Details> = emptyMap(), countLoans: Boolean = false) = Book(
        (Ledger.load(listOf(Source(1, 1_000_00, "IDR"), Source(2, 50_00, "USD")), listOf(1, 2), emptyList(), transactions) as Change.Accepted).ledger,
        mapOf(1L to "Bank", 2L to "Dollars"), mapOf(1L to "Salary", 2L to "Food"), details = details, settings = Settings("IDR", 2, countLoans),
        rates = Rates(mapOf("IDR" to BigDecimal("16000")), day("2027-01-01")),
    )

    private val book = book(
        listOf(
            Transaction(1, 500_00, Direction.INCOME, 1, day("2025-12-31"), categoryId = 1),
            Transaction(2, 900_00, Direction.INCOME, 1, day("2026-01-01"), categoryId = 1),
            Transaction(3, 200_00, Direction.EXPENSE, 1, day("2026-02-10"), categoryId = 2),
            Transaction(4, 160_000_00, Direction.INCOME, 1, day("2026-02-10")),
            Transaction(5, 160_000_00, Direction.TRANSFER, 1, day("2026-03-01"), toSourceId = 2, arrived = 10_00),
            Transaction(6, 300_00, Direction.EXPENSE, 1, day("2026-04-01"), Kind.LENT),
            Transaction(7, 100_00, Direction.INCOME, 1, day("2026-05-01"), Kind.REPAYMENT, loanId = 6),
            Transaction(8, 200_00, Direction.INCOME, 1, day("2027-01-01"), Kind.REPAYMENT, loanId = 6),
            Transaction(9, 70_00, Direction.INCOME, 1, day("2026-12-31"), Kind.CORRECTION),
            Transaction(10, 99_00, Direction.EXPENSE, 1, day("2026-06-01"), Kind.UPCOMING, dueDate = day("2026-06-05"), paid = false),
            Transaction(11, 5_00, Direction.EXPENSE, 2, day("2026-07-01"), categoryId = 2),
        ),
        mapOf(3L to Details("line one\n  line two", time = LocalTime.of(12, 0)), 6L to Details("For the trip", person = "Budi")),
    )

    private fun summary(book: Book = this.book, first: String = "2026-01-01", last: String = "2026-12-31") = Summary(book, day(first), day(last)) { inLanguage(Language.ENGLISH).getString(it) }

    @Test
    fun `each account goes from what it had to what it has`() {
        val (bank, dollars) = summary().accounts
        // The last day of 2025 is before, and the first one of 2026 is in it.
        assertEquals(1_500_00, bank.opening)
        assertEquals(listOf(2L, 4, 3, 5, 6, 7, 9), bank.lines.map { it.id })
        assertEquals(bank.closing, bank.lines.last().balance)
        assertEquals(1_500_00 + 900_00 - 200_00 - 300_00 + 100_00 + 70_00, bank.closing)
        assertEquals(bank.closing, bank.opening + bank.moneyIn - bank.moneyOut)
        assertEquals(listOf(Type.INCOME, Type.INCOME, Type.EXPENSE, Type.TRANSFER, Type.OTHER, Type.OTHER, Type.OTHER), bank.lines.map { it.type })
        assertEquals(listOf("Salary", "Uncategorized", "Food", "Transfer", "Lent", "Repayment", "Balance correction"), bank.lines.map { it.title })
        assertEquals(listOf("", "", "line one line two", "→ Dollars", "Budi · For the trip", "", ""), bank.lines.map { it.about })
        assertEquals(listOf(10_00L to "← Bank", -5_00L to ""), dollars.lines.map { it.amount to it.about })
        assertEquals(listOf(50_00L, 55_00L), listOf(dollars.opening, dollars.closing))
    }

    @Test
    fun `the totals add up, and so do their categories and months`() {
        val summary = summary()
        assertEquals(1_500_00 + 50_00 * 16_000L, summary.atStart.amount)
        assertEquals(900_00L + 160_000_00, summary.income.amount)
        assertEquals(200_00L + 5_00 * 16_000, summary.expenses.amount)
        // What was lent isn't lost.
        assertEquals(summary.accounts[0].closing + 200_00 + 55_00 * 16_000, summary.atEnd.amount)
        assertEquals(70_00, summary.otherChanges.amount)
        assertEquals(mapOf("IDR" to 200_00L, "USD" to 5_00L), summary.expenses.parts)
        assertEquals(listOf("Food" to summary.expenses.amount), summary.categories(Direction.EXPENSE).map { it.name to it.total.amount })
        assertEquals(listOf("Uncategorized" to 160_000_00L, "Salary" to 900_00L), summary.categories(Direction.INCOME).map { it.name to it.total.amount })
        assertEquals(12, summary.parts.size)
        assertEquals(summary.income.amount, summary.parts.sumOf { it.income.amount })
        assertEquals(summary.expenses.amount, summary.parts.sumOf { it.expenses.amount })
    }

    @Test
    fun `a loan is as large as it was on the last day`() {
        val loan = summary().loans.single()
        assertEquals(listOf(true, "Budi", "For the trip", 300_00L, 200_00L), listOf(loan.isLent, loan.name, loan.about, loan.amount, loan.left))
        // Paid back the day after, and not lent yet.
        assertEquals(emptyList(), summary(last = "2027-01-01").loans)
        assertEquals(emptyList(), summary(last = "2026-03-31").loans)
        val counted = summary(book(book.ledger.transactions, countLoans = true))
        assertEquals(300_00, counted.expenses.amount - summary().expenses.amount)
        // Counted as an expense, and still worth the same, so it has to be said somewhere else.
        assertEquals(summary().atEnd.amount, counted.atStart.amount + counted.income.amount - counted.expenses.amount + counted.otherChanges.amount)
    }

    @Test
    fun `any period works, until today`() {
        fun days(span: Span) = Summary.days(book, span, today)?.let { "${it.first} ${it.second}" }
        assertEquals("2027-01-01 2027-01-02", days(Span(Period.THIS_YEAR)))
        assertEquals("2026-12-01 2026-12-31", days(Span(Period.LAST_MONTH)))
        assertEquals("2025-12-31 2027-01-02", days(Span(Period.ALL_TIME)))
        assertEquals("2026-03-05 2026-04-01", days(Span(from = day("2026-03-05"), until = day("2026-04-01"))))
        assertEquals("2026-03-05 2027-01-02", days(Span(from = day("2026-03-05"), until = day("2028-04-01"))))
        assertNull(days(Span(from = day("2027-01-03"), until = day("2027-02-01"))))
        assertEquals("2027-01-02 2027-01-02", Summary.days(Book(settings = Settings("IDR", 2)), Span(Period.ALL_TIME), today)?.let { "${it.first} ${it.second}" })

        val parts = summary(first = "2026-01-15", last = "2026-03-10").parts
        assertEquals(listOf("2026-01-15 2026-01-31", "2026-02-01 2026-02-28", "2026-03-01 2026-03-10"), parts.map { "${it.first} ${it.last}" })
        assertEquals(31, summary(first = "2026-01-01", last = "2026-01-31").parts.size)
        assertEquals(1, summary(first = "2026-01-05", last = "2026-01-05").parts.size)
        // Not one for each of the years between.
        assertEquals(listOf(2025, 2026, 2027), summary(first = "0001-01-01", last = "2027-01-02").parts.map { it.first.year })
        val nothing = summary(first = "2026-08-01", last = "2026-08-31")
        assertEquals(nothing.atStart.amount, nothing.atEnd.amount)
        assertTrue(nothing.accounts.all { it.lines.isEmpty() } && nothing.categories(Direction.EXPENSE).isEmpty())
    }

    @Test
    fun `without a rate, it is said that something is missing`() {
        val summary = summary(book.copy(rates = Rates()))
        assertEquals(mapOf<String, BigDecimal?>("USD" to null), summary.rates)
        assertEquals(1_500_00, summary.atStart.amount)
        assertContains(SummaryWords(inLanguage(Language.ENGLISH)).notes(summary).last(), "no exchange rate for USD")
    }

    // ---------- The web page ----------

    private fun page(book: Book, language: Language = Language.ENGLISH, first: String = "2026-01-01", last: String = "2026-12-31"): String {
        val context = inLanguage(language)
        val words = SummaryWords(context)
        return StringWriter().also { SummaryPage(Summary(book, day(first), day(last)) { context.getString(it) }, words, Money.of(book, words.locale), today, context.assets).write(it) }.toString()
    }

    @Test
    fun `nothing the user wrote can become part of the page`() {
        val evil = "</script><script>alert(1)</script><img src=x onerror='alert(2)'>\" autofocus onfocus=\"alert(3)"
        val bad = book.copy(
            sourceNames = mapOf(1L to evil, 2L to "& co"), categoryNames = mapOf(1L to evil, 2L to evil), details = mapOf(3L to Details(evil), 6L to Details(evil, person = evil)),
        )
        val page = page(bad)
        assertEquals(1, Regex("<script").findAll(page).count())
        assertFalse("<img" in page)
        assertFalse("\" autofocus" in page)
        assertContains(page, "&lt;img src=x onerror=&#39;alert(2)&#39;&gt;")
        assertEquals("&amp;&lt;&gt;&quot;&#39; \n\uD83C\uDF5C", "&<>\"'\u0000\n\uD83C\uDF5C".safe())
    }

    @Test
    fun `it only runs its own script, and needs nothing else`() {
        val page = page(book)
        val script = page.substringAfter("<script>").substringBefore("</script>")
        val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(script.toByteArray()))
        assertContains(page, "script-src 'sha256-$hash'")
        assertContains(page, "default-src 'none'")
        assertEquals(emptyList(), Regex("https?:|//[a-z]+\\.|@import|url\\(").findAll(page).map { it.value }.toList())
    }

    @Test
    fun `it is in the language of the app, with the amounts of the app`() {
        val english = page(book)
        listOf("<html lang=\"en", "Net worth at the end", "Rp\u00a0900", "Jan 1", "January 2026", "1 USD = ", "value=\"16000\"", "Loans and repayments aren&#39;t").forEach { assertContains(english, it) }
        val indonesian = page(book, Language.INDONESIAN)
        listOf("<html lang=\"id", "Kekayaan bersih di akhir", "31 Des 2026</p>", "Januari 2026", "160.000", "Semua akun").forEach { assertContains(indonesian, it) }
    }

    /** Nobody, and nothing of anybody. To look at it in a browser. */
    @Test
    fun `a year of transactions`() {
        val random = Random(1)
        val categories = listOf("Gaji", "Makan & minum", "Transport", "Belanja", "Tagihan rumah", "Hiburan", "Kesehatan", "Bonus")
        val sources = listOf("Bank Utama", "Dompet", "GoDana", "Dollar savings")
        val notes = listOf("Nasi goreng sama teman-teman kantor di dekat stasiun", "Bensin", "Kopi", "", "Belanja bulanan", "Tiket", "", "Obat")
        var id = 0L
        val transactions = (1..12).flatMap { month ->
            val first = LocalDate.of(2026, month, 1)
            listOf(
                Transaction(++id, 12_500_000_00, Direction.INCOME, 1, first.withDayOfMonth(25), categoryId = 1),
                Transaction(++id, 1_500_000_00, Direction.TRANSFER, 1, first.withDayOfMonth(26), toSourceId = 2),
                Transaction(++id, 1_625_000_00, Direction.TRANSFER, 1, first.withDayOfMonth(27), toSourceId = 4, arrived = 100_00),
            ) + List(25) {
                Transaction(++id, random.nextLong(10, 400) * 1_000_00, Direction.EXPENSE, if (it % 5 == 0) 2 else 1, first.withDayOfMonth(random.nextInt(1, 28)), categoryId = random.nextLong(2, 8))
            } + Transaction(++id, random.nextLong(5, 30) * 1_00, Direction.EXPENSE, 4, first.withDayOfMonth(12), categoryId = 6)
        } + listOf(
            Transaction(++id, 3_000_000_00, Direction.INCOME, 1, LocalDate.of(2026, 3, 20), categoryId = 8),
            Transaction(++id, 750_000_00, Direction.EXPENSE, 1, LocalDate.of(2026, 9, 2), Kind.LENT), Transaction(++id, 2_000_000_00, Direction.INCOME, 1, LocalDate.of(2026, 10, 2), Kind.BORROWED),
            Transaction(++id, 12_345_67, Direction.EXPENSE, 1, LocalDate.of(2026, 11, 2), Kind.CORRECTION),
        )
        val details = transactions.associate { it.id to Details(if (it.direction == Direction.EXPENSE) notes.random(random) else "") } +
            mapOf(id - 2 to Details("Buat servis motor", person = "Budi"), id - 1 to Details(person = "Kantor"))
        val year = Book(
            (Ledger.load(listOf(Source(1, 20_000_000_00, "IDR"), Source(2, 500_000_00, "IDR"), Source(3, 0, "IDR"), Source(4, 250_00, "USD")), (1L..8).toList(), emptyList(), transactions) as Change.Accepted).ledger,
            sources.withIndex().associate { (index, name) -> index + 1L to name }, categories.withIndex().associate { (index, name) -> index + 1L to name }, details = details, settings = Settings("IDR", 2),
            rates = Rates(mapOf("IDR" to BigDecimal("16250.5")), day("2027-01-01")),
        )
        Language.entries.forEach { File("build/summary-${it.tag}.html").writeText(page(year, it)) }
        File("build/summary-month.html").writeText(page(year, first = "2026-11-01", last = "2026-11-30"))
        assertEquals(12 * 29 + 4 + 12 * 2, Regex("<li data-id").findAll(page(year)).count())
    }
}
