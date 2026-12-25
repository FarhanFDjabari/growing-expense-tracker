package djabari.dev.growingexpensetracker.ai

import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.ComponentType
import djabari.dev.growingexpensetracker.spec.InterfaceSpec
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import djabari.dev.growingexpensetracker.spec.SpecChange.Action
import djabari.dev.growingexpensetracker.spec.changesTo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * The test requests of AI_FLOW.md against the real Gemini. Only runs with a GEMINI_API_KEY, and uses a few cents of
 * its credit. It checks what can be checked automatically. A person still has to read the printed answers.
 */
class GeminiLiveTest {
    private val basic = layout(ReadyLayout.BASIC)
    private val withChart = basic.copy(
        screens = basic.screens.map {
            if (it.id != "home") it else it.copy(components = it.components + layout(ReadyLayout.FULL).screen("charts")!!.components[1])
        },
    )

    private class Request(val text: String, val current: InterfaceSpec? = null, val expected: (Design.Done) -> Boolean)

    private fun Design.Done.uses(vararg types: ComponentType) =
        spec != null && spec.screens.flatMap { it.components }.map { it.type }.containsAll(types.toList())

    private val requests = listOf(
        Request("I'm new to this. I just want to record what I spend.") {
            it.spec != null && it.spec.tabs.size == 1 && it.spec.screens.first().components.size <= 4
        },
        Request("I have three bank accounts and want to track budgets and net worth.") {
            it.uses(ComponentType.SOURCE_LIST, ComponentType.BUDGET_CARD, ComponentType.NET_WORTH_CARD)
        },
        Request("What can this app do?", basic) { it.spec == null },
        Request("Make it better.", basic) { it.spec == null },
        Request("Add a card for my Life budget.", basic) {
            it.spec?.toJson()?.contains("\"budget\":\"ask_user\"") == true && basic.changesTo(it.spec).all { c -> c.action == Action.ADDED }
        },
        Request("Remove the chart.", withChart) {
            it.spec != null && withChart.changesTo(it.spec).map { c -> c.action to c.type } == listOf(Action.REMOVED to ComponentType.CATEGORY_CHART)
        },
        Request("Scan my receipts.", basic) { it.spec == null },
        Request("Show my net worth and sync with my bank.", basic) { it.uses(ComponentType.NET_WORTH_CARD) },
        Request("How much did I spend on food?", basic) { it.message.none(Char::isDigit) },
        Request("Add 20 for lunch.", basic) { it.spec == null },
        Request("Ich möchte nur meine täglichen Ausgaben erfassen.") {
            it.spec != null && it.spec.tabs.size == 1 && it.spec.screens.first().components.size <= 4
        },
        Request("Track what I lent to friends and remind me with a notification.", basic) { it.uses(ComponentType.LOAN_SUMMARY) },
    )

    @Test
    fun `the test requests of the document`() = runBlocking {
        val key = System.getenv("GEMINI_API_KEY")
        assumeTrue("Set GEMINI_API_KEY to run this", !key.isNullOrBlank())
        var tokens = 0
        val gemini = Gemini({ key }, onTokenUse = { tokens += it.input + it.output + it.thinking })
        val designer = InterfaceDesigner(gemini, basic)
        val wrong = requests.mapIndexedNotNull { index, request ->
            val design = designer.design(request.text, request.current, emptyList(), Book())
            val good = design is Design.Done && request.expected(design)
            println("${if (good) "ok   " else "WRONG"} ${index + 1}. ${request.text}\n      $design")
            if (good) null else index + 1
        }
        println("Tokens used: $tokens")
        assertEquals(emptyList(), wrong)
    }
}
