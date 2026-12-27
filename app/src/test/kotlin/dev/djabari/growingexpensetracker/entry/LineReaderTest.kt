package dev.djabari.growingexpensetracker.entry

import calculation.Direction
import calculation.Kind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LineReaderTest {
    /** A Saturday. */
    private val today = LocalDate.parse("2026-12-26")
    private val sources = listOf("Bank BCA", "GoPay", "Dompet", "Jenius Card", "DBS")
    private val rupiah = mapOf("IDR" to setOf("Rp", "IDR"), "USD" to setOf("$", "USD", "US$"), "SGD" to setOf("S$", "SGD", "$"))

    private fun read(line: String, monthFirst: Boolean = false) = LineReader(sources, rupiah, today, monthFirst).read(line)

    /** Everything that was understood, as one short text. What is as usual isn't in it. */
    private fun SpokenTransaction.short() = listOfNotNull(
        amount.ifEmpty { "?" }, currency, direction.name.lowercase().takeIf { direction != Direction.EXPENSE }, kind.name.lowercase().takeIf { kind != Kind.DEFAULT },
        sourceGuesses.takeIf { it.isNotEmpty() }?.let { "from ${it.first()}" }, toSourceGuesses.takeIf { it.isNotEmpty() }?.let { "to ${it.first()}" },
        person?.let { "person $it" }, date?.let { "on ${LocalDate.parse(it).toString().drop(if (it.startsWith("2026")) 5 else 0)}" }, time?.let { "at $it" }, "'$notes'",
    ).joinToString(" ")

    private fun check(vararg lines: Pair<String, String>) {
        val wrong = lines.mapNotNull { (line, expected) -> read(line).joinToString(" | ") { it.short() }.takeIf { it != expected }?.let { "$line\n   is  $it\n   not $expected" } }
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${lines.size}:\n" + wrong.joinToString("\n"))
    }

    @Test
    fun `amounts as people write them`() = check(
        "lunch 45k" to "45000 'lunch'",
        "makan siang 45rb" to "45000 'makan siang'",
        "makan siang 45 ribu" to "45000 'makan siang'",
        "laptop 12,5jt" to "12500000 'laptop'",
        "laptop 1.25 juta" to "1250000 'laptop'",
        "kopi 28.500" to "28500 'kopi'",
        "kopi Rp28.500" to "28500 'kopi'",
        "kopi Rp 28.500,00" to "28500 'kopi'",
        "28.500 kopi" to "28500 'kopi'",
        "lunch 12.50" to "12.5 'lunch'",
        "2 coffees 30k" to "30000 '2 coffees'",
        "2 kopi 30000" to "30000 '2 kopi'",
        "20 lunch" to "20 'lunch'",
        "dinner at 7pm 200k" to "200000 at 19:00 'dinner'",
        "dinner 19:30 200k" to "200000 at 19:30 'dinner'",
        "diskon 20% baju 150rb" to "150000 'diskon 20% baju'",
        "lunch" to "? 'lunch'",
        "" to "",
        "   " to "",
        "45" to "45 ''",
    )

    @Test
    fun `the time of day`() = check(
        "makan malam jam 7 45rb" to "45000 at 19:00 'makan malam'",
        "kemarin jam 7 malam makan 45rb" to "45000 on 12-25 at 19:00 'makan'",
        "bakso 20rb jam 19.30" to "20000 at 19:30 'bakso'",
        "sarapan jam 6 20rb" to "20000 at 06:00 'sarapan'",
        "kopi jam 8 pagi 25rb" to "25000 at 08:00 'kopi'",
        "makan siang jam 1 30rb" to "30000 at 13:00 'makan siang'",
        "makan siang pukul 12:15, 30rb" to "30000 at 12:15 'makan siang'",
        "nasi goreng jam 12 malam 25rb" to "25000 at 00:00 'nasi goreng'",
        "nasi goreng jam 1 malam 25rb" to "25000 at 01:00 'nasi goreng'",
        "lunch 45k at 12:30 pm" to "45000 at 12:30 'lunch'",
        "taxi 07:05 60k" to "60000 at 07:05 'taxi'",
        "breakfast 6:30 20k" to "20000 at 06:30 'breakfast'",
        "dinner at 7:30 200k, taxi 40k" to "200000 at 19:30 'dinner' | 40000 at 19:30 'taxi'",
        // None of these is a time.
        "coffee 3.50" to "3.5 'coffee'",
        "coffee at 7" to "7 'coffee'",
        "coffee at 3.50" to "3.5 'coffee'",
        "parkir 2 jam 5rb" to "5000 'parkir 2 jam'",
        "beli jam 500rb" to "500000 'jam'",
        "beli jam 20 ribu" to "20000 'jam'",
        "roti 2 pagi ini 15rb" to "15000 'roti 2 pagi ini'",
        "kopi 20.00" to "20 'kopi'",
        "jam 45:80 tes 5rb" to "5000 'jam 45:80 tes'",
    )

    @Test
    fun `amounts as people say them`() = check(
        "makan siang empat puluh lima ribu pakai gopay" to "45000 from GoPay 'makan siang'",
        "parkir lima ribu" to "5000 'parkir'",
        "kopi dua belas ribu lima ratus" to "12500 'kopi'",
        "sewa satu juta dua ratus lima puluh ribu" to "1250000 'sewa'",
        "sewa 1 juta 200 ribu" to "1200000 'sewa'",
        "laptop dua setengah juta" to "2500000 'laptop'",
        "arisan setengah juta" to "500000 'arisan'",
        "parkir seribu" to "1000 'parkir'",
        "es teh goceng" to "5000 'es teh'",
        "lunch forty-five thousand from cash" to "45000 from Dompet 'lunch'",
        "a hundred thousand for shoes" to "100000 'shoes'",
        "two hundred and fifty thousand for shoes" to "250000 'shoes'",
        "half a million for rent" to "500000 'rent'",
        "lunch twelve fifty from cash" to "12.5 from Dompet 'lunch'",
        "bus three twenty-five" to "3.25 'bus'",
        "lunch twenty for me" to "20 'lunch for me'",
        "bensin lima puluh ribu dua liter" to "50000 'bensin dua liter'",
        "lunch fifty thousand and coffee twenty thousand" to "50000 'lunch' | 20000 'coffee'",
        "makan tiga puluh ribu dan parkir dua ribu" to "30000 'makan' | 2000 'parkir'",
        // These count something.
        "two coffees 30k" to "30000 'two coffees'",
        "dua kopi 30rb" to "30000 'dua kopi'",
        "ten eggs 30k" to "30000 'ten eggs'",
        "dua kopi" to "? 'dua kopi'",
        "one lunch and a coffee" to "? 'one lunch and a coffee'",
    )

    @Test
    fun `money in another currency`() = check(
        "hotel 120 usd" to "120 USD 'hotel'",
        "hotel US$120" to "120 USD 'hotel'",
        "hotel S$120" to "120 SGD 'hotel'",
        "hotel IDR 120000" to "120000 'hotel'",
    )

    @Test
    fun `where the money comes from`() = check(
        "lunch 45k from cash" to "45000 from Dompet 'lunch'",
        "lunch 45k cash" to "45000 from Dompet 'lunch'",
        "makan siang 45rb pakai gopay" to "45000 from GoPay 'makan siang'",
        "makan siang pake gopay 45rb" to "45000 from GoPay 'makan siang'",
        "groceries 200k with my jenius card" to "200000 from Jenius Card 'groceries'",
        "bensin 50rb bca" to "50000 from Bank BCA 'bensin'",
        "bank fee 5k" to "5000 'bank fee'",
        "biaya admin 5rb dari bank bca" to "5000 from Bank BCA 'biaya admin'",
        // Not one of the user's own, so they have to choose. But a shop isn't a source.
        "kopi 20rb pakai ovo" to "20000 from ovo 'kopi'",
        "shoes 300k from Zara" to "300000 'shoes from Zara'",
        "lunch with Ana 45k" to "45000 'lunch with Ana'",
        "makan sama Budi 50rb" to "50000 'makan sama Budi'",
    )

    @Test
    fun `days`() = check(
        "lunch 45k yesterday" to "45000 on 12-25 'lunch'",
        "kemarin makan siang 45rb" to "45000 on 12-25 'makan siang'",
        "kemarin lusa bensin 50rb" to "50000 on 12-24 'bensin'",
        "tadi pagi bubur 15rb" to "15000 on 12-26 'bubur'",
        "taxi 50k 3 days ago" to "50000 on 12-23 'taxi'",
        "taksi 50rb 2 minggu lalu" to "50000 on 12-12 'taksi'",
        "lunch 45k on monday" to "45000 on 12-21 'lunch'",
        "makan 45rb hari senin" to "45000 on 12-21 'makan'",
        "lunch 45k last saturday" to "45000 on 12-19 'lunch'",
        "lunch 45k saturday" to "45000 on 12-26 'lunch'",
        "lunch 3 dec 45k" to "45000 on 12-03 'lunch'",
        "lunch 45k dec 3rd" to "45000 on 12-03 'lunch'",
        "makan 45rb tgl 5" to "45000 on 12-05 'makan'",
        "makan 45rb tanggal 28" to "45000 on 11-28 'makan'",
        "makan 45rb 17 agustus" to "45000 on 08-17 'makan'",
        "lunch 45k 5/12" to "45000 on 12-05 'lunch'",
        "lunch 45k 2026-12-01" to "45000 on 12-01 'lunch'",
        "hadiah 31 feb 45rb" to "45000 'hadiah 31 feb'",
    )

    @Test
    fun `the month comes first where the phone writes it so`() {
        assertEquals("2026-05-12", read("lunch 45 5/12", monthFirst = true).single().date)
        assertEquals("2026-12-05", read("lunch 45 5/12").single().date)
    }

    @Test
    fun `money that comes in`() = check(
        "salary 15jt" to "15000000 income 'salary'",
        "gaji 15jt ke bca" to "15000000 income from Bank BCA 'gaji'",
        "dapat bonus 2jt" to "2000000 income 'dapat bonus'",
        "refund 120k from Tokopedia" to "120000 income 'refund from Tokopedia'",
        "+50k found on the street" to "50000 income 'found on the street'",
        "beli kado buat bonus 50rb" to "50000 'kado buat bonus'",
        "sold my bike 900k" to "900000 income 'sold my bike'",
    )

    @Test
    fun `moving money`() = check(
        "transfer 200k from bca to cash" to "200000 transfer from Bank BCA to Dompet ''",
        "pindah 200rb dari bca ke gopay" to "200000 transfer from Bank BCA to GoPay ''",
        "200k bca to gopay" to "200000 transfer from Bank BCA to GoPay ''",
        "200k from bca to gopay" to "200000 transfer from Bank BCA to GoPay ''",
        "topup gopay 100rb" to "100000 transfer to GoPay ''",
        "top up gopay 100k from bca" to "100000 transfer from Bank BCA to GoPay ''",
        "tarik tunai 500rb dari bca" to "500000 transfer from Bank BCA to cash ''",
        "withdraw 500k from dbs yesterday" to "500000 transfer from DBS to cash on 12-25 ''",
        // Rani isn't one of the user's sources.
        "transfer 50k from bca to Rani" to "50000 from Bank BCA 'transfer to Rani'",
    )

    @Test
    fun `loans and bills`() = check(
        "lent Rani 200k yesterday" to "200000 lent person Rani on 12-25 ''",
        "lent 200k to Rani for lunch" to "200000 lent person Rani 'lunch'",
        "pinjamin Budi 50rb dari gopay" to "50000 lent from GoPay person Budi ''",
        "borrowed 200k from Rani" to "200000 income borrowed person Rani ''",
        "pinjam 100rb dari Budi buat makan" to "100000 income borrowed person Budi 'makan'",
        "utang ke Budi 100rb" to "100000 income borrowed person Budi ''",
        "bayar utang 100rb" to "100000 'utang'",
        "netflix 65k every month" to "65000 subscription 'netflix'",
        "langganan spotify 55rb" to "55000 subscription 'langganan spotify'",
        "netflix 65k monthly due on the 3rd" to "65000 subscription on 2027-01-03 'netflix'",
        "listrik 300rb jatuh tempo 5 januari" to "300000 upcoming on 2027-01-05 'listrik'",
        "rent 3jt due friday" to "3000000 upcoming on 2027-01-01 'rent'",
        "dinner 200k tomorrow" to "200000 upcoming on 12-27 'dinner'",
    )

    @Test
    fun `several at once`() = check(
        "Tadi makan siang 45rb pakai gopay sama kopi 28.500" to "45000 from GoPay on 12-26 'makan siang' | 28500 on 12-26 'kopi'",
        "lunch 45k, coffee 20k and bus 5k" to "45000 'lunch' | 20000 'coffee' | 5000 'bus'",
        "bread and butter 20k" to "20000 'bread and butter'",
        "bread, butter 20k, milk 15k" to "20000 'bread, butter' | 15000 'milk'",
        "2 coffees and 3 teas 50k" to "50000 '2 coffees and 3 teas'",
        "coffee 4 and bus 2.50" to "4 'coffee' | 2.5 'bus'",
        "lunch 45k and" to "45000 'lunch'",
        "lunch 45k with Ana and Budi" to "45000 'lunch with Ana and Budi'",
    )

    @Test
    fun `every start of a line can be read, whatever is in it`() {
        val lines = listOf("Tadi makan siang 45rb pakai gopay sama kopi 28.500, 31/12/99 & $ 1.2.3 @cash", "transfer 0 from from to to ke 99999999999999999999 jt", "((((--++ Rp Rp 5 5 5 /5/5/5 hari minggu lalu")
        lines.forEach { line -> line.indices.forEach { end -> read(line.take(end)); read(line.drop(end)) } }
    }

    @Test
    fun `names of sources are only text`() {
        val strange = LineReader(listOf("A+ (main)", "$$$", "", ".*"), rupiah, today, false)
        assertEquals("A+ (main)", strange.read("lunch 5 from a+ (main)").single().sourceGuesses.single())
        assertEquals("", LineReader(emptyList(), emptyMap(), today, false).read("lunch").single().amount)
    }
}
