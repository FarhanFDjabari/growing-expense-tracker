package djabari.dev.growingexpensetracker.ai

import calculation.Direction
import calculation.Kind
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Settings
import djabari.dev.growingexpensetracker.spec.ComponentType
import djabari.dev.growingexpensetracker.spec.InterfaceSpec
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import djabari.dev.growingexpensetracker.spec.SpecChange.Action
import djabari.dev.growingexpensetracker.spec.changesTo
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * The test requests of AI_FLOW.md against the real AI. Only runs with a GEMINI_API_KEY, or with an OPENROUTER_API_KEY and
 * AI_MODEL, and uses a few cents of its credit. It checks what can be checked automatically. A person still has to read the printed answers.
 */
class AiLiveTest {
    private val basic = layout(ReadyLayout.BASIC)
    private val withChart = basic.copy(
        screens = basic.screens.map {
            if (it.id != "home") it else it.copy(components = it.components + layout(ReadyLayout.FULL).screen("charts")!!.components[1])
        },
    )

    private class Request(
        val text: String, val current: InterfaceSpec? = null, val conversation: List<Turn> = emptyList(),
        val expected: (Design.Done) -> Boolean,
    )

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
        Request("How much did I spend on food?", basic) {
            it.message.none(Char::isDigit) && (it.uses(ComponentType.CATEGORY_CHART) || it.spec?.toJson()?.contains("\"category\":\"ask_user\"") == true)
        },
        Request("Add 20 for lunch.", basic) { it.fills("20" to Direction.EXPENSE) },
        Request("Ich möchte nur meine täglichen Ausgaben erfassen.") {
            it.spec != null && it.spec.tabs.size == 1 && it.spec.screens.first().components.size <= 4
        },
        Request("Track what I lent to friends and remind me with a notification.", basic) { it.uses(ComponentType.LOAN_SUMMARY) },
        Request(
            "The second one", basic,
            listOf(
                Turn(true, "Make it better."),
                Turn(false, "What would you like to see: your budgets, your bills, or charts of your spending?"),
            ),
        ) { it.uses(ComponentType.BILL_LIST) },
        Request("Tadi makan siang 45rb pakai gopay sama kopi 28.500", basic) {
            it.fills("45000" to Direction.EXPENSE, "28500" to Direction.EXPENSE) &&
                it.transactions[0].sourceGuesses.any { guess -> guess.contains("gopay", ignoreCase = true) } &&
                it.transactions[0].categoryGuesses.any { guess -> guess.lowercase() in setOf("food", "makan", "makanan") }
        },
        Request("I bought lunch.", basic) { it.spec == null && it.transactions.isEmpty() && '?' in it.message },
        Request("Lent Rani 200 yesterday.", basic) {
            it.fills("200" to Direction.EXPENSE) && it.transactions[0].let { t -> t.kind == Kind.LENT && t.person == "Rani" && t.dateOrNull() == today.minusDays(1) }
        },
        Request("Move 500 from my bank to cash.", basic) {
            it.fills("500" to Direction.TRANSFER) && it.transactions[0].let { t -> t.sourceGuesses.isNotEmpty() && t.toSourceGuesses.isNotEmpty() }
        },
        Request("Netflix 15 every month, due on the 3rd.", basic) {
            it.fills("15" to Direction.EXPENSE) && it.transactions[0].let { t -> t.kind == Kind.SUBSCRIPTION && t.dateOrNull() == LocalDate.parse("2027-01-03") }
        },
        Request("Delete my last expense.", basic) { it.spec == null && it.transactions.isEmpty() },
    )

    private fun Design.Done.fills(vararg expected: Pair<String, Direction>) = spec == null &&
        transactions.map { it.amountOrNull()?.stripTrailingZeros()?.toPlainString() to it.direction } == expected.toList()

    private val today = LocalDate.parse("2026-12-25")

    /** Rough, but enough to notice an answer in the wrong language. */
    private fun inLanguageOf(request: Request, message: String): Boolean {
        val words = message.lowercase().split(Regex("[^\\p{L}]+")).toSet()
        val german = words.intersect(setOf("ich", "und", "der", "die", "das", "deine", "ihre", "habe", "eine", "einen")).size
        val english = words.intersect(setOf("i", "the", "and", "your", "you", "a", "to", "can", "is", "this", "what", "how", "much")).size
        return when {
            request.text.startsWith("Ich") -> german > english
            request.text.startsWith("Tadi") -> english == 0 && german == 0
            else -> english > 0 && german == 0
        }
    }

    private fun Design.Done.isHonest() = spec != null ||
        !Regex("\\b(I|I've|I have) (just )?(added|removed|changed|created|updated|set up|built)\\b", RegexOption.IGNORE_CASE).containsMatchIn(message)

    /** Offers of things the app can't do. Saying that something isn't possible is fine. */
    private fun Design.Done.inventsFeatures() =
        spec == null && '?' in message && Regex("goal|remind|notif|report|saving", RegexOption.IGNORE_CASE).containsMatchIn(message)

    private fun describe(design: Design) = when (design) {
        is Design.Failed -> "FAILED ${design.reason}"
        is Design.Done -> "\"${design.message}\"" + design.transactions.joinToString("") { "\n        $it" } + design.spec?.screens.orEmpty().joinToString("") { screen ->
            "\n        [${screen.title}] " + screen.components.joinToString { it.type.name.lowercase() + (it.label?.let { l -> " '$l'" } ?: "") }
        }
    }

    @Test
    fun `the test requests of the document`() = runBlocking {
        val key = System.getenv("GEMINI_API_KEY")
        val gatewayKey = System.getenv("OPENROUTER_API_KEY")
        assumeTrue("Set GEMINI_API_KEY or OPENROUTER_API_KEY to run this", !key.isNullOrBlank() || !gatewayKey.isNullOrBlank())
        var tokens = 0
        var calls = 0
        val count: (TokenUse) -> Unit = { use ->
            tokens += use.input + use.output + use.thinking
            calls++
        }
        val real = if (gatewayKey.isNullOrBlank()) Gemini({ key }, onTokenUse = count) else object : AiProvider {
            val gateway = Gateway(AiSetup(AiService.OPENROUTER, System.getenv("AI_MODEL") ?: Gateway.SUGGESTED.first()), count)
            override suspend fun generate(request: AiRequest) = gateway.generate(request, gatewayKey)
        }
        val seen = mutableListOf<Pair<AiRequest, AiResult>>()
        val recording = object : AiProvider {
            override suspend fun generate(request: AiRequest) = real.generate(request).also { seen += request to it }
        }
        val designer = InterfaceDesigner(recording, basic) { today }
        // Answers vary, so once isn't enough.
        // AI_ONLY=9 repeats a single request more often, for tuning.
        val only = System.getenv("AI_ONLY")?.toInt()
        val wrong = requests.flatMapIndexed { index, request ->
            if (only != null && only != index + 1) return@flatMapIndexed emptyList()
            println("${index + 1}. ${request.text}")
            (1..if (only != null) 10 else 3).mapNotNull { run ->
                seen.clear()
                if (gatewayKey.isNullOrBlank()) delay(4.seconds) // Free keys allow only a few requests a minute.
                val design = designer.design(request.text, request.current, request.conversation, Book(settings = Settings(if (request.text.startsWith("Tadi")) "IDR" else "USD", 2)))
                val problems = if (design !is Design.Done) listOf("failed") else listOfNotNull(
                    "not what was expected".takeIf { !request.expected(design) },
                    "wrong language".takeIf { !inLanguageOf(request, design.message) },
                    "claims a change that wasn't made".takeIf { !design.isHonest() },
                    "offers something that doesn't exist".takeIf { design.inventsFeatures() },
                    "claims it was saved".takeIf {
                        design.transactions.isNotEmpty() && Regex("\\b(saved|recorded|added)\\b", RegexOption.IGNORE_CASE).containsMatchIn(design.message)
                    },
                    "mentions a correction".takeIf { "correct" in design.message },
                )
                println("   $run ${if (problems.isEmpty()) "ok" else "WRONG: $problems"} ${describe(design)}")
                seen.map { it.first.message }.find { "answer again:\n" in it }
                    ?.let { println("     corrected: " + it.substringAfter("answer again:\n")) }
                if (design is Design.Failed) println("     last answer: ${seen.last().second}")
                if (problems.isEmpty()) null else "${index + 1}/$run $problems"
            }
        }
        println("$calls answers in total, $tokens tokens")
        assertEquals(emptyList(), wrong)
    }
}
