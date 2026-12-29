package dev.djabari.growingexpensetracker.transfer

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What a cell of a [Workbook] can hold. Null is an empty one. */
sealed interface Cell {
    /** Never run as a formula, whatever it starts with. */
    data class Words(val text: String) : Cell
    data class Number(val value: BigDecimal) : Cell
    data class Day(val date: LocalDate) : Cell
    data class Clock(val time: LocalTime) : Cell
}

/** [columns] are the names in the first row. */
class Sheet(val name: String, val columns: List<String>, val rows: List<List<Cell?>>)

/**
 * Writes an Excel file (.xlsx). That is a ZIP file with a few XML documents, and says itself which characters it uses, so
 * every program shows them right. It is written by hand, because the usual library is larger than this whole app.
 */
object Workbook {
    const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val LINKS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006"
    private const val KIND = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    /** Excel refuses a file with a longer text. */
    private const val MAX_TEXT = 32_767

    /** Excel counts days from here, and gets the ones before March 1900 wrong. */
    private val DAY_ZERO = LocalDate.of(1899, 12, 30)
    private val FIRST_DAY = LocalDate.of(1900, 3, 1)

    // The formats in styles(), by their place there.
    private const val HEADING = 1
    private const val NUMBER = 2
    private const val DATE = 3
    private const val TIME = 4

    /** Whether this is the start of such a file, or of any other ZIP file. */
    fun isOne(bytes: ByteArray): Boolean = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()

    /** Numbers are shown with this many [decimals]. */
    fun write(sheets: List<Sheet>, decimals: Int): ByteArray {
        // Every text is written once, and the cells have its number.
        val texts = LinkedHashMap<String, Int>()
        val pages = sheets.map { page(it, texts) }
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            fun file(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write((HEAD + content).toByteArray())
                zip.closeEntry()
            }
            file(
                "[Content_Types].xml",
                """<Types xmlns="$PACKAGE/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                    """<Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$KIND.sheet.main+xml"/>""" +
                    pages.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="$KIND.worksheet+xml"/>""" } +
                    """<Override PartName="/xl/styles.xml" ContentType="$KIND.styles+xml"/><Override PartName="/xl/sharedStrings.xml" ContentType="$KIND.sharedStrings+xml"/></Types>""",
            )
            file("_rels/.rels", """<Relationships xmlns="$PACKAGE/relationships"><Relationship Id="rId1" Type="$LINKS/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            file(
                "xl/workbook.xml",
                """<workbook xmlns="$MAIN" xmlns:r="$LINKS"><sheets>""" +
                    sheets.withIndex().joinToString("") { (i, sheet) -> """<sheet name="${xml(sheet.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" } + "</sheets></workbook>",
            )
            file(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="$PACKAGE/relationships">""" +
                    pages.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$LINKS/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                    """<Relationship Id="rId${pages.size + 1}" Type="$LINKS/styles" Target="styles.xml"/>""" +
                    """<Relationship Id="rId${pages.size + 2}" Type="$LINKS/sharedStrings" Target="sharedStrings.xml"/></Relationships>""",
            )
            file("xl/styles.xml", styles(decimals))
            pages.forEachIndexed { i, page -> file("xl/worksheets/sheet${i + 1}.xml", page) }
            file(
                "xl/sharedStrings.xml",
                """<sst xmlns="$MAIN" uniqueCount="${texts.size}">""" + texts.keys.joinToString("") { """<si><t xml:space="preserve">${xml(it)}</t></si>""" } + "</sst>",
            )
        }
        return bytes.toByteArray()
    }

    private fun page(sheet: Sheet, texts: MutableMap<String, Int>): String = buildString {
        val last = column(sheet.columns.lastIndex)
        // The first row stays in view, and has a filter for each column.
        append("""<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
        sheet.columns.forEachIndexed { i, name ->
            val width = (sheet.rows.maxOfOrNull { row -> row[i].width() } ?: 0).coerceAtLeast(name.length + 3).coerceIn(8, 50)
            append("""<col min="${i + 1}" max="${i + 1}" width="${width + 2}" customWidth="1"/>""")
        }
        append("</cols><sheetData>")
        (listOf(sheet.columns.map { Cell.Words(it) }) + sheet.rows).forEachIndexed { y, row ->
            append("""<row r="${y + 1}">""")
            row.forEachIndexed { x, cell -> if (cell != null) append(cell(cell, "${column(x)}${y + 1}", isHeading = y == 0, texts)) }
            append("</row>")
        }
        append("""</sheetData><autoFilter ref="A1:$last${sheet.rows.size + 1}"/></worksheet>""")
    }

    private fun cell(cell: Cell, at: String, isHeading: Boolean, texts: MutableMap<String, Int>): String {
        fun words(text: String) = """<c r="$at"${if (isHeading) """ s="$HEADING"""" else ""} t="s"><v>${texts.getOrPut(readable(text)) { texts.size }}</v></c>"""
        fun number(value: String, style: Int) = """<c r="$at" s="$style"><v>$value</v></c>"""
        return when (cell) {
            is Cell.Words -> words(cell.text)
            is Cell.Number -> number(cell.value.toPlainString(), NUMBER)
            is Cell.Day -> if (cell.date < FIRST_DAY) words(cell.date.toString()) else number("${ChronoUnit.DAYS.between(DAY_ZERO, cell.date)}", DATE)
            is Cell.Clock -> number("${cell.time.toSecondOfDay() / (24 * 60 * 60.0)}", TIME)
        }
    }

    private fun Cell?.width(): Int = when (this) {
        null -> 0
        is Cell.Words -> text.lineSequence().maxOf { it.length }
        // With the separators of thousands.
        is Cell.Number -> value.toPlainString().length * 4 / 3
        is Cell.Day -> 10
        is Cell.Clock -> 5
    }

    /** 0 is A, 26 is AA. */
    internal fun column(index: Int): String = (if (index >= 26) column(index / 26 - 1) else "") + ('A' + index % 26)

    /** 14 and 20 are the date and the time the way the reader's own Excel writes them. */
    private fun styles(decimals: Int): String {
        val amount = "#,##0" + if (decimals > 0) "." + "0".repeat(decimals) else ""
        fun format(id: Int, font: Int = 0) = """<xf numFmtId="$id" fontId="$font" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/>"""
        val font = """<sz val="11"/><name val="Calibri"/><family val="2"/>"""
        return """<styleSheet xmlns="$MAIN"><numFmts count="1"><numFmt numFmtId="164" formatCode="$amount"/></numFmts>""" +
            """<fonts count="2"><font>$font</font><font><b/>$font</font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="5">${format(0)}${format(0, font = 1)}${format(164)}${format(14)}${format(20)}</cellXfs>""" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
    }

    /** Without what XML doesn't allow. One such character, and Excel calls the whole file damaged. */
    private fun readable(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val code = text.codePointAt(i)
            i += Character.charCount(code)
            if (code == 0x9 || code == 0xA || code in 0x20..0xD7FF || code in 0xE000..0xFFFD || code in 0x10000..0x10FFFF) {
                if (length + Character.charCount(code) > MAX_TEXT) break
                appendCodePoint(code)
            }
        }
    }

    // Excel reads _x0041_ as an A.
    private val CODE = Regex("_(?=x[0-9A-Fa-f]{4}_)")

    private fun xml(text: String): String = text.replace(CODE, "_x005F_").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
