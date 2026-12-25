package dev.djabari.growingexpensetracker.payments

import calculation.Direction
import java.math.BigDecimal

/** What a notification says about a payment. */
data class PaymentText(val amount: BigDecimal, val direction: Direction, /** Who was paid, or who paid. */ val name: String?)

/**
 * Reads a payment from the text of a notification, on the phone and with fixed rules. It only has to be right most of
 * the time, because the user checks every payment before it is recorded.
 *
 * The words are English and Indonesian. Without a known word a payment is an expense.
 */
object PaymentReader {
    private const val NUMBER = "[0-9]{1,3}(?:[.,' \\u00a0\\u202f][0-9]{2,3})+(?:[.,][0-9]{1,2})?(?![0-9])|[0-9]+(?:[.,][0-9]{1,2})?(?![0-9])"

    /** An amount after one of these isn't what was paid. */
    private val NOT_PAID = Regex("\\b(saldo|balance|sisa|limit|available|tersedia|remaining|minimum|min)\\b[^0-9]{0,25}$", RegexOption.IGNORE_CASE)

    /** Advertising and codes. They often have amounts, too. */
    private val NOT_A_PAYMENT = Regex(
        "\\b(otp|verification code|kode verifikasi|promo|diskon|discount|voucher|up to|hingga|s\\.?/?d\\.?|win|menangkan|undian|" +
            "gagal|failed|declined|ditolak|dibatalkan|cancelled|canceled|request(ed)?|permintaan|tagihan|due|jatuh tempo)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val INCOME = Regex(
        "\\b(received|diterima|menerima|masuk|credited|refund(ed)?|pengembalian|deposit(ed)?|paid you|sent you|mengirimi?|cashback)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val NAME = Regex(
        "\\b(?:at|to|from|ke|kepada|di|dari)\\s+([\\p{L}0-9][\\p{L}0-9 &'*./-]{1,40}?)" +
            "(?=\\s+(?:on|pada|berhasil|sebesar|telah|was|has|for|using|with|via|sukses|successful|tanggal|tgl|dengan|senilai|at|di|is|as)\\b|\\.(?:\\s|$)|[,;:!?\\n(]|\\s-\\s|\\s*$)",
        RegexOption.IGNORE_CASE,
    )

    /** [marks] are the ways this currency is written, such as Rp and IDR. Null if there is no payment in [text]. */
    fun read(text: String, marks: Collection<String>): PaymentText? {
        if (NOT_A_PAYMENT.containsMatchIn(text)) return null
        val mark = marks.filter { it.isNotBlank() }.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        // A mark made of letters must not be the end of another word.
        val amount = Regex("(?<![\\p{L}])(?:$mark)[.:]?\\s?($NUMBER)|(?<![0-9.,])($NUMBER)\\s?(?:$mark)(?![\\p{L}])", RegexOption.IGNORE_CASE)
            .findAll(text).filter { !NOT_PAID.containsMatchIn(text.substring(0, it.range.first)) }
            .firstNotNullOfOrNull { found -> number(found.groupValues.drop(1).first { it.isNotEmpty() })?.takeIf { it.signum() > 0 } }
            ?: return null
        val name = NAME.findAll(text).map { it.groupValues[1].trim() }
            .firstOrNull { name -> name.any { it.isLetter() } && !name.startsWith("your ", ignoreCase = true) && !Regex("(rekening|akun)\\b.*", RegexOption.IGNORE_CASE).matches(name) }
        return PaymentText(amount, if (INCOME.containsMatchIn(text)) Direction.INCOME else Direction.EXPENSE, name)
    }

    /** "45.000", "45,000.50" and "1 250,00". A single separator before three digits groups thousands. */
    internal fun number(text: String): BigDecimal? {
        val clean = text.filter { it.isDigit() || it == '.' || it == ',' }
        val last = clean.indexOfLast { !it.isDigit() }
        if (last < 0) return clean.toBigDecimalOrNull()
        val decimals = clean.length - last - 1
        val onlyKind = clean.count { it == '.' } == 0 || clean.count { it == ',' } == 0
        val isDecimal = decimals in 1..2 && (!onlyKind || clean.count { !it.isDigit() } == 1)
        val digits = clean.filter { it.isDigit() }
        return if (isDecimal) BigDecimal(digits).movePointLeft(decimals) else digits.toBigDecimalOrNull()
    }
}
