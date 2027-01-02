package dev.djabari.growingexpensetracker.nano

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import calculation.Direction
import calculation.Kind
import com.google.mlkit.genai.common.GenAiException
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NanoTest {
    private class FakeModel(var status: NanoStatus = NanoStatus.READY, var answer: NanoAnswer = NanoAnswer.Text("[]")) : NanoModel {
        /** What would have started Google's library. */
        val used = mutableListOf<String>()
        var downloadFails = false
        override val isLikely = true
        override suspend fun status() = status.also { used += "status" }
        override fun download(): Flow<Long> = flow {
            used += "download"
            emit(700)
            if (downloadFails) throw GenAiException(null, GenAiException.ErrorCode.NOT_ENOUGH_DISK_SPACE)
            status = NanoStatus.READY
        }
        override suspend fun ask(prompt: String) = answer.also { used += prompt }
    }

    private val stored: SharedPreferences = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_nano", Context.MODE_PRIVATE)
    private val model = FakeModel()
    private val today = LocalDate.parse("2026-12-27")
    private val rules = LineReader(listOf("Bank BCA", "Dompet"), mapOf("IDR" to setOf("Rp"), "USD" to setOf("$")), today, monthFirst = false)

    @Test
    fun `a receipt is read into one payment`() = runTest {
        model.answer = NanoAnswer.Text("```json\n{\"total\":45300,\"shop\":\"Kopi Senja\",\"about\":\"coffee\",\"paid_with\":\"OVO\"}\n```")
        val assistant = NanoLineAssistant(nano()) { today }
        val read = (assistant.readReceipt("KOPI SENJA\nTotal  45.300\nOVO", "IDR") as Described.Done).transactions.single()
        assertEquals(listOf("45300", "Kopi Senja", listOf("OVO")), listOf(read.amount, read.notes, read.sourceGuesses))
        assertTrue("Coffee" in read.categoryGuesses)
        assertTrue(model.used.last().endsWith("Receipt:\nKOPI SENJA\nTotal  45.300\nOVO\nJSON:"))
        // A long one loses its middle, and still has the name and the total.
        assistant.readReceipt("KOPI SENJA\n" + "Es kopi  1  20.000\n".repeat(400) + "Total  8.000.000", "IDR")
        assertTrue(model.used.last().length < 4500 && "KOPI SENJA" in model.used.last() && "Total  8.000.000" in model.used.last())
        // Nothing there, and something that isn't an answer.
        model.answer = NanoAnswer.Text("{}")
        assertEquals("", (assistant.readReceipt("x", "IDR") as Described.Done).transactions.single().amount)
        model.answer = NanoAnswer.Text("I can't read that")
        assertEquals(Described.Failed(AiFailure.UNSURE), assistant.readReceipt("x", "IDR"))
    }

    private fun nano() = Nano(stored, model, CoroutineScope(Dispatchers.Unconfined))
    private suspend fun describe(line: String, answer: String): Described {
        model.answer = NanoAnswer.Text(answer)
        return NanoLineAssistant(nano()) { today }.describe(line, "IDR", rules.read(line))
    }
    private suspend fun read(line: String, answer: String): List<SpokenTransaction> = (describe(line, answer) as Described.Done).transactions

    @Test
    fun `nothing of Google's starts before the user turns it on, or after they turned it off`() {
        val nano = nano()
        nano.check()
        nano.download()
        assertFalse(nano.state.value.isReady)
        assertEquals(emptyList(), model.used)
        nano.turnOn()
        assertTrue(nano.state.value.isReady)
        assertEquals(listOf("status"), model.used)
        // Also not when the app starts again.
        assertTrue(nano().state.value.isReady)
        assertEquals(listOf("status"), model.used)
        nano.turnOff()
        nano.check()
        assertEquals(Nano.State(), nano().state.value)
        assertEquals(listOf("status"), model.used)
    }

    @Test
    fun `a phone without it turns it off again and says why`() {
        model.status = NanoStatus.NOT_AVAILABLE
        val nano = nano()
        nano.turnOn()
        assertEquals(Nano.State(on = false, NanoStatus.NOT_AVAILABLE), nano.state.value)
        assertFalse(nano().state.value.on)
    }

    @Test
    fun `a download can fail and be tried again`() {
        model.status = NanoStatus.DOWNLOADABLE
        model.downloadFails = true
        val nano = nano()
        nano.turnOn()
        assertEquals(NanoStatus.DOWNLOADABLE, nano.state.value.status)
        nano.download()
        assertTrue(nano.state.value.downloadFailed && !nano.state.value.isReady)
        model.downloadFails = false
        nano.download()
        assertTrue(nano.state.value.isReady && !nano.state.value.downloadFailed)
    }

    @Test
    fun `a download that Android started is noticed when it ends`() {
        model.status = NanoStatus.DOWNLOADING
        val nano = nano()
        nano.turnOn()
        assertEquals(NanoStatus.DOWNLOADING, nano.state.value.status)
        model.status = NanoStatus.READY
        nano.check()
        assertTrue(nano.state.value.isReady)
    }

    @Test
    fun `if Android removed it, the app notices`() = runTest {
        val nano = nano()
        nano.turnOn()
        model.answer = NanoAnswer.Failed(AiFailure.PHONE_NOT_READY)
        model.status = NanoStatus.DOWNLOADABLE
        assertEquals(Described.Failed(AiFailure.PHONE_NOT_READY), NanoLineAssistant(nano) { today }.describe("kopi 20rb", "IDR"))
        assertFalse(nano.state.value.isReady)
    }

    @Test
    fun `it gets the line and nothing else about the user`() = runTest {
        describe("kopi\n 20rb", "[]")
        assertEquals(listOf(NanoInstructions.RULES + "## Now\nLine: kopi 20rb\nJSON:"), model.used)
    }

    @Test
    fun `it works out sums, and the rules keep the account and the day`() = runTest {
        val one = read("kemarin makan malam 300rb dibagi 4 dari bca", """[{"amount":75000,"type":"expense","from":"b c a","notes":"makan malam"}]""").single()
        assertEquals("75000" to "2026-12-26", one.amount to one.date)
        assertEquals(listOf("Bank BCA") to "makan malam", one.sourceGuesses to one.notes)
        assertTrue(one.categoryGuesses.isNotEmpty())
    }

    @Test
    fun `an amount that doesn't follow from the line is refused`() = runTest {
        listOf(
            "makan bakso dua mangkok 40rb" to """[{"amount":8000,"type":"expense"}]""",
            "nonton 100rb, popcorn 45rb, parkir 5rb" to """[{"amount":14500,"type":"expense"}]""",
            "kopi 20rb" to """[{"amount":2000,"type":"expense"}]""",
            "coffee $3.50" to """[{"amount":4,"type":"expense"}]""",
            "kopi" to """[{"amount":20000,"type":"expense"}]""",
            "kopi 20rb" to """[{"amount":-20000,"type":"expense"}]""",
            "kopi 20rb" to "I can't do that",
        ).forEach { (line, answer) -> assertEquals(Described.Failed(AiFailure.UNSURE), describe(line, answer), line) }
    }

    @Test
    fun `cents and other currencies stay exact`() = runTest {
        val one = read("2 coffees at $3.50 each", """[{"amount":7,"type":"expense","notes":"coffees"}]""").single()
        assertEquals("7" to "USD", one.amount to one.currency)
        assertEquals("33.33", read("dinner $100 split by 3", """[{"amount":33.33,"type":"expense","notes":"dinner"}]""").single().amount)
    }

    @Test
    fun `it can't turn an expense into a transfer or a bill that repeats`() = runTest {
        val transfer = read("tiket kereta 135.500", """[{"amount":135500,"type":"transfer","notes":"tiket kereta"}]""").single()
        assertEquals(Direction.EXPENSE, transfer.direction)
        val monthly = read("paket data 3 bulan 150rb", """[{"amount":150000,"type":"subscription","notes":"paket data"}]""").single()
        assertEquals(Kind.DEFAULT, monthly.kind)
        // Nor lent into borrowed, where the rules know the word.
        val borrowed = read("pinjam 100rb dari Rani", """[{"amount":100000,"type":"lent","person":"Rani"}]""").single()
        assertEquals(Direction.INCOME to Kind.BORROWED, borrowed.direction to borrowed.kind)
    }

    @Test
    fun `what it reads can always be used in the form`() = runTest {
        val read = read("dikasih mama 200rb", """[{"amount":200000,"type":"income","to":"dompet","notes":"mama"}]""")
        assertEquals(emptyList(), read.flatMapIndexed { i, one -> one.problems(i) })
        assertEquals(Direction.INCOME to listOf("dompet"), read.single().direction to read.single().sourceGuesses)
    }
}
