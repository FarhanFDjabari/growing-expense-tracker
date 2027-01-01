package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.summary.Summary
import dev.djabari.growingexpensetracker.summary.SummaryPage
import dev.djabari.growingexpensetracker.summary.SummaryPdf
import dev.djabari.growingexpensetracker.summary.SummaryWords
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.DateRangeDialog
import java.time.LocalDate

/** Makes a [Summary] of any period, and saves it as a PDF or a web page. The main numbers are here already, to see whether it is the right period. */
@Composable
internal fun SummaryScreen(book: Book, documents: Documents, today: LocalDate, onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var span by rememberSaveable { mutableStateOf(Span(Period.THIS_YEAR)) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Boolean?>(null) }
    // Years of transactions take a moment on a slow phone. They are written in the background, also if the user leaves this screen meanwhile.
    var saving by remember { mutableStateOf(false) }
    fun save(write: () -> Unit) {
        saving = true
        write()
    }
    fun onSaved(done: Boolean) {
        saving = false
        saved = done
    }
    val days = remember(book, span, today) { Summary.days(book, span, today) }
    val summary = remember(book, days, resources) { days?.let { (first, last) -> Summary(book, first, last) { resources.getString(it) } } }
    val money = remember(book) { Money.of(book) }
    val savePdf = documents.largeSaver(SummaryPdf.TYPE, { save { SummaryPdf(summary!!, SummaryWords(context), money, today, resources).write(it) } }, ::onSaved)
    val savePage = documents.largeSaver(SummaryPage.TYPE, { save { SummaryPage(summary!!, SummaryWords(context), money, today, context.assets).write(it.writer()) } }, ::onSaved)
    fun choose(new: Span) {
        span = new
        saved = null
    }

    BuiltInScreen(stringResource(R.string.summary), onBack) {
        Text(stringResource(R.string.summary_text), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        // All of them can be seen, because the period is the one thing to decide here.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val years = remember(book, today) { yearsBefore(book, today) }
            Chip(Period.THIS_YEAR.text(), span == Span(Period.THIS_YEAR)) { choose(Span(Period.THIS_YEAR)) }
            years.forEach { year -> wholeYear(year).let { Chip("$year", span == it) { choose(it) } } }
            listOf(Period.THIS_MONTH, Period.LAST_MONTH, Period.ALL_TIME).forEach { Chip(it.text(), span == Span(it)) { choose(Span(it)) } }
            Chip(stringResource(R.string.own_dates), span.isChosen && years.none { span == wholeYear(it) }) { choosing = true }
        }
        if (summary == null) Text(stringResource(R.string.summary_not_yet), Modifier.padding(horizontal = 4.dp), palette.mutedInk)
        else Panel(formattedRange(summary.first, summary.last)) {
            ItemRow(stringResource(R.string.summary_worth_start), value = money.format(summary.atStart.amount))
            ItemRow(stringResource(R.string.income), value = money.format(summary.income.amount), valueColor = palette.income.content)
            ItemRow(stringResource(R.string.expenses), value = money.format(summary.expenses.amount), valueColor = palette.expense)
            if (summary.otherChanges.amount != 0L) ItemRow(stringResource(R.string.summary_other), value = money.format(summary.otherChanges.amount))
            ItemRow(stringResource(R.string.summary_worth_end), value = money.format(summary.atEnd.amount))
        }
        if (summary != null) {
            val name = "summary-${summary.first}-${summary.last}"
            Panel(null) {
                Column(Modifier.padding(horizontal = Space.edge)) {
                    Button({ savePdf("$name.pdf") }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !saving, shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.summary_save_pdf)) }
                    Text(stringResource(R.string.summary_pdf_about), Modifier.padding(top = 4.dp, bottom = 16.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton({ savePage("$name.html") }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !saving, shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.summary_save_page)) }
                    Text(stringResource(R.string.summary_page_about), Modifier.padding(top = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
                    if (saving || saved != null) {
                        Text(
                            stringResource(if (saving) R.string.summary_saving else if (saved == true) R.string.export_done else R.string.export_failed),
                            Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            if (saving) palette.mutedInk else if (saved == true) palette.income.content else palette.danger.content,
                        )
                    }
                }
            }
            Text(stringResource(R.string.summary_open), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (choosing) DateRangeDialog(span.from, span.until, { first, last -> choose(Span(from = first, until = last)) }) { choosing = false }
}

private fun wholeYear(year: Int) = Span(from = LocalDate.of(year, 1, 1), until = LocalDate.of(year, 12, 31))

/** The years before this one with something in them, the last one first. */
internal fun yearsBefore(book: Book, today: LocalDate): List<Int> = book.ledger.transactions.map { it.date.year }.filter { it < today.year }.distinct().sortedDescending()
