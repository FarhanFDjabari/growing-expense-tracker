package djabari.dev.growingexpensetracker.ai

import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.ComponentType
import djabari.dev.growingexpensetracker.spec.Parameter
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import java.io.File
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
    private val unreachable = basic.copy(screens = basic.screens + basic.screens[1].copy(id = "lost"))

    private suspend fun design(provider: AiProvider, text: String = "Hi", conversation: List<Turn> = emptyList()) =
        InterfaceDesigner(provider, basic).design(text, basic, conversation, Book())

    @Test
    fun `a valid answer is used`() = runTest {
        assertEquals(Design.Done("Done", basic), design(FakeProvider(answer("Done", basic))))
        assertEquals(Design.Done("Which one?", null), design(FakeProvider(answer("Which one?"))))
        assertEquals(Design.Done("No camera", null), design(FakeProvider(answer("No camera", result = "not_possible"))))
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
