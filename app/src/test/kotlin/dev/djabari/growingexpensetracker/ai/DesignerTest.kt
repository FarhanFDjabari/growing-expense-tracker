package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

@OptIn(ExperimentalCoroutinesApi::class)
class DesignerTest {
    private val basic = layout(ReadyLayout.BASIC)
    private val book = Book(settings = Settings("IDR", 2))
    private val unreachable = basic.copy(screens = basic.screens + basic.screens[1].copy(id = "lost"))

    private suspend fun design(provider: AiProvider, text: String = "Hi", conversation: List<Turn> = emptyList()) =
        InterfaceDesigner(provider, basic) { LocalDate.parse("2026-12-25") }.design(text, basic, conversation, book)

    @Test
    fun `a valid answer is used`() = runTest {
        assertEquals(Design.Done("Done", basic), design(FakeProvider(answer("Done", basic))))
        assertEquals(Design.Done("Which one?", null), design(FakeProvider(answer("Which one?"))))
        assertEquals(Design.Done("No camera", null), design(FakeProvider(answer("No camera", result = "not_possible"))))
    }

    @Test
    fun `a tab that only repeats another one is taken out without asking again`() = runTest {
        val full = layout(ReadyLayout.FULL)
        val filled = full.copy(
            screens = full.screens.map { screen ->
                when (screen.id) {
                    "home" -> screen.copy(components = screen.components + full.screen("budgets")!!.components)
                    "budgets" -> screen.copy(components = listOf(ComponentSpec("filler", ComponentType.TRANSACTION_LIST)))
                    else -> screen
                }
            },
        )
        val provider = FakeProvider(answer("Done", filled))
        val spec = (design(provider) as Design.Done).spec!!
        assertEquals(1, provider.requests.size)
        assertEquals(listOf("home", "history", "accounts", "charts"), spec.tabs.map { it.screen })
    }

    @Test
    fun `an invalid answer is sent back once, with what is wrong`() = runTest {
        val provider = FakeProvider(answer("Oops", unreachable), answer("Fixed", basic))
        assertEquals(Design.Done("Fixed", basic), design(provider, "Add a chart"))
        val second = provider.requests[1].message
        assertContains(second, "Add a chart")
        assertContains(second, "Screen 'lost' can't be reached from a tab")
        assertContains(second, "\"Oops\"")
    }

    @Test
    fun `two invalid answers in a row change nothing`() = runTest {
        listOf(
            AiResult.Success("not json"),
            AiResult.Success("""{"language":"English","plan":"","result":"interface","message":"No spec","spec":null}"""),
            AiResult.Success("""{"language":"English","plan":"","result":"dance","message":"?","spec":null}"""),
            AiResult.Success("""{"language":"English","plan":"Add a chart","result":"not_possible","message":"Can't","spec":null}"""),
            answer("", basic),
            answer("Both", basic, result = "answer"),
        ).forEach {
            val provider = FakeProvider(it, answer("Oops", unreachable))
            assertEquals(Design.Failed(AiFailure.INVALID_ANSWER), design(provider), "$it")
            assertEquals(2, provider.requests.size)
        }
    }

    @Test
    fun `transactions are passed on, but nothing impossible`() = runTest {
        val lunch = spoken("45000", categories = "Food,Makan", sources = "cash", notes = "lunch")
        val exact = lunch.replace("\"45000\"", "45000.10")
        assertEquals("45000.10", (design(FakeProvider(transactions(exact))) as Design.Done).transactions.single().amount)
        val good = design(FakeProvider(transactions(lunch, spoken("20000.5", kind = "lent", person = "Ana"))))
        assertEquals(listOf("45000", "20000.5"), (good as Design.Done).transactions.map { it.amount })
        assertEquals(null, good.spec)

        listOf(
            transactions(spoken("45k")), transactions(spoken("0")), transactions(spoken("-5")), transactions(spoken("1,000")),
            transactions(spoken("5", date = "yesterday")), transactions(spoken("5", date = "2026-02-30")),
            transactions(spoken("5", kind = "repayment")), transactions(spoken("5", direction = "income", kind = "lent")),
            transactions(spoken("5", direction = "transfer", kind = "upcoming")), transactions(),
            transactions(*Array(SpokenTransaction.MOST + 1) { lunch }),
            AiResult.Success("""{"language":"English","plan":"","result":"answer","message":"Hi","spec":null,"transactions":[$lunch]}"""),
        ).forEach { bad ->
            val provider = FakeProvider(bad, transactions(lunch))
            assertEquals(1, (design(provider) as Design.Done).transactions.size, "$bad")
            assertEquals(2, provider.requests.size, "$bad")
        }
    }

    @Test
    fun `without an interface it has to build one first`() = runTest {
        val provider = FakeProvider(transactions(spoken("5")), answer("Here", basic))
        val design = InterfaceDesigner(provider, basic).design("Lunch 5", null, emptyList(), book)
        assertEquals(Design.Done("Here", basic), design)
        assertContains(provider.requests[1].message, "There is no interface yet")
    }

    @Test
    fun `a busy provider is tried three times, waiting longer each time`() = runTest {
        val busy = AiResult.Failure(AiFailure.UNAVAILABLE)
        val limited = AiResult.Failure(AiFailure.RATE_LIMITED)
        assertEquals(Design.Done("Done", basic), design(FakeProvider(busy, limited, answer("Done", basic))))
        assertEquals(8_000, currentTime)
        assertEquals(Design.Failed(AiFailure.UNAVAILABLE), design(FakeProvider(busy, busy, busy)))
    }

    @Test
    fun `other failures aren't retried`() = runTest {
        AiFailure.entries.filter { it != AiFailure.UNAVAILABLE && it != AiFailure.RATE_LIMITED }.forEach {
            val provider = FakeProvider(AiResult.Failure(it))
            assertEquals(Design.Failed(it), design(provider))
            assertEquals(1, provider.requests.size)
        }
    }

    @Test
    fun `the request has the catalog, the interface and the last messages`() = runTest {
        val provider = FakeProvider(answer("Done", basic))
        val conversation = List(8) { Turn(it % 2 == 0, "message $it", if (it == 7) "The user undid this change." else null) }
        design(provider, "Newest", conversation)
        val request = provider.requests.single()
        ComponentType.entries.forEach { assertContains(request.instructions, "\n${it.name.lowercase()}: ") }
        Parameter.entries.filter { it != Parameter.SOURCE && it != Parameter.BUDGET && it != Parameter.CATEGORY }
            .forEach { assertContains(request.instructions, "- ${it.name.lowercase()}: ") }
        assertContains(request.message, basic.toJson())
        assertContains(request.message, "Friday 2026-12-25. The currency is IDR")
        assertFalse("message 1" in request.message)
        assertContains(request.message, "User: message 2")
        assertContains(request.message, "You: message 7\n(The user undid this change.)")
        assertContains(request.message, "# New message from the user\nNewest")
        println("Instructions: ${request.instructions.length} characters, schema: ${request.responseSchema.toString().length}")
    }

    /** SPEC_FORMAT.md shows the schema that is really sent. */
    @Test
    fun `the schema in the format document is the one in use`() {
        val document = File("../SPEC_FORMAT.md").readText().substringAfter("## JSON Schema").substringAfter("```json\n").substringBefore("```")
        assertEquals(Prompt.responseSchema, Json.parseToJsonElement(document))
    }
}
