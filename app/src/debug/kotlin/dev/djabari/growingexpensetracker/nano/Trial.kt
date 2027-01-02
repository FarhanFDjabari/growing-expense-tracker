package dev.djabari.growingexpensetracker.nano

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.receipts.ReceiptReader
import java.time.LocalDate

/** What has to be understood in a line. Everything else is a matter of taste. */
internal class Expected(val amount: Long, val direction: Direction = Direction.EXPENSE, val kind: Kind = Kind.DEFAULT, val daysAgo: Long = 0)

internal class TrialLine(val text: String, vararg val expected: Expected) {
    fun isRight(read: List<SpokenTransaction>?, today: LocalDate): Boolean = read != null && read.size == expected.size && read.zip(expected).all { (one, right) ->
        one.amountOrNull()?.compareTo(right.amount.toBigDecimal()) == 0 && one.direction == right.direction && one.kind == right.kind &&
            (one.dateOrNull() ?: today) == today.minusDays(right.daysAgo)
    }
}

/** The text of a receipt as the phone could recognize it, and what was paid. All of them are made up. */
internal class TrialReceipt(val total: Long, val shop: String, val text: String) {
    fun isRight(read: SpokenTransaction?): Boolean = read?.amountOrNull()?.compareTo(total.toBigDecimal()) == 0 && shop.lowercase() in read.notes.lowercase()
}

/** The same lines for the rules in [LineReader] and for Gemini Nano. None of them is in [NanoInstructions]. */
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

    /** Written after the instructions were, and the instructions weren't changed to suit them. Some look like sums but aren't. */
    val fresh = listOf(
        TrialLine("kemarin lusa beli pulsa 25rb", Expected(25_000, daysAgo = 2)),
        TrialLine("groceries 230k two days ago with bca", Expected(230_000, daysAgo = 2)),
        TrialLine("dua hari lalu servis motor 275rb", Expected(275_000, daysAgo = 2)),
        TrialLine("wingi tuku bakso 15ewu", Expected(15_000, daysAgo = 1)),
        TrialLine("minjem duit Andre 150rb buat bensin", Expected(150_000, Direction.INCOME, Kind.BORROWED)),
        TrialLine("ngasih pinjaman ke Sinta 75rb", Expected(75_000, kind = Kind.LENT)),
        TrialLine("borrowed 60k from Maya for movie tickets", Expected(60_000, Direction.INCOME, Kind.BORROWED)),
        TrialLine("pindahin 500rb dari bca ke gopay", Expected(500_000, Direction.TRANSFER)),
        TrialLine("moved 2jt from savings to cash", Expected(2_000_000, Direction.TRANSFER)),
        TrialLine("jual sepeda lama 850rb", Expected(850_000, Direction.INCOME)),
        TrialLine("refund tiket pesawat 1,2jt masuk ke bca", Expected(1_200_000, Direction.INCOME)),
        TrialLine("3 porsi sate masing-masing 28rb", Expected(84_000)),
        TrialLine("6 egg tarts at 15k each", Expected(90_000)),
        TrialLine("patungan kado 250rb dibagi 5, catat punyaku", Expected(50_000)),
        TrialLine("beli jaket 400rb diskon 25%", Expected(300_000)),
        TrialLine("makan bakso dua mangkok 40rb", Expected(40_000)),
        TrialLine("paket data 3 bulan 150rb", Expected(150_000)),
        TrialLine("nonton 100rb, popcorn 45rb, parkir 5rb", Expected(100_000), Expected(45_000), Expected(5_000)),
        TrialLine("iuran gym 350rb tiap bulan", Expected(350_000, kind = Kind.SUBSCRIPTION)),
        TrialLine("tip driver sepuluh ribu", Expected(10_000)),
    )

    /** From one that is easy to some that the rules can't read. */
    val receipts = listOf(
        TrialReceipt(50_900, "Indomaret", "PT INDOMARCO PRISMATAMA\nJL. ANCOL 1\nSUSU UHT 1L  2  18,500  37,000\nROTI TAWAR  1  15,900  15,900\nDISKON  (2,000)\nTOTAL  50,900\nTUNAI  100,000\nKEMBALI  49,100"),
        TrialReceipt(87_500, "Kopi Tuku", "Pembayaran berhasil\nRp87.500\nKopi Tuku Cipete\nGoPay\nSaldo kamu Rp1.212.500\nPromo cashback s.d. Rp150.000"),
        TrialReceipt(210_000, "Salon Cantika", "salon cantika\njl. anggrek 7\ncreambath  95.000\npotong rambut  115.000\nyg dibayarkan pelanggan  210.000\nkartu hadiah senilai  500.000 utk kunjungan berikut"),
        TrialReceipt(64_000, "Apotek Sehat", "No antrian 12\nApotek Sehat Selalu\nParacetamol 500mg  12.000\nVitamin C 1000  52.000\nJml  64.000\nUang  70.000\nKmbl  6.000"),
        TrialReceipt(325_000, "Bengkel Maju", "NOTA\nTuan/Toko  ......\nBengkel Maju\nganti oli  125.000\nkampas rem  200.000\n325.000\nDP kemarin 400.000 lunas"),
    )

    fun receiptRules(today: LocalDate) = ReceiptReader(listOf("Bank BCA", "GoPay", "Dompet"), mapOf("IDR" to setOf("Rp", "IDR")), today, monthFirst = false)

    fun rules(today: LocalDate) = LineReader(
        listOf("Bank BCA", "GoPay", "Dompet"), mapOf("IDR" to setOf("Rp", "IDR")), today, monthFirst = false,
    )
}
