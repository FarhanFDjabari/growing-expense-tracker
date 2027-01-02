package dev.djabari.growingexpensetracker.receipts

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A piece of text in a picture, in pixels. [x] and [y] are its middle, and [angle] is how far it is turned, in degrees. */
data class Piece(val text: String, val x: Float, val y: Float, val width: Float, val height: Float, val angle: Float = 0f)

/** What is printed next to each other. [height] is how large it is, which often says what is the name of the shop. */
data class ReceiptRow(val text: String, val height: Float = 1f)

/**
 * Puts the pieces back into rows. What recognizes the text finds "TOTAL" on the left and "45.300" on the right as two
 * separate pieces, and only together they mean something.
 */
internal fun rowsOf(pieces: List<Piece>): List<ReceiptRow> {
    if (pieces.isEmpty()) return emptyList()
    // Nobody holds the phone quite straight. Long pieces say best how the paper lies.
    val lean = pieces.sortedByDescending { it.width }.take(15).map { it.angle }.sorted().let { it[it.size / 2] }
    val turn = Math.toRadians(-lean.toDouble())
    val straight = pieces.map { it.copy(x = (it.x * cos(turn) - it.y * sin(turn)).toFloat(), y = (it.x * sin(turn) + it.y * cos(turn)).toFloat()) }.sortedBy { it.y }

    val rows = mutableListOf<MutableList<Piece>>()
    straight.forEach { piece ->
        val row = rows.takeLast(4).filter { row -> row.all { it.isBeside(piece) } }.minByOrNull { row -> row.minOf { abs(it.y - piece.y) } }
        if (row == null) rows += mutableListOf(piece) else row += piece
    }
    return rows.sortedBy { row -> row.map { it.y }.average() }.map { row ->
        ReceiptRow(row.sortedBy { it.x }.joinToString("  ") { it.text.trim() }, row.maxOf { it.height })
    }
}

private fun Piece.isBeside(other: Piece): Boolean {
    val overlap = min(x + width / 2, other.x + other.width / 2) - max(x - width / 2, other.x - other.width / 2)
    return abs(y - other.y) < 0.55f * max(height, other.height) && overlap < 0.3f * min(width, other.width)
}
