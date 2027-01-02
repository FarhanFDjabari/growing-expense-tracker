package dev.djabari.growingexpensetracker.receipts

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The receipts are made up, in the way that common ones are printed. */
class ReceiptReaderTest {
    private val today = LocalDate.parse("2027-01-02")
    private val rupiah = mapOf("IDR" to listOf("Rp", "IDR"))
    private val sources = listOf("Dompet", "Bank Mandiri", "BCA", "GoPay", "Dana")

    private fun read(text: String, marks: Map<String, Collection<String>> = rupiah, sources: List<String> = this.sources, monthFirst: Boolean = false) =
        ReceiptReader(sources, marks, today, monthFirst).read(text.trimIndent().lines().map { ReceiptRow(it) })

    private fun ReceiptFacts.short() = transaction.run { listOf(amount, notes, date, time, sourceGuesses.firstOrNull()) }

    @Test
    fun `a minimarket, paid in cash`() {
        val facts = read(
            """
            PT INDOMARCO PRISMATAMA
            JL. ANCOL 1 NO 9-10 JAKARTA UTARA
            NPWP : 01.337.994.6-092.000
            CIPUTAT RAYA 12
            30.12.26-18:05 2.1.20 912345/SITI/01
            SUSU UHT 1L      2    18,500    37,000
            ROTI TAWAR       1    15,900    15,900
            DISKON                           (2,000)
            HARGA JUAL :                     52,900
            TOTAL      :                     50,900
            TUNAI      :                    100,000
            KEMBALI    :                     49,100
            PPN : DPP= 45,855 PPN= 5,045
            LAYANAN KONSUMEN 0811-1500-280
            """,
        )
        assertEquals(listOf("50900", "Indomaret", "2026-12-30", "18:05", "Dompet"), facts.short())
        assertTrue(facts.isSure)
        assertTrue("Groceries" in facts.transaction.categoryGuesses)
    }

    @Test
    fun `the number of items isn't the total`() {
        val facts = read(
            """
            ALFAMART BINTARO 9
            PT SUMBER ALFARIA TRIJAYA, TBK
            Bon 5E2-123-0102  Kasir : RINI
            INDOMIE GRG 85G   5   3.100   15.500
            TELUR AYAM 10S    1  29.900   29.900
            Total Item        6            45.400
            Total Disc.                     1.400
            Total Belanja                  44.000
            Non Tunai                      44.000
            Kartu Debit BCA
            Kembalian                           0
            Tgl. 01-01-2027 20:15:33 V.2026.12.1
            """,
        )
        assertEquals(listOf("44000", "Alfamart", "2027-01-01", "20:15", "BCA"), facts.short())
    }

    @Test
    fun `a restaurant with tax and service`() {
        val facts = read(
            """
            WARUNG BU SRI
            Jl. Kemang Raya No. 8, Jakarta
            Telp 021-7191234
            Meja 7            02/01/2027 12.47
            2 Nasi Goreng             70.000
            1 Ayam Bakar              45.000
            2 Es Teh Manis            20.000
            Sub Total                135.000
            Service 5%                 6.750
            PB1 10%                   14.175
            Pembulatan                    75
            Grand Total          Rp 156.000
            QRIS                     156.000
            Terima kasih
            """,
        )
        assertEquals(listOf("156000", "Warung Bu Sri", "2027-01-02", "12:47", null), facts.short())
        assertTrue("Food" in facts.transaction.categoryGuesses)
        assertEquals("IDR", facts.transaction.currency)
    }

    @Test
    fun `a payment in an app, with the values below their names`() {
        val facts = read(
            """
            Pembayaran Berhasil
            31 Des 2026 • 19:22
            Total Pembayaran
            Rp87.500
            Merchant
            Kopi Kenangan - Blok M Plaza
            Metode Pembayaran
            GoPay
            ID Transaksi
            A120261231122233445566
            Saldo GoPay  Rp1.212.500
            """,
        )
        assertEquals(listOf("87500", "Kopi Kenangan - Blok M Plaza", "2026-12-31", "19:22", "GoPay"), facts.short())
        assertTrue("Coffee" in facts.transaction.categoryGuesses)
    }

    @Test
    fun `a transfer at a bank`() {
        val facts = read(
            """
            Transfer Berhasil
            28 Dec 2026, 08:03:11 WIB
            Nominal Transfer      IDR 1.250.000,00
            Biaya Admin           IDR 2.500,00
            Total Transaksi       IDR 1.252.500,00
            Penerima              ANDI WIJAYA
            Bank Mandiri - 1370012345678
            Sumber Dana           BCA
            No. Ref 2612280803110012
            """,
        )
        assertEquals(listOf("1252500.00", "Andi Wijaya", "2026-12-28", "08:03", "BCA"), facts.short())
    }

    @Test
    fun `an invoice by email`() {
        val facts = read(
            """
            INVOICE
            Toko Buku Sejahtera
            Nomor Invoice: INV/20261220/MPL/4455667788
            Tanggal Pembelian: 20 Desember 2026
            Jatuh tempo: 20 Januari 2027
            Atomic Habits        2    Rp98.000    Rp196.000
            Total Harga (2 Barang)                 Rp196.000
            Total Ongkos Kirim                      Rp12.000
            Diskon Ongkos Kirim                    -Rp10.000
            Total Belanja                          Rp198.000
            Biaya Layanan                            Rp1.000
            Total Tagihan                          Rp199.000
            """,
        )
        assertEquals(listOf("199000", "Toko Buku Sejahtera", "2026-12-20", null, null), facts.short())
    }

    @Test
    fun `an English receipt in dollars`() {
        val dollars = mapOf("USD" to listOf("$", "USD", "US$"))
        val facts = read(
            """
            TRADER'S CORNER MARKET
            123 Main Street, Springfield
            12/30/2026 6:41 PM
            MILK 2%                 4.29
            SOURDOUGH BREAD         5.49
            SUBTOTAL                9.78
            TAX 8.5%                0.83
            TOTAL                 $10.61
            VISA ************4242  $10.61
            CHANGE                  0.00
            """,
            dollars, listOf("Visa", "Cash"), monthFirst = true,
        )
        assertEquals(listOf("10.61", "Trader's Corner Market", "2026-12-30", "18:41", "Visa"), facts.short())
        assertEquals("USD", facts.transaction.currency)
    }

    @Test
    fun `money the user has no source for is said to be that`() {
        val facts = read("KOPITIAM\nTotal  SGD 12.50\n2026-12-25")
        assertEquals("12.50" to "SGD", facts.transaction.amount to facts.transaction.currency)
        assertEquals("2026-12-25", facts.transaction.date)
    }

    @Test
    fun `numbers that were recognized wrong`() {
        val facts = read("TOKO MAJU\nT0TAL  45. 3O0\nTUNAI  50.000\nKEMBALI  4.700")
        assertEquals("45300", facts.transaction.amount)
        assertTrue(facts.isSure)
    }

    /** What the recognition really made of pictures of such receipts. */
    @Test
    fun `gaps that were recognized in a day or a time`() {
        assertEquals("2026-12-30" to "18:05", read("TOKO\n30.12.26-18 : 05  2.1.20 912345/SITI/01\nTOTAL  50,900").transaction.run { date to time })
        assertEquals("2027-01-02" to "10:12", read("TOKO\nTOTAL  50,900\nKEMBALI\n02-01-2027 10: 12").transaction.run { date to time })
        assertEquals("2026-12-28", read("BENGKEL JAYA MOTOR\nTgl 28/12/2 026\n0li mesin  85.000\nJumlah  125.000").transaction.date)
        // A tax number has dots, too.
        assertEquals(emptyList(), read("TOKO\nNPWP : 01.337.994.6-092.000\nRoti  15.900").others)
        assertEquals("USD", read("MARKET\nTOTAL  $10.61").transaction.currency)
    }

    @Test
    fun `without a word for the total, the change or the largest amount says it`() {
        assertEquals("32500", read("WARTEG BAHARI\nNASI RAMES 32.500\nTUNAI 50.000\nKEMBALI 17.500").transaction.amount)
        val faded = read("BENGKEL JAYA\nOli mesin 85.000\nJasa 40.000\n125.000")
        assertEquals("125000", faded.transaction.amount)
        // So the user is offered the others.
        assertFalse(faded.isSure)
        assertEquals(listOf("85000", "40000").map(::BigDecimal), faded.others)
    }

    @Test
    fun `nothing is made up`() {
        val facts = read("Selamat datang\nno wifi: 081234567890\nmeja 4")
        assertEquals(listOf("", "", null, null, null), facts.short())
        assertFalse(facts.isSure)
        assertEquals(emptyList(), facts.others)
        assertEquals("", read("").transaction.amount)
    }

    @Test
    fun `a day that could be two is the one that has been`() {
        // The 1st of February hasn't come yet.
        assertEquals("2027-01-02", read("TOKO\nTotal 5.000\n02/01/2027").transaction.date)
        assertEquals("2027-01-02", read("TOKO\nTotal 5.000\n01/02/2027").transaction.date)
        assertEquals("2026-05-12", read("TOKO\nTotal 5.000\n05/12/26", monthFirst = true).transaction.date)
        assertEquals("2026-12-05", read("TOKO\nTotal 5.000\n05/12/26").transaction.date)
        // An offer that ends later, and a shop registered long ago.
        assertEquals("2026-12-30", read("TOKO\nPengukuhan 01/04/1995\nTotal 5.000\n30/12/2026\nBerlaku s/d 31/01/2027").transaction.date)
    }

    @Test
    fun `pieces next to each other are one row, also if the phone was held askew`() {
        fun piece(text: String, x: Float, y: Float, width: Float) = Piece(text, x, y, width, 20f)
        val straight = listOf(
            piece("TOTAL", 60f, 300f, 100f), piece("45.300", 420f, 302f, 90f), piece("TUNAI", 60f, 330f, 100f), piece("50.000", 420f, 331f, 90f),
            Piece("TOKO MAJU", 250f, 40f, 300f, 44f), piece("KEMBALI", 70f, 360f, 120f), piece("4.700", 425f, 361f, 80f),
        )
        val rows = listOf("TOKO MAJU", "TOTAL  45.300", "TUNAI  50.000", "KEMBALI  4.700")
        assertEquals(rows, rowsOf(straight.shuffled(kotlin.random.Random(1))).map { it.text })
        val angle = Math.toRadians(6.0)
        val askew = straight.map {
            it.copy(x = (it.x * Math.cos(angle) - it.y * Math.sin(angle)).toFloat(), y = (it.x * Math.sin(angle) + it.y * Math.cos(angle)).toFloat(), angle = 6f)
        }
        assertEquals(rows, rowsOf(askew).map { it.text })
        assertEquals(emptyList(), rowsOf(emptyList()))
    }

    @Test
    fun `the largest line at the top is the name`() {
        val rows = listOf(ReceiptRow("Cabang Tebet", 20f), ReceiptRow("SOTO SEGER", 48f), ReceiptRow("Jl. Tebet Raya 5", 18f), ReceiptRow("Total 30.000", 20f))
        assertEquals("Soto Seger", ReceiptReader(sources, rupiah, today, false).read(rows).transaction.notes)
    }
}
