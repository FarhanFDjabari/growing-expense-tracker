package dev.djabari.growingexpensetracker.ui.form

import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.receipts.Recorded
import dev.djabari.growingexpensetracker.ui.AttachmentTools
import dev.djabari.growingexpensetracker.ui.LocalSpeech
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.Picked
import dev.djabari.growingexpensetracker.ui.amountColor
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Only a box to write in, over whatever the user looks at. What they send comes back as a card with what was understood,
 * and so does a receipt. They add it, or say what is wrong. What is most often wrong can also be changed on the card, and [onAll] goes on in the
 * complete form.
 */
@Composable
internal fun QuickEntry(
    book: Book, money: Money, store: LedgerStore, today: LocalDate, start: TransactionDraft, onAll: (Filled) -> Unit, onDismiss: () -> Unit,
    /** Starts listening each time it grows. */
    listening: Int = 0,
    /** While the app is locked: it takes what the user writes, and shows nothing that was there before. */
    hidden: Boolean = false,
    onSaved: (Transaction) -> Unit = {},
) {
    val talk = rememberTalk(book, money, today, start)
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val assistant = LocalLineAssistant.current
    val currency = book.settings?.currency
    val focus = remember { FocusRequester() }
    var changing by rememberSaveable { mutableStateOf<Field?>(null) }
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // A receipt is read into an entry of its own, the same way as in the form.
    val entry = rememberEntry(book, money, today) { Filled(start, "", emptyList(), start) }
    val intake = rememberReceiptIntake(entry, currency, today)
    val receipt = entry.receipt
    /** What was written about the receipt makes no sense. */
    var notUnderstood by rememberSaveable { mutableStateOf(false) }
    var refused by remember { mutableStateOf<Refusal?>(null) }

    fun takeReceipt(picked: Picked) {
        changing = null
        notUnderstood = false
        refused = null
        intake?.take(picked)
    }
    val send: () -> Unit = {
        changing = null
        scope.launch {
            val text = talk.line.trim()
            if (receipt == null) talk.send(assistant, currency)
            else if (text.isNotEmpty() && receipt.isRead && !entry.asking) {
                val paid = money.parse(entry.draft.amount)?.let { BigDecimal.valueOf(it, money.decimals).stripTrailingZeros() }
                notUnderstood = !entry.correct(text, paid, assistant, currency)
                if (!notUnderstood) talk.write("")
            }
        }
    }

    fun addReceipt() {
        val built = entry.draft.build(book, money)
        if (built !is Built.Ready) {
            // The card asks for the account that is missing.
            touch(Touch.REFUSED)
            return
        }
        saving = true
        scope.launch {
            when (val result = store.saveDraft(built.item, today)) {
                is SaveResult.Saved -> {
                    onSaved(built.item.first)
                    touch(Touch.DONE)
                    onDismiss()
                }
                is SaveResult.Refused -> {
                    touch(Touch.REFUSED)
                    refused = result.reason
                }
            }
            saving = false
        }
    }

    /** All of them, one after the other. What was added goes, so nothing can be added twice. */
    fun add() {
        val built = talk.cards.map { it.build(book, money) }
        val incomplete = built.indexOfFirst { it !is Built.Ready }
        if (incomplete >= 0) {
            touch(Touch.REFUSED)
            talk.current = incomplete
            return
        }
        saving = true
        scope.launch {
            for (one in built.filterIsInstance<Built.Ready<Pair<Transaction, Details>>>()) {
                when (val result = store.saveDraft(one.item, today)) {
                    is SaveResult.Saved -> {
                        onSaved(one.item.first)
                        talk.remove(0)
                    }
                    is SaveResult.Refused -> {
                        touch(Touch.REFUSED)
                        talk.refuse(result.reason)
                        break
                    }
                }
            }
            saving = false
            if (talk.cards.isEmpty()) {
                touch(Touch.DONE)
                onDismiss()
            }
        }
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // The shade is drawn below, darker where the box is. And it moves up for the keyboard by itself.
            window?.floatOver()
        }
        val listen = LocalSpeech.current.listener {
            talk.hear(it)
            send()
        }
        // Not again after the phone was turned.
        var heard by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(listening) {
            focus.requestFocus()
            if (listening > heard) {
                heard = listening
                listen?.invoke()
            }
        }
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.7f))))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }.statusBarsPadding().navigationBarsPadding().imePadding(),
            Alignment.BottomCenter,
        ) {
            Column(
                // A tap between the cards doesn't close it.
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(12.dp).pointerInput(Unit) { detectTapGestures { } },
                Arrangement.spacedBy(10.dp),
            ) {
                if (receipt != null && intake != null) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), reverseScrolling = true)) {
                        Appearing {
                            FromReceipt(
                                entry, receipt, intake.tools, book, money, store, today, changing, { changing = it }, saving, hidden, refused,
                                onAsk = assistant?.takeIf { !it.isOnPhone }?.let { { scope.launch { entry.askAboutReceipt(it, currency, today) } } },
                                onPicked = ::takeReceipt, onAll = { onAll(entry.filled) }, onAdd = ::addReceipt,
                                onAttach = { recorded ->
                                    saving = true
                                    scope.launch {
                                        val isAttached = store.attach(receipt.attachment, recorded) is SaveResult.Saved
                                        saving = false
                                        touch(if (isAttached) Touch.DONE else Touch.REFUSED)
                                        if (isAttached) {
                                            // Nothing else would say what became of it.
                                            Toast.makeText(context, R.string.receipt_attached, Toast.LENGTH_SHORT).show()
                                            onDismiss()
                                        }
                                    }
                                },
                            )
                        }
                    }
                } else if (talk.cards.isNotEmpty()) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), reverseScrolling = true), Arrangement.spacedBy(10.dp)) {
                        Text(
                            talk.said, Modifier.align(Alignment.End).widthIn(max = 420.dp).padding(start = 48.dp).clip(RoundedCornerShape(20.dp)).background(palette.primary).padding(horizontal = 16.dp, vertical = 10.dp),
                            palette.onPrimary, style = MaterialTheme.typography.bodyMedium,
                        )
                        Appearing {
                            Understood(
                                talk, book, money, store, today, changing, { changing = it }, saving, hidden,
                                onAsk = assistant?.takeIf { !it.isOnPhone && talk.readBy == null }?.let { { scope.launch { talk.ask(it, currency) } } },
                                onRevise = {
                                    changing = null
                                    talk.revise()
                                    focus.requestFocus()
                                },
                                onAll = { onAll(talk.filled()) }, onAdd = ::add,
                            )
                        }
                    }
                }
                val isNew = receipt == null && talk.cards.isEmpty()
                MessageBox(
                    talk.line, {
                        talk.write(it)
                        notUnderstood = false
                    },
                    stringResource(if (isNew || talk.revises) R.string.quick_widget_text else R.string.quick_correct),
                    when {
                        intake?.trouble() != null -> intake.trouble()
                        notUnderstood -> stringResource(R.string.quick_not_understood)
                        talk.noAmount -> stringResource(R.string.quick_no_amount)
                        else -> talk.problem?.text()
                    },
                    talk.asking || intake?.isTaking == true, focus, listen, send,
                    // On a card for a receipt, it has its own.
                    receiptButton = intake?.takeIf { isNew }?.let { { ReceiptButton(it.tools, ::takeReceipt) } },
                )
            }
        }
    }
}

@Suppress("DEPRECATION") // What takes their place does nothing on older versions of Android.
private fun Window.floatOver() {
    setDimAmount(0f)
    setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    // Before Android 15, a dialog has a black bar behind the phone's buttons.
    navigationBarColor = android.graphics.Color.TRANSPARENT
}

/** Grows into its place the first time. */
@Composable
private fun Appearing(content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(shown, enter = expandVertically(Motion.screen(), Alignment.Bottom) + fadeIn(Motion.screen())) { content() }
}

/** What the app made of the words: one card for each payment, and what to do with them. */
@Composable
private fun Understood(
    talk: Talk, book: Book, money: Money, store: LedgerStore, today: LocalDate, changing: Field?, onChanging: (Field?) -> Unit, saving: Boolean, hidden: Boolean,
    onAsk: (() -> Unit)?, onRevise: () -> Unit, onAll: () -> Unit, onAdd: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).background(palette.background).border(1.dp, palette.line, RoundedCornerShape(Radius.panel))
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 14.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        talk.cards.forEachIndexed { index, card ->
            key(index) {
                if (index == talk.current) Card(card, book, money, store, today, changing, onChanging, hidden, if (talk.cards.size > 1) ({ talk.remove(index) }) else null) { talk.change(it, index) }
                else Collapsed(card, book, money, hidden) {
                    onChanging(null)
                    talk.current = index
                }
            }
        }
        val by = talk.readBy
        if (by != null) Text(stringResource(if (by.isOnPhone) R.string.line_by_nano else R.string.line_by_ai), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
        talk.refused?.let { Text(refusalText(it), Modifier.padding(horizontal = Space.edge), palette.danger.content) }
        if (onAsk != null) TextButton(onAsk, Modifier.padding(horizontal = 4.dp), enabled = !talk.asking) { Text(stringResource(R.string.line_ask)) }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = Space.edge), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            TextButton(onRevise, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.revise)) }
            TextButton(onAll, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.all_fields)) }
            Button(onAdd, Modifier.weight(1f).heightIn(min = 48.dp), !saving && !talk.asking && talk.cards.all { money.parse(it.amount) != null }, MaterialTheme.shapes.medium) {
                Text(if (talk.cards.size == 1) stringResource(R.string.add) else pluralStringResource(R.plurals.add_all, talk.cards.size, talk.cards.size), maxLines = 1)
            }
        }
    }
}

/** What was read on a receipt. The same card as for words, below the receipt itself. */
@Composable
private fun FromReceipt(
    entry: Entry, receipt: Receipt, tools: AttachmentTools, book: Book, money: Money, store: LedgerStore, today: LocalDate, changing: Field?, onChanging: (Field?) -> Unit,
    saving: Boolean, hidden: Boolean, refused: Refusal?, onAsk: (() -> Unit)?, onPicked: (Picked) -> Unit, onAll: () -> Unit, onAdd: () -> Unit, onAttach: (Recorded) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).background(palette.background).border(1.dp, palette.line, RoundedCornerShape(Radius.panel)).padding(vertical = 14.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        ReceiptPanel(
            entry, receipt, tools, money.of(book.currencyOf(entry.draft.sourceId)), onAmount = { entry.draft = entry.draft.copy(amount = it.typedIn(money)) }, onAsk, onPicked,
            // Nothing else is here, so it starts again.
            onRemove = entry::forgetReceipt,
        )
        if (receipt.isRead) Card(entry.draft, book, money, store, today, changing, onChanging, hidden, onRemove = null) { entry.draft = it }
        // Behind the lock, nothing says what is recorded.
        if (!hidden) rememberRecorded(book, money, entry.draft, receipt)?.let { recorded -> RecordedPanel(recorded, book, money, enabled = !saving) { onAttach(recorded) } }
        refused?.let { Text(refusalText(it), Modifier.padding(horizontal = Space.edge), palette.danger.content) }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = Space.edge), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            TextButton(onAll, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.all_fields)) }
            Button(onAdd, Modifier.weight(1f).heightIn(min = 48.dp), !saving && receipt.isRead && !entry.asking && money.parse(entry.draft.amount) != null, MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.add), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TransactionDraft.Tile(book: Book, hidden: Boolean) {
    val category = categoryId.takeIf { !hidden }
    if (category != null && category in book.categoryNames) LetterTile(book.categoryNames.getValue(category), category)
    else IconTile(when (direction) { Direction.TRANSFER -> R.drawable.ic_loan; Direction.INCOME -> R.drawable.ic_money_in; Direction.EXPENSE -> R.drawable.ic_money_out })
}

@Composable
private fun TransactionDraft.written(book: Book, money: Money): String {
    val own = money.of(book.currencyOf(sourceId))
    val value = money.parse(amount) ?: return own.withSymbol("0")
    return (if (direction == Direction.INCOME) "+" else "") + own.format(value)
}

/** One that isn't being looked at. */
@Composable
private fun Collapsed(card: TransactionDraft, book: Book, money: Money, hidden: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.edge, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        card.Tile(book, hidden)
        Text(card.notes.ifBlank { card.direction.text() }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(card.written(book, money), color = card.amountColor(), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Card(
    draft: TransactionDraft, book: Book, money: Money, store: LedgerStore, today: LocalDate, changing: Field?, onChanging: (Field?) -> Unit, hidden: Boolean, onRemove: (() -> Unit)?,
    onChange: (TransactionDraft) -> Unit,
) {
    val amount = money.parse(draft.amount)
    // Nothing can be saved without a source, so it asks for one.
    val lacksSource = draft.sourceId == null || (draft.direction == Direction.TRANSFER && draft.toSourceId == null)
    val open = if (hidden) changing.takeIf { it == Field.DATE } else changing ?: when {
        draft.sourceId == null -> Field.SOURCE
        draft.direction == Direction.TRANSFER && draft.toSourceId == null -> Field.DESTINATION
        else -> null
    }
    fun toggle(field: Field): () -> Unit = { onChanging(field.takeIf { changing != it }) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = Space.edge, end = if (onRemove == null) Space.edge else 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            draft.Tile(book, hidden)
            Column(Modifier.weight(1f)) {
                // Whether it is an expense is easily understood wrong, so it is said in words.
                Text(
                    listOf(if (draft.kind == Kind.DEFAULT) draft.direction.text() else draft.kind.text(), draft.person, draft.notes).filter { it.isNotBlank() }.joinToString(" · "),
                    color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                BigAmount(
                    draft.written(book, money), MaterialTheme.typography.headlineMedium,
                    color = if (amount == null) palette.mutedInk else draft.amountColor(),
                )
            }
            if (onRemove != null) IconButton(onRemove) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_card), Modifier.size(20.dp), palette.mutedInk) }
        }
        ChipRow {
            if (!hidden && draft.direction != Direction.TRANSFER) {
                val name = book.categoryNames[draft.categoryId]
                Chip(name ?: stringResource(R.string.category), open == Field.CATEGORY, role = Role.DropdownList, onClick = toggle(Field.CATEGORY))
            }
            if (!hidden) Chip(book.sourceNames[draft.sourceId] ?: stringResource(R.string.source), open == Field.SOURCE, role = Role.DropdownList, onClick = toggle(Field.SOURCE))
            if (!hidden && draft.direction == Direction.TRANSFER) {
                Chip("→ " + (book.sourceNames[draft.toSourceId] ?: stringResource(R.string.destination)), open == Field.DESTINATION, role = Role.DropdownList, onClick = toggle(Field.DESTINATION))
            }
            val day = if (draft.isBill) draft.dueDate else draft.date
            val near = when (day) {
                today -> R.string.today
                today.minusDays(1) -> R.string.yesterday
                today.plusDays(1) -> R.string.tomorrow
                else -> null
            }
            Chip(listOfNotNull(near?.let { stringResource(it) } ?: day.formatted(), draft.time?.takeIf { !draft.isBill }?.formatted()).joinToString(), open == Field.DATE, role = Role.DropdownList, onClick = toggle(Field.DATE))
        }
        if (hidden) Text(
            stringResource(if (lacksSource) R.string.quick_locked_source else R.string.quick_locked), Modifier.padding(horizontal = Space.edge),
            palette.mutedInk, style = MaterialTheme.typography.bodySmall,
        )
        when (open) {
            Field.CATEGORY -> Categories(book, draft.direction, draft.categoryId, store) { onChange(draft.copy(categoryId = it)) }
            Field.SOURCE -> Sources(book.sourceNames, draft.sourceId, store) { onChange(draft.copy(sourceId = it, arrived = "")) }
            Field.DESTINATION -> Sources(book.sourceNames - setOfNotNull(draft.sourceId), draft.toSourceId, store) { onChange(draft.copy(toSourceId = it, arrived = "")) }
            Field.DATE -> if (draft.isBill) Dates(draft.dueDate, listOf(today to R.string.today, today.plusDays(1) to R.string.tomorrow)) { onChange(draft.copy(dueDate = it)) }
            else {
                Dates(draft.date, listOf(today to R.string.today, today.minusDays(1) to R.string.yesterday)) { onChange(draft.copy(date = it, dueDate = it)) }
                Time(draft, today) { onChange(draft.copy(time = it)) }
            }
            else -> Unit
        }
    }
}

/** What the user writes in. The microphone is there as long as it is empty. */
@Composable
private fun MessageBox(line: String, onChange: (String) -> Unit, hint: String, trouble: String?, asking: Boolean, focus: FocusRequester, listen: (() -> Unit)?, onSend: () -> Unit, receiptButton: (@Composable () -> Unit)?) {
    // Writing goes on behind what was put there, not in front of it.
    var typed by remember { mutableStateOf(TextFieldValue(line, TextRange(line.length))) }
    if (typed.text != line) typed = TextFieldValue(line, TextRange(line.length))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (trouble != null) Text(
            trouble, Modifier.clip(RoundedCornerShape(16.dp)).background(palette.danger.container).semantics { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 14.dp, vertical = 8.dp),
            palette.danger.content, style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.background).border(1.dp, palette.line, RoundedCornerShape(28.dp)).padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                typed,
                {
                    val changed = it.text != typed.text
                    typed = it
                    if (changed) onChange(it.text)
                },
                Modifier.weight(1f).focusRequester(focus), placeholder = { Text(hint, color = palette.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions { onSend() },
                maxLines = 4,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            when {
                asking -> {
                    val working = stringResource(R.string.working)
                    Box(Modifier.size(48.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = working }, strokeWidth = 2.dp) }
                }
                line.isBlank() -> {
                    receiptButton?.invoke()
                    if (listen != null) IconButton(listen) { Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.speak), tint = palette.mutedInk) }
                }
                else -> IconButton(onSend) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(palette.primary), Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_send), stringResource(R.string.send), Modifier.size(20.dp), palette.onPrimary)
                    }
                }
            }
        }
    }
}
