package dev.djabari.growingexpensetracker.transfer

import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectionCsvTest {
    private fun day(text: String) = LocalDate.parse(text)
    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 0, "IDR"), Source(2, 0, "USD")), listOf(1), emptyList(),
                listOf(
                    Transaction(1, 4_500_000, Direction.EXPENSE, 1, day("2026-12-26"), categoryId = 1),
                    Transaction(2, 18_000_000, Direction.TRANSFER, 1, day("2026-12-25"), toSourceId = 2, arrived = 990),
                    Transaction(3, 100, Direction.INCOME, 1, day("2026-12-24")),
                    Transaction(4, 5_000, Direction.EXPENSE, 1, day("2026-12-26"), Kind.UPCOMING, dueDate = day("2026-12-30"), paid = false),
                ),
            ) as Change.Accepted
            ).ledger,
        mapOf(1L to "=Bank", 2L to "Dollars"), mapOf(1L to "Food, drinks"),
        details = mapOf(1L to Details("Lunch \"big\"", time = LocalTime.of(12, 5))), settings = Settings("IDR", 2),
    )

    @Test
    fun `only what was picked, the oldest first`() {
        assertEquals(
            """
            Date,Time,Type,Kind,Amount,Currency,Account,To account,Arrived,Arrived currency,Category,Person,Paid,Notes
            2026-12-25,,transfer,,180000.00,IDR,'=Bank,Dollars,9.90,USD,,,yes,
            2026-12-26,,expense,upcoming,-50.00,IDR,'=Bank,,,,,,no,
            2026-12-26,12:05,expense,,-45000.00,IDR,'=Bank,,,,"Food, drinks",,yes,"Lunch ""big""\"
            """.trimIndent().replace("\\", "") + "\n",
            SelectionCsv.write(book, setOf(1, 2, 4)).replace("\r\n", "\n"),
        )
    }

    @Test
    fun `what an import joined with a dot is written in plain characters`() {
        val imported = book.copy(categoryNames = mapOf(1L to "Food · Coffee"), details = mapOf(1L to Details("Latte · with Rani")))
        val csv = SelectionCsv.write(imported, setOf(1))
        assertEquals(listOf("Food - Coffee", "Latte - with Rani"), Csv.read(csv)!!.rows[1].let { listOf(it[10], it[13]) })
        assertTrue(csv.all { it.code < 128 })
    }

    @Test
    fun `a skipped bill says so`() {
        val bill = book.ledger.transactions.single { !it.paid }.id
        assertEquals("skipped", Csv.read(SelectionCsv.write(book.copy(details = mapOf(bill to Details(skipped = true))), setOf(bill)))!!.rows[1][12])
    }

    /** That format replaces everything, and this file is only a part. */
    @Test
    fun `it can't be taken for a backup`() = assertFalse(Backup.isBackup(Csv.read(SelectionCsv.write(book, setOf(1)))!!))
}
