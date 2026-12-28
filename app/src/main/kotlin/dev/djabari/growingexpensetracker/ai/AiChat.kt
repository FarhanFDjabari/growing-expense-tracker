package dev.djabari.growingexpensetracker.ai

import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.ChangeOutcome
import dev.djabari.growingexpensetracker.data.ChatMessageRow
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.SpecChange
import dev.djabari.growingexpensetracker.spec.changesTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val outcome: ChangeOutcome? = null,
    val changes: List<SpecChange> = emptyList(),
    /** What the user told about a payment. It belongs in the form for a transaction, which this message leads to. */
    val line: String? = null,
    /** What became of the settings the user wanted changed. */
    val settings: List<SettingChange> = emptyList(),
    /** Whether everything the app can do is listed below it. Only on the device: the AI gets the text. */
    val overview: Boolean = false,
)

/** A change that removes something, waiting for the user's yes. */
data class Proposal(val message: String, val spec: InterfaceSpec, val changes: List<SpecChange>, val settings: List<Wish> = emptyList())

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val working: Boolean = false,
    /** Why the last message got no answer. The message is kept, so [AiChat.retry] can send it again. */
    val failure: AiFailure? = null,
    val proposal: Proposal? = null,
)

/**
 * The conversation about the interface. It lives as long as the app, so an answer still arrives when the user has
 * left the chat. Nothing here can read or change financial data.
 */
class AiChat(
    database: AppDatabase,
    private val interfaces: InterfaceStore,
    private val designer: InterfaceDesigner,
    /** Only used to check that IDs in an interface exist. */
    private val book: () -> Book,
    private val scope: CoroutineScope,
    internal val desk: SettingsDesk,
) {
    private val dao = database.chatDao()
    private val current = MutableStateFlow(ChatState())
    private var request: Job? = null

    val state: StateFlow<ChatState> = current.asStateFlow()

    suspend fun load() {
        current.update { it.copy(messages = dao.messages().map { row -> row.toMessage() }) }
    }

    fun send(text: String) {
        if (text.isBlank() || busy()) return
        ask {
            add(ChatMessage(0, fromUser = true, text.trim()))
        }
    }

    /** Sends the last message again after a failure. */
    fun retry() {
        if (current.value.failure != null && !busy()) ask {}
    }

    fun cancel() {
        request?.cancel()
    }

    /** Shows everything the app can do, without the AI. Not again while it is the last thing in the chat. */
    fun showOverview(question: String, answer: String) {
        if (busy() || current.value.messages.lastOrNull()?.overview == true) return
        // Trying again would send this question instead of the one that failed.
        current.update { it.copy(failure = null) }
        scope.launch {
            add(ChatMessage(0, fromUser = true, question))
            add(ChatMessage(0, fromUser = false, answer, overview = true))
        }
    }

    fun acceptProposal() {
        val proposal = current.value.proposal ?: return
        current.update { it.copy(proposal = null) }
        scope.launch { apply(proposal) }
    }

    fun declineProposal() {
        val proposal = current.value.proposal ?: return
        current.update { it.copy(proposal = null) }
        scope.launch {
            add(ChatMessage(0, false, proposal.message, ChangeOutcome.DECLINED, proposal.changes))
            // That was only about the interface.
            change(proposal.settings)
        }
    }

    /** Takes back everything this message changed, the interface and the settings. For the interface it has to be the last one that did. */
    fun undo(message: ChatMessage) {
        scope.launch {
            val now = current.value.messages.find { it.id == message.id }?.takeIf { it.outcome == ChangeOutcome.APPLIED } ?: return@launch
            if (now.changesInterface && (current.value.messages.last { it.changesInterface }.id != now.id || !interfaces.undo())) return@launch
            desk.undo(now.settings)
            markUndone(now)
        }
    }

    private suspend fun markUndone(message: ChatMessage) {
        val undone = message.copy(outcome = ChangeOutcome.UNDONE)
        dao.update(undone.toRow())
        current.update { state -> state.copy(messages = state.messages.map { if (it.id == message.id) undone else it }) }
    }

    fun deleteConversation() {
        cancel()
        scope.launch {
            dao.deleteAll()
            current.value = ChatState()
        }
    }

    // A proposal has to be answered first. Otherwise it could be applied on top of a newer change.
    private fun busy() = current.value.working || current.value.proposal != null

    private fun ask(before: suspend () -> Unit) {
        current.update { it.copy(working = true, failure = null) }
        request = scope.launch {
            try {
                before()
                respond()
            } finally {
                current.update { it.copy(working = false) }
            }
        }
    }

    private suspend fun respond() {
        val messages = current.value.messages
        val question = messages.last { it.fromUser }
        val conversation = messages.filter { it.id < question.id }.map { it.toTurn() }
        when (val design = designer.design(question.text, shownInterface(), conversation, book())) {
            is Design.Failed -> current.update { it.copy(failure = design.reason) }
            is Design.Done -> if (design.settings.isNotEmpty() && design.spec == null) {
                change(design.settings, design.message)
            } else if (design.spec == null) {
                add(ChatMessage(0, fromUser = false, design.message, line = question.text.takeIf { design.isPayment }))
            } else {
                // Compared with what is shown now, because the user may have picked an item in the meantime.
                val changes = shownInterface()?.changesTo(design.spec).orEmpty()
                val proposal = Proposal(design.message, design.spec, changes, design.settings)
                if (changes.any { it.action == SpecChange.Action.REMOVED }) current.update { it.copy(proposal = proposal) }
                else apply(proposal)
            }
        }
    }

    private suspend fun apply(proposal: Proposal) {
        val errors = interfaces.save(proposal.spec, book(), undoable = true)
        if (errors.isEmpty()) {
            // One message, so there is one undo for all of it. The first interface has nothing to go back to, only its settings have.
            val together = proposal.changes.isNotEmpty() && proposal.settings.isNotEmpty()
            add(ChatMessage(0, fromUser = false, proposal.message, ChangeOutcome.APPLIED, proposal.changes, settings = if (together) desk.follow(proposal.settings) else emptyList()))
            if (!together) change(proposal.settings)
        } else {
            // An item it points to was deleted while the user was deciding.
            current.update { it.copy(failure = AiFailure.INVALID_ANSWER) }
        }
    }

    /** Without a [message], it belongs to the one before. */
    private suspend fun change(wishes: List<Wish>, message: String = "") {
        if (wishes.isEmpty()) return
        val changes = desk.follow(wishes)
        add(ChatMessage(0, fromUser = false, message, ChangeOutcome.APPLIED.takeIf { changes.any { it.result == SettingChange.Result.DONE } }, settings = changes))
    }

    /** Without the IDs of deleted items, like the user sees it. */
    private fun shownInterface(): InterfaceSpec? = interfaces.saved.value?.spec?.withoutDeletedItems(book())

    private suspend fun add(message: ChatMessage) {
        val id = dao.insert(message.toRow())
        current.update { it.copy(messages = it.messages + message.copy(id = id)) }
    }
}

/** Whether undoing it is about the interface, too. */
internal val ChatMessage.changesInterface get() = outcome == ChangeOutcome.APPLIED && (settings.isEmpty() || changes.isNotEmpty())

private fun ChatMessage.toTurn() = Turn(
    fromUser, text,
    when (outcome) {
        ChangeOutcome.UNDONE -> "The user undid this change."
        ChangeOutcome.DECLINED -> "The user declined this change, so it was not made."
        ChangeOutcome.APPLIED, null -> settings.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Settings: ") {
            "${it.setting.id} ${it.value} " + when (it.result) {
                SettingChange.Result.DONE, SettingChange.Result.SAME -> "is set"
                SettingChange.Result.USER -> "was left to the user"
                SettingChange.Result.REFUSED -> "wasn't possible"
            }
        }
    },
)

private val settingsSerializer = ListSerializer(SettingChange.serializer())

private val changesSerializer = ListSerializer(SpecChange.serializer())

private fun ChatMessage.toRow() = ChatMessageRow(
    id, fromUser, text, outcome,
    if (changes.isEmpty()) null else Json.encodeToString(changesSerializer, changes),
    line, overview, if (settings.isEmpty()) null else Json.encodeToString(settingsSerializer, settings),
)

private fun ChatMessageRow.toMessage() = ChatMessage(
    id, fromUser, text, outcome,
    changes?.let { Json.decodeFromString(changesSerializer, it) }.orEmpty(),
    line, settings?.let { Json.decodeFromString(settingsSerializer, it) }.orEmpty(), overview,
)
