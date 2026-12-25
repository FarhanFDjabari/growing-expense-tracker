package djabari.dev.growingexpensetracker.ai

import djabari.dev.growingexpensetracker.spec.InterfaceSpec
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import java.io.File
import kotlinx.serialization.json.Json

/** Gives prepared answers and remembers what it was asked. */
class FakeProvider(vararg answers: AiResult) : AiProvider {
    private val answers = ArrayDeque(answers.toList())
    val requests = mutableListOf<AiRequest>()

    fun then(vararg more: AiResult) {
        answers += more
    }

    override suspend fun generate(request: AiRequest): AiResult {
        requests += request
        return answers.removeFirst()
    }
}

fun layout(layout: ReadyLayout) = InterfaceSpec.parse(File("src/main/assets/${layout.file}").readText())

fun answer(message: String, spec: InterfaceSpec? = null, result: String = if (spec == null) "answer" else "interface") =
    AiResult.Success("""{"language":"English","plan":"","result":"$result","message":${Json.encodeToString(message)},"spec":${spec?.toJson()}}""")
