package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Ledger
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.ui.design.Bar
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.filling
import dev.djabari.growingexpensetracker.ui.design.opens
import dev.djabari.growingexpensetracker.ui.design.palette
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
    Panel(label, link = link) {
        Column(Modifier.padding(horizontal = Space.edge)) {
            BigAmount(money.format(shown.amount), MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth())
            Text(shown.date.formatted(), color = palette.mutedInk, style = MaterialTheme.typography.bodySmall)
            if (points.size > 1) {
                Line(
                    points, chosen, { chosen = it },
                    Modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp).semantics { contentDescription = summary },
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                    AxisText(points.first().date.formatted())
                    AxisText(points.last().date.formatted())
                }
                if (low != high) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(Space.edge)) {
                        AxisText(stringResource(R.string.lowest, money.short(low)), Modifier.weight(1f))
                        AxisText(stringResource(R.string.highest, money.short(high)))
                    }
                }
            }
        }
    }
}

/** Room for the marker at both ends of the line. */
private val CHART_MARGIN = 8.dp

@Composable
private fun Line(points: List<NetWorthPoint>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier) {
    val line = palette.primary
    val grid = palette.line
    val panel = palette.panel
    val drawn = filling(1f)
    fun PointerInputScope.choose(at: Offset) =
        CHART_MARGIN.toPx().let { margin ->
            onChoose(((at.x - margin) / (size.width - 2 * margin) * points.lastIndex).roundToInt().coerceIn(points.indices))
        }
    val touch = Modifier
        .pointerInput(points) { detectTapGestures(onTap = { choose(it) }) }
        .pointerInput(points) { detectHorizontalDragGestures { change, _ -> choose(change.position) } }
    Canvas(modifier.then(touch)) {
        val margin = CHART_MARGIN.toPx()
        val positions = positions(points, side = margin, top = margin)
        listOf(margin, size.height / 2, size.height - margin).forEach { drawLine(grid, Offset(0f, it), Offset(size.width, it)) }
        clipRect(right = size.width * drawn()) { drawTrend(positions, line, 2.5.dp.toPx()) }
        if (drawn() < 1f) return@Canvas
        val marked = positions[chosen ?: positions.lastIndex]
        if (chosen != null) drawLine(line, Offset(marked.x, 0f), Offset(marked.x, size.height), 1.dp.toPx())
        drawCircle(panel, 7.dp.toPx(), marked)
        drawCircle(line, 5.dp.toPx(), marked)
    }
}

/** The shape of a development, without numbers. The amount next to it says the rest. */
@Composable
internal fun Sparkline(points: List<NetWorthPoint>, color: Color, modifier: Modifier) {
    val drawn = filling(1f)
    Canvas(modifier) {
        clipRect(right = size.width * drawn()) { drawTrend(positions(points, side = 0f, top = 4.dp.toPx()), color, 2.5.dp.toPx()) }
    }
}

/** Positions only. The amounts shown as text are always exact. */
private fun DrawScope.positions(points: List<NetWorthPoint>, side: Float, top: Float): List<Offset> {
    val low = points.minOf { it.amount }
    val span = (points.maxOf { it.amount } - low).toFloat()
    return points.mapIndexed { index, point ->
        val height = if (span == 0f) 0.5f else (point.amount - low) / span
        Offset(side + (size.width - 2 * side) * index / points.lastIndex, size.height - top - (size.height - 2 * top) * height)
    }
}

private fun DrawScope.drawTrend(positions: List<Offset>, color: Color, width: Float) {
    val path = Path()
    positions.forEachIndexed { i, it -> if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) }
    val area = Path().apply {
        addPath(path)
        lineTo(positions.last().x, size.height)
        lineTo(positions.first().x, size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f))))
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Income or spending per category in [period], the largest first. [onOpen] gets null for what has no category. */
@Composable
fun CategoryChart(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    link: Link? = null,
    period: Period = Period.THIS_MONTH,
    direction: Direction = Direction.EXPENSE,
    onOpen: (categoryId: Long?) -> Unit,
) {
    val totals = book.ledger
        .totalByCategory(direction, period.range(today), book.settings?.countLoansInTotals == true)
        .toList().sortedByDescending { it.second }
    Panel(label, link = link) {
        if (totals.isEmpty()) EmptyText(stringResource(R.string.no_transactions))
        val sum = totals.sumOf { it.second.toDouble() }
        totals.forEach { (categoryId, amount) ->
            val name = categoryId?.let { book.categoryNames[it] } ?: stringResource(R.string.uncategorized)
            // The bar belongs to the row, so both open it.
            key(categoryId) {
                Column(Modifier.opens(RectangleShape) { onOpen(categoryId) }) {
                    ItemRow(
                        name, value = money.format(amount),
                        details = stringResource(R.string.share, (amount / sum * 100).roundToInt()),
                    ) { if (categoryId != null) LetterTile(name, categoryId) else IconTile(R.drawable.ic_budget) }
                    Bar(
                        amount.toFloat() / totals.first().second, palette.primary,
                        Modifier.padding(start = 68.dp, end = Space.edge, bottom = 8.dp), height = 8.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AxisText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = palette.mutedInk, style = MaterialTheme.typography.labelMedium)
}
