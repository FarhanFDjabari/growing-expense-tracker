package dev.djabari.growingexpensetracker.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.spec.BillStatus
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Day
import dev.djabari.growingexpensetracker.spec.Listing
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.ui.design.Bar
import dev.djabari.growingexpensetracker.ui.design.DateTile
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.Hold
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.Mark
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.PanelHeader
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.RollingAmount
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Tint
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.groupedShape
import dev.djabari.growingexpensetracker.ui.design.opens
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.design.rolling
import java.time.LocalDate

// The display components of the catalog in SPEC_FORMAT.md. Charts are in Charts.kt.


/** Sources with their balances. */
@Composable
fun SourceList(book: Book, money: Money, label: String, link: Link? = null, limit: Int? = null, onOpen: (Long) -> Unit) {
    val sources = book.ledger.sources
    Panel(label, link = link) {
        if (sources.isEmpty()) EmptyText(stringResource(R.string.no_sources))
        sources.take(limit ?: sources.size).forEach { source ->
            val name = book.sourceNames[source.id].orEmpty()
            val balance = book.ledger.balance(source.id)
            // Rolls to the new amount, whichever currency it is shown in.
            val shown = shownAmount(rolling(balance), source.currency, book, money)
            ItemRow(
                name, value = shown.text, details = shown.original ?: inMain(balance, source.currency, book, money),
                valueColor = if (balance < 0) palette.danger.content else palette.ink,
                onClick = { onOpen(source.id) },
            ) { LetterTile(name, source.id) }
        }
    }
}

/** About what [amount] is in the main currency. Null if it is in that one, or nobody knows. */
internal fun inMain(amount: Long, currency: String, book: Book, money: Money): String? =
    if (currency == book.main || amount == 0L) null else book.rates.convert(amount, currency, book.main)?.let { "≈ ${money.about(it)}" }

/** The one dark panel: net worth, with a small line of how it got there over the last 6 months. With several currencies, also what it is in each. */
@Composable
fun NetWorthCard(book: Book, money: Money, label: String, today: LocalDate, link: Link? = null, onCurrency: (String) -> Unit) {
    val points = remember(book, today) { netWorthPoints(book, Period.LAST_6_MONTHS.range(today), today, count = 40) }
    Column(
        Modifier.fillMaxWidth().then(if (link != null) Modifier.opens(onClick = link.open) else Modifier)
            .clip(RoundedCornerShape(Radius.panel)).background(palette.hero)
            .padding(top = 6.dp, bottom = Space.edge),
    ) {
        CompositionLocalProvider(LocalContentColor provides palette.mutedOnHero) {
            PanelHeader(label, link, Modifier.padding(horizontal = Space.edge), linkColor = palette.accent)
        }
        RollingAmount(
            book.sum { it.netWorth() }, money::format, MaterialTheme.typography.displayMedium,
            Modifier.fillMaxWidth().padding(horizontal = Space.edge), palette.onHero,
        )
        if (book.currencies.size > 1 && LocalCurrencyMode.current == CurrencyMode.SEVERAL) CurrencySwitch(book, onCurrency)
        if (points.any { it.amount != points.first().amount }) {
            Sparkline(points, palette.accent, Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp))
        }
    }
}

/** Income and spending in [span], or only one of them if [direction] is set. */
@Composable
fun IncomeExpenseSummary(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    span: Span,
    corner: @Composable () -> Unit,
    direction: Direction? = null,
    onOpen: (Direction) -> Unit,
) {
    fun total(wanted: Direction) = book.sum { it.total(wanted, span.range(today), book.countLoans) }
    Panel(label, corner = corner, onClick = direction?.let { { onOpen(it) } }) {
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
        // Each side reaches a little further than its text, so a touch on it looks right.
        Row(Modifier.padding(horizontal = Space.edge - SIDE_MARGIN)) {
            Side(stringResource(R.string.income), income, money, Direction.INCOME, Modifier.weight(1f)) { onOpen(Direction.INCOME) }
            Side(stringResource(R.string.expenses), expenses, money, Direction.EXPENSE, Modifier.weight(1f)) { onOpen(Direction.EXPENSE) }
        }
        if (income > 0) {
            val spent = share(expenses, income)
            Bar(
                spent / 100f, if (expenses > income) palette.danger.content else palette.primary,
                Modifier.padding(start = Space.edge, end = Space.edge, top = 6.dp),
            )
            Text(
                stringResource(R.string.income_spent, spent), Modifier.padding(horizontal = Space.edge).padding(top = 6.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private val SIDE_MARGIN = 8.dp

@Composable
private fun Side(name: String, amount: Long, money: Money, direction: Direction, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.opens(RoundedCornerShape(Radius.tile), onClick = onClick).padding(horizontal = SIDE_MARGIN, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val income = direction == Direction.INCOME
            Icon(
                painterResource(if (income) R.drawable.ic_money_in else R.drawable.ic_money_out), null,
                Modifier.padding(end = 4.dp).size(16.dp), if (income) palette.income.content else palette.expense,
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
    // With a single currency, compared in that one. Opened, it is shown in its own.
    val single = LocalCurrencyMode.current == CurrencyMode.SINGLE
    val post = book.ledger.budgets.find { it.id == budgetPostId }?.let { post ->
        book.rates.convert(post.limit, post.currency, book.main)?.takeIf { single && it > 0 }?.let { post.copy(limit = it, currency = book.main) } ?: post
    }
    val pace = post?.let { book.budgetPace(it, today) }
    Panel(label, link = link, onClick = { onOpen(budgetPostId) }) {
        if (pace == null) EmptyText(stringResource(R.string.budget_not_active)) else BudgetProgress(pace, money.of(post.currency))
    }
}

@Composable
internal fun BudgetProgress(pace: BudgetPace, money: Money) {
    val color = when {
        pace.isOver -> palette.danger.content
        pace.percent >= 80 -> palette.warning.content
        else -> palette.primary
    }
    Column(Modifier.padding(horizontal = Space.edge)) {
        val overBy = stringResource(R.string.over_by)
        val left = stringResource(R.string.left)
        RollingAmount(
            pace.left, { if (it < 0) overBy.format(money.format(-it)) else left.format(money.format(it)) },
            MaterialTheme.typography.headlineSmall, Modifier.fillMaxWidth(), if (pace.isOver) color else palette.ink,
        )
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            // How far the period has come. A bar that is shorter than that is within its limit so far.
            Column(Modifier.weight(1f)) {
                if (pace.isRunning) {
                    Text(
                        stringResource(R.string.today), Modifier.align(BiasAlignment.Horizontal(pace.elapsed * 2 - 1)),
                        color = palette.mutedInk, style = MaterialTheme.typography.labelSmall,
                    )
                }
                Bar(pace.percent / 100f, color, Modifier.padding(vertical = 5.dp), marker = pace.elapsed.takeIf { pace.isRunning })
            }
            Text("${pace.percent}%", color = color, style = MaterialTheme.typography.labelLarge)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
            val small = MaterialTheme.typography.bodySmall
            Text(
                stringResource(R.string.spent_of, money.short(pace.spent), money.short(pace.limit)), Modifier.weight(1f),
                color = palette.mutedInk, style = small,
            )
            val dates = when {
                pace.isRunning -> stringResource(R.string.until, pace.lastDay.formatted())
                pace.hasEnded -> stringResource(R.string.ended, pace.lastDay.formatted())
                else -> stringResource(R.string.starts_on, pace.period.start.formatted())
            }
            Text(dates, color = palette.mutedInk, style = small)
        }
        val perDay = pace.perDay(money.whole)
        if (perDay > 0) {
            Text(
                pluralStringResource(R.plurals.spend_per_day, pace.daysLeft, money.format(perDay), pace.daysLeft),
                Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** What the open subscriptions cost in a year. */
internal fun yearlySubscriptions(book: Book): Long =
    book.sumOf(book.openBills.filter { it.kind == Kind.SUBSCRIPTION }) { bill ->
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

/** What can be done with the row above it, in line with its text. */
@Composable
private fun RowButton(text: String, @DrawableRes icon: Int, start: Dp, onClick: () -> Unit) {
    FilledTonalButton(
        onClick, Modifier.padding(start = start, bottom = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(palette.quiet, palette.ink),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        Icon(painterResource(icon), null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(text)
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
    onSkip: (Long) -> Unit,
    onRemind: (() -> Unit)?,
) {
    val bills = book.openBills
        .filter { status == BillStatus.ALL || it.isOverdue(today) == (status == BillStatus.OVERDUE) }
        .sortedBy { it.dueDate }
    Panel(label, link = link) {
        if (bills.isEmpty()) EmptyText(stringResource(R.string.no_bills))
        bills.take(limit ?: bills.size).forEach { bill ->
            val due = bill.dueDate!!
            val overdue = bill.isOverdue(today)
            val shown = shownAmount(bill.amount, book.currencyOf(bill), book, money)
            ItemRow(
                title(bill, book), value = shown.text,
                details = listOfNotNull(
                    stringResource(if (overdue) R.string.overdue_since else R.string.due_on, due.formatted()),
                    shown.original,
                    book.details[bill.id]?.repeat?.every?.text(),
                    // The category alone doesn't say which bill it is.
                    book.details[bill.id]?.notes?.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                detailsColor = if (overdue) palette.danger.content else palette.mutedInk,
                onClick = { onOpen(bill.id) },
            ) { DateTile(due, if (overdue) palette.danger else palette.tints[0]) }
            FlowRow(Modifier.padding(start = 72.dp, end = Space.edge), Arrangement.spacedBy(8.dp)) {
                RowButton(stringResource(R.string.mark_paid), R.drawable.ic_check, 0.dp) { onPay(bill.id) }
                if (book.skip(bill.id) != null) RowButton(stringResource(R.string.skip), R.drawable.ic_skip, 0.dp) { onSkip(bill.id) }
            }
        }
        // Found here, because this is where someone thinks of it.
        if (onRemind != null && bills.isNotEmpty()) TextButton(onRemind, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.remind_me)) }
        val yearly = yearlySubscriptions(book)
        if (yearly > 0 && status != BillStatus.OVERDUE) {
            Text(
                stringResource(R.string.subscriptions_cost, money.short(yearly / 12), money.short(yearly)),
                Modifier.padding(horizontal = Space.edge, vertical = 4.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Loans that aren't fully repaid, with what is left of each. */
@Composable
fun LoanSummary(
    book: Book, money: Money, label: String, link: Link? = null, onOpen: (Long) -> Unit, onRepay: (loan: Transaction, left: Long) -> Unit,
) {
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
                    val shown = shownAmount(left, book.currencyOf(loan), book, money)
                    ItemRow(
                        person, value = shown.text,
                        details = listOfNotNull(shown.original, stringResource(R.string.left_of, money.of(book.currencyOf(loan)).short(loan.amount))).joinToString(" "), onClick = { onOpen(loan.id) },
                    ) { LetterTile(person, loan.id) }
                    if (left < loan.amount) {
                        Bar(
                            share(loan.amount - left, loan.amount) / 100f, palette.primary,
                            Modifier.padding(start = 68.dp, end = Space.edge, bottom = 8.dp), height = 6.dp,
                        )
                    }
                    RowButton(stringResource(R.string.record_repayment), R.drawable.ic_repeat, 68.dp) { onRepay(loan, left) }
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
    listing: Listing,
    link: Link? = null,
    /** Nothing comes after it. Then the day at the top stays in view while its rows scroll. */
    isLast: Boolean = false,
    /** Whether a search or filter may be why there is nothing. */
    isNarrowed: Boolean = false,
    onPay: (Long) -> Unit,
    onOpen: (Long) -> Unit,
) {
    item(key = id) {
        LocalSelection.current?.let { selection -> SideEffect { selection.list(id, (listing.upcoming + listing.days.flatMap { it.transactions }).map { it.id }.toSet()) } }
        Column(Modifier.padding(horizontal = Space.edge)) {
            if (label != NO_LABEL) PanelHeader(label ?: stringResource(R.string.transactions), link, Modifier.padding(horizontal = 4.dp))
            if (listing.upcoming.isNotEmpty()) {
                Upcoming(listing.upcoming, book, money, listing.currency, today, startsOpen = isNarrowed, onPay, onOpen, Modifier.padding(bottom = Space.gap))
            }
            // What was looked for may be upcoming.
            if (listing.days.isEmpty() && !(isNarrowed && listing.upcoming.isNotEmpty())) Panel(label = null) { EmptyText(stringResource(if (isNarrowed) R.string.no_match else R.string.no_transactions)) }
        }
    }
    listing.days.forEach { day ->
        val transactions = day.transactions
        if (isLast) stickyHeader(key = "$id-${day.date}") { DayHeader(day, money.of(listing.currency), today, Modifier.animateItem()) }
        else item(key = "$id-${day.date}") { DayHeader(day, money.of(listing.currency), today, Modifier.animateItem()) }
        itemsIndexed(transactions, key = { _, it -> "$id-${it.id}" }) { index, transaction ->
            val first = index == 0
            val last = index == transactions.lastIndex
            Box(
                Modifier.animateItem().padding(horizontal = Space.edge).padding(bottom = if (last) Space.gap else 0.dp).clip(groupedShape(first, last)).background(palette.panel)
                    .padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp),
            ) { TransactionRow(transaction, book, money, listing.currency, today, { onPay(transaction.id) }) { onOpen(transaction.id) } }
        }
    }
}

/**
 * What is still to pay, in one row above what has happened, so nobody takes a bill for something they already spent. A tap
 * shows the bills. With [startsOpen] they are shown at once, because the user is looking for something.
 */
@Composable
private fun Upcoming(
    bills: List<Transaction>, book: Book, money: Money,
    /** Of the total. */
    currency: String, today: LocalDate, startsOpen: Boolean, onPay: (Long) -> Unit, onOpen: (Long) -> Unit, modifier: Modifier,
) {
    // Only for what is on screen now. A search that starts later has to show what it found.
    var chosen by rememberSaveable(startsOpen) { mutableStateOf<Boolean?>(null) }
    val isOpen = chosen ?: startsOpen
    val overdue = bills.count { it.isOverdue(today) }
    val total = book.sumOf(bills.filter { it.direction != Direction.TRANSFER }, currency) { if (it.direction == Direction.INCOME) it.amount else -it.amount }
    val turned by animateFloatAsState(if (isOpen) 180f else 0f, Motion.screen(), label = "arrow")
    val state = stringResource(if (isOpen) R.string.expanded else R.string.collapsed)
    Panel(label = null, modifier) {
        Row(Modifier.clickable { chosen = !isOpen }.semantics { stateDescription = state }, verticalAlignment = Alignment.CenterVertically) {
            ItemRow(
                stringResource(R.string.upcoming), Modifier.weight(1f), value = if (total == 0L) "" else money.of(currency).format(total), valueColor = palette.mutedInk,
                details = listOfNotNull(
                    pluralStringResource(R.plurals.count_unpaid, bills.size, bills.size),
                    if (overdue > 0) pluralStringResource(R.plurals.count_overdue, overdue, overdue) else null,
                ).joinToString(" · "),
                detailsColor = if (overdue > 0) palette.danger.content else palette.mutedInk, isPart = true,
            ) { IconTile(R.drawable.ic_calendar) }
            Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(end = Space.edge).size(20.dp).graphicsLayer { rotationZ = turned }, palette.mutedInk)
        }
        if (isOpen) bills.forEach { bill -> key(bill.id) { TransactionRow(bill, book, money, currency, today, { onPay(bill.id) }) { onOpen(bill.id) } } }
    }
}

/** For a list whose screen already says what it is. */
internal const val NO_LABEL = ""

/** The day on the left and what it added up to on the right, in line with the amounts below it. */
@Composable
private fun DayHeader(day: Day, money: Money, today: LocalDate, modifier: Modifier) {
    val date = remember(day.date, today) { day.date.withWeekday(today) }
    val name = when (day.date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> null
    }
    Row(
        // Rows pass behind it while it stays at the top.
        modifier.fillMaxWidth().background(palette.background).semantics(true) { heading() }
            .padding(start = Space.edge + 4.dp, end = Space.edge * 2, top = 6.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Text(name ?: date, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleSmall)
        Text(
            if (name != null) date else "", Modifier.weight(1f).alignByBaseline(), color = palette.mutedInk,
            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val total = day.total
        if (total != null) {
            Text(
                (if (total > 0) "+" else "") + money.format(total), Modifier.alignByBaseline(),
                color = if (total > 0) palette.income.content else palette.ink, style = MaterialTheme.typography.titleSmall, maxLines = 1,
            )
        }
    }
}

@Composable
private fun TransactionRow(
    transaction: Transaction, book: Book, main: Money,
    /** Of the totals around it. */
    currency: String, today: LocalDate, onPay: () -> Unit, onClick: () -> Unit,
) {
    val source = listOfNotNull(transaction.sourceId, transaction.toSourceId)
        .joinToString(" → ") { book.sourceNames[it].orEmpty() }
    val notes = book.details[transaction.id]?.notes?.takeIf { it.isNotEmpty() }
    val isSkipped = book.isSkipped(transaction)
    val isOverdue = !isSkipped && transaction.isOverdue(today)
    // Its day stands above a skipped one, as above everything else in the history.
    val due = if (isSkipped) stringResource(R.string.skipped) else transaction.dueDate?.takeIf { !transaction.paid }?.let {
        stringResource(if (isOverdue) R.string.overdue_since else R.string.due_on, it.formatted())
    }
    val shown = shownAmount(
        if (transaction.direction == Direction.EXPENSE) -transaction.amount else transaction.amount, book.currencyOf(transaction), book, main,
        currency, plus = transaction.direction == Direction.INCOME,
    )
    val arrived = transaction.arrived?.let { stringResource(R.string.arrived, main.of(book.currencyOf(transaction.toSourceId)).format(it)) }
    val time = book.details[transaction.id]?.time?.formatted()
    val details = listOfNotNull(due, time, shown.original, source, arrived, notes).joinToString(" · ")
    val mark = if (book.details[transaction.id]?.attachments.isNullOrEmpty()) null else R.drawable.ic_attach to stringResource(R.string.has_attachments)
    val selection = LocalSelection.current
    val isPicked = selection != null && transaction.id in selection.ids
    val touch = rememberTouch()
    fun pick() {
        touch(Touch.CHOOSE)
        selection?.toggle(transaction.id)
    }
    // While some are picked, a tap picks more instead of opening one.
    val picks = selection?.isActive == true
    val pickedColor = palette.selected.container
    Column {
        Row(
            // A little smaller than the row, so it stays clear of the rounded corners around the day.
            Modifier.drawBehind { if (isPicked) drawRoundRect(pickedColor, Offset(6.dp.toPx(), 1.dp.toPx()), Size(size.width - 12.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(16.dp.toPx())) }
                .then(if (picks) Modifier.toggleable(isPicked, role = Role.Checkbox) { pick() } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val hold = selection?.let { Hold(stringResource(R.string.select)) { pick() } }
            if (transaction.direction == Direction.TRANSFER && transaction.paid) {
                TransferRow(transaction, book, main, listOfNotNull(time, notes).joinToString(" · "), mark, isPicked, onClick.takeIf { !picks }, hold)
                return@Row
            }
            ItemRow(
                title(transaction, book), Modifier.weight(1f), shown.text, details,
                valueColor = when {
                    !transaction.paid -> palette.mutedInk
                    // Gray while it is still to pay, so the colors are only for what has happened. A correction is neither.
                    transaction.kind == Kind.CORRECTION -> palette.ink
                    transaction.direction == Direction.INCOME -> palette.income.content
                    transaction.direction == Direction.EXPENSE -> palette.expense
                    else -> palette.ink
                },
                detailsColor = if (isOverdue) palette.danger.content else palette.mutedInk,
                onClick = onClick.takeIf { !picks }, onHold = hold, isPart = picks, mark = mark,
            ) {
                if (isPicked) {
                    IconTile(R.drawable.ic_check, Tint(palette.primary, palette.onPrimary))
                    return@ItemRow
                }
                // A page of a calendar for what is still to come, so it can't be taken for something that has happened.
                if (transaction.paid) TransactionTile(transaction, book)
                else if (isSkipped) IconTile(R.drawable.ic_skip)
                else DateTile(transaction.dueDate!!, if (isOverdue) palette.danger else palette.tints[0])
            }
            // A bill is paid where it is seen, without opening it.
            if (!transaction.paid && !isSkipped && !picks) {
                Box(
                    Modifier.padding(end = Space.edge).size(44.dp).clip(CircleShape).background(palette.warning.container).clickable(role = Role.Button, onClick = onPay),
                    Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_check), stringResource(R.string.mark_paid), Modifier.size(20.dp), palette.warning.content) }
            }
        }
        // Below, because next to the amount it would take the room of the name.
        val skip = LocalSkip.current?.takeIf { !picks && !transaction.paid && book.skip(transaction.id) != null }
        if (skip != null) RowButton(stringResource(R.string.skip), R.drawable.ic_skip, 72.dp) { skip(transaction.id) }
    }
}

/** Money that only moves is neither spent nor earned, so it looks different: a line for each account, with what left and what arrived there. */
@Composable
private fun TransferRow(transfer: Transaction, book: Book, main: Money, about: String, mark: Pair<Int, String>?, isPicked: Boolean, onClick: (() -> Unit)?, onHold: Hold?) {
    Row(
        (if (onClick == null) Modifier else Modifier.opens(RectangleShape, onHold = onHold, onClick = onClick)).fillMaxWidth().padding(horizontal = Space.edge, vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        if (isPicked) IconTile(R.drawable.ic_check, Tint(palette.primary, palette.onPrimary)) else IconTile(R.drawable.ic_loan)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.transfer), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
                mark?.let { Box(Modifier.align(Alignment.CenterVertically)) { Mark(it) } }
                Text(about, Modifier.weight(1f).alignByBaseline(), palette.mutedInk, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val from = main.of(book.currencyOf(transfer.sourceId))
            val to = main.of(book.currencyOf(transfer.toSourceId))
            Lane(book.sourceNames[transfer.sourceId].orEmpty(), from.format(-transfer.amount), palette.expense)
            Lane(book.sourceNames[transfer.toSourceId].orEmpty(), "+" + to.format(transfer.arrived ?: transfer.amount), palette.income.content)
        }
    }
}

/** An account and, at the end of a line, what happened to it. The line only gets what the two leave, and a name is cut before an amount is. */
@Composable
private fun Lane(account: String, amount: String, color: Color) {
    Layout({
        Text(
            account, Modifier.clip(RoundedCornerShape(8.dp)).background(palette.quiet).padding(horizontal = 8.dp, vertical = 2.dp),
            palette.ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.background(palette.line))
        Text(amount, color = color, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1)
    }, Modifier.fillMaxWidth()) { (name, line, end), constraints ->
        val gap = 8.dp.roundToPx()
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val amountPlaced = end.measure(free)
        val namePlaced = name.measure(free.copy(maxWidth = (constraints.maxWidth - amountPlaced.width - 2 * gap - 12.dp.roundToPx()).coerceAtLeast(0)))
        val linePlaced = line.measure(Constraints.fixed((constraints.maxWidth - amountPlaced.width - namePlaced.width - 2 * gap).coerceAtLeast(0), 1.dp.roundToPx()))
        val height = maxOf(amountPlaced.height, namePlaced.height)
        layout(constraints.maxWidth, height) {
            namePlaced.placeRelative(0, (height - namePlaced.height) / 2)
            linePlaced.placeRelative(namePlaced.width + gap, height / 2)
            amountPlaced.placeRelative(constraints.maxWidth - amountPlaced.width, (height - amountPlaced.height) / 2)
        }
    }
}

/** The category's letter, or what kind of movement it is. */
@Composable
private fun TransactionTile(transaction: Transaction, book: Book) {
    val category = transaction.categoryId
    when {
        category != null -> LetterTile(book.categoryNames[category].orEmpty(), category)
        transaction.kind == Kind.CORRECTION -> IconTile(R.drawable.ic_wallet)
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
        transaction.kind in listOf(Kind.LENT, Kind.BORROWED, Kind.REPAYMENT, Kind.CORRECTION) -> transaction.kind.text()
        else -> stringResource(R.string.uncategorized)
    }
}
