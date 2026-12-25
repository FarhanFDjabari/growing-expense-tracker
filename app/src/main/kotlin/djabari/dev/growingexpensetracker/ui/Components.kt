package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.BudgetPost
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.RepeatEvery
import djabari.dev.growingexpensetracker.spec.BillStatus
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.spec.TransactionFilter
import djabari.dev.growingexpensetracker.ui.design.Bar
import djabari.dev.growingexpensetracker.ui.design.BigAmount
import djabari.dev.growingexpensetracker.ui.design.DateTile
import djabari.dev.growingexpensetracker.ui.design.EmptyText
import djabari.dev.growingexpensetracker.ui.design.IconTile
import djabari.dev.growingexpensetracker.ui.design.ItemRow
import djabari.dev.growingexpensetracker.ui.design.LetterTile
import djabari.dev.growingexpensetracker.ui.design.Link
import djabari.dev.growingexpensetracker.ui.design.Panel
import djabari.dev.growingexpensetracker.ui.design.PanelHeader
import djabari.dev.growingexpensetracker.ui.design.Radius
import djabari.dev.growingexpensetracker.ui.design.RollingAmount
import djabari.dev.growingexpensetracker.ui.design.Space
import djabari.dev.growingexpensetracker.ui.design.StatusChip
import djabari.dev.growingexpensetracker.ui.design.groupedShape
import djabari.dev.growingexpensetracker.ui.design.opens
import djabari.dev.growingexpensetracker.ui.design.palette
import djabari.dev.growingexpensetracker.ui.design.rolling
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// The display components of the catalog in SPEC_FORMAT.md. Charts are in Charts.kt.

private val Book.countLoans get() = settings?.countLoansInTotals == true

/** Sources with their balances. */
@Composable
fun SourceList(book: Book, money: Money, label: String, link: Link? = null, limit: Int? = null, onOpen: (Long) -> Unit) {
    val sources = book.ledger.sources
    Panel(label, link = link) {
        if (sources.isEmpty()) EmptyText(stringResource(R.string.no_sources))
        sources.take(limit ?: sources.size).forEach { source ->
            val name = book.sourceNames[source.id].orEmpty()
            val balance = book.ledger.balance(source.id)
            ItemRow(
                name, value = money.format(rolling(balance)),
                valueColor = if (balance < 0) palette.danger.content else palette.ink,
                onClick = { onOpen(source.id) },
            ) { LetterTile(name, source.id) }
        }
    }
}

/** The one dark panel: net worth, with a small line of how it got there over the last 6 months. */
@Composable
fun NetWorthCard(book: Book, money: Money, label: String, today: LocalDate, link: Link? = null) {
    val points = remember(book.ledger, today) { netWorthPoints(book.ledger, Period.LAST_6_MONTHS, today, count = 40) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).background(palette.hero)
            .padding(top = 6.dp, bottom = Space.edge),
    ) {
        CompositionLocalProvider(LocalContentColor provides palette.mutedOnHero) {
            PanelHeader(label, link, Modifier.padding(horizontal = Space.edge), linkColor = palette.accent)
        }
        RollingAmount(
            book.ledger.netWorth(), money::format, MaterialTheme.typography.displayMedium,
            Modifier.fillMaxWidth().padding(horizontal = Space.edge), palette.onHero,
        )
        if (points.any { it.amount != points.first().amount }) {
            Sparkline(points, palette.accent, Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp))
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
    link: Link? = null,
    period: Period = Period.THIS_MONTH,
    direction: Direction? = null,
) {
    fun total(wanted: Direction) = book.ledger.total(wanted, period.range(today), book.countLoans)
    Panel(label, link = link) {
        if (direction != null) {
            RollingAmount(
                total(direction), money::format, MaterialTheme.typography.displaySmall,
                Modifier.fillMaxWidth().padding(horizontal = Space.edge),
                if (direction == Direction.INCOME) palette.income.content else palette.ink,
            )
            return@Panel
        }
        val income = total(Direction.INCOME)
        val expenses = total(Direction.EXPENSE)
        Row(Modifier.padding(horizontal = Space.edge, vertical = 4.dp), Arrangement.spacedBy(Space.edge)) {
            Side(stringResource(R.string.income), income, money, Direction.INCOME, Modifier.weight(1f))
            Side(stringResource(R.string.expenses), expenses, money, Direction.EXPENSE, Modifier.weight(1f))
        }
        if (income > 0) {
            val spent = share(expenses, income)
            Bar(
                spent / 100f, if (expenses > income) palette.danger.content else palette.primary,
                Modifier.padding(start = Space.edge, end = Space.edge, top = 10.dp),
            )
            Text(
                stringResource(R.string.income_spent, spent), Modifier.padding(horizontal = Space.edge).padding(top = 6.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Side(name: String, amount: Long, money: Money, direction: Direction, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val income = direction == Direction.INCOME
            Icon(
                painterResource(if (income) R.drawable.ic_money_in else R.drawable.ic_money_out), null,
                Modifier.padding(end = 4.dp).size(16.dp), if (income) palette.income.content else palette.mutedInk,
            )
            Text(name, color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
        }
        RollingAmount(amount, money::format, MaterialTheme.typography.headlineSmall, Modifier.fillMaxWidth())
    }
}

/** Whole percent, rounded down, for display only. */
private fun share(part: Long, whole: Long): Int = (part.toDouble() / whole * 100).toInt()

/** What is left of a budget post in the period [today] falls in. */
@Composable
fun BudgetCard(
    book: Book, money: Money, label: String, today: LocalDate, budgetPostId: Long, link: Link? = null, onOpen: (Long) -> Unit,
) {
    val post = book.ledger.budgets.find { it.id == budgetPostId } ?: return
    val period = post.periodOn(today)
    Panel(label, link = link, onClick = { onOpen(budgetPostId) }) {
        if (period == null) {
            EmptyText(stringResource(R.string.budget_not_active))
        } else {
            val spent = book.ledger.budgetSpent(post.id, period, book.countLoans)
            BudgetProgress(post, spent, money, period, today)
        }
    }
}

@Composable
private fun BudgetProgress(post: BudgetPost, spent: Long, money: Money, period: DateRange, today: LocalDate) {
    val percent = post.percentUsed(spent)
    val color = when {
        spent > post.limit -> palette.danger.content
        percent >= 80 -> palette.warning.content
        else -> palette.primary
    }
    Column(Modifier.padding(horizontal = Space.edge)) {
        val over = spent > post.limit
        val overBy = stringResource(R.string.over_by)
        val left = stringResource(R.string.left)
        RollingAmount(
            post.limit - spent, { if (it < 0) overBy.format(money.format(-it)) else left.format(money.format(it)) },
            MaterialTheme.typography.headlineSmall, Modifier.fillMaxWidth(), if (over) color else palette.ink,
        )
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            // How far the period has come. A bar that is shorter than that is within its limit so far.
            val elapsed = period.elapsedOn(today)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.today), Modifier.align(BiasAlignment.Horizontal(elapsed * 2 - 1)),
                    color = palette.mutedInk, style = MaterialTheme.typography.labelSmall,
                )
                Bar(percent / 100f, color, Modifier.padding(vertical = 5.dp), marker = elapsed)
            }
            Text("$percent%", color = color, style = MaterialTheme.typography.labelLarge)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
            val small = MaterialTheme.typography.bodySmall
            Text(
                stringResource(R.string.spent_of, money.format(spent), money.format(post.limit)), Modifier.weight(1f),
                color = palette.mutedInk, style = small,
            )
            Text(stringResource(R.string.until, period.lastDay.formatted()), color = palette.mutedInk, style = small)
        }
        val perDay = perDay(post.limit - spent, period, today, money)
        if (perDay > 0) {
            val days = period.daysLeftOn(today)
            Text(
                pluralStringResource(R.plurals.spend_per_day, days, money.format(perDay), days), Modifier.padding(bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private val DateRange.lastDay: LocalDate get() = endExclusive.minusDays(1)

/** Including [today]. */
internal fun DateRange.daysLeftOn(today: LocalDate): Int = ChronoUnit.DAYS.between(today, endExclusive).toInt()

/** The middle of [today] as a part of the whole period, from 0 to 1. */
internal fun DateRange.elapsedOn(today: LocalDate): Float =
    (ChronoUnit.DAYS.between(start, today) + 0.5f) / ChronoUnit.DAYS.between(start, endExclusive)

/** What can be spent each day until the period ends, rounded down, so following it never goes over the limit. */
internal fun perDay(left: Long, period: DateRange, today: LocalDate, money: Money): Long {
    val exact = left / period.daysLeftOn(today)
    // Cents only matter if there is nothing else.
    return if (exact >= money.whole) exact / money.whole * money.whole else maxOf(exact, 0)
}

/** What the open subscriptions cost in a year. */
internal fun yearlySubscriptions(book: Book): Long = book.ledger.transactions
    .filter { it.kind == Kind.SUBSCRIPTION && !it.paid }
    .sumOf { bill ->
        val times = when (book.details[bill.id]?.repeat?.every) {
            RepeatEvery.DAY -> 365
            RepeatEvery.WEEK -> 52
            RepeatEvery.MONTH -> 12
            RepeatEvery.YEAR -> 1
            null -> 0
        }
        // For a sum on screen, a cut-off is better than a crash with absurd amounts.
        bill.amount.coerceAtMost(Long.MAX_VALUE / 1_000_000) * times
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
    val haptics = LocalHapticFeedback.current
    Panel(label, link = link) {
        if (bills.isEmpty()) EmptyText(stringResource(R.string.no_bills))
        bills.take(limit ?: bills.size).forEach { bill ->
            val due = bill.dueDate!!
            val overdue = bill.isOverdue(today)
            ItemRow(
                title(bill, book), value = money.format(bill.amount),
                details = listOfNotNull(
                    stringResource(if (overdue) R.string.overdue_since else R.string.due_on, due.formatted()),
                    book.details[bill.id]?.repeat?.every?.text(),
                ).joinToString(" · "),
                detailsColor = if (overdue) palette.danger.content else palette.mutedInk,
                onClick = { onOpen(bill.id) },
            ) { DateTile(due, if (overdue) palette.danger else palette.tints[0]) }
            FilledTonalButton(
                {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onPay(bill.id)
                },
                Modifier.padding(start = 72.dp, bottom = 8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(palette.quiet, palette.ink),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.mark_paid))
            }
        }
        val yearly = yearlySubscriptions(book)
        if (yearly > 0 && status != BillStatus.OVERDUE) {
            Text(
                stringResource(R.string.subscriptions_cost, money.format(yearly / 12), money.format(yearly)),
                Modifier.padding(horizontal = Space.edge, vertical = 4.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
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
    Panel(label, link = link) {
        if (open.isEmpty()) EmptyText(stringResource(R.string.no_loans))
        listOf(Kind.LENT to R.string.owed_to_you, Kind.BORROWED to R.string.you_owe).forEach { (kind, heading) ->
            val loans = open.filter { (loan, _) -> loan.kind == kind }
            if (loans.isNotEmpty()) {
                Text(
                    stringResource(heading), Modifier.padding(start = Space.edge, top = 8.dp),
                    color = palette.mutedInk, style = MaterialTheme.typography.labelLarge,
                )
                loans.forEach { (loan, left) ->
                    val person = book.details[loan.id]?.person.orEmpty()
                    ItemRow(
                        person, value = money.format(left),
                        details = stringResource(R.string.left_of, money.format(loan.amount)), onClick = { onOpen(loan.id) },
                    ) { LetterTile(person, loan.id) }
                    if (left < loan.amount) {
                        Bar(
                            share(loan.amount - left, loan.amount) / 100f, palette.primary,
                            Modifier.padding(start = 68.dp, end = Space.edge, bottom = 8.dp), height = 6.dp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryList(book: Book, label: String, link: Link? = null, onOpen: (Long) -> Unit) {
    Panel(label, link = link) {
        if (book.categoryNames.isEmpty()) EmptyText(stringResource(R.string.no_categories))
        FlowRow(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            book.categoryNames.forEach { (id, name) ->
                val tint = palette.tintFor(id)
                Box(
                    Modifier.opens(CircleShape) { onOpen(id) }.background(tint.container)
                        .heightIn(min = 48.dp).padding(horizontal = 18.dp),
                    Alignment.Center,
                ) { Text(name, color = tint.content, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

/**
 * Transactions by day. Part of the surrounding lazy list, so a long history only draws the rows on screen.
 * The rows of one day look like one panel.
 */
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
    val days = filter.apply(book.ledger, today).groupBy { it.date }
    item(key = id) {
        PanelHeader(label ?: stringResource(R.string.transactions), link, Modifier.padding(horizontal = 4.dp))
        if (days.isEmpty()) Panel(label = null) { EmptyText(stringResource(R.string.no_transactions)) }
    }
    days.forEach { (date, transactions) ->
        item(key = "$id-$date") {
            Text(
                when (date) {
                    today -> stringResource(R.string.today)
                    today.minusDays(1) -> stringResource(R.string.yesterday)
                    else -> date.formatted()
                },
                Modifier.animateItem().padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.labelLarge,
            )
        }
        itemsIndexed(transactions, key = { _, it -> "$id-${it.id}" }) { index, transaction ->
            val first = index == 0
            val last = index == transactions.lastIndex
            Box(
                Modifier.animateItem().padding(bottom = if (last) Space.gap else 0.dp).clip(groupedShape(first, last)).background(palette.panel)
                    .padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp),
            ) { TransactionRow(transaction, book, money) { onOpen(transaction.id) } }
        }
    }
}

@Composable
private fun TransactionRow(transaction: Transaction, book: Book, money: Money, onClick: () -> Unit) {
    val source = listOfNotNull(transaction.sourceId, transaction.toSourceId)
        .joinToString(" → ") { book.sourceNames[it].orEmpty() }
    val notes = book.details[transaction.id]?.notes?.takeIf { it.isNotEmpty() }
    val details = listOfNotNull(source, notes).joinToString(" · ")
    val amount = when (transaction.direction) {
        Direction.INCOME -> "+" + money.format(transaction.amount)
        Direction.EXPENSE -> money.format(-transaction.amount)
        Direction.TRANSFER -> money.format(transaction.amount)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ItemRow(
            title(transaction, book), Modifier.weight(1f), amount, details,
            valueColor = when {
                !transaction.paid -> palette.mutedInk
                transaction.direction == Direction.INCOME -> palette.income.content
                else -> palette.ink
            },
            onClick = onClick,
        ) { TransactionTile(transaction, book) }
        if (!transaction.paid) {
            Box(Modifier.padding(end = Space.edge)) { StatusChip(stringResource(R.string.unpaid), palette.warning) }
        }
    }
}

/** The category's letter, or what kind of movement it is. */
@Composable
private fun TransactionTile(transaction: Transaction, book: Book) {
    val category = transaction.categoryId
    when {
        category != null -> LetterTile(book.categoryNames[category].orEmpty(), category)
        transaction.direction == Direction.TRANSFER -> IconTile(R.drawable.ic_loan)
        transaction.direction == Direction.INCOME -> IconTile(R.drawable.ic_money_in, palette.income)
        else -> IconTile(R.drawable.ic_money_out)
    }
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
