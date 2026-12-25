package djabari.dev.growingexpensetracker.payments

import calculation.Direction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The texts are written like real ones, but they are made up. No real notification was available. */
class PaymentReaderTest {
    private fun rupiah(text: String) = PaymentReader.read(text, listOf("Rp", "IDR"))?.let { Triple(it.amount.toPlainString(), it.direction, it.name) }
    private fun dollars(text: String) = PaymentReader.read(text, listOf("$", "USD", "US$"))?.let { Triple(it.amount.toPlainString(), it.direction, it.name) }

    @Test
    fun `reads payments`() {
        assertEquals(Triple("45000", Direction.EXPENSE, "KOPI KENANGAN"), rupiah("Pembayaran Rp45.000 ke KOPI KENANGAN berhasil. Saldo Rp1.200.000"))
        assertEquals(Triple("125500.00", Direction.EXPENSE, "Superindo Dago"), rupiah("Transaksi berhasil\nIDR 125,500.00 di Superindo Dago pada 25/12/2026 10:12"))
        assertEquals(Triple("50000.00", Direction.EXPENSE, "ANA"), rupiah("Transfer ke ANA sebesar Rp 50.000,00 berhasil"))
        assertEquals(Triple("12.50", Direction.EXPENSE, "Blue Bottle"), dollars("You paid $12.50 at Blue Bottle on Dec 24"))
        assertEquals(Triple("1234.56", Direction.EXPENSE, "AMAZON"), dollars("USD 1,234.56 was charged to AMAZON with card *1234"))
        assertEquals(Triple("7", Direction.EXPENSE, null), dollars("Payment of 7 USD completed"))
    }

    @Test
    fun `reads money coming in`() {
        assertEquals(Triple("250000", Direction.INCOME, "Budi Santoso"), rupiah("Kamu menerima Rp250.000 dari Budi Santoso"))
        assertEquals(Triple("30.00", Direction.INCOME, null), dollars("Sam sent you $30.00"))
        assertEquals(Triple("8.99", Direction.INCOME, "Spotify"), dollars("Refund of $8.99 from Spotify"))
    }

    @Test
    fun `the balance is never the payment`() {
        assertEquals("20000", rupiah("Saldo Anda Rp500.000. Debit Rp20.000")?.first)
        assertNull(rupiah("Saldo GoPay kamu sekarang Rp500.000"))
        assertNull(dollars("Your available balance is $500.00"))
    }

    @Test
    fun `leaves out what isn't a payment`() {
        listOf(
            "Diskon hingga Rp50.000 untuk kamu!", "OTP 123456 untuk transaksi Rp50.000", "Pembayaran Rp45.000 gagal",
            "Tagihan Rp200.000 jatuh tempo besok", "Halo, sudah makan?", "Transaksi 45000 berhasil", "Harp 45", "",
        ).forEach { assertNull(rupiah(it), it) }
        listOf("Get $10 discount", "Card declined for $20.00", "Ana requested $15").forEach { assertNull(dollars(it), it) }
    }

    @Test
    fun `reads separators the way they are meant`() {
        mapOf(
            "45.000" to "45000", "45,000" to "45000", "1.250.000" to "1250000", "1,250,000.75" to "1250000.75", "1.250,5" to "1250.5",
            "12.5" to "12.5", "12,50" to "12.50", "7" to "7", "1 250,00" to "1250.00", "12,34,567" to "1234567",
        ).forEach { (text, expected) -> assertEquals(expected, PaymentReader.number(text)?.toPlainString(), text) }
    }
}
