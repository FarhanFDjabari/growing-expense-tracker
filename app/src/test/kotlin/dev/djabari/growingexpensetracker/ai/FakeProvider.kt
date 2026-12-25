package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.ReadyLayout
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

/** An answer with filled-in transactions, each as JSON. */
fun transactions(vararg transactions: String, message: String = "Please check it") = AiResult.Success(
    """{"language":"English","plan":"","result":"transaction","message":"$message","spec":null,"transactions":[${transactions.joinToString()}]}""",
)

fun spoken(
    amount: String, direction: String = "expense", kind: String = "default", categories: String = "", sources: String = "",
    to: String = "", person: String? = null, notes: String = "", date: String? = null,
): String {
    fun list(text: String) = text.split(',').filter { it.isNotBlank() }.joinToString(prefix = "[", postfix = "]") { "\"${it.trim()}\"" }
    return """{"amount":"$amount","direction":"$direction","kind":"$kind","category_guesses":${list(categories)},""" +
        """"source_guesses":${list(sources)},"to_source_guesses":${list(to)},"person":${person?.let { "\"$it\"" }},""" +
        """"notes":"$notes","date":${date?.let { "\"$it\"" }}}"""
}
