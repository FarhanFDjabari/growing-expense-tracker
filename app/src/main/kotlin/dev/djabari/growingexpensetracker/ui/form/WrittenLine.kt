package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.payments.Currencies
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** Null while no AI is connected. The phone reads the line anyway. */
val LocalLineAssistant = staticCompositionLocalOf<LineAssistant?> { null }

/** For the names and currencies of this [book], and the way the phone's language writes a date. */
internal fun LineReader.Companion.of(book: Book, today: LocalDate, locale: Locale = Locale.getDefault()): LineReader {
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale)
    return LineReader(
        book.sourceNames.values, book.currencies.associateWith { Currencies.marksOf(it) }, today,
        monthFirst = pattern.indexOf('M') < pattern.indexOf('d'),
    )
}

/** One line in the user's own words, which fills in the form below it. */
@Composable
internal fun WrittenLine(
    line: String, onChange: (String) -> Unit,
    /** How many come after this one. */
    more: Int,
    /** Null without an AI. */
    onAsk: (() -> Unit)?,
    asking: Boolean,
    /** Why the AI couldn't help. */
    problem: String?,
) {
    val focus = LocalFocusManager.current
    Column(Modifier.padding(horizontal = Space.edge)) {
        TextField(
            line, onChange, Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.line_hint), color = palette.mutedInk) },
            trailingIcon = when {
                asking -> {
                    {
                        val working = stringResource(R.string.working)
                        CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = working }, strokeWidth = 2.dp)
                    }
                }
                line.isBlank() || onAsk == null -> null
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
                more > 0 -> {
                    { Text(pluralStringResource(R.plurals.line_more, more, more), color = palette.mutedInk) }
                }
                else -> null
            },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { focus.clearFocus() },
            singleLine = true, shape = MaterialTheme.shapes.medium, colors = inputColors(),
        )
    }
}
