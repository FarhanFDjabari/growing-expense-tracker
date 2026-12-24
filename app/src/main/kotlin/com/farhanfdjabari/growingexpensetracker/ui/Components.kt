package com.farhanfdjabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.Book
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Sources with their balances. */
@Composable
fun SourceList(book: Book, money: Money, label: String, modifier: Modifier = Modifier, limit: Int? = null) {
    val sources = book.ledger.sources
    Section(label, modifier) {
        if (sources.isEmpty()) EmptyText(stringResource(R.string.no_sources))
        sources.take(limit ?: sources.size).forEach { source ->
            ItemRow(book.sourceNames[source.id].orEmpty(), money.format(book.ledger.balance(source.id)))
        }
    }
}

/** Income and spending in [period], or only one of them if [direction] is set. */
@Composable
fun IncomeExpenseSummary(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    modifier: Modifier = Modifier,
    period: Period = Period.THIS_MONTH,
    direction: Direction? = null,
    includeLoans: Boolean = false,
) {
    fun total(wanted: Direction) = money.format(book.ledger.total(wanted, period.range(today), includeLoans))
    Section(label, modifier) {
        if (direction != Direction.EXPENSE) ItemRow(stringResource(R.string.income), total(Direction.INCOME))
        if (direction != Direction.INCOME) ItemRow(stringResource(R.string.expenses), total(Direction.EXPENSE))
    }
}

/** Part of the surrounding lazy list, so a long history only draws the rows on screen. */
fun LazyListScope.transactionList(
    id: String,
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    filter: TransactionFilter = TransactionFilter(),
) {
    val transactions = filter.apply(book.ledger, today)
    item(key = id) {
        SectionTitle(label)
        if (transactions.isEmpty()) EmptyText(stringResource(R.string.no_transactions))
    }
    items(transactions, key = { "$id-${it.id}" }) { TransactionRow(it, book, money) }
}

@Composable
private fun TransactionRow(transaction: Transaction, book: Book, money: Money) {
    val category = transaction.categoryId?.let { book.categoryNames[it] }
    val title = category ?: stringResource(
        when {
            transaction.direction == Direction.TRANSFER -> R.string.transfer
            transaction.kind == Kind.LENT -> R.string.lent
            transaction.kind == Kind.BORROWED -> R.string.borrowed
            transaction.kind == Kind.REPAYMENT -> R.string.repayment
            else -> R.string.uncategorized
        },
    )
    val source = listOfNotNull(transaction.sourceId, transaction.toSourceId)
        .joinToString(" → ") { book.sourceNames[it].orEmpty() }
    val details = listOfNotNull(
        transaction.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
        source,
        if (transaction.paid) null else stringResource(R.string.unpaid),
    ).joinToString(" · ")
    val amount = when (transaction.direction) {
        Direction.INCOME -> "+" + money.format(transaction.amount)
        Direction.EXPENSE -> money.format(-transaction.amount)
        Direction.TRANSFER -> money.format(transaction.amount)
    }
    ItemRow(title, amount, details)
}

@Composable
private fun Section(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SectionTitle(label)
            content()
        }
    }
}

@Composable
private fun SectionTitle(label: String) {
    Text(
        label,
        Modifier.padding(bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ItemRow(title: String, value: String, details: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (details != null) {
                Text(
                    details,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Text(value)
    }
}
