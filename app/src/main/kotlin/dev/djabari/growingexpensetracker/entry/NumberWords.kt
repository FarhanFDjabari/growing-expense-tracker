package dev.djabari.growingexpensetracker.entry

import java.math.BigDecimal

/**
 * Turns numbers written as words into digits, such as "empat puluh lima ribu" or "forty-five thousand" into 45000. People
 * speak like that, and what listens to them doesn't always write digits.
 *
 * Small numbers are left alone, because "two coffees" and "dua kopi" aren't amounts.
 */
internal object NumberWords {
    private val ONES = values("satu dua tiga empat lima enam tujuh delapan sembilan", "one two three four five six seven eight nine", from = 1)

    private val MORE = values("ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen", from = 10) +
        mapOf("sepuluh" to 10, "sebelas" to 11, "seratus" to 100) +
        "twenty thirty forty fifty sixty seventy eighty ninety".split(' ').withIndex().associate { (i, word) -> word to (i + 2) * 10 }
    private val SCALES = mapOf("ribu" to 1_000L, "thousand" to 1_000L, "juta" to 1_000_000L, "million" to 1_000_000L)
    private val WHOLE = mapOf("seribu" to 1_000L, "sejuta" to 1_000_000L)
    private val SLANG = mapOf("seceng" to 1_000L, "goceng" to 5_000L, "ceban" to 10_000L, "noban" to 20_000L, "goban" to 50_000L)
    private val HALF = setOf("setengah", "half")
    private val HUNDREDS = BigDecimal(100)
    private val HUNDRED = setOf("ratus", "hundred")

    private val PIECE = Regex("\\p{L}+|[0-9]+(?:[.,][0-9]+)*")

    private fun values(vararg lists: String, from: Int) = lists.flatMap { list -> list.split(' ').mapIndexed { i, word -> word to from + i } }.toMap()

    fun toDigits(line: String): String {
        val pieces = PIECE.findAll(line).toList()
        val hasDigits = pieces.any { it.value.first().isDigit() }
        val result = StringBuilder()
        var written = 0
        var at = 0
        while (at < pieces.size) {
            val number = Reader(line, pieces, at).read()
            if (number == null) {
                at++
                continue
            }
            // "Twelve fifty" is how a price is said.
            val cents = if (number.isLarge || hasDigits || number.next >= pieces.size) null else Reader(line, pieces, number.next).read()
                ?.takeIf { !it.isLarge && it.value >= BigDecimal.TEN && line.substring(pieces[number.next - 1].range.last + 1, pieces[number.next].range.first).isBlank() }
            if (cents != null) {
                result.append(line, written, pieces[at].range.first).append("${number.value}.${cents.value}")
                written = pieces[cents.next - 1].range.last + 1
                at = cents.next
                continue
            }
            // Without a hundred or thousand in it, only the one number of the line can be the amount.
            if (number.isLarge || (!hasDigits && number.value >= BigDecimal.TEN)) {
                result.append(line, written, pieces[at].range.first).append(number.value.stripTrailingZeros().toPlainString())
                written = pieces[number.next - 1].range.last + 1
            }
            at = number.next
        }
        return result.append(line, written, line.length).toString()
    }

    private class Number(val value: BigDecimal, /** The piece after it. */ val next: Int, val isLarge: Boolean)

    /** Reads one number that starts at [start]. */
    private class Reader(private val line: String, private val pieces: List<MatchResult>, private val start: Int) {
        private var total = BigDecimal.ZERO
        /** What belongs to the next thousand or million. */
        private var group = BigDecimal.ZERO
        private var lowest = Long.MAX_VALUE
        /** The size of what was added to the group last. What follows has to be smaller. */
        private var room = 1_000
        private var isLarge = false
        /** The last place where it could end. */
        private var end: Number? = null
        private var endOfTotal: Number? = null

        private fun word(at: Int): String? = pieces.getOrNull(at)?.takeIf { at == start || line.substring(pieces[at - 1].range.last + 1, it.range.first).let { gap -> gap.isBlank() || gap == "-" } }?.value?.lowercase()

        fun read(): Number? {
            var at = start
            while (true) {
                val word = word(at) ?: return end
                val next = word(at + 1)
                when (word) {
                    in SLANG -> return if (at == start) Number(SLANG.getValue(word).toBigDecimal(), at + 1, true) else end
                    in WHOLE -> if (group.signum() != 0 || !scale(WHOLE.getValue(word), BigDecimal.ONE)) return end
                    in SCALES -> {
                        if (group.signum() == 0) return end
                        // "Twenty thousand thirty thousand" is two numbers.
                        if (!scale(SCALES.getValue(word), group)) return endOfTotal
                    }
                    in ONES -> {
                        val value = ONES.getValue(word)
                        // "Lima belas" and "lima puluh" are said with the smaller number first.
                        when {
                            next == "belas" -> if (!add(10 + value, 100, 1)) return end else at++
                            next == "puluh" -> if (!add(value * 10, 100, 10)) return end else at++
                            next in HUNDRED -> if (!add(value * 100, 1_000, 100)) return end else {
                                at++
                                isLarge = true
                            }
                            else -> if (!add(value, 10, 1)) return end
                        }
                    }
                    in MORE -> MORE.getValue(word).let { value ->
                        if (!add(value, if (value >= 100) 1_000 else 100, if (value >= 100) 100 else if (value in 11..19 || word == "ten" || word == "sepuluh") 1 else 10)) return end
                        if (value >= 100) isLarge = true
                    }
                    in HALF -> {
                        val skipped = if (next == "a") 1 else 0
                        if (word(at + 1 + skipped) !in SCALES || group.remainder(BigDecimal.ONE).signum() != 0) return end
                        group += BigDecimal("0.5")
                        room = 0
                        at += skipped + 1
                        continue
                    }
                    "a", "an" -> {
                        if (next !in SCALES && next !in HUNDRED) return end
                        if (next in HUNDRED) {
                            if (!add(100, 1_000, 100)) return end
                            isLarge = true
                            at++
                        } else {
                            if (group.signum() != 0) return end
                            group = BigDecimal.ONE
                            at++
                            continue
                        }
                    }
                    // "Two hundred and fifty", but not "twenty thousand and coffee".
                    "and" -> {
                        if (room != 100 || (next !in ONES && next !in MORE)) return end
                        at++
                        continue
                    }
                    else -> {
                        val digits = word.toIntOrNull()?.takeIf { it in 1..999 && (next in SCALES || next in HUNDRED) } ?: return end
                        if (next in HUNDRED) {
                            if (digits > 9 || !add(digits * 100, 1_000, 100)) return end
                            isLarge = true
                            at++
                        } else {
                            if (group.signum() != 0) return end
                            group = digits.toBigDecimal()
                            at++
                            continue
                        }
                    }
                }
                at++
                // "Lima puluh ribu dua kopi": nobody says two after a thousand and means it as part of the amount.
                if (total.signum() == 0 || group.signum() == 0 || group >= HUNDREDS) end = Number(total + group, at, isLarge)
                if (group.signum() == 0) endOfTotal = end
            }
        }

        /** False if it can't follow what is there, such as "five" after "three". */
        private fun add(value: Int, needs: Int, leaves: Int): Boolean {
            if (room < needs) return false
            group += value.toBigDecimal()
            room = leaves
            return true
        }

        /** False if there was one like it before, so this is another number. */
        private fun scale(size: Long, count: BigDecimal): Boolean {
            if (size >= lowest) return false
            total += count * size.toBigDecimal()
            lowest = size
            group = BigDecimal.ZERO
            room = 1_000
            isLarge = true
            return true
        }
    }
}
