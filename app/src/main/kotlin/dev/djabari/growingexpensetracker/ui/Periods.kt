package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.form.DateRangeDialog

@Composable
fun Span.text(): String = if (from != null && until != null) formattedRange(from, until) else period.text()

/** The one list of periods, wherever one can be chosen: all time first, then the usual ones, then dates of the user's own. */
@Composable
private fun PeriodMenu(open: Boolean, span: Span, onChange: (Span) -> Unit, onDismiss: () -> Unit) {
    val touch = rememberTouch()
    var choosing by rememberSaveable { mutableStateOf(false) }
    DropdownMenu(open, onDismiss) {
        (listOf(Period.ALL_TIME) + (Period.entries - Period.ALL_TIME)).forEach { period ->
            DropdownMenuItem(
                { Text(period.text()) },
                {
                    touch(Touch.CHOOSE)
                    onChange(Span(period))
                    onDismiss()
                },
                trailingIcon = if (span == Span(period)) ({ Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) }) else null,
            )
        }
        HorizontalDivider(color = palette.line)
        DropdownMenuItem(
            { Text(stringResource(R.string.own_dates)) },
            {
                choosing = true
                onDismiss()
            },
            trailingIcon = if (span.isChosen) ({ Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) }) else null,
        )
    }
    if (choosing) DateRangeDialog(span.from, span.until, { first, last -> onChange(Span(from = first, until = last)) }) { choosing = false }
}

/** For a filter bar. All time is no filter, so then it only says what it is for. */
@Composable
internal fun PeriodChip(span: Span, onChange: (Span) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(
            if (span.isAllTime) stringResource(R.string.date) else span.text(), !span.isAllTime, role = Role.DropdownList,
            trailing = { Icon(painterResource(R.drawable.ic_expand), null, Modifier.size(18.dp), palette.mutedInk) },
        ) { open = true }
        PeriodMenu(open, span, onChange) { open = false }
    }
}

/** For the corner of a card, where others have a link. [isNamed] is set if the label of the card says the period already. */
@Composable
internal fun PeriodPicker(span: Span, isNamed: Boolean, onChange: (Span) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = "${stringResource(R.string.period)}: ${span.text()}"
    Box {
        Row(
            Modifier.clip(CircleShape).clickable(role = Role.DropdownList) { open = true }.semantics { contentDescription = description }
                .heightIn(min = 44.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isNamed) Text(span.text(), color = palette.primary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 2.dp).size(20.dp), palette.primary)
        }
        PeriodMenu(open, span, onChange) { open = false }
    }
}
