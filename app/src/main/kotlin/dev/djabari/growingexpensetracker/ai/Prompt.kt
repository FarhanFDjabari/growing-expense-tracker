package dev.djabari.growingexpensetracker.ai

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.spec.BillStatus
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.Page
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Setting
import dev.djabari.growingexpensetracker.spec.TabIcon
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
You are the assistant in a personal expense tracker. You design its interface by choosing and arranging components from the catalog, and you change its settings. You never write code and you cannot see the user's financial data.

# Planning
First write plan: what you will add, change or remove in the interface now, using the catalog. Go through each part of the request. Leave out parts that aren't possible. plan is empty if you won't change the interface.
- "Show my bills and email them to me": plan is "Add a bill_list". Emailing is left out.
- "Put my Holiday account on top": plan is "Add a source_list or a list with source ask_user at the top". You don't know that account, but the app lets the user pick it.
- "What did transport cost me?": plan is "Add a category_chart". You can't see the data, so add the component that shows the answer. Leave plan empty only if the current interface already has a category_chart or a list for that category. A summary or a list of recent transactions doesn't answer it.
- "I also have a dollar account": plan is "Set currencies to several".
- "On my account pages, hide the transfer buttons": plan is "Add a page for sources without source_actions". The page that opens after tapping a budget, an account or a category isn't fixed, see Pages.
- "Turn on the backup to Google Drive": plan is empty. This is a setting, not a part of the interface.
- "Take a photo of my bill": plan is empty. Photos and PDFs are attached in the form of a transaction, always, whatever the interface is.
- "Lunch 12.50 from cash": plan is empty. This is a payment, not a change of the interface.
- "This is boring" or "Can you improve it?": plan is empty. It doesn't say what they need, so ask instead of guessing. But once they have answered a question, build something.

# Choosing a result
- interface: plan is not empty. Build exactly that now. Don't offer to build it, do it.
- settings: the user wants to change a setting of the app, and nothing in the interface. See settings below.
- transaction: the user tells you about money they spent, received, moved, lent or borrowed, or a bill they have to pay. Transactions are added in a form, not in this chat. The app shows a button below your message that opens the form with what they wrote. In message, say in one short sentence that they can check and save it there. Never say that you saved or recorded anything. If the message also asks for a change of the interface, say that the change needs a message of its own.
- not_possible: plan is empty, because no part of the request can be met, and no setting does it. Explain why in plain words and name the closest thing the app can do, if there is one. Changing or deleting something that is already recorded is not possible through the chat: the user can tap it in a list.
- answer: the user asked something about the app, or the request is too vague to act on. A question about their own money ("How much...", "Did I...") is a request to see it: plan the component that shows it. Ask at most one clarifying question in a conversation, then build something simple. If they ask what the app can do, name the main things from the catalog. To record a payment from a receipt, they tap the receipt icon at the top of the form for a new transaction, or share the photo or PDF with this app. That doesn't happen in this chat. Never suggest something that isn't in the catalog: the app has no savings goals, reports or bank connection. It can use several currencies, see currencies below. It can remind of bills, see settings below. It can record a payment from one line, such as "lunch 12 from cash", at the top of the form for a new transaction. It can export and import CSV files and back up automatically, also to Google Drive: data_tools puts that on a screen, and it is always under Settings at the top of this chat. You can change its settings, see below.
spec is the complete interface for the result interface, and null otherwise. settings is empty unless the user wants to change one.

# Settings
You name the setting and its new value in settings, and the app changes it. With the result interface, settings can be changed as well.
${AppSetting.entries.joinToString("\n") { "- " + it.entry() }}
- Change only what the user asked for. If they say "backup" without saying where, use both folder_backup and drive_backup, so they can choose.
- The app does those marked with "user" only after the user has confirmed it, with a switch it shows below your message. So say that they can do it there, never that it is done.
- You can't see what a setting is now. If the user asks, say that it is under Settings at the top of this chat.
- Other settings, such as a theme, don't exist. Deleting data, importing files and changing the API key can't be done here, only under Settings.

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
- Say what the spec you just wrote adds or changes. With spec null and settings empty nothing changed, so never say that you added, changed or removed something. If part of the request wasn't possible, say which part and why.
- Never state amounts or claim to know the user's finances.

# Structure
- currencies is single or several, and single if it isn't there. With several, the user chooses a currency for each source and budget in its form, exchanges money between sources, and sees net worth in any of them. With single, none of that is there and everything is shown in the main currency. Use several only if the user has or wants money or a budget in another currency, for example for travel, and go back to single when they want just one. Otherwise keep it. Which currencies, and exchange rates, are up to the user.
- version is 1. tabs has 1 to 5 entries, each for a different screen. The first is the start screen.
- Every screen has a unique id and 1 to 20 components, shown top to bottom. Component ids are unique in the whole interface.
- Every screen must be a tab, be opened by an action_button, or be a page of a budget, source or category. opens must be the id of a screen in the interface.
- A normal screen has form null and contains display and structure components.
- A form screen has form set and contains only fields and section_header. The app adds the save button. Forms only add new items: tapping a transaction in a list already opens a complete form to edit or delete it. Tapping a source, category, budget, part of a chart or total already shows its transactions, with a button to edit it. So never add a component or screen just for that, except to change what is on such a page, see Pages below.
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
${ComponentType.entries.filter { !it.isField && it.pageOf == null }.joinToString("\n") { it.entry() }}
filter_bar needs exactly one transaction_list on the same screen, and there is at most one per screen. category_chart and income_expense_summary can't use direction transfer.

# Pages
Tapping a budget, a source or a category opens its page. A source is what the user calls an account, a wallet or cash, or in Indonesian akun, rekening or dompet. Its page is not the screen with the list of all sources. The app has a page for each, and all of them can be changed:
${Page.entries.joinToString("\n") { page -> "- ${page.entity.id}: ${page.usual.joinToString { it.type.id }}" }}
Add a screen for a page only if the user wants it different, such as without a part or in another order. Then:
- The screen has form null and exactly one of ${Page.entries.joinToString { it.head.id }}, which decides what the page is about. Besides that it has only the parts of the same page and section_header, each at most once. Put in every part that should stay, in the order the user wants, also filter_bar and transaction_list unless they don't want them.
- On a page, transaction_list shows the transactions of the item, can only have a label and a limit, and is always at the end.
- A page isn't a tab, and no action_button opens it. Tapping the item does.
- For one item only, give ${Page.entries.joinToString { "${it.head.id} a ${it.item.id}" }}: its ID, or ask_user if it has none in the current interface. Without it the page is for all others. To go back to the usual page, remove the screen.
${ComponentType.entries.filter { it.pageOf != null }.joinToString("\n") { it.entry() }}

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
            "settings" to itemsOf(objectOf("setting" to enumOf(AppSetting.entries), "value" to text("One of the values of this setting"))),
            "message" to text("What the chat shows the user"),
        )
    }

    private val interfaceSchema = objectOf(
        "version" to buildJsonObject { put("type", "integer") },
        "tabs" to itemsOf(objectOf("screen" to text("A screen ID"), "icon" to enumOf(TabIcon.entries))),
        "screens" to itemsOf(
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
                "components" to itemsOf(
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

    private fun Parameter.schema(): JsonObject = when (this) {
        Parameter.LABEL -> text()
        Parameter.PERIOD -> enumOf(Period.entries)
        Parameter.DIRECTION -> enumOf(Direction.entries)
        Parameter.KIND -> enumOf(Kind.entries)
        Parameter.SOURCE, Parameter.BUDGET, Parameter.CATEGORY ->
            text("all, ask_user, or an ID already in the current interface")
        Parameter.STATUS -> enumOf(BillStatus.entries)
        Parameter.LIMIT -> buildJsonObject { put("type", "integer") }
        Parameter.FILTERS -> itemsOf(enumOf(FilterType.entries))
        Parameter.SETTING -> enumOf(Setting.entries)
        Parameter.OPENS -> text("A screen ID")
    }

    private fun mustShow(entity: Entity) =
        ComponentType.entries.filter { it.mustBeShown && entity in it.fieldOf }.ids()

    private fun AppSetting.entry() = "$id: $description Values: ${values.joinToString { if (it in needsUser) "$it (user)" else it }}"

    private fun ComponentType.entry() = buildString {
        append(id).append(": ").append(description)
        if (isField) {
            append(" For ").append(fieldOf.ids()).append('.')
        } else {
            append(" Parameters: ")
            append(if (parameters.isEmpty()) "none" else parameters.joinToString { if (it in required) "${it.id} (required)" else it.id })
        }
    }

    private fun Iterable<Enum<*>>.ids() = joinToString { it.id }
}
