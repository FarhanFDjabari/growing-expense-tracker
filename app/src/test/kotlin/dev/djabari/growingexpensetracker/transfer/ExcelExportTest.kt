package dev.djabari.growingexpensetracker.transfer

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
class ExcelExportTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun inLanguage(language: Language): Context =
        app.createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(language.tag)) })

    private fun day(text: String) = LocalDate.parse(text)
    private val book = Book(
        (
            Ledger.load(
                listOf(Source(1, 10_000_000, "IDR"), Source(2, 0, "USD")), listOf(1), listOf(BudgetPost(1, 200_000_000, day("2026-12-01"), cycle = BudgetCycle.MONTHLY, currency = "IDR")),
                listOf(
                    Transaction(1, 4_500_000, Direction.EXPENSE, 1, day("2026-12-26"), categoryId = 1),
                    Transaction(2, 1_800_000, Direction.TRANSFER, 1, day("2026-12-25"), toSourceId = 2, arrived = 990),
                    Transaction(3, 100, Direction.INCOME, 1, day("2026-12-24")),
                    Transaction(4, 5_000, Direction.EXPENSE, 1, day("2026-12-26"), Kind.UPCOMING, dueDate = day("2026-12-30"), paid = false),
                    Transaction(5, 5_000, Direction.EXPENSE, 1, day("2026-12-27"), Kind.UPCOMING, dueDate = day("2026-12-31"), paid = false),
                ),
            ) as Change.Accepted
            ).ledger,
        mapOf(1L to "=Bank & \"Co\" <1>", 2L to "Dollars"), mapOf(1L to "🍜 Café · Makan"), mapOf(1L to "Daily"),
        mapOf(1L to Details("line one\r\nline _x0041_ \u0007two", time = LocalTime.of(12, 0)), 5L to Details(skipped = true)), Settings("IDR", 2),
    )

    private fun export(language: Language = Language.ENGLISH) = inLanguage(language).let { context -> ExcelExport(book) { context.getString(it) } }

    /** What is in each file of the ZIP file. All of it has to be XML. */
    private fun open(bytes: ByteArray): Map<String, Element> = ZipInputStream(bytes.inputStream()).use { zip ->
        generateSequence { zip.nextEntry }.associate { entry ->
            entry.name to DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(zip.readBytes().inputStream()).documentElement
        }
    }

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { found -> List(found.length) { found.item(it) as Element } }

    /** The cells of a sheet, by their place. */
    private fun Map<String, Element>.sheet(number: Int): Map<String, String> {
        val texts = getValue("xl/sharedStrings.xml").all("t").map { it.textContent }
        return getValue("xl/worksheets/sheet$number.xml").all("c").associate { cell ->
            val value = cell.all("v").single().textContent
            cell.getAttribute("r") to if (cell.getAttribute("t") == "s") texts[value.toInt()] else value
        }
    }

    @Test
    fun `everything has a sheet for transactions, accounts and budgets`() {
        val bytes = export().everything()
        // To open it in a spreadsheet.
        File("build/export-test.xlsx").writeBytes(bytes)
        val file = open(bytes)
        assertEquals(listOf("Transactions", "Accounts", "Budgets"), file.getValue("xl/workbook.xml").all("sheet").map { it.getAttribute("name") })

        val transactions = file.sheet(1)
        assertEquals(
            listOf("Date", "Time", "Direction", "Kind", "Amount", "Currency", "Account", "Category", "Notes", "Status", "Due date", "Person", "To account", "Amount arrived", "Currency arrived"),
            ('A'..'O').map { transactions["${it}1"] },
        )
        // The oldest first. Days are counted from the end of 1899, and noon is half a day.
        assertEquals(listOf("46380", "Income", "1.00"), listOf("A2", "C2", "E2").map { transactions[it] })
        assertEquals(listOf("Transfer", "18000.00", "Dollars", "9.90", "USD"), listOf("C3", "E3", "M3", "N3", "O3").map { transactions[it] })
        val lunch = transactions.keys.single { transactions[it] == "🍜 Café · Makan" }.drop(1)
        assertEquals(listOf("46382", "0.5", "-45000.00", "=Bank & \"Co\" <1>", "Paid"), listOf("A", "B", "E", "G", "J").map { transactions[it + lunch] })
        // Without the character that XML doesn't allow, and in a way that Excel doesn't read as an A.
        assertEquals("line one\nline _x005F_x0041_ two", transactions["I$lunch"])
        assertEquals(setOf("Paid", "Unpaid", "Skipped"), (2..6).map { transactions["J$it"] }.toSet())

        assertEquals(listOf("=Bank & \"Co\" <1>", "IDR", "100000.00", "37001.00"), ('A'..'D').map { file.sheet(2)["${it}2"] })
        assertEquals(listOf("Daily", "2000000.00", "IDR", "Monthly", "46357", null), ('A'..'F').map { file.sheet(3)["${it}2"] })
    }

    @Test
    fun `only the picked ones, in the language of the app`() {
        val file = open(export(Language.INDONESIAN).only(setOf(1, 3)))
        assertEquals(listOf("Transaksi"), file.getValue("xl/workbook.xml").all("sheet").map { it.getAttribute("name") })
        assertEquals(listOf("Tanggal", "Pemasukan", "Pengeluaran", null), listOf("A1", "C2", "C3", "C4").map { file.sheet(1)[it] })
    }

    /** Excel calls the file damaged if one of these is broken. */
    @Test
    fun `names and texts keep the rules of Excel`() {
        Language.entries.forEach { language ->
            val names = open(export(language).everything()).getValue("xl/workbook.xml").all("sheet").map { it.getAttribute("name") }
            assertEquals(names.size, names.map { it.lowercase() }.toSet().size, "$names")
            names.forEach { assertTrue(it.length in 1..31 && it.none { char -> char in "[]:*?/\\'" }, it) }
        }
        val hard = "\uD83C" + "🍜".repeat(20_000)
        val texts = open(Workbook.write(listOf(Sheet("A", listOf("x"), listOf(listOf(Cell.Words(hard)), listOf(null), listOf(Cell.Day(day("1899-01-01")))))), 0)).sheet(1)
        assertEquals("🍜".repeat(16_383), texts["A2"])
        assertEquals("1899-01-01", texts["A4"])
        assertEquals(listOf("A", "Z", "AA", "AZ", "BA"), listOf(0, 25, 26, 51, 52).map(Workbook::column))
        assertEquals("12", open(Workbook.write(listOf(Sheet("A", listOf("x"), listOf(listOf(Cell.Number(BigDecimal("12")))))), 0)).sheet(1)["A2"])
    }

    @Test
    fun `an import knows that it can't read it`() {
        assertTrue(Workbook.isOne(export().everything()))
        assertFalse(Workbook.isOne(Csv.encode("record,id")))
        assertFalse(Workbook.isOne(ByteArray(0)))
    }
}
