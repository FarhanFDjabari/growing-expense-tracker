package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class LineAssistantTest {
    private suspend fun describe(provider: AiProvider) = ConnectedLineAssistant(provider) { LocalDate.parse("2026-12-25") }.describe("Lunch 45k", "IDR")

    @Test
    fun `transactions are passed on, but nothing impossible`() = runTest {
        val lunch = spoken("45000", categories = "Food,Makan", sources = "cash", notes = "lunch", currency = "IDR")
        val exact = lunch.replace("\"45000\"", "45000.10")
        assertEquals("45000.10", (describe(FakeProvider(transactions(exact))) as Described.Done).transactions.single().amount)
        val good = describe(FakeProvider(transactions(lunch, spoken("20000.5", kind = "lent", person = "Ana"))))
        assertEquals(listOf("45000", "20000.5"), (good as Described.Done).transactions.map { it.amount })
        assertEquals(Described.Done(emptyList()), describe(FakeProvider(transactions())))

        listOf(
            transactions(spoken("45k")), transactions(spoken("0")), transactions(spoken("-5")), transactions(spoken("1,000")), transactions(spoken("")),
            transactions(spoken("5", date = "yesterday")), transactions(spoken("5", date = "2026-02-30")),
            transactions(spoken("5", kind = "repayment")), transactions(spoken("5", direction = "income", kind = "lent")),
            transactions(spoken("5", direction = "transfer", kind = "upcoming")),
            transactions(*Array(SpokenTransaction.MOST + 1) { lunch }), AiResult.Success("not json"),
        ).forEach { bad ->
            val provider = FakeProvider(bad, transactions(lunch))
            assertEquals(1, (describe(provider) as Described.Done).transactions.size, "$bad")
            assertEquals(2, provider.requests.size, "$bad")
            assertEquals(Described.Failed(AiFailure.INVALID_ANSWER), describe(FakeProvider(bad, bad)))
        }
    }

    @Test
    fun `the request has the line, the day and the currency, and nothing else`() = runTest {
        val provider = FakeProvider(transactions(spoken("45000")))
        describe(provider)
        assertEquals("# Today\nFriday 2026-12-25. The currency is IDR\n\n# What the user wrote\nLunch 45k", provider.requests.single().message)
        assertContains(provider.requests.single().responseSchema.toString(), "category_guesses")
    }

    @Test
    fun `of a receipt, only the text is sent, without numbers that say nothing about the payment`() = runTest {
        val provider = FakeProvider(transactions(spoken("45300", notes = "Toko Maju")))
        val text = "TOKO MAJU\nTelp 0812-3456-7890\nTotal  45.300\nKartu 4567 12XX XXXX 3456\n30-12-2026 18:05\nRef 20261230180512\nkasir@tokomaju.id\nRp 1.250.000.000"
        val answer = ConnectedLineAssistant(provider) { LocalDate.parse("2027-01-02") }.readReceipt(text, "IDR")
        assertEquals("45300", (answer as Described.Done).transactions.single().amount)
        assertEquals(
            "# Today\nSaturday 2027-01-02. The currency is IDR\n\n# The text of the receipt\nTOKO MAJU\nTelp …\nTotal  45.300\nKartu …\n30-12-2026 18:05\nRef …\n…\nRp 1.250.000.000",
            provider.requests.single().message,
        )
        // One receipt is one payment.
        val two = transactions(spoken("45300"), spoken("10000"))
        assertEquals(Described.Failed(AiFailure.INVALID_ANSWER), ConnectedLineAssistant(FakeProvider(two, two)).readReceipt(text, "IDR"))
    }

    @Test
    fun `a failure keeps its reason`() = runTest {
        assertEquals(Described.Failed(AiFailure.OFFLINE), describe(FakeProvider(AiResult.Failure(AiFailure.OFFLINE))))
    }
}
