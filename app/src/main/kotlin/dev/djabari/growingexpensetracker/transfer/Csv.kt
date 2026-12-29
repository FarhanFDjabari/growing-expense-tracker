package dev.djabari.growingexpensetracker.transfer

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** Rows of text. [rows] includes the header. Empty lines are left out, so [lines] says where each row really was. */
class CsvTable(
    val rows: List<List<String>>,
    val lines: List<Int>,
    /** Quotes in the middle of a cell. They are a sign of the wrong delimiter. */
    internal val strayQuotes: Int = 0,
)

object Csv {
    private val DELIMITERS = listOf(',', ';', '\t', '|')

    fun write(rows: List<List<String>>): String = rows.joinToString("") { row ->
        row.joinToString(",") { cell ->
            if (cell.any { it in DELIMITERS || it == '"' || it == '\n' || it == '\r' }) "\"${cell.replace("\"", "\"\"")}\"" else cell
        } + "\r\n"
    }

    /**
     * Null if a quote is never closed. The delimiter is the one that leaves no quotes inside cells, and then the one
     * that gives the most rows with as many cells as the header.
     */
    fun read(text: String): CsvTable? {
        // Excel can write its delimiter in a first line of its own.
        val declared = Regex("^sep=(.)\r?\n").find(text)
        val body = if (declared == null) text else text.substring(declared.range.last + 1)
        val firstLine = if (declared == null) 1 else 2
        if (declared != null) return read(body, declared.groupValues[1].single(), firstLine)
        val tables = DELIMITERS.map { read(body, it, firstLine) }
        val best = tables.filterNotNull().maxWithOrNull(
            compareBy(
                { -it.strayQuotes },
                { table -> table.width.let { width -> if (width > 1) table.rows.count { it.size == width } else 0 } },
                { it.width },
            ),
        )
        // The right delimiter was probably the one that ended inside a quote.
        return best?.takeIf { it.strayQuotes == 0 || null !in tables }
    }

    private val CsvTable.width get() = rows.firstOrNull()?.size ?: 0

    private fun read(body: String, delimiter: Char, firstLine: Int): CsvTable? {
        val rows = mutableListOf<List<String>>()
        val lines = mutableListOf<Int>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var strayQuotes = 0
        var line = firstLine
        var startedAt = line

        fun endRow() {
            row += cell.toString()
            cell.clear()
            if (row.any { it.isNotBlank() }) {
                rows += row
                lines += startedAt
            }
            row = mutableListOf()
        }

        var i = 0
        while (i < body.length) {
            val c = body[i]
            when {
                quoted && c == '"' && body.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                !quoted && c == delimiter -> {
                    row += cell.toString()
                    cell.clear()
                }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && body.getOrNull(i + 1) == '\n') i++
                    endRow()
                    line++
                    startedAt = line
                }
                else -> {
                    if (c == '"') strayQuotes++
                    if (c == '\n') line++
                    cell.append(c)
                }
            }
            i++
        }
        if (quoted) return null
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return CsvTable(rows, lines, strayQuotes)
    }

    /** Files from Excel are often not UTF-8. */
    fun decode(bytes: ByteArray): String {
        fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        return when {
            startsWith(0xFF, 0xFE) || startsWith(0xFE, 0xFF) -> bytes.toString(Charsets.UTF_16)
            startsWith(0xEF, 0xBB, 0xBF) -> bytes.decodeToString(3)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                bytes.toString(Charset.forName("windows-1252"))
            }
        }
    }

    /**
     * The mark at the start tells Excel that this is UTF-8. Some programs show the mark itself as strange letters, so it
     * is only there if the text needs it.
     */
    fun encode(text: String): ByteArray = (if (text.all { it.code < 128 }) text else "\uFEFF$text").toByteArray()

    /** An import joins a title and a note with a dot, which a program that doesn't know UTF-8 can't show. */
    fun plain(text: String?): String? = text?.replace(" · ", " - ")

    /** The same JSON without any character that needs UTF-8. */
    fun plainJson(json: String): String = buildString {
        json.forEach { if (it.code < 128) append(it) else append("\\u%04x".format(it.code)) }
    }
}
