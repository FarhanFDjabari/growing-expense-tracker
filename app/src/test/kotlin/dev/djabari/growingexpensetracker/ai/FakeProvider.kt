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
/** An answer about a line, see [LineAssistant]. */
fun transactions(vararg transactions: String) = AiResult.Success("""{"transactions":[${transactions.joinToString()}]}""")

/** The chat noticed that a message is about a payment. */
fun payment(message: String = "You can check it in the form") = AiResult.Success("""{"language":"English","plan":"","result":"transaction","message":"$message","spec":null}""")

fun spoken(
    amount: String, direction: String = "expense", kind: String = "default", categories: String = "", sources: String = "",
    to: String = "", person: String? = null, notes: String = "", date: String? = null, currency: String? = null,
): String {
    fun list(text: String) = text.split(',').filter { it.isNotBlank() }.joinToString(prefix = "[", postfix = "]") { "\"${it.trim()}\"" }
    return """{"amount":"$amount","direction":"$direction","kind":"$kind","category_guesses":${list(categories)},""" +
        """"source_guesses":${list(sources)},"to_source_guesses":${list(to)},"person":${person?.let { "\"$it\"" }},""" +
        """"notes":"$notes","date":${date?.let { "\"$it\"" }},"currency":${currency?.let { "\"$it\"" }}}"""
}

/** The user wanted settings changed, each as "setting value". */
fun settings(message: String, vararg wishes: String, spec: InterfaceSpec? = null) = AiResult.Success(
    """{"language":"English","plan":"","result":"${if (spec == null) "settings" else "interface"}","message":"$message","spec":${spec?.toJson()},"settings":[${
        wishes.joinToString { it.split(' ').let { (setting, value) -> """{"setting":"$setting","value":"$value"}""" } }
    }]}""",
)

/** Remembers what is set, and what was set in between. */
class FakeDesk(vararg now: Pair<AppSetting, String>) : SettingsDesk {
    val now = now.toMap().toMutableMap()
    val written = mutableListOf<String>()
    var refuses = false
    override fun read(setting: AppSetting) = now[setting]
    override suspend fun write(setting: AppSetting, value: String): Boolean {
        if (refuses) return false
        now[setting] = value
        written += "$setting $value"
        return true
    }
}
