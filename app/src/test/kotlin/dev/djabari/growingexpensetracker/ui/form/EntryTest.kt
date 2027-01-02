package dev.djabari.growingexpensetracker.ui.form

import calculation.Direction
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.ui.Money
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class EntryTest {
    private val today = LocalDate.parse("2026-12-27")
    private val book = Book(sourceNames = mapOf(1L to "Dompet"), settings = Settings("IDR", 2))
    private val money = Money(Settings("IDR", 2), Locale.US)
    private val empty = TransactionDraft.startingWith(book, today)
    private val entry = Entry(Filled(empty, "", emptyList(), empty)).also {
        it.reader = LineReader(book.sourceNames.values, mapOf("IDR" to setOf("Rp")), today, monthFirst = false)
        it.toDraft = { spoken -> TransactionDraft.of(spoken, book, money, today, empty) }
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

    private fun done(amount: String) = Described.Done(listOf(SpokenTransaction(amount, Direction.EXPENSE, notes = "makan malam")))
    private suspend fun hear(words: String, assistant: LineAssistant?) {
        entry.hear(words)
        entry.readHeard(assistant, "IDR")
    }

    private fun amount() = money.parse(entry.draft.amount)

    @Test
    fun `the AI on the phone reads what was said right away`() = runTest {
        val nano = FakeAssistant(isOnPhone = true)
        val hearing = launch { hear("makan malam 300rb dibagi 4", nano) }
        runCurrent()
        // The rules' reading is there while it works.
        assertTrue(entry.asking)
        assertEquals(30_000_000L, amount())
        nano.answer.complete(done("75000"))
        hearing.join()
        assertEquals(listOf("makan malam 300rb dibagi 4"), nano.asked)
        assertEquals(7_500_000L, amount())
        assertFalse(entry.asking)
        // It says who did that, until the user goes on.
        assertEquals(nano, entry.readBy)
        entry.write("makan malam 300rb")
        assertNull(entry.readBy)
    }

    @Test
    fun `a connected AI doesn't get what was said without a tap`() = runTest {
        val connected = FakeAssistant(isOnPhone = false)
        hear("kopi 20rb", connected)
        hear("dari dompet", null)
        assertEquals(emptyList(), connected.asked)
        assertEquals("kopi 20rb dari dompet", entry.line)
        assertEquals(2_000_000L, amount())
    }

    @Test
    fun `noise isn't given to the AI, and the user is told`() = runTest {
        val nano = FakeAssistant(isOnPhone = true)
        hear("eh anu gitu deh", nano)
        assertEquals(emptyList(), nano.asked)
        assertTrue(entry.noAmountHeard)
        assertNull(amount())
        // It goes as soon as the user corrects it.
        entry.write("eh anu gitu deh 20rb")
        assertFalse(entry.noAmountHeard)
        entry.write("")
        nano.answer.complete(done("45000"))
        hear("makan siang empat puluh lima ribu", nano)
        assertFalse(entry.noAmountHeard)
        assertEquals(1, nano.asked.size)
    }

    @Test
    fun `an answer about words that changed since is thrown away`() = runTest {
        val nano = FakeAssistant(isOnPhone = true)
        val hearing = launch { hear("makan malam 300rb dibagi 4", nano) }
        runCurrent()
        entry.write("makan malam 200rb")
        assertFalse(entry.asking)
        nano.answer.complete(done("75000"))
        hearing.join()
        assertEquals(20_000_000L, amount())
    }

    @Test
    fun `saving one of several while it reads goes on with the next`() = runTest {
        val nano = FakeAssistant(isOnPhone = true)
        val hearing = launch { hear("kopi 20rb, parkir 5rb", nano) }
        runCurrent()
        assertTrue(entry.next())
        assertFalse(entry.asking)
        nano.answer.complete(done("75000"))
        hearing.join()
        assertEquals(500_000L, amount())
    }

    @Test
    fun `it only says that it failed if the user asked, or if the amount is uncertain`() = runTest {
        suspend fun fail(reason: AiFailure, byItself: Boolean): AiFailure? {
            val nano = FakeAssistant(isOnPhone = true).apply { answer.complete(Described.Failed(reason)) }
            entry.write("")
            if (byItself) hear("kopi 20rb", nano) else entry.run { write("kopi 20rb"); ask(nano, "IDR") }
            assertEquals(2_000_000L, amount())
            return entry.problem
        }
        assertNull(fail(AiFailure.PHONE_RESTS, byItself = true))
        assertEquals(AiFailure.UNSURE, fail(AiFailure.UNSURE, byItself = true))
        assertEquals(AiFailure.PHONE_RESTS, fail(AiFailure.PHONE_RESTS, byItself = false))
    }
}
