package dev.djabari.growingexpensetracker.nano

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import java.time.LocalDate

/** What has to be understood in a line. Everything else is a matter of taste. */
internal class Expected(val amount: Long, val direction: Direction = Direction.EXPENSE, val kind: Kind = Kind.DEFAULT, val daysAgo: Long = 0)

internal class TrialLine(val text: String, vararg val expected: Expected) {
    fun isRight(read: List<SpokenTransaction>?, today: LocalDate): Boolean = read != null && read.size == expected.size && read.zip(expected).all { (one, right) ->
        one.amountOrNull()?.compareTo(right.amount.toBigDecimal()) == 0 && one.direction == right.direction && one.kind == right.kind &&
            (one.dateOrNull() ?: today) == today.minusDays(right.daysAgo)
    }
}

/** The same lines for the rules in [LineReader] and for Gemini Nano. None of them is in the instructions for Nano. */
internal object Trial {
    /** What the rules are made for. */
    val everyday = listOf(
        TrialLine("makan siang 45rb pakai gopay", Expected(45_000)),
        TrialLine("lunch 45k from cash yesterday", Expected(45_000, daysAgo = 1)),
        TrialLine("bensin 50.000 bca", Expected(50_000)),
        TrialLine("gaji 15jt ke bca", Expected(15_000_000, Direction.INCOME)),
        TrialLine("topup gopay 100rb dari bca", Expected(100_000, Direction.TRANSFER)),
        TrialLine("pinjamin Budi 50rb", Expected(50_000, kind = Kind.LENT)),
        TrialLine("pinjam 100rb dari Rani", Expected(100_000, Direction.INCOME, Kind.BORROWED)),
        TrialLine("langganan spotify 55rb", Expected(55_000, kind = Kind.SUBSCRIPTION)),
        TrialLine("taksi 60rb 3 hari lalu", Expected(60_000, daysAgo = 3)),
        TrialLine("tadi sarapan 20rb sama kopi 18.500", Expected(20_000), Expected(18_500)),
    )

    /** What fixed rules can hardly do. */
    val hard = listOf(
        TrialLine("three lunches at 40k each", Expected(120_000)),
        TrialLine("beli 2 kopi @18rb", Expected(36_000)),
        TrialLine("makan malam 300rb dibagi 4 orang, catat bagianku aja", Expected(75_000)),
        TrialLine("dinner was 240k, split between three of us, record my share", Expected(80_000)),
        TrialLine("parkir lima ribu", Expected(5_000)),
        TrialLine("fifty thousand for a haircut", Expected(50_000)),
        TrialLine("dikasih mama 200rb", Expected(200_000, Direction.INCOME)),
        TrialLine("isi bensin full 75rb, parkirnya 2rb", Expected(75_000), Expected(2_000)),
        TrialLine("uang tiket kereta 135.500 udah balik ke rekening", Expected(135_500, Direction.INCOME)),
        TrialLine("gestern 60000 fürs Abendessen", Expected(60_000, daysAgo = 1)),
        TrialLine("beli sepatu 350rb tapi dapat diskon 50rb", Expected(300_000)),
        TrialLine("Rani belum balikin 80rb yang aku pinjamkan kemarin", Expected(80_000, kind = Kind.LENT, daysAgo = 1)),
    )

    fun rules(today: LocalDate) = LineReader(
        listOf("Bank BCA", "GoPay", "Dompet"), mapOf("IDR" to setOf("Rp", "IDR")), today, monthFirst = false,
    )
}
