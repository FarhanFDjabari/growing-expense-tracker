package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.BillStatus
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.spec.TransactionFilter
import java.time.LocalDate

// The display components of the catalog in SPEC_FORMAT.md. Charts are in Charts.kt.

/** The `opens` parameter: a button next to the label, named after the screen it opens. */
class Link(val title: String, val open: () -> Unit)

private val Book.countLoans get() = settings?.countLoansInTotals == true

/** Sources with their balances. */
@Composable
fun SourceList(book: Book, money: Money, label: String, link: Link? = null, limit: Int? = null, onOpen: (Long) -> Unit) {
    val sources = book.ledger.sources
    Section(label, link) {
        if (sources.isEmpty()) EmptyText(stringResource(R.string.no_sources))
        sources.take(limit ?: sources.size).forEach { source ->
            ItemRow(
                book.sourceNames[source.id].orEmpty(), money.format(book.ledger.balance(source.id)),
                onClick = { onOpen(source.id) },
            )
        }
    }
}

@Composable
fun NetWorthCard(book: Book, money: Money, label: String, link: Link? = null) {
    Section(label, link) { Text(money.format(book.ledger.netWorth()), style = MaterialTheme.typography.headlineMedium) }
}

/** Income and spending in [period], or only one of them if [direction] is set. */
@Composable
fun IncomeExpenseSummary(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    link: Link? = null,
    period: Period = Period.THIS_MONTH,
    direction: Direction? = null,
) {
    fun total(wanted: Direction) = money.format(book.ledger.total(wanted, period.range(today), book.countLoans))
    Section(label, link) {
        if (direction != Direction.EXPENSE) ItemRow(stringResource(R.string.income), total(Direction.INCOME))
        if (direction != Direction.INCOME) ItemRow(stringResource(R.string.expenses), total(Direction.EXPENSE))
    }
}

/** What was spent from a budget post in the period [today] falls in. */
@Composable
fun BudgetCard(
    book: Book, money: Money, label: String, today: LocalDate, budgetPostId: Long, link: Link? = null, onOpen: (Long) -> Unit,
) {
    val post = book.ledger.budgets.find { it.id == budgetPostId } ?: return
    val period = post.periodOn(today)
    Section(label, link, onClick = { onOpen(budgetPostId) }) {
        if (period == null) {
            EmptyText(stringResource(R.string.budget_not_active))
            return@Section
        }
        val spent = book.ledger.budgetSpent(post.id, period, book.countLoans)
        val percent = post.percentUsed(spent)
        ItemRow(
            stringResource(R.string.spent_of, money.format(spent), money.format(post.limit)), "$percent%",
            stringResource(R.string.until, period.endExclusive.minusDays(1).formatted()),
        )
        val over = spent > post.limit
        LinearProgressIndicator(
            progress = { percent.coerceIn(0, 100) / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        if (over) {
            Text(
                stringResource(R.string.over_by, money.format(spent - post.limit)),
                Modifier.padding(top = 4.dp), MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Unpaid bills, the earliest due date first. */
@Composable
fun BillList(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    link: Link? = null,
    status: BillStatus = BillStatus.ALL,
    limit: Int? = null,
    onOpen: (Long) -> Unit,
    onPay: (Long) -> Unit,
) {
    val bills = book.ledger.transactions
        .filter { !it.paid && (status == BillStatus.ALL || it.isOverdue(today) == (status == BillStatus.OVERDUE)) }
        .sortedBy { it.dueDate }
    Section(label, link) {
        if (bills.isEmpty()) EmptyText(stringResource(R.string.no_bills))
        bills.take(limit ?: bills.size).forEach { bill ->
            val due = bill.dueDate!!.formatted()
            val overdue = bill.isOverdue(today)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemRow(
                    title(bill, book), money.format(bill.amount),
                    stringResource(if (overdue) R.string.overdue_since else R.string.due_on, due),
                    detailsColor = if (overdue) MaterialTheme.colorScheme.error else null,
                    modifier = Modifier.weight(1f), onClick = { onOpen(bill.id) },
                )
                TextButton({ onPay(bill.id) }) { Text(stringResource(R.string.mark_paid)) }
            }
        }
    }
}

/** Loans that aren't fully repaid, with what is left of each. */
@Composable
fun LoanSummary(book: Book, money: Money, label: String, link: Link? = null, onOpen: (Long) -> Unit) {
    val open = book.ledger.transactions
        .filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }
        .map { it to book.ledger.outstanding(it.id) }
        .filter { (_, left) -> left > 0 }
    Section(label, link) {
        if (open.isEmpty()) EmptyText(stringResource(R.string.no_loans))
        listOf(Kind.LENT to R.string.owed_to_you, Kind.BORROWED to R.string.you_owe).forEach { (kind, heading) ->
            val loans = open.filter { (loan, _) -> loan.kind == kind }
            if (loans.isNotEmpty()) {
                Text(
                    stringResource(heading), Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
                loans.forEach { (loan, left) ->
                    ItemRow(
                        book.details[loan.id]?.person.orEmpty(), money.format(left),
                        stringResource(R.string.left_of, money.format(loan.amount)), onClick = { onOpen(loan.id) },
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryList(book: Book, label: String, link: Link? = null, onOpen: (Long) -> Unit) {
    Section(label, link) {
        if (book.categoryNames.isEmpty()) EmptyText(stringResource(R.string.no_categories))
        book.categoryNames.forEach { (id, name) -> ItemRow(name, onClick = { onOpen(id) }) }
    }
}

/** Part of the surrounding lazy list, so a long history only draws the rows on screen. */
fun LazyListScope.transactionList(
    id: String,
    book: Book,
    money: Money,
    label: String?,
    today: LocalDate,
    filter: TransactionFilter = TransactionFilter(),
    link: Link? = null,
    onOpen: (Long) -> Unit,
) {
    val transactions = filter.apply(book.ledger, today)
    item(key = id) {
        SectionHeader(label ?: stringResource(R.string.transactions), link)
        if (transactions.isEmpty()) EmptyText(stringResource(R.string.no_transactions))
    }
    items(transactions, key = { "$id-${it.id}" }) { TransactionRow(it, book, money) { onOpen(it.id) } }
}

@Composable
private fun TransactionRow(transaction: Transaction, book: Book, money: Money, onClick: () -> Unit) {
    val source = listOfNotNull(transaction.sourceId, transaction.toSourceId)
        .joinToString(" → ") { book.sourceNames[it].orEmpty() }
    val details = listOfNotNull(
        transaction.date.formatted(),
        source,
        if (transaction.paid) null else stringResource(R.string.unpaid),
        book.details[transaction.id]?.notes?.takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
    val amount = when (transaction.direction) {
        Direction.INCOME -> "+" + money.format(transaction.amount)
        Direction.EXPENSE -> money.format(-transaction.amount)
        Direction.TRANSFER -> money.format(transaction.amount)
    }
    ItemRow(title(transaction, book), amount, details, onClick = onClick)
}

/** The category, or what else describes the transaction best. */
@Composable
private fun title(transaction: Transaction, book: Book): String {
    transaction.categoryId?.let { return book.categoryNames[it].orEmpty() }
    return when {
        transaction.direction == Direction.TRANSFER -> stringResource(R.string.transfer)
        transaction.kind in listOf(Kind.LENT, Kind.BORROWED, Kind.REPAYMENT) -> transaction.kind.text()
        else -> stringResource(R.string.uncategorized)
    }
}

// ---------- Shared parts ----------

@Composable
internal fun Section(label: String, link: Link? = null, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Card(Modifier.fillMaxWidth()) {
        Column(clickable.padding(16.dp)) {
            SectionHeader(label, link)
            content()
        }
    }
}

@Composable
fun SectionHeader(label: String, link: Link? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            Modifier.weight(1f).padding(bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (link != null) TextButton(link.open) { Text(link.title) }
    }
}

@Composable
internal fun EmptyText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun ItemRow(
    title: String,
    value: String = "",
    details: String? = null,
    modifier: Modifier = Modifier,
    detailsColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val interaction = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.semantics(true) {}
    Row(
        modifier.fillMaxWidth().then(interaction).padding(vertical = if (onClick != null) 12.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (details != null) {
                Text(
                    details,
                    color = detailsColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Text(value)
    }
}
