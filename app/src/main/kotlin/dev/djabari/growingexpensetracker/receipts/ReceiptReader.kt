package dev.djabari.growingexpensetracker.receipts

import calculation.Direction
import dev.djabari.growingexpensetracker.data.simplified
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.entry.Topics
import dev.djabari.growingexpensetracker.payments.PaymentReader
import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

/** What the rules found on a receipt. */
data class ReceiptFacts(
    /** Without an amount if there is none. */
    val transaction: SpokenTransaction,
    /** Whether the receipt itself confirms the amount, such as by the change. */
    val isSure: Boolean,
    /** Whether the receipt says that this is the shop, and not only its first line. */
    val knowsShop: Boolean,
    /** Other amounts that could be meant, the likeliest first. */
    val others: List<BigDecimal>,
)

/**
 * Finds what was paid in the text of a receipt, on the phone and with fixed rules: the total, the day, the shop, and what it
 * was paid with. Like for a notification, it only has to be right most of the time, because the user checks it.
 *
 * The words are English and Indonesian. A receipt is one payment, whatever was bought.
 */
class ReceiptReader(
    /** The names of the user's own sources. */
    private val sources: Collection<String>,
    /** The ways each of the user's currencies is written, the main one first. */
    private val marks: Map<String, Collection<String>>,
    private val today: LocalDate,
    /** Whether 5/12 is the 12th of May. */
    private val monthFirst: Boolean,
) {
    private val currencyOf = buildMap {
        marks.forEach { (code, all) -> all.filter { it.isNotBlank() }.forEach { putIfAbsent(it.lowercase(), code) } }
        // One the user doesn't have must not be taken for theirs.
        FOREIGN.forEach { (mark, code) -> putIfAbsent(mark.lowercase(), code) }
    }
    private val amount = Regex(
        "(?:(?<!\\p{L})(${currencyOf.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})[.:]?\\s?|(?<![\\p{L}\\p{N}.,/:#*]))" +
            "($NUMBER)(?!\\s?%|[\\p{N}:/*]|[.,]\\p{N}|\\p{L}{2})",
        RegexOption.IGNORE_CASE,
    )

    private class Amount(val value: BigDecimal, val currency: String?, /** Whether it is written like one, and not only a number. */ val isClear: Boolean)
    private class Row(val text: String, val height: Float, val amounts: List<Amount>) {
        val label = text.lowercase().replace(Regex("(?<=\\p{L})0|0(?=\\p{L}{2})"), "o")
        val letters = text.count { it.isLetter() }
    }
    private class Found(val row: Int, val amount: Amount, val rank: Int)

    fun read(text: List<ReceiptRow>): ReceiptFacts {
        val rows = text.map { Row(it.text, it.height, if (NOT_MONEY.containsMatchIn(it.text)) emptyList() else amountsIn(it.text)) }
        val totals = totals(rows)
        val change = paidLessChange(rows)
        val confirmed = totals.find { change != null && it.amount.value.compareTo(change) == 0 }?.amount
        val named = totals.minOfOrNull { it.rank }?.let { best -> totals.last { it.rank == best } }
        val guessed = rows.filter { !NOT_PAID.containsMatchIn(it.label) }.flatMap { it.amounts }.filter { it.isClear }
            .let { all -> all.filter { it.currency != null }.ifEmpty { all } }.maxByOrNull { it.value }
        val total = confirmed ?: named?.amount ?: change?.let { Amount(it, null, true) } ?: guessed
        val times = if (total == null) 0 else rows.sumOf { row -> row.amounts.count { it.value.compareTo(total.value) == 0 } }
        val others = (totals.sortedBy { it.rank }.map { it.amount.value } + rows.flatMap { row -> row.amounts.filter { it.isClear }.map { it.value } }.sortedDescending())
            .distinctBy { it.stripTrailingZeros() }.filter { total == null || it.compareTo(total.value) != 0 }

        val (date, time) = whenPaid(rows)
        val knownShop = knownShop(rows)
        val shop = knownShop ?: firstLine(rows)
        val topic = Topics.guesses(shop)
        // Without a word about the shop, what was bought says what it was for.
        val guesses = if (topic.size > Topics.ownWords(shop)) topic else topic + Topics.mostly(rows.joinToString("\n") { it.text })
        return ReceiptFacts(
            SpokenTransaction(
                total?.value?.toPlainString().orEmpty(), Direction.EXPENSE, categoryGuesses = guesses, sourceGuesses = listOfNotNull(paidWith(rows)),
                notes = shop, date = date?.toString(), time = time?.toString(), currency = total?.currency ?: rows.flatMap { it.amounts }.firstNotNullOfOrNull { it.currency },
            ),
            isSure = total != null && (confirmed != null || (named == null && change != null) || named?.rank == 0 || (named?.rank == 1 && times > 1)),
            knowsShop = knownShop != null, others = others.take(MOST_OTHERS),
        )
    }

    private fun amountsIn(row: String): List<Amount> = amount.findAll(readable(row)).mapNotNull { found ->
        val (mark, number) = found.destructured
        val isPlain = number.all { it.isDigit() }
        val value = PaymentReader.number(number)
        when {
            value == null || number.count { it.isDigit() } > 12 || (isPlain && number.length > 1 && number.startsWith('0')) -> null
            // A number of a card, a phone or a receipt.
            isPlain && mark.isEmpty() && number.length > 8 -> null
            else -> Amount(value, currencyOf[mark.lowercase()], mark.isNotEmpty() || !isPlain)
        }
    }.toList()

    /** Every amount next to or below a word for the total. A lower rank is a clearer word. */
    private fun totals(rows: List<Row>): List<Found> {
        // With 45.300 on it, a 3 is how many there are.
        val areLarge = rows.any { row -> row.amounts.any { it.isClear && it.value >= THOUSAND } }
        fun Row.total() = amounts.lastOrNull { it.value.signum() > 0 && (it.isClear || !areLarge || it.value >= THOUSAND) }
        return rows.flatMapIndexed { index, row ->
            val rank = TOTALS.indexOfFirst { it.containsMatchIn(row.label) }
            if (rank < 0 || NOT_TOTAL.containsMatchIn(row.label)) return@flatMapIndexed emptyList()
            // In an app, the amount is often below its name. A row of its own has no other words.
            val near = listOfNotNull(row, rows.getOrNull(index + 1)?.takeIf { it.isOnlyAmount() }, rows.getOrNull(index - 1)?.takeIf { it.isOnlyAmount() })
            listOfNotNull(near.firstNotNullOfOrNull { it.total() }?.let { Found(index, it, rank) })
        }
    }

    private fun Row.isOnlyAmount() = amounts.isNotEmpty() && letters <= 4

    /** What was handed over less what came back. */
    private fun paidLessChange(rows: List<Row>): BigDecimal? {
        val at = rows.indexOfLast { CHANGE.containsMatchIn(it.label) && it.amounts.isNotEmpty() }
        if (at < 0) return null
        val paid = rows.subList(maxOf(0, at - 4), at).lastOrNull { CASH.containsMatchIn(it.label) && !TOTALS[1].containsMatchIn(it.label) && it.amounts.isNotEmpty() } ?: return null
        return (paid.amounts.last().value - rows[at].amounts.last().value).takeIf { it.signum() > 0 }
    }

    /** The latest day that isn't in the future: others are when a card or an offer ends, or when the shop was registered. */
    private fun whenPaid(rows: List<Row>): Pair<LocalDate?, LocalTime?> {
        val texts = rows.map { withoutGaps(it.text) }
        val days = texts.flatMapIndexed { index, row -> daysIn(row).map { (day, rest) -> Triple(index, day, rest) } }.filter { it.second in today.minusYears(10)..today }
        val (index, day, rest) = days.maxByOrNull { it.second } ?: return null to null
        // Here, 18.05 can't be an amount. Not "[:.]", which Android takes for the name of a class of letters, unlike Java.
        val time = timeIn(rest, "[.:]") ?: listOf(index + 1, index - 1).firstNotNullOfOrNull { texts.getOrNull(it)?.let { row -> timeIn(row, ":") } }
        return day to time
    }

    /** With what is left of the row. */
    private fun daysIn(text: String): List<Pair<LocalDate, String>> = DATES.flatMap { (pattern, order) ->
        pattern.findAll(text).mapNotNull { found ->
            val parts = found.groupValues.drop(1).filter { it.isNotEmpty() && it.any(Char::isLetterOrDigit) }
            val year = parts[order.indexOf('y')].toInt().let { if (it < 100) it + 2000 else it }
            val month = parts[order.indexOf('m')].let { name -> name.toIntOrNull() ?: monthOf(name) }
            val number = parts[order.indexOf('d')].toInt()
            val usual = dayOf(year, month, number)
            val turned = if (order == "dmy" && parts[1].toIntOrNull() != null) dayOf(year, number, month) else null
            val (first, second) = if (monthFirst) turned to usual else usual to turned
            (first?.takeIf { it <= today } ?: second?.takeIf { it <= today })?.let { it to text.removeRange(found.range) }
        }.toList()
    }

    private fun knownShop(rows: List<Row>): String? {
        rows.forEach { row -> LEGAL_NAMES.entries.find { it.key in row.label }?.let { return it.value } }
        rows.forEachIndexed { index, row ->
            val said = SHOP.find(row.text) ?: return@forEachIndexed
            val name = said.groupValues[1].trim().ifEmpty { rows.getOrNull(index + 1)?.text.orEmpty() }
            if (name.count { it.isLetter() } > 2 && amountsIn(name).none { it.isClear }) return tidy(name)
        }
        return null
    }

    /** What is at the top, before anything is counted. */
    private fun firstLine(rows: List<Row>): String {
        val end = rows.indexOfFirst { row -> row.amounts.any { it.isClear } || TOTALS.any { it.containsMatchIn(row.label) } }.let { if (it < 0) rows.size else it }
        val names = rows.take(minOf(end, 8)).filter { row ->
            row.text.length <= 45 && row.letters > 2 && row.letters >= 0.6 * row.text.count { !it.isWhitespace() } && !NOT_A_NAME.containsMatchIn(row.label) && daysIn(withoutGaps(row.text)).isEmpty()
        }
        val first = names.firstOrNull() ?: return ""
        return tidy((names.maxBy { it.height }.takeIf { it.height > 1.35f * first.height } ?: first).text)
    }

    private fun tidy(name: String): String {
        val plain = name.replace(Regex("^(pt|cv|ud|pd)\\b\\.?\\s*|[,.]?\\s*\\btbk\\b\\.?", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim { !it.isLetterOrDigit() && it !in "()'" }.take(60)
        val words = plain.split(' ')
        // Printed in capitals, but some are short for something, such as KFC or PLN.
        fun isShort(word: String) = word.length <= 4 && (words.size == 1 || word.none { it in "AEIOUY" })
        return if (plain.any { it.isLowerCase() }) plain else words.joinToString(" ") { word -> if (isShort(word)) word else word.lowercase().replaceFirstChar { it.uppercase() } }
    }

    /** One of the user's own sources, if it is named where the receipt says how it was paid. */
    private fun paidWith(rows: List<Row>): String? {
        val about = rows.filterIndexed { index, row -> PAID_WITH.containsMatchIn(row.label) || (index > 0 && PAID_WITH_TITLE.containsMatchIn(rows[index - 1].label)) }
        val words = about.joinToString(" ") { it.text.replace(Regex("sumber dana", RegexOption.IGNORE_CASE), "") }.simplified().split(' ').toSet()
        // Such as "VISA 45.300" on its own.
        val starts = rows.filter { it.amounts.isNotEmpty() }.map { it.text.simplified() + " " }
        fun isNamed(source: String): Boolean {
            val name = source.simplified().split(' ').filter { it.isNotEmpty() && it !in VAGUE }
            return name.isNotEmpty() && (name.all(words::contains) || starts.any { it.startsWith(name.joinToString(" ") + " ") })
        }
        sources.filter(::isNamed).maxByOrNull { it.length }?.let { return it }
        val isCash = rows.any { row -> Regex("\\b(tunai|cash)\\b").containsMatchIn(row.label) && row.amounts.isNotEmpty() && !NOT_CASH.containsMatchIn(row.label) }
        return if (isCash) sources.find { source -> source.simplified().split(' ').any { it in CASH_NAMES } } else null
    }

    companion object {
        private const val NUMBER = "[0-9]{1,3}(?:[.,'’\\u00a0\\u202f][0-9]{3})+(?:[.,][0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?"
        private const val MOST_OTHERS = 4
        private val THOUSAND = BigDecimal(1000)

        /** The marks of other countries' money that are often on a receipt, for what was paid on a journey. */
        private val FOREIGN = mapOf(
            "USD" to "USD", "US$" to "USD", "EUR" to "EUR", "€" to "EUR", "GBP" to "GBP", "£" to "GBP", "SGD" to "SGD", "S$" to "SGD", "MYR" to "MYR", "RM" to "MYR",
            "AUD" to "AUD", "JPY" to "JPY", "¥" to "JPY", "￥" to "JPY", "THB" to "THB", "฿" to "THB", "HKD" to "HKD", "HK$" to "HKD", "CNY" to "CNY", "RMB" to "CNY", "KRW" to "KRW", "₩" to "KRW",
            "INR" to "INR", "₹" to "INR", "PHP" to "PHP", "₱" to "PHP", "VND" to "VND", "₫" to "VND", "TWD" to "TWD", "SAR" to "SAR", "AED" to "AED", "CHF" to "CHF", "IDR" to "IDR", "Rp" to "IDR",
            // Many countries write their own money like this, but it is never rupiah.
            "$" to "USD",
        )

        private fun words(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

        /** The clearest first. */
        private val TOTALS = listOf(
            words(
                "\\bgrand\\s*total|\\btotal\\s*(yang\\s*)?(di)?(bayar|pembayaran|belanja|tagihan|transaksi|akhir|due|paid|amount|payable|to pay|payment|purchase|charged?|transfer|debit)\\b|" +
                    "\\b(jumlah|amount)\\s*(yang\\s*)?(harus\\s*)?(di)?(bayar|due|paid|payable|charged|transfer|pembayaran|tagihan)\\b|\\bbalance due\\b|\\byou paid\\b|\\bnominal( transfer| transaksi| pembayaran)?\\b|\\bnet(to?)? total\\b",
            ),
            words("\\btotal\\b"),
            words("\\b(jumlah|amount|netto?|harga jual)\\b"),
        )
        private val NOT_TOTAL = words(
            "\\bsub\\s*-?\\s*total|\\btotal\\s*(item|qty|quantity|barang|produk|disc|diskon|potongan|hemat|saving|pajak|tax|ppn|pb1|vat|gst|service|point|poin|berat|weight|ongkos|ongkir|shipping|promo|voucher|dpp|refund|tunai|cash|kembali|change)|" +
                "\\b(anda hemat|hemat|you saved|sebelum|before)\\b",
        )
        private val NOT_PAID = words("\\b(saldo|balance|sisa|kembali(an)?|change|tunai|cash|dis[ck]|dis[ck]ount|diskon|potongan|hemat|saved?|admin|ongkir|poin|points?|ppn|dpp|tax|pajak|vat|gst|limit|cashback|sub\\s*-?\\s*total)\\b")
        /** Rows with numbers that only look like amounts. */
        private val NOT_MONEY = words("\\b(npwp|telp?|tlp|phone|fax|call|whatsapp|rekening|ref|referensi|id transaksi|transaction id|(nomor|no\\.?) invoice|invoice (no|number))\\b")
        private val CHANGE = words("\\b(kembali(an)?|change|uang kembali(an)?)\\b")
        private val CASH = words("\\b(tunai|cash|(di)?bayar|uang|tendered|paid|pembayaran)\\b")
        private val NOT_CASH = words("\\b(cashback|cash back|non[ -]?tunai|non[ -]?cash)\\b")

        private const val MONTHS = "jan|feb|peb|mar|apr|may|mei|jun|jul|aug|agu|agt|ags|sep|oct|okt|nov|nop|dec|des"
        private val DATES = listOf(
            Regex("(?<![0-9])([0-9]{1,2})([/.-])([0-9]{1,2})\\2([0-9]{4}|[0-9]{2})(?![0-9])") to "dmy",
            Regex("(?<![0-9])([0-9]{4})([/.-])([0-9]{1,2})\\2([0-9]{1,2})(?![0-9])") to "ymd",
            words("(?<![0-9])([0-9]{1,2})(?:st|nd|rd|th)?[ ./-]{0,2}((?:$MONTHS)[a-z]*)[ .,/'-]{0,3}([0-9]{4}|[0-9]{2})(?![0-9:])") to "dmy",
            words("\\b((?:$MONTHS)[a-z]*)\\.? ([0-9]{1,2})(?:st|nd|rd|th)?,? ([0-9]{4})(?![0-9])") to "mdy",
        )

        private fun monthOf(name: String): Int = when (name.take(3).lowercase()) {
            "jan" -> 1; "feb", "peb" -> 2; "mar" -> 3; "apr" -> 4; "may", "mei" -> 5; "jun" -> 6; "jul" -> 7
            "aug", "agu", "agt", "ags" -> 8; "sep" -> 9; "oct", "okt" -> 10; "nov", "nop" -> 11; else -> 12
        }

        private fun dayOf(year: Int, month: Int, day: Int): LocalDate? = try {
            LocalDate.of(year, month, day)
        } catch (_: DateTimeException) {
            null
        }

        private fun timeIn(text: String, between: String): LocalTime? =
            words("(?<![0-9:.,])([01]?[0-9]|2[0-3])$between([0-5][0-9])(?:$between[0-5][0-9])?(?![0-9:])\\s*(am|pm)?\\b").find(text)?.let { found ->
                val (hour, minute, half) = found.destructured
                val said = hour.toInt()
                LocalTime.of(if (half.equals("pm", true) && said < 12) said + 12 else if (half.equals("am", true) && said == 12) 0 else said, minute.toInt())
            }

        /** The name of the company is printed, and nobody knows it by that. */
        private val LEGAL_NAMES = mapOf(
            "indomarco" to "Indomaret", "sumber alfaria" to "Alfamart", "midi utama" to "Alfamidi", "lion super indo" to "Super Indo", "matahari putra" to "Hypermart", "trans retail" to "Transmart",
            "fast food indonesia" to "KFC", "rekso nasional" to "McDonald's", "sari coffee" to "Starbucks", "sari burger" to "Burger King", "sarimelati" to "Pizza Hut", "duta intidaya" to "Watsons",
        )
        /** Many shops are called "Toko …", so such a word needs a colon or a gap behind it. */
        private val SHOP = words(
            "^\\s*(?:(?:(?:nama\\s+)?(?:merchant|penerima)|merchant name|dibayar ke|recipient|beneficiary|paid to)(?!\\s*(?:id|pan|no|code|kode|criteria|copy|\\.))\\s*:?|" +
                "(?:(?:nama\\s+)?(?:toko|penjual)|kepada|tujuan|seller|sold by|store|outlet|to|ke)(?:\\s*:|\\s{2}|\\s*$))\\s*(.*)$",
        )
        private val NOT_A_NAME = words(
            "\\b(jl|jln|jalan|ruko|komplek|kav|kec|kab|kel|rt|rw|blok|lt|lantai|no|telp?|tlp|phone|fax|npwp|nib|street|st|road|rd|avenue|ave|suite|struk|receipt|invoice|nota|faktur|bill|welcome|selamat|terima kasih|thank|bukti|" +
                "transaksi|transaction|transfer|berhasil|success(ful)?|sukses|selesai|completed?|pembayaran|payment|customer|pelanggan|copy|kasir|cashier|tanggal|tgl|date|waktu|time|order|pesanan|meja|table|detail|details|rincian|ringkasan|status|lunas|paid|" +
                "total|qris|call|layanan|whatsapp|member|terminal|merchant|tid|mid|dine|take away|takeaway|salinan|cetak|reprint)\\b|www\\.|https?:|@|\\.(com|co|id)\\b",
        )

        private val PAID_WITH = words("\\b(tunai|cash|debit|debet|kredit|credit|card|kartu|qris|bayar|dibayar|pembayaran|payment|paid|metode|method|sumber|source|e-?money|e-?wallet|wallet|dompet|dari|from|flazz|brizzi|tapcash|gopay|ovo|shopeepay|linkaja)\\b")
        private val PAID_WITH_TITLE = words("\\b(metode|method|sumber dana|source of funds?|dibayar dengan|paid with|payment)\\b")
        /** In the name of many sources, and on most receipts. */
        private val VAGUE = setOf("bank", "card", "kartu", "debit", "kredit", "credit", "account", "rekening", "akun", "tabungan", "savings", "my", "saya", "pay", "wallet", "dompet", "uang", "cash", "tunai")
        private val CASH_NAMES = setOf("cash", "tunai", "dompet", "wallet", "kas", "purse")

        /** What was recognized wrong, where it is clear what it has to be: "45. 300" and "45.3O0". */
        private fun readable(row: String): String = row
            .replace(Regex("(?<=[0-9])\\s?([.,])\\s?(?=[0-9]{3}(?![0-9]))"), "$1")
            .replace(Regex("(?<![\\p{L}])[0-9][0-9oO]{0,2}(?:[.,][0-9oO]{2,3})+(?![\\p{L}])")) { it.value.replace('o', '0').replace('O', '0') }

        /** "18 : 05" and "28/12/2 026". */
        private fun withoutGaps(row: String): String = row.replace(Regex("(?<=[0-9])\\s?([:/])\\s?(?=[0-9])"), "$1").replace(Regex("(?<=[0-9][/.-]2)\\s(?=0[0-9]{2}(?![0-9]))"), "")

        /** Every number in the text, to tell whether an amount is really on the receipt. */
        internal fun numbersIn(text: String): Set<BigDecimal> = Regex(NUMBER).findAll(text.lineSequence().joinToString("\n", transform = ::readable))
            .mapNotNull { PaymentReader.number(it.value)?.stripTrailingZeros() }.toSet()
    }
}
