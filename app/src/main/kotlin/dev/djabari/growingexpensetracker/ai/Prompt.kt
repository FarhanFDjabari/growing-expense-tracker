package dev.djabari.growingexpensetracker.ai

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.spec.BillStatus
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Setting
import dev.djabari.growingexpensetracker.spec.TabIcon
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** One line of the conversation, as the AI sees it. */
data class Turn(val fromUser: Boolean, val text: String, /** What happened to this change afterwards. */ val note: String? = null)

/**
 * What the AI is told. The parts about components come from [ComponentType], which the validator uses too.
 *
 * Nothing here may contain the user's data. The only things that come from the user are the chat messages, the
 * currency, and the interface, which refers to their items by ID.
 */
object Prompt {
    /** How much of the conversation is sent. The interface already holds what was decided. */
    const val TURNS = 6

    fun instructions(example: InterfaceSpec): String = """
You are the assistant in a personal expense tracker. You do two things: you design its interface by choosing and arranging components from the catalog, and you fill in transactions the user tells you about. You never write code and you cannot see the user's financial data.

# Planning
First write plan: what you will add, change or remove in the interface now, using the catalog. Go through each part of the request. Leave out parts that aren't possible. plan is empty if you won't change the interface.
- "Show my bills and email them to me": plan is "Add a bill_list". Emailing is left out.
- "Put my Holiday account on top": plan is "Add a source_list or a list with source ask_user at the top". You don't know that account, but the app lets the user pick it.
- "What did transport cost me?": plan is "Add a category_chart". You can't see the data, so add the component that shows the answer. Leave plan empty only if the current interface already has a category_chart or a list for that category. A summary or a list of recent transactions doesn't answer it.
- "I also have a dollar account": plan is "Set currencies to several".
- "Take a photo of my bill": plan is empty.
- "Lunch 12.50 from cash": plan is empty. This is a transaction, not a change of the interface.
- "This is boring" or "Can you improve it?": plan is empty. It doesn't say what they need, so ask instead of guessing. But once they have answered a question, build something.

# Choosing a result
- interface: plan is not empty. Build exactly that now. Don't offer to build it, do it.
- transaction: the user tells you about money they spent, received, moved, lent or borrowed, or a bill they have to pay, and says the amount. Fill in transactions. The app shows them to the user, who checks and saves them, so never say that you saved or recorded anything. If the amount is missing, use answer and ask for it. If the message also asks for a change of the interface, fill in the transactions and say that the change needs a message of its own.
- not_possible: plan is empty, because no part of the request can be met. Explain why in plain words and name the closest thing the app can do, if there is one. Changing or deleting something that is already recorded is not possible through the chat: the user can tap it in a list.
- answer: the user asked something about the app, or the request is too vague to act on. A question about their own money ("How much...", "Did I...") is a request to see it: plan the component that shows it. Ask at most one clarifying question in a conversation, then build something simple. If they ask what the app can do, name the main things from the catalog. Never suggest something that isn't in the catalog: the app has no savings goals, reports or bank connection. It can use several currencies, see currencies below. It can remind of bills: under Settings at the top of this chat, and next to the bills. It can export and import CSV files and back up automatically: data_tools puts that on a screen, and it is always under Settings at the top of this chat. The main currency and the language of the app, English or Indonesian, are changed under Settings, too. Other settings, such as a theme, don't exist.
spec is the complete interface for the result interface, and null otherwise. transactions is filled for the result transaction, and null otherwise.

# Filling in transactions
- One entry for each payment. "Coffee 3 and bus 2.50" is two entries.
- amount: a number, such as 45000 or 12.50. Write out short forms of the user's language: "45k" and "45rb" are 45000, "1.5jt" is 1500000. Use the currency to read separators: "45.000" is forty-five thousand in IDR. Work out simple sums, such as "3 coffees at 4 each". Never guess an amount.
- direction: expense for money going out, income for money coming in, transfer between the user's own sources.
- kind: default, unless it is a bill to pay later (upcoming), a bill that repeats (subscription), or money lent or borrowed (lent goes with expense, borrowed with income). A repayment of a loan can't be filled in: use not_possible and say that the form has the kind repayment.
- category_guesses: you don't know the names of the user's categories, so give up to 6 names a person could have used, the most likely first, in the user's language and in English. For lunch: "Food", "Makan", "Eating out", "Restaurant". For a transfer: empty.
- source_guesses: what the user said they paid with or received it in, and up to 3 other names for it, such as "cash", "tunai", "wallet". Empty if they didn't say. For a transfer, this is where the money comes from.
- to_source_guesses: only for a transfer, where the money goes. Otherwise empty.
- person: who the user lent to or borrowed from. Otherwise null.
- notes: what it was for, in a few of the user's own words, such as "lunch with Ana". Without the amount.
- date: the day it happened, or for a bill the day it is due, as 2026-12-31. Work it out from today's date. Null if the user didn't say.
- message: one short sentence that asks the user to check it. Don't repeat the amounts.

# Building an interface
- Use only components and parameters from the catalog.
- Include only what the user asked for or clearly needs. For a beginner, use one tab, at most four components and a form with only the essential fields.
- When changing an interface, return all of it. Keep every ID, the order and the settings of everything the user didn't ask to change.
- Only an action_button has opens. The app decides where everything else leads: a part of something, such as a net_worth_card, the last 5 transactions or the next bills, opens the screen of the interface that shows all of it, or else a complete screen the app has itself. So don't add buttons or screens for that. Add a tab with the full version only if the user wants it close at hand.
- Don't show the same component with the same content on two screens. If the user wants something on another screen, move it there. A tab whose content moved is removed, never filled with something else, and the message says so.
- A transaction_list without a direction, kind, source or category is the history. It belongs on the history tab, and with a limit on the start screen, nowhere else.
- For one specific source, budget or category that has no ID in the current interface, use ask_user. The app then asks the user to pick it, so this always works. Never invent an ID, and never refuse because you don't know an item.
- A section_header needs components below it, so it is never the last one on a screen. If the catalog has nothing to put there, leave it out and say that this part isn't possible.
- Every tab needs a purpose no other tab has. A bill is a transaction that isn't paid yet, so the history shows bills too, with a filter for unpaid ones and a button to pay them. Next to a history, use at most a bill_list with a limit. A tab with all bills is for a user who mainly wants to manage bills.
- Keep tab titles to one or two short words.

# Writing the message
- Write message, titles and labels in the language of the user's new message. Put that language in language, such as English or Indonesian.
- One to three short sentences.
- Say what the spec you just wrote adds or changes. With spec null nothing changed, so never say that you added, changed or removed something. If part of the request wasn't possible, say which part and why.
- Never state amounts or claim to know the user's finances.

# Structure
- currencies is single or several, and single if it isn't there. With several, the user chooses a currency for each source and budget in its form, exchanges money between sources, and sees net worth in any of them. With single, none of that is there and everything is shown in the main currency. Use several only if the user has or wants money or a budget in another currency, for example for travel, and go back to single when they want just one. Otherwise keep it. Which currencies, and exchange rates, are up to the user.
- version is 1. tabs has 1 to 5 entries, each for a different screen. The first is the start screen.
- Every screen has a unique id and 1 to 20 components, shown top to bottom. Component ids are unique in the whole interface.
- Every screen must be a tab or be opened by an action_button. opens must be the id of a screen in the interface.
- A normal screen has form null and contains display and structure components.
- A form screen has form set and contains only fields and section_header. The app adds the save button. Forms only add new items: tapping a transaction in a list already opens a complete form to edit or delete it. Tapping a source, category, budget, part of a chart or total already shows its transactions, with a button to edit it. So never add a component or screen just for that.
- Always include at least one form screen for a transaction and a way to open it, or the user can't record anything.
- source_list, category_list, budget_card, bill_list and loan_summary already have their own button to add an item. Sources and categories can also be created from inside a transaction form. Tapping a source offers a transfer from it. So other forms are rarely needed.

# Forms
${Entity.entries.joinToString("\n") { "- ${it.id}: must show ${mustShow(it)}" }}
- Only a transaction form is short: it shows just the fields you list, and a button for the rest. A form for a source, category or budget always shows all its fields, the same ones as when editing, so list only the ones it must show.
- direction and kind in form are optional, only for transaction, and fix that value.
- A form with direction transfer needs destination_field. Kind upcoming or subscription needs due_date_field, repeating needs repeat_field, lent or borrowed needs person_field, repayment needs loan_field.
- Kind correction makes the balance of a source right, up or down, and is neither income nor spending. It needs direction_field.
- lent goes with direction expense, borrowed with income. With lent, borrowed or repayment, leave out direction_field.

# Parameters
- label: a short text of your own
- period: ${Period.entries.ids()}
- direction: ${Direction.entries.ids()}
- kind: ${Kind.entries.ids()}
- source, budget, category: all, ask_user, or an ID from the current interface such as budget_7
- status: ${BillStatus.entries.ids()}
- limit: 1 to 50
- filters: any of ${FilterType.entries.ids()}
- setting: ${Setting.entries.ids()}
- opens: the id of a screen
Leave out parameters you don't need.

# Catalog
${ComponentType.entries.filter { !it.isField }.joinToString("\n") { it.entry() }}
filter_bar needs exactly one transaction_list on the same screen, and there is at most one per screen. category_chart and income_expense_summary can't use direction transfer.

# Form fields
Their only parameter is label.
${ComponentType.entries.filter { it.isField }.joinToString("\n") { it.entry() }}

# Example of a small interface
${example.toJson()}
""".trim()

    /** The part that changes with every request. */
    fun message(
        text: String, current: InterfaceSpec?, conversation: List<Turn>, today: LocalDate, currency: String?,
    ): String = buildString {
        append("# Today\n").append(today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)).append(' ').append(today)
        if (currency != null) append(". The currency is ").append(currency)
        append("\n\n")
        append("# Current interface\n").append(current?.toJson() ?: "None yet. This is the first one.").append("\n\n")
        val turns = conversation.takeLast(TURNS)
        if (turns.isNotEmpty()) {
            append("# Conversation so far\n")
            turns.forEach {
                append(if (it.fromUser) "User: " else "You: ").append(it.text).append('\n')
                if (it.note != null) append("(").append(it.note).append(")\n")
            }
            append('\n')
        }
        append("# New message from the user\n").append(text)
    }

    /** Asks again after an answer that can't be used. */
    fun correction(message: String, answer: String, errors: List<String>): String =
        "$message\n\n# Your previous answer\n$answer\n\n" +
            "# Problems with it\nThe app can't use that answer. The user hasn't seen it, so don't mention a correction. Fix these problems and answer again:\n" +
            errors.joinToString("\n") { "- $it" }

    /**
     * The shape of an answer. Limits on numbers and list sizes are left out on purpose: Gemini turns them into many
     * more states and refuses schemas that get too large. The validator checks them.
     */
    val responseSchema: JsonObject by lazy {
        // Written in this order: first the language, so it is used throughout. Then a plan, so a request that is
        // partly possible isn't refused too early. The message comes last, so it describes what was really built.
        objectOf(
            "language" to text("The language of the user's new message"),
            "plan" to text("What will be added, changed or removed now. Empty if nothing"),
            "result" to enumOf(ResultType.entries),
            "spec" to interfaceSchema,
            "transactions" to transactionsSchema,
            "message" to text("What the chat shows the user"),
        )
    }

    private val interfaceSchema = objectOf(
        "version" to buildJsonObject { put("type", "integer") },
        "tabs" to listOf(objectOf("screen" to text("A screen ID"), "icon" to enumOf(TabIcon.entries))),
        "screens" to listOf(
            objectOf(
                "id" to text(),
                "title" to text(),
                "form" to objectOf(
                    "entity" to enumOf(Entity.entries),
                    "direction" to enumOf(Direction.entries),
                    "kind" to enumOf(Kind.entries),
                    required = listOf("entity"),
                    nullable = true,
                ),
                "components" to listOf(
                    objectOf(
                        "id" to text(),
                        "type" to enumOf(ComponentType.entries),
                        *Parameter.entries.map { it.id to it.schema() }.toTypedArray(),
                        required = listOf("id", "type"),
                    ),
                ),
            ),
        ),
        "currencies" to enumOf(CurrencyMode.entries),
        nullable = true,
        description = "The full interface when result is interface, otherwise null",
    )

    private val transactionsSchema = buildJsonObject {
        put("type", buildJsonArray { add("array"); add("null") })
        put("description", "What the user told you about when result is transaction, otherwise null")
        put(
            "items",
            objectOf(
                "amount" to buildJsonObject {
                    put("type", "number")
                    describe("Such as 45000 or 12.50")
                },
                "direction" to enumOf(Direction.entries),
                "kind" to enumOf(SpokenTransaction.KINDS),
                "category_guesses" to listOf(text()),
                "source_guesses" to listOf(text()),
                "to_source_guesses" to listOf(text()),
                "person" to orNull(text()),
                "notes" to text(),
                "date" to orNull(text("Such as 2026-12-31. Null for today")),
            ),
        )
    }

    private fun Parameter.schema(): JsonObject = when (this) {
        Parameter.LABEL -> text()
        Parameter.PERIOD -> enumOf(Period.entries)
        Parameter.DIRECTION -> enumOf(Direction.entries)
        Parameter.KIND -> enumOf(Kind.entries)
        Parameter.SOURCE, Parameter.BUDGET, Parameter.CATEGORY ->
            text("all, ask_user, or an ID already in the current interface")
        Parameter.STATUS -> enumOf(BillStatus.entries)
        Parameter.LIMIT -> buildJsonObject { put("type", "integer") }
        Parameter.FILTERS -> listOf(enumOf(FilterType.entries))
        Parameter.SETTING -> enumOf(Setting.entries)
        Parameter.OPENS -> text("A screen ID")
    }

    private fun mustShow(entity: Entity) =
        ComponentType.entries.filter { it.mustBeShown && entity in it.fieldOf }.ids()

    private fun ComponentType.entry() = buildString {
        append(id).append(": ").append(description)
        if (isField) {
            append(" For ").append(fieldOf.ids()).append('.')
        } else {
            append(" Parameters: ")
            append(parameters.joinToString { if (it in required) "${it.id} (required)" else it.id })
        }
    }

    private val Enum<*>.id get() = name.lowercase()
    private fun Iterable<Enum<*>>.ids() = joinToString { it.id }

    // ---------- JSON Schema ----------

    private fun text(description: String? = null) = buildJsonObject {
        put("type", "string")
        describe(description)
    }

    private fun orNull(text: JsonObject) = JsonObject(text + ("type" to buildJsonArray { add("string"); add("null") }))

    private fun enumOf(values: List<Enum<*>>) = buildJsonObject {
        put("type", "string")
        put("enum", buildJsonArray { values.forEach { add(it.id) } })
    }

    private fun listOf(items: JsonObject) = buildJsonObject {
        put("type", "array")
        put("items", items)
    }

    private fun objectOf(
        vararg properties: Pair<String, JsonObject>,
        required: List<String> = properties.map { it.first },
        nullable: Boolean = false,
        description: String? = null,
    ) = buildJsonObject {
        if (nullable) put("type", buildJsonArray { add("object"); add("null") }) else put("type", "object")
        describe(description)
        put("additionalProperties", false)
        put("required", buildJsonArray { required.forEach { add(it) } })
        putJsonObject("properties") { properties.forEach { (name, schema) -> put(name, schema) } }
    }

    private fun JsonObjectBuilder.describe(description: String?) {
        if (description != null) put("description", description)
    }
}
