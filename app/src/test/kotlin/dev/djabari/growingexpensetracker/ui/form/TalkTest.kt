package dev.djabari.growingexpensetracker.ui.form

import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.entry.Correction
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TalkTest {
    private val today = LocalDate.parse("2026-12-27")
    private val book = Book(
        (Ledger.load(listOf(Source(1, 0), Source(2, 0)), listOf(1, 2), emptyList(), emptyList()) as Change.Accepted).ledger,
        sourceNames = mapOf(1L to "Bank BCA", 2L to "Dompet"), categoryNames = mapOf(1L to "Makan", 2L to "Transport"), settings = Settings("IDR", 2),
    )
    private val money = Money(Settings("IDR", 2), Locale.US)
    private val empty = TransactionDraft(today, sourceId = 1)
    private val talk = Talk(empty).also {
        it.reader = LineReader(book.sourceNames.values, mapOf("IDR" to setOf("Rp")), today, monthFirst = false)
        it.toDraft = { spoken, start -> TransactionDraft.of(spoken, book, money, today, start) }
    }

    private class FakeAssistant(override val isOnPhone: Boolean = true) : LineAssistant {
        val asked = mutableListOf<String>()
        var answer = CompletableDeferred<Described>()
        override suspend fun describe(line: String, currency: String?, rules: List<SpokenTransaction>): Described {
            asked += line
            return answer.await()
        }
        fun says(amount: String, notes: String) = apply { answer = CompletableDeferred(Described.Done(listOf(SpokenTransaction(amount, Direction.EXPENSE, notes = notes)))) }
        override suspend fun readReceipt(text: String, currency: String?): Described = error("Not here")
    }

    private suspend fun say(text: String, assistant: LineAssistant? = null) {
        talk.write(text)
        talk.send(assistant, "IDR")
    }

    /** What is on the cards. */
    private fun shown() = talk.cards.map { card ->
        listOfNotNull(
            money.parse(card.amount)?.div(100), card.notes, book.sourceNames[card.sourceId] ?: "?", card.direction.name.lowercase().takeIf { card.direction != Direction.EXPENSE },
            card.date.toString().drop(5).takeIf { card.date != today }, card.time,
        ).joinToString(" ")
    }

    @Test
    fun `nothing is shown before it is sent`() = runTest {
        talk.write("makan siang 45rb")
        assertEquals(emptyList(), talk.cards)
        talk.send(null, "IDR")
        assertEquals(listOf("45000 makan siang Bank BCA"), shown())
        assertEquals("" to "makan siang 45rb", talk.line to talk.said)
        assertEquals(1L, talk.cards.single().categoryId)
    }

    @Test
    fun `a correction changes only what it names`() = runTest {
        say("makan siang 45rb")
        say("bukan, 50rb")
        assertEquals(listOf("50000 makan siang Bank BCA"), shown())
        say("dari dompet")
        say("kemarin jam 7 malam")
        assertEquals(listOf("50000 makan siang Dompet 12-26 19:00"), shown())
        say("bukan makan siang tapi taksi")
        assertEquals(listOf("50000 taksi Dompet 12-26 19:00"), shown())
        assertEquals(2L, talk.cards.single().categoryId)
        say("bukan 50rb tapi 60rb")
        say("eh salah, 65rb")
        assertEquals(listOf("65000 taksi Dompet 12-26 19:00"), shown())
        assertEquals("", talk.line)
    }

    @Test
    fun `the words around a correction aren't a part of it`() {
        mapOf(
            "no, 50k" to "50k", "bukan, 50rb" to "50rb", "bukan 50rb tapi 45rb" to "45rb", "45rb bukan 50rb" to "45rb", "it was 20" to "20",
            "harusnya dari dompet" to "dari dompet", "eh maaf salah, kemarin" to "kemarin", "actually, coffee" to "coffee", "20 not 30" to "20",
            "sama Rani" to "sama Rani", "no" to "no", "notebook 20k" to "notebook 20k", "nota 5rb" to "nota 5rb",
        ).forEach { (text, right) -> assertEquals(right, Correction.of(text), text) }
        assertTrue(listOf("dibagi 4", "split by 3", "diskon 10%", "x2", "2x").all(Correction::needsTheRest))
        assertFalse(listOf("50rb", "dari dompet", "taxi", "xl 50rb", "exit 5").any(Correction::needsTheRest))
    }

    @Test
    fun `sharing it is read together with what was said`() = runTest {
        val nano = FakeAssistant().says("300000", "makan malam")
        say("makan malam 300rb", nano)
        nano.says("75000", "makan malam")
        say("dibagi 4", nano)
        assertEquals(listOf("makan malam 300rb", "makan malam 300rb dibagi 4"), nano.asked)
        assertEquals(listOf("75000 makan malam Bank BCA"), shown())
        assertEquals(nano, talk.readBy)
    }

    @Test
    fun `more words are added, and what was changed on the card stays`() = runTest {
        say("makan siang 45rb")
        talk.change(talk.cards.single().copy(sourceId = 2))
        say("sama Rani")
        assertEquals(listOf("45000 makan siang sama Rani Dompet"), shown())
    }

    @Test
    fun `revising puts the text back and starts again`() = runTest {
        say("makan siang 45rb")
        talk.revise()
        assertEquals("makan siang 45rb", talk.line)
        say("kopi 20rb dari dompet")
        assertEquals(listOf("20000 kopi Dompet"), shown())
        assertFalse(talk.revises)
    }

    @Test
    fun `without an amount the text stays in the box`() = runTest {
        val nano = FakeAssistant()
        say("eh anu gitu", nano)
        assertTrue(talk.noAmount)
        assertEquals("eh anu gitu" to emptyList(), talk.line to talk.cards)
        assertEquals(emptyList(), nano.asked)
        talk.write("kopi 20rb")
        assertFalse(talk.noAmount)
    }

    @Test
    fun `the AI on the phone is asked before anything is shown, and a connected one only on request`() = runTest {
        val nano = FakeAssistant()
        talk.write("makan malam 300rb dibagi 4")
        val sending = launch { talk.send(nano, "IDR") }
        runCurrent()
        assertTrue(talk.asking)
        // Otherwise the user could add the wrong amount in the meantime.
        assertEquals(emptyList(), talk.cards)
        nano.answer.complete(Described.Failed(AiFailure.PHONE_RESTS))
        sending.join()
        assertEquals(listOf("300000"), shown().map { it.substringBefore(' ') })
        assertNull(talk.problem)

        val connected = FakeAssistant(isOnPhone = false).says("75000", "makan malam")
        talk.revise()
        talk.send(connected, "IDR")
        assertEquals(emptyList(), connected.asked)
        talk.ask(connected, "IDR")
        assertEquals(listOf("75000 makan malam Bank BCA"), shown())
    }

    @Test
    fun `several payments are several cards, and a correction is about the chosen one`() = runTest {
        say("kopi 20rb, parkir 5rb")
        assertEquals(2, talk.cards.size)
        talk.current = 1
        say("bukan, 6rb")
        assertEquals(listOf("20000 kopi Bank BCA", "6000 parkir Bank BCA"), shown())
        // The chosen one comes first in the form.
        assertEquals(listOf("parkir", "kopi"), talk.filled().written.map { it.notes })
        talk.remove(0)
        assertEquals(listOf("6000 parkir Bank BCA"), shown())
        assertEquals(0, talk.current)
        talk.remove(0)
        assertEquals("" to emptyList(), talk.said to talk.cards)
    }

    @Test
    fun `an expense can become income or a loan`() = runTest {
        say("dikasih mama 200rb")
        say("bukan, dapat dari mama")
        assertEquals(Direction.INCOME, talk.cards.single().direction)
        assertEquals(200_000_00L, money.parse(talk.cards.single().amount))
        say("eh, pinjam dari Rani")
        assertEquals(Kind.BORROWED to "Rani", talk.cards.single().let { it.kind to it.person })
    }

    @Test
    fun `it survives Android closing the app`() = runTest {
        say("kopi 20rb, parkir 5rb")
        talk.current = 1
        talk.write("bukan")
        assertEquals(talk.kept, Talk(empty, talk.kept).kept)
    }
}
