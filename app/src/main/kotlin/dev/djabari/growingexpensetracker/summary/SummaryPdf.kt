package dev.djabari.growingexpensetracker.summary

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withTranslation
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.LightPalette
import java.io.OutputStream
import java.text.NumberFormat
import java.time.LocalDate
import kotlin.math.ceil

/**
 * A [Summary] on sheets of A4, to keep, print or send. Everything is laid out before the first sheet is drawn, because each of them says how many
 * there are. Sizes are in points, 72 to an inch.
 */
internal class SummaryPdf(private val summary: Summary, private val words: SummaryWords, private val money: Money, private val today: LocalDate, private val resources: Resources) {
    private val ink = LightPalette.ink.toArgb()
    private val muted = LightPalette.mutedInk.toArgb()
    private val incoming = LightPalette.income.content.toArgb()
    private val outgoing = LightPalette.expense.toArgb()

    private val title = text(R.font.plex_semibold, 22f)
    private val heading = text(R.font.plex_semibold, 12f)
    private val normal = text(R.font.plex_regular, 8.5f)
    private val strong = text(R.font.plex_semibold, 8.5f)
    private val quiet = text(R.font.plex_regular, 8.5f, muted)
    private val small = text(R.font.plex_regular, 7.5f, muted)
    private val came = text(R.font.plex_regular, 8.5f, incoming)
    private val went = text(R.font.plex_regular, 8.5f, outgoing)
    private val line = Paint().apply {
        color = LightPalette.line.toArgb()
        strokeWidth = 0.5f
    }

    private val pages = mutableListOf<MutableList<(Canvas) -> Unit>>()
    private var y = 0f

    fun write(to: OutputStream) {
        turn()
        top()
        totals()
        if (summary.accounts.isNotEmpty()) accounts()
        loans()
        parts()
        categories(Direction.EXPENSE)
        categories(Direction.INCOME)
        summary.accounts.filter { it.lines.isNotEmpty() }.forEach(::account)
        notes()

        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, drawings ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, index + 1).create())
                drawings.forEach { it(page.canvas) }
                foot(page.canvas, index + 1)
                document.finishPage(page)
            }
            document.writeTo(to)
        } finally {
            document.close()
        }
    }

    // ---------- What is on them ----------

    private fun top() {
        paragraph(words[R.string.summary], title)
        paragraph(words.period(summary), text(R.font.plex_regular, 11f, muted))
        y += 14
    }

    private fun foot(canvas: Canvas, number: Int) {
        val baseline = HEIGHT - 24f
        canvas.drawText("${words[R.string.summary]} · ${words.period(summary)}", MARGIN, baseline, small)
        val page = words[R.string.summary_page_of, number, pages.size]
        canvas.drawText(page, WIDTH - MARGIN - small.measureText(page), baseline, small)
    }

    private fun totals() {
        val rows = listOfNotNull(
            Row(Cell(words[R.string.summary_worth_start]), Cell(money.format(summary.atStart.amount))),
            Row(Cell(words[R.string.income]), Cell(signed(summary.income.amount), came)),
            Row(Cell(words[R.string.expenses]), Cell(signed(-summary.expenses.amount), went)),
            Row(Cell(words[R.string.summary_other]), Cell(signed(summary.otherChanges.amount))).takeIf { summary.otherChanges.parts.any { it.value != 0L } },
            Row(Cell(words[R.string.summary_worth_end], strong), Cell(money.format(summary.atEnd.amount), strong)),
        )
        table(null, listOf(Column(), Column(isNumber = true)), null, rows)
    }

    private fun accounts() = table(
        words[R.string.accounts],
        listOf(Column(), Column(isNumber = true), Column(isNumber = true), Column(isNumber = true), Column(isNumber = true)),
        listOf(words[R.string.account], words[R.string.summary_start], words[R.string.summary_in], words[R.string.summary_out], words[R.string.summary_end]),
        summary.accounts.map {
            val own = money.of(it.currency)
            Row(Cell(it.name), Cell(own.format(it.opening)), Cell(own.format(it.moneyIn), came), Cell(own.format(it.moneyOut), went), Cell(own.format(it.closing), strong))
        },
    )

    private fun loans() = listOf(true to R.string.owed_to_you, false to R.string.you_owe).forEach { (isLent, name) ->
        val loans = summary.loans.filter { it.isLent == isLent }
        if (loans.isNotEmpty()) table(
            words[name], listOf(Column(), Column(isNumber = true)), null,
            loans.map { loan -> money.of(loan.currency).let { Row(Cell(loan.name, about = words.about(loan, it.format(loan.amount))), Cell(it.format(loan.left), strong)) } },
        )
    }

    private fun parts() {
        // Every day of a month would only be a long list. They are in the accounts anyway.
        if (summary.dividedInto == Summary.Parts.DAYS || summary.parts.size < 2) return
        table(
            words[R.string.income_and_expenses], listOf(Column(), Column(isNumber = true), Column(isNumber = true), Column(isNumber = true)),
            listOf(words[R.string.period], words[R.string.income], words[R.string.expenses], words[R.string.total]),
            summary.parts.map {
                Row(Cell(words.name(it, summary.dividedInto)), Cell(money.format(it.income.amount), came), Cell(money.format(it.expenses.amount), went), Cell(signed(it.income.amount - it.expenses.amount)))
            },
        )
    }

    private fun categories(direction: Direction) {
        val categories = summary.categories(direction)
        if (categories.isEmpty()) return
        val all = categories.sumOf { it.total.amount }
        val percent = NumberFormat.getPercentInstance(words.locale)
        table(
            words.byCategory(direction), listOf(Column(), Column(isNumber = true), Column(isNumber = true)), null,
            categories.map { Row(Cell(it.name), Cell(percent.format(if (all <= 0) 0.0 else it.total.amount.toDouble() / all), quiet), Cell(money.format(it.total.amount))) },
        )
    }

    private fun account(account: Summary.Account) {
        val own = money.of(account.currency)
        table(
            "${account.name} · ${account.currency}",
            listOf(Column(isNumber = true, isLeft = true), Column(), Column(isNumber = true), Column(isNumber = true), Column(isNumber = true)),
            listOf(words[R.string.date], words[R.string.summary_description], words[R.string.summary_in], words[R.string.summary_out], words[R.string.balance]),
            buildList {
                add(Row(Cell(words.date(summary.first), quiet), Cell(words[R.string.summary_start], quiet), Cell(""), Cell(""), Cell(own.plain(account.opening), strong)))
                account.lines.forEach {
                    add(
                        Row(
                            Cell(words.date(it.date)), Cell(it.title, about = it.about), Cell(if (it.amount > 0) own.plain(it.amount) else "", came),
                            Cell(if (it.amount < 0) own.plain(-it.amount) else "", went), Cell(own.plain(it.balance)),
                        ),
                    )
                }
                add(Row(Cell(words.date(summary.last), quiet), Cell(words[R.string.summary_end], quiet), Cell(own.plain(account.moneyIn), came), Cell(own.plain(account.moneyOut), went), Cell(own.plain(account.closing), strong)))
            },
        )
    }

    private fun notes() {
        y += 4
        (words.notes(summary) + words[R.string.summary_made, words.date(today)]).forEach {
            paragraph(it, small)
            y += 3
        }
    }

    private fun signed(amount: Long) = (if (amount > 0) "+" else "") + money.format(amount)

    // ---------- How they are laid out ----------

    /** [about] is below [text], and smaller. */
    private class Cell(val text: String, val paint: TextPaint? = null, val about: String = "")
    private class Row(vararg val cells: Cell)

    /** A number is never cut or broken, so its column is as wide as the longest one. The others share what is left. */
    private class Column(val isNumber: Boolean = false, val isLeft: Boolean = !isNumber)

    private fun turn() {
        pages += mutableListOf<(Canvas) -> Unit>()
        y = MARGIN
    }

    private fun draw(drawing: (Canvas) -> Unit) {
        pages.last() += drawing
    }

    private fun isFull(height: Float) = y + height > HEIGHT - BOTTOM

    private fun paragraph(text: String, paint: TextPaint) {
        val layout = layout(text, paint, INNER)
        if (isFull(layout.height.toFloat())) turn()
        place(layout, MARGIN, y)
        y += layout.height
    }

    private fun place(layout: StaticLayout, x: Float, top: Float) = draw { canvas -> canvas.withTranslation(x, top) { layout.draw(this) } }

    private fun layout(text: String, paint: TextPaint, width: Float, isLeft: Boolean = true, lines: Int = Int.MAX_VALUE): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, ceil(width).toInt()).setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
            .setAlignment(if (isLeft) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE).build()

    private fun table(name: String?, columns: List<Column>, header: List<String>?, rows: List<Row>) {
        val widths = widths(columns, header, rows)
        fun top() = header?.let { row(Row(*it.map { text -> Cell(text, small) }.toTypedArray()), columns, widths) }
        // A heading alone at the end of a page belongs to the next one.
        if (name != null) {
            if (isFull(80f)) turn()
            paragraph(name, heading)
            y += 3
        }
        top()
        rows.forEach { row ->
            if (isFull(heightOf(row, widths))) {
                turn()
                if (name != null) {
                    paragraph(name, small)
                    y += 2
                }
                top()
            }
            row(row, columns, widths)
        }
        y += 18
    }

    private fun widths(columns: List<Column>, header: List<String>?, rows: List<Row>): List<Float> {
        val needed = columns.mapIndexed { index, column ->
            if (!column.isNumber) 0f
            else maxOf(header?.get(index)?.let(small::measureText) ?: 0f, rows.maxOfOrNull { row -> row.cells[index].let { (it.paint ?: normal).measureText(it.text) } } ?: 0f) + 1
        }
        val free = INNER - GAP * (columns.size - 1) - needed.sum()
        val others = columns.count { !it.isNumber }
        // Amounts that are far too long get smaller, so there is always some room for a name.
        val scale = if (others > 0 && free < LEAST * others) (INNER - GAP * (columns.size - 1) - LEAST * others) / needed.sum() else 1f
        return columns.mapIndexed { index, column -> if (column.isNumber) needed[index] * scale else maxOf(free, LEAST * others) / others }
    }

    private fun layouts(row: Row, widths: List<Float>, columns: List<Column>? = null) = row.cells.mapIndexed { index, cell ->
        val isLeft = columns?.get(index)?.isLeft != false
        val paint = cell.paint ?: normal
        val isNumber = columns?.get(index)?.isNumber == true
        val fitting = if (!isNumber || paint.measureText(cell.text) <= widths[index]) paint else TextPaint(paint).apply { textSize *= widths[index] / (paint.measureText(cell.text) + 1) }
        listOfNotNull(layout(cell.text, fitting, widths[index], isLeft, lines = 2), cell.about.takeIf { it.isNotEmpty() }?.let { layout(it, small, widths[index], lines = 3) })
    }

    private fun heightOf(row: Row, widths: List<Float>) = layouts(row, widths).maxOf { cell -> cell.sumOf { it.height } } + 2 * PADDING

    private fun row(row: Row, columns: List<Column>, widths: List<Float>) {
        val layouts = layouts(row, widths, columns)
        var x = MARGIN
        layouts.forEachIndexed { index, cell ->
            var top = y + PADDING
            cell.forEach {
                place(it, x, top)
                top += it.height
            }
            x += widths[index] + GAP
        }
        y += layouts.maxOf { cell -> cell.sumOf { it.height } } + 2 * PADDING
        val end = y
        draw { it.drawLine(MARGIN, end, WIDTH - MARGIN, end, line) }
    }

    private fun text(@FontRes font: Int, size: Float, color: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = resources.getFont(font)
        textSize = size
        this.color = color
    }

    companion object {
        const val TYPE = "application/pdf"
        private const val WIDTH = 595
        private const val HEIGHT = 842
        private const val MARGIN = 42f
        private const val INNER = WIDTH - 2 * MARGIN
        /** Room for the number of the page. */
        private const val BOTTOM = 48f
        private const val GAP = 10f
        private const val PADDING = 3f
        /** What a name gets at least. */
        private const val LEAST = 110f
    }
}
