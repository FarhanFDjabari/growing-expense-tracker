package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.DateRange
import calculation.Direction
import calculation.Ledger
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.ui.design.Bar
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.filling
import dev.djabari.growingexpensetracker.ui.design.opens
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class NetWorthPoint(val date: LocalDate, val amount: Long)

/** Net worth at up to [count] evenly spread dates, always including the first and last. Never after [today]. */
fun netWorthPoints(ledger: Ledger, range: DateRange?, today: LocalDate, count: Int = 60): List<NetWorthPoint> {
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
    book: Book, money: Money, label: String, today: LocalDate, span: Span, corner: @Composable () -> Unit,
) {
    val points = remember(book.ledger, span, today) { netWorthPoints(book.ledger, span.range(today), today) }
    var chosen by remember(points) { mutableStateOf<Int?>(null) }
    val shown = points[chosen ?: points.lastIndex]
    val low = points.minOf { it.amount }
    val high = points.maxOf { it.amount }
    val summary = stringResource(
        R.string.net_worth_chart_summary,
        money.format(points.first().amount), points.first().date.formatted(),
        money.format(points.last().amount), points.last().date.formatted(),
    )
    Panel(label, corner = corner) {
        Column(Modifier.padding(horizontal = Space.edge)) {
            BigAmount(money.format(shown.amount), MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth())
            Text(shown.date.formatted(), color = palette.mutedInk, style = MaterialTheme.typography.bodySmall)
            if (points.size > 1) {
                LineChart(
                    points.map { it.amount }, chosen, { chosen = it },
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

/**
 * One line, and what it can be compared with. Tapping or dragging chooses a point, and whoever shows the chart says what
 * is there. [before] is an earlier line on the same scale, and [level] a height to stay below. With [slots], the line
 * ends early because the rest hasn't happened yet.
 */
@Composable
internal fun LineChart(
    amounts: List<Long>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier = Modifier,
    before: List<Long> = emptyList(), level: Long? = null, slots: Int = amounts.size, fromZero: Boolean = false,
) {
    val line = palette.primary
    val quiet = palette.mutedInk
    val grid = palette.line
    val panel = palette.panel
    val drawn = filling(1f)
    val touched = rememberTouch()
    val last by rememberUpdatedState(chosen)
    fun PointerInputScope.choose(at: Offset, how: Touch) =
        CHART_MARGIN.toPx().let { margin ->
            val index = ((at.x - margin) / (size.width - 2 * margin) * (slots - 1)).roundToInt().coerceIn(amounts.indices)
            if (index != last) touched(how)
            onChoose(index)
        }
    val touch = Modifier
        .pointerInput(amounts, slots) { detectTapGestures(onTap = { choose(it, Touch.CHOOSE) }) }
        .pointerInput(amounts, slots) { detectHorizontalDragGestures { change, _ -> choose(change.position, Touch.ALONG) } }
    Canvas(modifier.then(touch)) {
        val margin = CHART_MARGIN.toPx()
        val all = amounts + before + listOfNotNull(level) + if (fromZero) listOf(0L) else emptyList()
        val scale = Scale(all.min(), all.max(), slots, side = margin, top = margin)
        val positions = positions(amounts, scale)
        listOf(margin, size.height / 2, size.height - margin).forEach { drawLine(grid, Offset(0f, it), Offset(size.width, it)) }
        if (level != null) {
            val y = height(level, scale)
            drawLine(quiet, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        }
        if (before.size > 1) drawPath(positions(before, scale).toPath(), quiet.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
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
        clipRect(right = size.width * drawn()) { drawTrend(positions(points.map { it.amount }, Scale(points.minOf { it.amount }, points.maxOf { it.amount }, points.size, side = 0f, top = 4.dp.toPx())), color, 2.5.dp.toPx()) }
    }
}

/** Where amounts are drawn: from [low] to [high], next to each other in [slots] places. */
private class Scale(val low: Long, val high: Long, val slots: Int, val side: Float, val top: Float)

/** Positions only. The amounts shown as text are always exact. */
private fun DrawScope.height(amount: Long, scale: Scale): Float {
    val span = (scale.high - scale.low).toFloat()
    val part = if (span == 0f) 0.5f else (amount - scale.low) / span
    return size.height - scale.top - (size.height - 2 * scale.top) * part
}

private fun DrawScope.positions(amounts: List<Long>, scale: Scale): List<Offset> = amounts.mapIndexed { index, amount ->
    Offset(scale.side + (size.width - 2 * scale.side) * index / (scale.slots - 1).coerceAtLeast(1), height(amount, scale))
}

private fun List<Offset>.toPath() = Path().also { path ->
    forEachIndexed { i, it -> if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) }
}

private fun DrawScope.drawTrend(positions: List<Offset>, color: Color, width: Float) {
    val path = positions.toPath()
    val area = Path().apply {
        addPath(path)
        lineTo(positions.last().x, size.height)
        lineTo(positions.first().x, size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f))))
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Income or spending per category in [span], the largest first. [onOpen] gets null for what has no category. */
@Composable
fun CategoryChart(
    book: Book,
    money: Money,
    label: String,
    today: LocalDate,
    span: Span,
    corner: @Composable () -> Unit,
    direction: Direction = Direction.EXPENSE,
    onOpen: (categoryId: Long?) -> Unit,
) {
    val totals = book.ledger
        .totalByCategory(direction, span.range(today), book.settings?.countLoansInTotals == true)
        .toList().sortedByDescending { it.second }
    Panel(label, corner = corner) {
        if (totals.isEmpty()) EmptyText(stringResource(R.string.no_transactions))
        // Only for looking closer. Its transactions are one tap further, in the middle or in its row.
        var chosen by remember(totals) { mutableStateOf<Long?>(null) }
        CategoryDonut(book, money, totals, chosen, { chosen = if (it == chosen) null else it }, onOpen)
        CategoryBars(book, money, totals, onOpen)
    }
}

/** No more slices than there are colors. The rest is one gray slice, and the bars below still name all of it. */
private const val SLICES = 6
private const val OTHERS = -1L

/**
 * The [totals] as one whole. [chosen] is a category, [TransactionFilter.UNCATEGORIZED] or null. Not there for a single
 * category, because a full circle says nothing.
 */
@Composable
internal fun CategoryDonut(
    book: Book, money: Money, totals: List<Pair<Long?, Long>>, chosen: Long?, onChoose: (Long) -> Unit, onOpen: ((categoryId: Long?) -> Unit)?,
) {
    if (totals.size < 2) return
    val sum = totals.sumOf { it.second }
    val own = if (totals.size <= SLICES + 1) totals else totals.take(SLICES)
    val shown = own.map { (id, amount) -> (id ?: TransactionFilter.UNCATEGORIZED) to amount } +
        listOfNotNull(if (own.size < totals.size) OTHERS to totals.drop(own.size).sumOf { it.second } else null)
    val quiet = palette.mutedInk
    val names = shown.associate { (id, _) ->
        id to when (id) {
            OTHERS -> stringResource(R.string.other_categories)
            TransactionFilter.UNCATEGORIZED -> stringResource(R.string.uncategorized)
            else -> book.categoryNames[id].orEmpty()
        }
    }
    fun percent(amount: Long) = (amount.toDouble() / sum * 100).roundToInt()
    val index = shown.indexOfFirst { it.first == chosen }.takeIf { it >= 0 }
    val picked = index?.let(shown::get)
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
        Donut(
            shown.map { (id, amount) -> Slice(amount, if (id <= 0) quiet else palette.sliceFor(id)) }, index, { onChoose(shown[it].first) },
            onCenter = if (picked == null || picked.first == OTHERS || onOpen == null) null else ({ onOpen(picked.first.takeIf { it != TransactionFilter.UNCATEGORIZED }) }),
            title = if (picked == null) stringResource(R.string.total) else "${names[picked.first]} · ${percent(picked.second)}%",
            amount = money.short(picked?.second ?: sum),
            description = shown.joinToString { (id, amount) -> "${names[id]} ${percent(amount)}%" },
        )
    }
}

/**
 * The largest first, so the bars can be compared, which slices of a circle can't. Each has the color of its slice.
 * [selected] stands out from the others.
 * It isn't set if tapping leads somewhere else.
 */
@Composable
internal fun CategoryBars(
    book: Book, money: Money, totals: List<Pair<Long?, Long>>, onOpen: (categoryId: Long?) -> Unit, selected: Set<Long?>? = null,
) {
    val touch = rememberTouch()
    val sum = totals.sumOf { it.second.toDouble() }
    totals.forEach { (categoryId, amount) ->
        val name = categoryId?.let { book.categoryNames[it] } ?: stringResource(R.string.uncategorized)
        // The bar belongs to the row, so both open it.
        key(categoryId) {
            val chosen = selected?.contains(categoryId) == true
            val react = if (selected == null) Modifier.opens(RectangleShape) { onOpen(categoryId) }
            else Modifier.selectable(chosen) {
                touch(Touch.CHOOSE)
                onOpen(categoryId)
            }.background(if (chosen) palette.quiet.copy(alpha = 0.6f) else Color.Transparent)
            Column(react) {
                ItemRow(
                    name, value = money.format(amount),
                    details = stringResource(R.string.share, (amount / sum * 100).roundToInt()), isPart = true,
                ) { if (categoryId != null) LetterTile(name, categoryId) else IconTile(R.drawable.ic_budget) }
                val color = if (categoryId == null) palette.mutedInk else palette.sliceFor(categoryId)
                Bar(
                    amount.toFloat() / totals.first().second, if (selected.isNullOrEmpty() || chosen) color else color.copy(alpha = 0.35f),
                    Modifier.padding(start = 68.dp, end = Space.edge, bottom = 8.dp), height = 8.dp,
                )
            }
        }
    }
}

/** One bar of [ColumnChart]. [description] is what a screen reader says. */
internal class ChartColumn(val label: String, val amount: Long, val description: String)

/**
 * Amounts next to each other, such as the last months. Tapping one chooses it. [level] is a height to stay below, and
 * what is over it stands out.
 */
@Composable
internal fun ColumnChart(bars: List<ChartColumn>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier = Modifier, level: Long? = null) {
    // More than fit can be scrolled, starting with the latest.
    if (bars.size > COLUMNS_IN_VIEW) BoxWithConstraints(modifier.fillMaxWidth()) {
        val whole = maxWidth / COLUMNS_IN_VIEW * bars.size
        Box(Modifier.horizontalScroll(rememberScrollState(Int.MAX_VALUE))) { Columns(bars, chosen, onChoose, Modifier.width(whole), level) }
    } else Columns(bars, chosen, onChoose, modifier, level)
}

private const val COLUMNS_IN_VIEW = 6

@Composable
private fun Columns(bars: List<ChartColumn>, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier, level: Long?) {
    val high = maxOf(bars.maxOf { it.amount }, level ?: 0).coerceAtLeast(1).toFloat()
    val quiet = palette.mutedInk
    val grid = palette.line
    val drawn = filling(1f)
    val touch = rememberTouch()
    val height = 120.dp
    Row(
        modifier.fillMaxWidth().drawBehind {
            drawLine(grid, Offset(0f, height.toPx()), Offset(size.width, height.toPx()))
            if (level != null) {
                val y = height.toPx() * (1 - level / high)
                drawLine(quiet, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            }
        }.selectableGroup(),
    ) {
        bars.forEachIndexed { index, bar ->
            val selected = index == chosen
            val color = if (level != null && bar.amount > level) palette.danger.content else palette.primary
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(Radius.tile)).selectable(selected) {
                    touch(Touch.CHOOSE)
                    onChoose(index)
                }
                    .clearAndSetSemantics {
                        contentDescription = bar.description
                        this.selected = selected
                        onClick { onChoose(index); true }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.fillMaxWidth().height(height)) {
                    val width = minOf(size.width - 8.dp.toPx(), 40.dp.toPx())
                    val tall = size.height * bar.amount / high * drawn()
                    if (tall <= 0f) return@Canvas
                    val round = CornerRadius(minOf(4.dp.toPx(), tall))
                    val shape = RoundRect(Rect(Offset((size.width - width) / 2, size.height - tall), Size(width, tall)), topLeft = round, topRight = round)
                    drawPath(Path().apply { addRoundRect(shape) }, if (chosen == null || selected) color else color.copy(alpha = 0.35f))
                }
                Text(
                    bar.label, Modifier.padding(vertical = 6.dp), color = if (selected) palette.ink else palette.mutedInk,
                    style = MaterialTheme.typography.labelMedium, maxLines = 1,
                )
            }
        }
    }
}

/** Says which line is which. */
@Composable
internal fun LineKey(text: String, color: Color, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp, 8.dp)) {
            val dashes = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null
            drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = dashes)
        }
        AxisText(text, Modifier.padding(start = 6.dp))
    }
}

@Composable
internal fun AxisText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = palette.mutedInk, style = MaterialTheme.typography.labelMedium)
}
