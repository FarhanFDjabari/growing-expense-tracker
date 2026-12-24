package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Ledger
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.Period
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class NetWorthPoint(val date: LocalDate, val amount: Long)

/** Net worth at up to [count] evenly spread dates, always including the first and last. Never after [today]. */
fun netWorthPoints(ledger: Ledger, period: Period, today: LocalDate, count: Int = 60): List<NetWorthPoint> {
    val range = period.range(today)
    val end = minOf(range?.endExclusive?.minusDays(1) ?: today, today)
    val start = minOf(range?.start ?: ledger.transactions.minOfOrNull { it.date } ?: today, end)
    val days = ChronoUnit.DAYS.between(start, end)
    val steps = minOf(days, count - 1L)
    return (0..steps).map {
        val date = start.plusDays(if (steps == 0L) 0 else days * it / steps)
        NetWorthPoint(date, ledger.netWorthOn(date))
    }
}

/** Net worth over time. Tapping or dragging shows the amount on that date. */
@Composable
fun NetWorthChart(
    book: Book, money: Money, label: String, today: LocalDate, link: Link? = null, period: Period = Period.LAST_6_MONTHS,
) {
    val points = remember(book.ledger, period, today) { netWorthPoints(book.ledger, period, today) }
    var chosen by remember(points) { mutableStateOf<Int?>(null) }
    val shown = points[chosen ?: points.lastIndex]
    val low = points.minOf { it.amount }
    val high = points.maxOf { it.amount }
    val summary = stringResource(
        R.string.net_worth_chart_summary,
        money.format(points.first().amount), points.first().date.formatted(),
        money.format(points.last().amount), points.last().date.formatted(),
    )
    Section(label, link) {
        Text(money.format(shown.amount), style = MaterialTheme.typography.titleLarge)
        EmptyText(shown.date.formatted())
        if (points.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(140.dp), Arrangement.spacedBy(8.dp)) {
                Line(points, chosen, { chosen = it }, Modifier.weight(1f).semantics { contentDescription = summary })
                Column(Modifier.fillMaxHeight(), Arrangement.SpaceBetween) {
                    AxisText(money.format(high))
                    if (low != high) AxisText(money.format(low))
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                AxisText(points.first().date.formatted())
                AxisText(points.last().date.formatted())
            }
        }
    }
}

@Composable
private fun Line(points: List<NetWorthPoint>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val low = points.minOf { it.amount }
    val span = (points.maxOf { it.amount } - low).toFloat()
    val touch = Modifier.pointerInput(points) {
        fun choose(at: Offset) = onChoose((at.x / size.width * points.lastIndex).roundToInt().coerceIn(points.indices))
        detectTapGestures(onTap = ::choose)
    }.pointerInput(points) {
        detectHorizontalDragGestures { change, _ ->
            onChoose((change.position.x / size.width * points.lastIndex).roundToInt().coerceIn(points.indices))
        }
    }
    Canvas(modifier.fillMaxHeight().then(touch)) {
        val margin = 6.dp.toPx()
        // Positions only. The amounts shown as text are always exact.
        fun position(index: Int) = Offset(
            size.width * index / points.lastIndex,
            if (span == 0f) margin
            else size.height - margin - (size.height - 2 * margin) * ((points[index].amount - low) / span),
        )
        listOf(margin, size.height - margin).forEach { drawLine(grid, Offset(0f, it), Offset(size.width, it)) }
        val path = Path()
        points.indices.forEach { i -> position(i).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
        drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (chosen != null) {
            val at = position(chosen)
            drawLine(grid, Offset(at.x, 0f), Offset(at.x, size.height), 1.dp.toPx())
            drawCircle(line, 5.dp.toPx(), at)
        }
    }
}

/** Income or spending per category in [period], the largest first. */
@Composable
fun CategoryChart(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    link: Link? = null,
    period: Period = Period.THIS_MONTH,
    direction: Direction = Direction.EXPENSE,
) {
    val totals = book.ledger
        .totalByCategory(direction, period.range(today), book.settings?.countLoansInTotals == true)
        .toList().sortedByDescending { it.second }
    Section(label, link) {
        if (totals.isEmpty()) EmptyText(stringResource(R.string.no_transactions))
        totals.forEach { (categoryId, amount) ->
            val name = categoryId?.let { book.categoryNames[it] } ?: stringResource(R.string.uncategorized)
            ItemRow(name, money.format(amount))
            Box(
                Modifier.fillMaxWidth((amount.toFloat() / totals.first().second).coerceAtLeast(0.01f)).height(8.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
            )
        }
    }
}

@Composable
private fun AxisText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
}
