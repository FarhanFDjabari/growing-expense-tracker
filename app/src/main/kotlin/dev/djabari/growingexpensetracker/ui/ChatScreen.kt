package dev.djabari.growingexpensetracker.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.ChatMessage
import dev.djabari.growingexpensetracker.ai.Proposal
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.changesInterface
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.ChangeOutcome
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.spec.SavedInterface
import dev.djabari.growingexpensetracker.spec.SpecChange
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.StatusChip
import dev.djabari.growingexpensetracker.ui.design.Tint
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.form.of

/** The conversation that shapes the app. [spec] is null before there is a first interface. */
@Composable
fun ChatScreen(
    chat: AiChat, spec: InterfaceSpec?, saved: SavedInterface, book: Book,
    /** Without a key there is nobody to answer, but the chat still says what the app can do. */
    hasKey: Boolean,
    onOpen: (Feature) -> Unit, onPayments: () -> Unit, onReminders: () -> Unit, onCurrencies: () -> Unit, onConnect: () -> Unit,
    /** To the form for a transaction, with what the user wrote. */
    onRecord: (line: String) -> Unit,
    onPick: (ComponentSpec, Parameter, ItemRef) -> Unit, onLayout: (ReadyLayout) -> Unit,
    onLayouts: () -> Unit, onSettings: () -> Unit, onBack: (() -> Unit)?,
    /** The real switch of a setting that needs more than a yes, for below a message. */
    settingPanel: @Composable (AppSetting) -> Unit = {},
) {
    val state by chat.state.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val lastChange = state.messages.lastOrNull { it.changesInterface }
    // What became of settings can be a message of its own, which belongs to the one before.
    val newest = state.messages.lastOrNull { it.text.isNotEmpty() }

    // What just happened is at the end.
    val touch = rememberTouch()
    // Only while the user looks at it: an answer that changed the layout, or none at all.
    var known by remember { mutableStateOf(state.messages.lastOrNull()?.id) }
    LaunchedEffect(state.messages.lastOrNull()?.id, state.failure) {
        if (state.failure != null) touch(Touch.REFUSED)
        else if (lastChange != null && lastChange.id != known && lastChange.id == newest?.id) touch(Touch.DONE)
        known = state.messages.lastOrNull()?.id
    }
    LaunchedEffect(state.messages.size, state.working, state.proposal, state.failure) {
        val count = list.layoutInfo.totalItemsCount
        // What is there before the first message, and the overview, are read from their start.
        if (state.messages.isEmpty() && !state.working) return@LaunchedEffect
        if (state.messages.lastOrNull()?.overview == true) list.animateScrollToItem(state.messages.lastIndex)
        else if (count > 0) list.animateScrollToItem(count - 1)
    }
    val what = stringResource(R.string.example_what)
    val whatAnswer = stringResource(R.string.example_what_answer)
    val addToLayout = stringResource(R.string.add_to_layout_message)
    val isBusy = state.working || state.proposal != null
    val overview = @Composable {
        Overview(
            spec, book, onOpen, onPayments, onReminders, onCurrencies, onData = onSettings,
            onAdd = if (hasKey && !isBusy) ({ name -> chat.send(addToLayout.format(name)) }) else null,
        )
    }

    Scaffold(
        topBar = {
            AppBar(
                stringResource(R.string.chat), onBack,
                actions = {
                    // Always there, because the examples are gone after the first message.
                    if (!isBusy) IconAction(R.drawable.ic_help, R.string.example_what) { chat.showOverview(what, whatAnswer) }
                    IconAction(R.drawable.ic_layout, R.string.layout_button, onLayouts)
                    IconAction(R.drawable.ic_settings, R.string.settings, onSettings)
                },
            )
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(horizontal = Space.edge, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(Space.gap, Alignment.Bottom),
            ) {
                if (state.messages.isEmpty() && !state.working) {
                    item("start") {
                        if (hasKey) Start(first = spec == null, chat, onLayout) { text = it }
                        else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(what, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineMedium)
                            overview()
                        }
                    }
                }
                items(state.messages, key = { it.id }) { message ->
                    if (message.fromUser) {
                        UserMessage(message.text)
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppMessage(
                            message,
                            onUndo = when {
                                state.working -> null
                                message.changesInterface -> ({ chat.undo(message) }).takeIf { message.id == lastChange?.id && saved.previous != null }
                                else -> ({ chat.undo(message) }).takeIf { message.id == state.messages.last().id }
                            },
                            onShow = if (message.id == newest?.id && message.changesInterface) onBack else null,
                        )
                        // Only for the newest one. Later, they are in the settings.
                        if (message.id == state.messages.last().id) {
                            message.settings.filter { it.result == SettingChange.Result.USER }.forEach { key(it.setting) { settingPanel(it.setting) } }
                        }
                        if (message.overview) overview()
                        // Only for the newest one, so an old message can't record the same payment again.
                        message.line?.takeIf { message.id == state.messages.last().id }?.let { line ->
                            FilledTonalButton({ onRecord(line) }) { Text(stringResource(R.string.line_open)) }
                        }
                    }
                }
                if (spec != null && lastChange != null && lastChange.id == newest?.id) {
                    items(spec.openQuestions(), key = { (component, _) -> "pick-${component.id}" }) { (component, parameter) ->
                        Question(component, parameter, book, onPick)
                    }
                }
                state.proposal?.let { item("proposal") { Removal(it, chat) } }
                state.failure?.let { item("failure") { Failure(it, chat::retry, onSettings) } }
                if (state.working) item("working") { Working() }
                item("end") { Box(Modifier.height(4.dp)) }
            }
            if (!hasKey) Connect(onConnect)
            else if (state.proposal == null) {
                MessageInput(text, { text = it }, state.working, chat::cancel) {
                    chat.send(text)
                    text = ""
                }
            }
        }
    }
}

/** Before the first message. */
@Composable
private fun Start(first: Boolean, chat: AiChat, onLayout: (ReadyLayout) -> Unit, onFillIn: (String) -> Unit) {
    val what = stringResource(R.string.example_what)
    val whatAnswer = stringResource(R.string.example_what_answer)
    val record = stringResource(R.string.example_record)
    val budgets = stringResource(R.string.example_budgets)
    val spent = stringResource(R.string.example_spent)
    val chart = stringResource(R.string.example_chart)
    val bills = stringResource(R.string.example_bills)
    val backup = stringResource(R.string.example_backup)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(if (first) R.string.chat_first_title else R.string.chat_change_title),
            Modifier.padding(horizontal = 4.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineMedium,
        )
        // These need no AI, so they cost nothing.
        if (first) {
            Example(record) { onLayout(ReadyLayout.BASIC) }
            Example(budgets) { onLayout(ReadyLayout.BUDGETS) }
        } else {
            Example(spent) { onFillIn(spent) }
            Example(chart) { onFillIn(chart) }
            Example(bills) { onFillIn(bills) }
            Example(backup) { onFillIn(backup) }
        }
        Example(what) { chat.showOverview(what, whatAnswer) }
    }
}

@Composable
private fun Example(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.panel).clickable(onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = Space.edge, vertical = 14.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** In place of the message, while there is no AI to read it. */
@Composable
private fun Connect(onConnect: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.connect_why), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
        Button(onConnect, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.connect_title)) }
    }
}

@Composable
private fun UserMessage(text: String) {
    Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) {
        Bubble(text, Tint(palette.primary, palette.onPrimary), fromUser = true)
    }
}

@Composable
private fun AppMessage(message: ChatMessage, onUndo: (() -> Unit)?, onShow: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The overview is from the app itself.
        if (message.overview) Bubble(message.text, Tint(palette.panel, palette.ink), fromUser = false)
        else if (message.text.isNotEmpty()) Answer(message.text)
        SettingResults(message.settings)
        if (message.outcome != null) {
            Changes(message.changes)
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (message.outcome) {
                    ChangeOutcome.UNDONE -> StatusChip(stringResource(R.string.undone), palette.warning)
                    ChangeOutcome.DECLINED -> StatusChip(stringResource(R.string.declined), palette.warning)
                    ChangeOutcome.APPLIED -> {
                        if (onShow != null) FilledTonalButton(onShow) { Text(stringResource(R.string.show_it)) }
                        if (onUndo != null) TextButton(onUndo) { Text(stringResource(R.string.undo)) }
                    }
                }
            }
        }
    }
}

/** Something the AI wrote. Nobody checked it before, so the user can report it. */
@Composable
private fun Answer(text: String) {
    var reporting by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f, fill = false)) { Bubble(text, Tint(palette.panel, palette.ink), fromUser = false) }
        IconButton({ reporting = true }) { Icon(painterResource(R.drawable.ic_flag), stringResource(R.string.report), Modifier.size(20.dp), palette.mutedInk) }
    }
    if (reporting) ReportDialog(text) { reporting = false }
}

@Composable
private fun Bubble(text: String, tint: Tint, fromUser: Boolean) {
    // The corner next to who said it is smaller.
    val shape = RoundedCornerShape(
        Radius.panel, Radius.panel, if (fromUser) 6.dp else Radius.panel, if (fromUser) Radius.panel else 6.dp,
    )
    Text(
        text, Modifier.widthIn(max = 320.dp).clip(shape).background(tint.container).padding(horizontal = 16.dp, vertical = 12.dp),
        color = tint.content, style = MaterialTheme.typography.bodyLarge,
    )
}

/** What the app found to be different, not what the AI says it did. */
@Composable
private fun Changes(changes: List<SpecChange>, color: Color = palette.mutedInk) {
    Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
        changes.forEach { change ->
            val (icon, text) = when (change.action) {
                SpecChange.Action.ADDED -> R.drawable.ic_add to R.string.change_added
                SpecChange.Action.CHANGED -> R.drawable.ic_edit to R.string.change_changed
                SpecChange.Action.MOVED -> R.drawable.ic_loan to R.string.change_moved
                SpecChange.Action.REMOVED -> R.drawable.ic_delete to R.string.change_removed
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), null, Modifier.padding(end = 8.dp).size(18.dp), color)
                Text(stringResource(text, change.name()), color = color, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SpecChange.name(): String = when {
    currencies != null -> stringResource(if (currencies == CurrencyMode.SEVERAL) R.string.several_currencies else R.string.single_currency)
    type == null -> label.orEmpty()
    label == null -> type.text()
    else -> stringResource(R.string.labelled, label, type.text())
}

/** Something the AI left for the user to pick, because it doesn't know their items. */
@Composable
private fun Question(component: ComponentSpec, parameter: Parameter, book: Book, onPick: (ComponentSpec, Parameter, ItemRef) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val entity = parameter.entity!!
    Panel(component.label ?: component.type.text()) {
        Button({ picking = true }, Modifier.padding(horizontal = Space.edge)) { Text(entity.question()) }
    }
    if (picking) ItemPicker(entity, book, { onPick(component, parameter, it) }, { picking = false })
}

private fun InterfaceSpec.openQuestions(): List<Pair<ComponentSpec, Parameter>> = screens.flatMap { it.components }
    .mapNotNull { component -> component.items().entries.find { it.value == ItemRef.AskUser }?.let { component to it.key } }

@Composable
private fun Removal(proposal: Proposal, chat: AiChat) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.gap)) {
        Answer(proposal.message)
        Panel(stringResource(R.string.removal_title)) {
            Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(12.dp)) {
                Changes(proposal.changes, palette.ink)
                Text(stringResource(R.string.removal_text), color = palette.mutedInk, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(chat::acceptProposal) { Text(stringResource(R.string.apply)) }
                    TextButton(chat::declineProposal) { Text(stringResource(R.string.keep_as_is)) }
                }
            }
        }
    }
}

@Composable
internal fun AiFailure.text(): String = stringResource(
    when (this) {
        AiFailure.NO_KEY -> R.string.fail_no_key
        AiFailure.OFFLINE -> R.string.fail_offline
        AiFailure.INVALID_KEY -> R.string.fail_invalid_key
        AiFailure.NO_ACCESS -> R.string.fail_no_access
        AiFailure.NO_CREDIT -> R.string.fail_no_credit
        AiFailure.RATE_LIMITED -> R.string.fail_rate_limited
        AiFailure.QUOTA_REACHED -> R.string.fail_quota
        AiFailure.UNAVAILABLE -> R.string.fail_unavailable
        AiFailure.BLOCKED -> R.string.fail_blocked
        AiFailure.REJECTED -> R.string.fail_rejected
        AiFailure.NO_MODEL -> R.string.fail_no_model
        AiFailure.INVALID_ANSWER -> R.string.fail_invalid_answer
        AiFailure.UNSURE -> R.string.fail_unsure
        AiFailure.PHONE_RESTS -> R.string.fail_phone_rests
        AiFailure.PHONE_NOT_READY -> R.string.fail_phone_not_ready
        AiFailure.PHONE_FAILED -> R.string.fail_phone
    },
)

@Composable
private fun Failure(reason: AiFailure, onRetry: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.danger.container)
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Text(reason.text(), color = palette.danger.content)
        Row {
            if (reason != AiFailure.NO_KEY) {
                TextButton(onRetry) { Text(stringResource(R.string.retry), color = palette.danger.content) }
            }
            if (reason in listOf(AiFailure.NO_KEY, AiFailure.INVALID_KEY, AiFailure.NO_ACCESS, AiFailure.NO_CREDIT, AiFailure.NO_MODEL)) {
                TextButton(onSettings) { Text(stringResource(R.string.open_ai_settings), color = palette.danger.content) }
            }
        }
    }
}

/** The three bars of the icon, growing. */
@Composable
private fun Working() {
    val text = stringResource(R.string.working)
    val growing = rememberInfiniteTransition()
    Row(
        Modifier.height(36.dp).padding(start = 4.dp).semantics {
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
        },
        Arrangement.spacedBy(5.dp), Alignment.Bottom,
    ) {
        repeat(3) { index ->
            val size by growing.animateFloat(
                8f, 28f, infiniteRepeatable(tween(600), RepeatMode.Reverse, StartOffset(index * 180)),
            )
            Box(Modifier.width(9.dp).height(size.dp).background(palette.accent, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun MessageInput(text: String, onChange: (String) -> Unit, working: Boolean, onStop: () -> Unit, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.Bottom,
    ) {
        TextField(
            text, onChange, Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.chat_hint)) },
            maxLines = 5,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.panel,
                unfocusedContainerColor = palette.panel,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        FilledIconButton(
            if (working) onStop else onSend, Modifier.size(56.dp), enabled = working || text.isNotBlank(),
        ) {
            Icon(
                painterResource(if (working) R.drawable.ic_stop else R.drawable.ic_send),
                stringResource(if (working) R.string.stop else R.string.send),
            )
        }
    }
}
