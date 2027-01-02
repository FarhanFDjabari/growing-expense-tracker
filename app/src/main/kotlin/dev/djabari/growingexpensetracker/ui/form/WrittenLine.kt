package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.nano.NanoLineAssistant
import dev.djabari.growingexpensetracker.payments.Currencies
import dev.djabari.growingexpensetracker.receipts.ReceiptReader
import dev.djabari.growingexpensetracker.ui.LocalSpeech
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** Null while no AI is connected. The phone reads the line anyway. */
val LocalLineAssistant = staticCompositionLocalOf<LineAssistant?> { null }

/** The AI on the phone if the user turned it on, or else the one they connected. Never both: a line stays here if they chose that. */
@Composable
internal fun rememberLineAssistant(nano: Nano, connected: LineAssistant, vault: KeyVault): LineAssistant? {
    val onPhone by nano.state.collectAsState()
    val hasKey by vault.hasKey.collectAsState()
    val reader = remember(nano) { NanoLineAssistant(nano) }
    return if (onPhone.isReady) reader else connected.takeIf { hasKey }
}

/** For the names and currencies of this [book], and the way the phone's language writes a date. */
internal fun LineReader.Companion.of(book: Book, today: LocalDate, locale: Locale = Locale.getDefault()): LineReader =
    LineReader(book.sourceNames.values, book.marks(locale), today, locale.putsMonthFirst())

internal fun ReceiptReader.Companion.of(book: Book, today: LocalDate, locale: Locale = Locale.getDefault()): ReceiptReader =
    ReceiptReader(book.sourceNames.values, book.marks(locale), today, locale.putsMonthFirst())

private fun Locale.putsMonthFirst(): Boolean =
    DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, this).let { it.indexOf('M') < it.indexOf('d') }

/** The ways each currency is written, the main one first. */
private fun Book.marks(locale: Locale): Map<String, List<String>> {
    // What the app shows for one currency never means another one, whatever people call that at home.
    val shown = if (settings == null) emptyMap() else Money.of(this, locale).let { money -> currencies.associateWith { money.of(it).symbol } }
    return currencies.associateWith { code -> Currencies.marksOf(code).filter { mark -> shown.none { (other, symbol) -> other != code && symbol == mark } } + listOfNotNull(shown[code]) }
}

/** One line in the user's own words, which fills in the form below it. */
@Composable
internal fun WrittenLine(
    line: String, onChange: (String) -> Unit,
    /** How many come after this one. */
    more: Int,
    onHeard: (String) -> Unit,
    /** Null without an AI. */
    onAsk: (() -> Unit)?,
    asking: Boolean,
    /** Why the AI couldn't help. */
    problem: String?,
    /** Shown while nothing is written. */
    hint: String? = null,
    /** Who filled in the form, if it was an AI. */
    readBy: String? = null,
    /** Next to the microphone, as long as nothing is written. */
    receiptButton: (@Composable () -> Unit)? = null,
) {
    val listen = LocalSpeech.current.listener(onHeard)
    // Writing goes on behind what was heard, not in front of it.
    var typed by remember { mutableStateOf(TextFieldValue(line, TextRange(line.length))) }
    if (typed.text != line) typed = TextFieldValue(line, TextRange(line.length))
    val focus = LocalFocusManager.current
    Column(Modifier.padding(horizontal = Space.edge)) {
        TextField(
            typed,
            {
                val changed = it.text != typed.text
                typed = it
                if (changed) onChange(it.text)
            },
            Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.line_hint), color = palette.mutedInk) },
            trailingIcon = when {
                asking -> {
                    {
                        val working = stringResource(R.string.working)
                        CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = working }, strokeWidth = 2.dp)
                    }
                }
                line.isBlank() -> if (listen == null && receiptButton == null) null else {
                    {
                        Row {
                            receiptButton?.invoke()
                            if (listen != null) IconButton(listen) { Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.speak)) }
                        }
                    }
                }
                onAsk == null -> null
                else -> {
                    {
                        IconButton({
                            focus.clearFocus()
                            onAsk()
                        }) { Icon(painterResource(R.drawable.ic_send), stringResource(R.string.line_ask)) }
                    }
                }
            },
            supportingText = when {
                problem != null -> {
                    { Text(problem, color = palette.danger.content) }
                }
                more > 0 || readBy != null -> {
                    { Text(listOfNotNull(readBy, if (more > 0) pluralStringResource(R.plurals.line_more, more, more) else null).joinToString(" "), color = palette.mutedInk) }
                }
                hint != null && line.isBlank() -> {
                    { Text(hint, color = palette.mutedInk) }
                }
                else -> null
            },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { focus.clearFocus() },
            singleLine = true, shape = MaterialTheme.shapes.medium, colors = inputColors(),
        )
    }
}
