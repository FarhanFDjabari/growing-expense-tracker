package dev.djabari.growingexpensetracker.summary

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.Money
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** On an emulator, because only a real Android can write a PDF. The files stay in the cache, to look at them. */
class SummaryPdfTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val first = LocalDate.of(2026, 1, 1)
    private val last = LocalDate.of(2026, 12, 31)

    private fun write(name: String, book: Book, language: String = "en"): List<Bitmap> {
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(language)) })
        val words = SummaryWords(context)
        val file = File(app.cacheDir, "$name.pdf")
        file.outputStream().use { SummaryPdf(Summary(book, first, last) { context.getString(it) }, words, Money.of(book, words.locale), last.plusDays(2), context.resources).write(it) }
        return PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            List(pdf.pageCount) { index -> pdf.openPage(index).use { page -> createBitmap(page.width, page.height).also { it.eraseColor(Color.WHITE); page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT) } } }
        }
    }

    /** Nothing may be in the margins. */
    private fun Bitmap.isClearAround(): Boolean {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return pixels.indices.all { pixels[it] == Color.WHITE || (it % width in 38..(width - 38) && it / width in 36..(height - 14)) }
    }

    private fun book(transactions: List<Transaction>, names: List<String>, details: Map<Long, Details>) = Book(
        (Ledger.load(listOf(Source(1, 20_000_000_00, "IDR"), Source(2, 500_000_00, "IDR"), Source(3, 250_00, "USD")), (1L..4).toList(), emptyList(), transactions) as Change.Accepted).ledger,
        names.withIndex().associate { (index, name) -> index + 1L to name }, mapOf(1L to "Gaji", 2L to "🍜 Makan & minum", 3L to "Transport", 4L to "Belanja"),
        details = details, settings = Settings("IDR", 2), rates = Rates(mapOf("IDR" to BigDecimal("16250.5")), LocalDate.of(2027, 1, 1)),
    )

    @Test
    fun aYearFillsSeveralPages() {
        val random = Random(1)
        val notes = listOf("Nasi goreng sama teman-teman kantor di dekat stasiun, lalu kopi dan martabak untuk yang di rumah", "Bensin", "Kopi", "", "Belanja bulanan")
        var id = 0L
        val transactions = (1..12).flatMap { month ->
            val start = LocalDate.of(2026, month, 1)
            listOf(
                Transaction(++id, 12_500_000_00, Direction.INCOME, 1, start.withDayOfMonth(25), categoryId = 1), Transaction(++id, 1_500_000_00, Direction.TRANSFER, 1, start.withDayOfMonth(26), toSourceId = 2),
                Transaction(++id, 1_625_000_00, Direction.TRANSFER, 1, start.withDayOfMonth(27), toSourceId = 3, arrived = 100_00),
            ) + List(25) { Transaction(++id, random.nextLong(10, 400) * 1_000_00, Direction.EXPENSE, if (it % 5 == 0) 2 else 1, start.withDayOfMonth(random.nextInt(1, 28)), categoryId = random.nextLong(2, 5)) }
        } + listOf(Transaction(++id, 750_000_00, Direction.EXPENSE, 1, LocalDate.of(2026, 9, 2), Kind.LENT), Transaction(++id, 2_000_000_00, Direction.INCOME, 1, LocalDate.of(2026, 10, 2), Kind.BORROWED))
        val details = transactions.associate { it.id to Details(if (it.direction == Direction.EXPENSE) notes.random(random) else "") } + mapOf(id - 1 to Details("Buat servis motor", person = "Budi"), id to Details(person = "Kantor"))
        val year = book(transactions, listOf("Bank Utama", "Dompet", "Dollar savings"), details)
        listOf("en", "id").forEach { language ->
            val pages = write("summary-$language", year, language)
            assertTrue("${pages.size}", pages.size in 9..20)
            pages.forEachIndexed { index, page -> assertTrue("page ${index + 1}", page.isClearAround()) }
        }
    }

    /** Names without a space and amounts far beyond anybody's stay in their place. */
    @Test
    fun whatIsTooLongStaysOnThePage() {
        val long = "W".repeat(200)
        val transactions = List(40) { Transaction(it + 1L, 9_999_999_999_999_99, if (it % 2 == 0) Direction.INCOME else Direction.EXPENSE, 1, first.plusDays(it.toLong()), categoryId = 1) }
        val pages = write("summary-long", book(transactions, listOf(long, "ا".repeat(300), "🍜".repeat(100)), transactions.associate { it.id to Details(long.repeat(3), person = long) }))
        assertTrue(pages.all { it.isClearAround() })
    }

    @Test
    fun anEmptyBookIsOnePage() {
        assertEquals(1, write("summary-empty", Book(settings = Settings("IDR", 2))).size)
    }
}
