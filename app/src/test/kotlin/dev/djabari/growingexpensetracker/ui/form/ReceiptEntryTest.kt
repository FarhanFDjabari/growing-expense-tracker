package dev.djabari.growingexpensetracker.ui.form

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.receipts.Originals
import dev.djabari.growingexpensetracker.receipts.Piece
import dev.djabari.growingexpensetracker.receipts.ReaderState
import dev.djabari.growingexpensetracker.receipts.ReceiptProblem
import dev.djabari.growingexpensetracker.receipts.ReceiptReader
import dev.djabari.growingexpensetracker.receipts.ReceiptScanner
import dev.djabari.growingexpensetracker.receipts.TextReader
import dev.djabari.growingexpensetracker.receipts.recorded
import dev.djabari.growingexpensetracker.ui.AttachmentIntake
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.Taken
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** From the file to the filled in form, with everything but the recognition of letters. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptEntryTest {
    private val today = LocalDate.parse("2027-01-02")
    private val book = Book(sourceNames = mapOf(1L to "Dompet", 2L to "BCA"), categoryNames = mapOf(1L to "Belanja bulanan", 2L to "Kopi"), settings = Settings("IDR", 2))
    private val money = Money(Settings("IDR", 2), Locale.US)
    private val folder = File.createTempFile("receipts", "").also {
        it.delete()
        it.mkdirs()
    }
    private val store = AttachmentStore(File(folder, "attachments"))
    private val originals = Originals(File(folder, "originals"))
    private val intake = AttachmentIntake(store, folder, originals)

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    private class FakeReader(var rows: List<String>? = emptyList(), var state: ReaderState = ReaderState.READY) : TextReader {
        var widest = 0
        override suspend fun prepare(onDownload: () -> Unit) = state
        override suspend fun read(picture: Bitmap): List<Piece>? {
            widest = picture.height
            return rows?.mapIndexed { i, row -> Piece(row, 100f, 40f * i, 200f, 20f) }
        }
    }

    private class FakeAssistant(override val isOnPhone: Boolean) : LineAssistant {
        val asked = mutableListOf<String>()
        val answer = CompletableDeferred<Described>()
        override suspend fun describe(line: String, currency: String?, rules: List<SpokenTransaction>): Described {
            asked += line
            return answer.await()
        }
        override suspend fun readReceipt(text: String, currency: String?): Described {
            asked += text
            return answer.await()
        }
    }

    private val reader = FakeReader(listOf("PT INDOMARCO PRISMATAMA", "30.12.26-18:05", "TOTAL 50,900", "TUNAI 100,000", "KEMBALI 49,100"))
    private val scanner = ReceiptScanner(store, reader, originals)

    private fun photo(height: Int = 3000) = ByteArrayOutputStream().also { createBitmap(300, height).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    private fun taken(height: Int = 3000) = (intake.take("Receipt.png") { photo(height).inputStream() } as Taken.Done).attachment

    private fun entry(book: Book = this.book): Entry {
        val empty = TransactionDraft.startingWith(book, today).copy(sourceId = 2)
        return Entry(Filled(empty, "", emptyList(), empty)).also { entry ->
            entry.reader = LineReader.of(book, today, Locale.forLanguageTag("id-ID"))
            entry.receiptReader = ReceiptReader.of(book, today, Locale.forLanguageTag("id-ID"))
            entry.toDraft = { TransactionDraft.of(it, book, money, today, entry.empty) }
        }
    }

    private suspend fun Entry.read(assistant: LineAssistant? = null) = readReceipt(scanner, assistant, "IDR", today)
    private fun Entry.amount() = money.parse(draft.amount)
    private fun found(amount: String, shop: String = "", guesses: List<String> = emptyList()) = Described.Done(listOf(SpokenTransaction(amount, Direction.EXPENSE, categoryGuesses = guesses, notes = shop)))

    @Test
    fun `a photo fills in the form and is attached`() = runTest {
        val entry = entry()
        val receipt = taken()
        entry.take(receipt)
        assertFalse(entry.receipt!!.isRead)
        entry.read()
        assertEquals(5_090_000L, entry.amount())
        entry.draft.run { assertEquals(listOf<Any?>("Indomaret", LocalDate.parse("2026-12-30"), "18:05", 1L, 1L, listOf(receipt)), listOf(notes, date, time.toString(), sourceId, categoryId, attachments)) }
        assertNull(entry.receipt!!.problem)
        // The change confirms it, so there is nothing else to offer.
        assertEquals(emptyList(), entry.receipt!!.others)
        // It was read as the camera made it, and only what is attached is smaller.
        assertEquals(3000, reader.widest)
        assertNull(originals.file(receipt))
        assertEquals(2400, AttachmentIntake.LONGEST_SIDE)
        assertEquals(1, entry.filled.written.size)
        assertFalse(entry.next())
    }

    @Test
    fun `what the user already changed stays, and a receipt is read once`() = runTest {
        val entry = entry()
        entry.take(taken())
        entry.draft = entry.draft.copy(notes = "Untuk kantor", sourceId = 2, amount = "60000")
        entry.read()
        assertEquals(listOf<Any?>("Untuk kantor", 6_000_000L), listOf(entry.draft.notes, entry.amount()))
        reader.rows = listOf("TOTAL 1.000")
        entry.read()
        assertEquals(6_000_000L, entry.amount())
    }

    @Test
    fun `the AI on the phone looks at it by itself`() = runTest {
        reader.rows = listOf("KOPI SNJA", "2 es kopi 45.300", "parkir 90.000")
        val nano = FakeAssistant(isOnPhone = true)
        val entry = entry()
        entry.take(taken())
        val reading = launch { entry.read(nano) }
        while (nano.asked.isEmpty()) delay(10)
        // What the rules found is there while it works.
        assertTrue(entry.asking)
        assertEquals(9_000_000L, entry.amount())
        assertEquals(listOf("45300"), entry.receipt!!.others)
        entry.draft = entry.draft.copy(notes = "Kopi Senja")
        nano.answer.complete(found("45300", "Kopi Snja", listOf("Kopi")))
        reading.join()
        assertEquals(listOf<Any?>(4_530_000L, "Kopi Senja", 2L, nano), listOf(entry.amount(), entry.draft.notes, entry.draft.categoryId, entry.readBy))
        assertEquals(listOf("KOPI SNJA\n2 es kopi 45.300\nparkir 90.000"), nano.asked)
    }

    @Test
    fun `an AI can't change what the receipt confirms, or make up an amount`() = runTest {
        val sure = entry()
        sure.take(taken())
        sure.read(FakeAssistant(true).also { it.answer.complete(found("100000", "Toko Lain")) })
        assertEquals(listOf<Any?>(5_090_000L, "Indomaret"), listOf(sure.amount(), sure.draft.notes))

        reader.rows = listOf("KOPI SENJA", "es kopi 45.300")
        val unsure = entry()
        unsure.take(taken())
        unsure.read(FakeAssistant(true).also { it.answer.complete(found("54300", "Kopi Senja")) })
        assertEquals(4_530_000L, unsure.amount())
        // If it fails, nobody asked for it.
        val failed = entry()
        failed.take(taken())
        failed.read(FakeAssistant(true).also { it.answer.complete(Described.Failed(AiFailure.PHONE_RESTS)) })
        assertEquals(listOf<Any?>(4_530_000L, null), listOf(failed.amount(), failed.problem))
    }

    @Test
    fun `a connected AI gets the text only after a tap`() = runTest {
        reader.rows = listOf("KOPI SENJA", "es kopi 45.300", "parkir 90.000")
        val connected = FakeAssistant(isOnPhone = false)
        val entry = entry()
        entry.take(taken())
        entry.read(connected)
        assertEquals(emptyList(), connected.asked)
        connected.answer.complete(found("45300", "Kopi Senja"))
        entry.askAboutReceipt(connected, "IDR", today)
        assertEquals(1, connected.asked.size)
        assertEquals(listOf<Any?>(4_530_000L, connected), listOf(entry.amount(), entry.readBy))
        // Asked for, its failure is said.
        val wrong = FakeAssistant(false).also { it.answer.complete(found("12345")) }
        entry.askAboutReceipt(wrong, "IDR", today)
        assertEquals(listOf<Any?>(4_530_000L, AiFailure.UNSURE), listOf(entry.amount(), entry.problem))
    }

    @Test
    fun `without a reading it is attached all the same`() = runTest {
        suspend fun problem(state: ReaderState = ReaderState.READY, rows: List<String>? = emptyList()): ReceiptProblem? {
            reader.state = state
            reader.rows = rows
            val entry = entry()
            entry.take(taken())
            entry.read()
            assertEquals(1, entry.draft.attachments.size)
            assertEquals("", entry.draft.amount)
            return entry.receipt!!.problem
        }
        assertEquals(
            listOf(ReceiptProblem.OFFLINE, ReceiptProblem.NOT_YET, ReceiptProblem.NOT_HERE, ReceiptProblem.NO_TEXT, ReceiptProblem.FAILED, ReceiptProblem.NO_AMOUNT),
            listOf(problem(ReaderState.OFFLINE), problem(ReaderState.NOT_YET), problem(ReaderState.NOT_HERE), problem(), problem(rows = null), problem(rows = listOf("Terima kasih"))),
        )
        // With a connection, the same one can be read after all.
        reader.state = ReaderState.OFFLINE
        val entry = entry()
        entry.take(taken())
        entry.read()
        reader.state = ReaderState.READY
        reader.rows = listOf("TOTAL 45.300")
        entry.tryReceiptAgain()
        entry.read()
        assertEquals(listOf<Any?>(4_530_000L, null), listOf(entry.amount(), entry.receipt!!.problem))
    }

    @Test
    fun `in the quick entry, a correction changes only what it names`() = runTest {
        val entry = entry()
        entry.take(taken())
        entry.read()
        suspend fun write(text: String, assistant: LineAssistant? = null) = entry.correct(text, BigDecimal(50_900), assistant, "IDR")
        assertTrue(write("bukan 50rb tapi 45rb"))
        assertEquals(listOf<Any?>(4_500_000L, "Indomaret", LocalDate.parse("2026-12-30"), 1L), entry.draft.run { listOf(entry.amount(), notes, date, sourceId) })
        assertTrue(write("dari bca"))
        assertEquals(listOf<Any?>(4_500_000L, 2L), listOf(entry.amount(), entry.draft.sourceId))
        // A 4 in "shared by 4" isn't an amount. Without the AI on the phone, nobody works it out.
        assertFalse(write("dibagi 4"))
        assertFalse(write("dibagi 4", FakeAssistant(isOnPhone = false)))
        assertEquals(4_500_000L, entry.amount())
        val nano = FakeAssistant(isOnPhone = true).also { it.answer.complete(found("12725")) }
        assertTrue(write("dibagi 4", nano))
        assertEquals(listOf<Any?>(listOf("50900 dibagi 4"), 1_272_500L, "Indomaret", false), listOf(nano.asked, entry.amount(), entry.draft.notes, entry.asking))
        assertEquals(1, entry.draft.attachments.size)
        // Taken away, nothing of it is left.
        entry.forgetReceipt()
        assertEquals(listOf<Any?>(null, entry.empty), listOf(entry.receipt, entry.draft))
    }

    @Test
    fun `another photo takes the place of the first`() = runTest {
        val entry = entry()
        entry.take(taken(200))
        entry.read()
        val better = taken(210)
        entry.take(better)
        assertEquals(listOf(better), entry.draft.attachments)
    }

    @Test
    fun `a form that Android closed goes on with the receipt`() {
        val filled = Filled.from(Attachment("a.jpg", Attachment.JPEG, "a".repeat(64), 5), TransactionDraft.startingWith(book, today))
        val bytes = ByteArrayOutputStream().also { java.io.ObjectOutputStream(it).writeObject(filled) }.toByteArray()
        val back = Entry(java.io.ObjectInputStream(bytes.inputStream()).readObject() as Filled)
        assertFalse(back.receipt!!.isRead)
        assertEquals("a.jpg", back.draft.attachments.single().name)
        assertEquals(emptyList(), back.empty.attachments)
    }

    @Test
    fun `a payment that was recorded before is found`() {
        val receipt = Attachment("a.jpg", Attachment.JPEG, "a".repeat(64), 5)
        fun one(id: Long, amount: Long, date: String, kind: Kind = Kind.DEFAULT, paid: Boolean = true, direction: Direction = Direction.EXPENSE) =
            Transaction(id, amount, direction, 1, LocalDate.parse(date), kind, paid = paid, dueDate = if (kind == Kind.UPCOMING) LocalDate.parse(date) else null)
        fun book(vararg all: Transaction, details: Map<Long, Details> = emptyMap()) =
            Book((Ledger.load(listOf(Source(1, 0, "IDR")), emptyList(), emptyList(), all.toList()) as Change.Accepted).ledger, sourceNames = mapOf(1L to "Dompet"), settings = Settings("IDR", 2), details = details)
        fun Book.find() = recorded(receipt, 4_530_000, "IDR", Direction.EXPENSE, LocalDate.parse("2026-12-30"))
        assertEquals(2, book(one(1, 4_530_000, "2026-12-31"), one(2, 4_530_000, "2026-12-30")).find()!!.transaction.id)
        assertNull(book(one(1, 4_530_000, "2026-12-27"), one(2, 4_530_001, "2026-12-30"), one(3, 4_530_000, "2026-12-30", direction = Direction.INCOME)).find())
        // An open bill isn't a payment yet.
        assertNull(book(one(1, 4_530_000, "2026-12-30", Kind.UPCOMING, paid = false)).find())
        val known = book(one(1, 999, "2026-10-01"), details = mapOf(1L to Details(attachments = listOf(receipt)))).find()!!
        assertEquals(1L to true, known.transaction.id to known.hasReceipt)
    }
}
