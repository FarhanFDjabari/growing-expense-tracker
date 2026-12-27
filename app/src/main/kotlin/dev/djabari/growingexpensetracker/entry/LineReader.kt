package dev.djabari.growingexpensetracker.entry

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.payments.PaymentReader
import java.math.BigDecimal
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Reads transactions from what the user typed, such as "lunch 45k from cash yesterday", on the phone and with fixed rules.
 * It is fast enough to run with every letter. The user sees what it understood and can change it, so it only has to be
 * right most of the time.
 *
 * The words are English and Indonesian. What it doesn't understand stays in the notes, where the user can see it.
 */
class LineReader(
    /** The names of the user's own sources, which the reader finds in the line. */
    private val sources: Collection<String>,
    /** The ways each of the user's currencies is written, the main one first. */
    marks: Map<String, Collection<String>>,
    private val today: LocalDate,
    /** Whether 5/12 is the 12th of May. */
    private val monthFirst: Boolean,
) {
    private val main = marks.keys.firstOrNull()
    // A mark that several currencies share, such as $, means the first of them.
    private val currencyOf = buildMap { marks.forEach { (code, all) -> all.filter { it.isNotBlank() }.forEach { putIfAbsent(it.lowercase(), code) } } }
    private val mark = currencyOf.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }.ifEmpty { "(?!)" }
    private val amounts = regex("(?<![\\p{L}\\p{N}.,/])([+-]?)(?:($mark)\\.?\\s?)?($NUMBER)(?:\\s?($THOUSAND|$MILLION)(?!\\p{L}))?(?:\\s?($mark)(?![\\p{L}]))?(?![\\p{L}\\p{N}%:/]|[.,]\\p{N})")
    private val known: List<KnownSource> = knownSources()

    /** One for each amount in the line. Without an amount there is one that has none yet, and for an empty line there is nothing. */
    fun read(line: String): List<SpokenTransaction> {
        val parts = split(NumberWords.toDigits(line))
        // "Yesterday lunch 20 and coffee 5": said once, it goes for all of them.
        val time = parts.mapNotNull { Rest(it).time() }.singleOrNull()
        val date = parts.mapNotNull { Rest(it).run { time(); date(future = false) } }.singleOrNull()
        return parts.map { read(it, date, time) }
    }

    private fun read(part: String, sharedDate: LocalDate?, sharedTime: LocalTime?): SpokenTransaction {
        val rest = Rest(part)
        val time = (rest.time() ?: sharedTime)?.toString()
        val repays = REPAYS.containsMatchIn(part)
        val monthly = rest.take(MONTHLY) != null || SUBSCRIPTION.containsMatchIn(part)
        val due = rest.take(DUE) != null
        val date = rest.date(future = monthly || due) ?: sharedDate
        val amount = rest.amount()

        val transfer = rest.transfer()
        if (transfer != null) return SpokenTransaction(
            amount?.text.orEmpty(), Direction.TRANSFER, sourceGuesses = transfer.first, toSourceGuesses = transfer.second,
            notes = rest.notes(), date = date?.toString(), time = time, currency = amount?.currency,
        )

        val source = rest.source()
        val lent = if (repays) null else rest.take(LENT)
        val borrowed = if (repays || lent != null) null else rest.take(BORROWED)
        val person = if (lent == null && borrowed == null) null else rest.person(after = (lent ?: borrowed)!!.range.first)
        val income = borrowed != null || (lent == null && (amount?.plus == true || (INCOME.containsMatchIn(part) && !SPENT.containsMatchIn(part))))
        val notes = rest.notes()
        return SpokenTransaction(
            amount?.text.orEmpty(), if (income) Direction.INCOME else Direction.EXPENSE,
            kind = when {
                lent != null -> Kind.LENT
                borrowed != null -> Kind.BORROWED
                monthly -> Kind.SUBSCRIPTION
                due || date?.isAfter(today) == true -> Kind.UPCOMING
                else -> Kind.DEFAULT
            },
            categoryGuesses = Topics.guesses(notes), sourceGuesses = source, person = person, notes = notes,
            date = date?.toString(), time = time, currency = amount?.currency,
        )
    }

    /** What is left of the text while its parts are understood. */
    private inner class Rest(var text: String) {
        fun take(what: Regex): MatchResult? = what.find(text)?.also { remove(it.range) }

        fun remove(range: IntRange) {
            text = text.replaceRange(range, " ")
        }

        fun amount(): Amount? {
            val all = amounts.findAll(text).mapNotNull { amountOf(it) }.toList()
            // With "2 coffees 30k", the 2 isn't one. And "coffee 4 at gate 12" is a guess.
            val best = all.firstOrNull { it.sure } ?: all.filter { !it.counts }.maxByOrNull { it.value } ?: all.firstOrNull()
            best?.let { remove(it.range) }
            return best
        }

        private fun amountOf(found: MatchResult): Amount? {
            val (sign, before, number, unit, after) = found.destructured
            val million = unit.isNotEmpty() && Regex(MILLION, RegexOption.IGNORE_CASE).matches(unit)
            // "1.250 juta" is one and a quarter, but "1.250 rb" is 1250 thousand.
            val value = (if (million && number.count { !it.isDigit() } == 1) number.replace(',', '.').toBigDecimalOrNull() else PaymentReader.number(number)) ?: return null
            val whole = value * BigDecimal(if (unit.isEmpty()) 1 else if (million) 1_000_000 else 1_000)
            if (whole.signum() == 0) return null
            val currency = currencyOf[before.ifEmpty { after }.lowercase()]
            val counts = unit.isEmpty() && currency == null && number.length <= 2 && COUNTED.matchesAt(text, found.range.last + 1)
            return Amount(whole, found.range, sure = unit.isNotEmpty() || currency != null, counts, sign == "+", currency?.takeIf { it != main })
        }

        /** "Jam 7 malam", "19:30" or "7pm". */
        fun time(): LocalTime? {
            CLOCK.findAll(text).forEach { found ->
                val (word, hourText, separator, minutes, part) = found.destructured
                val isSure = word.lowercase() in SURE_CLOCK || separator == ":" || part.lowercase().startsWith("a") || (part.lowercase().startsWith("p") && !part.equals("pagi", ignoreCase = true))
                // "Coffee at 7" and "coffee 3.50" are prices, and "roti 2 pagi ini" is about two.
                if (!isSure) return@forEach
                val hour = hourText.toInt()
                val inDay = when (part.lowercase().filter { it.isLetter() }) {
                    "am", "pagi" -> if (hour == 12) 0 else hour
                    "pm" -> if (hour in 1..11) hour + 12 else hour
                    "siang", "sore" -> if (hour in 1..7) hour + 12 else hour
                    // Midnight, and the hours after it.
                    "malam" -> if (hour == 12) 0 else if (hour in 5..11) hour + 12 else hour
                    // Written as on a clock with 24 hours.
                    else -> if (hourText.length == 2 && hourText[0] == '0') hour
                    // "Dinner at 7:30" is said in the evening, and few people pay for something at 3 in the morning.
                    else if (hour in 1..11 && EVENING.containsMatchIn(text) || hour in 1..6 && !MORNING.containsMatchIn(text)) hour + 12 else hour
                }
                if (inDay > 24 || (inDay == 24 && minutes.any { it != '0' })) return@forEach
                remove(found.range)
                return LocalTime.of(inDay % 24, minutes.ifEmpty { "0" }.toInt())
            }
            return null
        }

        /** The newest day that fits, or with [future] the next one. */
        fun date(future: Boolean): LocalDate? {
            DAYS.forEach { (words, days) -> if (take(words) != null) return today.plusDays(days) }
            take(AGO)?.let { found ->
                val count = found.groupValues[1].toLong()
                return if (found.groupValues[2].lowercase().let { it.startsWith("w") || it.startsWith("m") }) today.minusWeeks(count) else today.minusDays(count)
            }
            WEEKDAY.find(text)?.let { found ->
                val day = DayOfWeek.of(WEEKDAYS.indexOfFirst { found.groupValues[2].lowercase() in it } + 1)
                remove(found.range)
                return when {
                    future || found.groupValues[1].lowercase() == "next" || found.groupValues[3].lowercase() == "depan" -> today.with(TemporalAdjusters.next(day))
                    found.groupValues[1].lowercase() == "last" || found.groupValues[3].isNotEmpty() -> today.with(TemporalAdjusters.previous(day))
                    else -> today.with(TemporalAdjusters.previousOrSame(day))
                }
            }
            fun taken(pattern: Regex, day: (List<String>) -> LocalDate?): LocalDate? {
                pattern.findAll(text).forEach { found -> day(found.groupValues)?.let { remove(found.range); return it } }
                return null
            }
            return taken(ISO) { (_, year, month, day) -> dateOf(year.toInt(), month.toInt(), day.toInt()) }
                ?: taken(DAY_MONTH) { (_, day, month, year) -> near(day.toInt(), monthOf(month), year, future) }
                ?: taken(MONTH_DAY) { (_, month, day, year) -> near(day.toInt(), monthOf(month), year, future) }
                ?: taken(SLASHES) { (_, one, two, year) -> if (monthFirst) near(two.toInt(), one.toInt(), year, future) else near(one.toInt(), two.toInt(), year, future) }
                ?: taken(DAY_ONLY) { (_, day, other) -> nearDay(day.ifEmpty { other }.toInt(), future) }
        }

        /** Where the money comes from and where it goes. Only between the user's own sources, or to cash. */
        fun transfer(): Pair<List<String>, List<String>>? {
            val moves = MOVES.find(text)
            // "Tarik tunai" names cash, but as a part of the word for it.
            val all = mentions().filter { moves == null || it.range.last < moves.range.first || it.range.first > moves.range.last }
            val to = all.find { it.preposition in INTO } ?: all.find { it.preposition !in OUT_OF }.takeIf { moves != null && TOPS_UP.containsMatchIn(moves.value) } ?: all.getOrNull(1).takeIf { moves != null }
            val withdrawn = to == null && moves != null && WITHDRAWS.containsMatchIn(moves.value)
            val from = all.find { it != to && it.source != to?.source }
            if (to == null && !withdrawn) return null
            // "Salary into BCA" names one, but nothing was moved.
            if (moves == null && (from == null || (from.preposition !in OUT_OF && !(from.range.last < to!!.range.first && text.substring(from.range.last + 1, to.range.first).isBlank())))) return null
            listOfNotNull(moves?.range, to?.range, from?.range).sortedByDescending { it.first }.forEach(::remove)
            return listOfNotNull(from?.source) to (to?.let { listOf(it.source) } ?: CASH.toList())
        }

        fun source(): List<String> {
            val all = mentions()
            // Without a word such as "from", only at the end: a "bank fee" isn't paid by the bank.
            val found = all.firstOrNull { it.preposition != null } ?: all.lastOrNull { text.substring(it.range.last + 1).isBlank() }
            if (found != null) {
                remove(found.range)
                return listOf(found.source)
            }
            // Clearly a way to pay, but none of the user's own. They have to choose.
            return take(PAID_WITH)?.let { listOf(it.groupValues[1].trim()) }.orEmpty()
        }

        fun person(after: Int): String {
            val named = PERSON.find(text) ?: Regex("\\s*($NAME)").find(text, after.coerceAtMost(text.length))
            val name = named?.groups?.get(1) ?: return ""
            remove(named.range)
            return name.value.trim()
        }

        /** Each of the user's sources that is named, in the order of the text. */
        private fun mentions(): List<Mention> = known.flatMap { source ->
            source.pattern.findAll(text).map { Mention(source.name, it.range, it.groupValues[1].lowercase().trim().ifEmpty { null }, it.value.length) }
        }.sortedByDescending { it.length }.fold(emptyList<Mention>()) { kept, new ->
            // "Bank BCA" is one, not also a "Bank".
            if (kept.any { it.range.first <= new.range.last && new.range.first <= it.range.last }) kept else kept + new
        }.sortedBy { it.range.first }

        fun notes(): String {
            var left = text.replace(Regex("\\s+"), " ").trim(*TRIMMED)
            while (true) {
                val shorter = left.replace(LEADING, "").replace(TRAILING, "").trim(*TRIMMED)
                if (shorter == left) return left
                left = shorter
            }
        }
    }

    private class Amount(val value: BigDecimal, val range: IntRange, val sure: Boolean, val counts: Boolean, val plus: Boolean, val currency: String?) {
        val text: String get() = value.stripTrailingZeros().toPlainString()
    }

    private class KnownSource(val name: String, val pattern: Regex)

    private data class Mention(val source: String, val range: IntRange, val preposition: String?, val length: Int)

    /** By the whole name, by a word that no other source has, and cash by all its names. */
    private fun knownSources(): List<KnownSource> {
        val words = sources.associateWith { name -> name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 && it !in COMMON }.toSet() }
        val cash = words.entries.singleOrNull { (_, own) -> own.any { it in CASH } }?.key
        return sources.filter { it.isNotBlank() }.map { name ->
            val whole = name.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
            val own = words.getValue(name).filter { word -> words.none { (other, theirs) -> other != name && word in theirs } }
            val ways = listOf(whole) + (own + if (name == cash) CASH else emptySet()).sortedByDescending { it.length }.map { Regex.escape(it) }
            KnownSource(name, regex("(?<![\\p{L}\\p{N}])(?:(?:my |the )?(${(INTO + OUT_OF + WITH).joinToString("|")}|@)\\s*(?:my |the )?)?(?<![\\p{L}\\p{N}])(?:${ways.joinToString("|")})(?![\\p{L}\\p{N}])"))
        }
    }

    /** "Lunch 45k and coffee 20k" is two, but "bread and butter 20k" is one. */
    private fun split(line: String): List<String> {
        val pieces = buildList {
            var start = 0
            SEPARATOR.findAll(line).forEach {
                add(start until it.range.first)
                start = it.range.last + 1
            }
            add(start until line.length)
        }.filter { line.substring(it).isNotBlank() }
        // Without its date and time, "3 May" and "jam 7" have no amount.
        val found = pieces.map { range -> Rest(line.substring(range)).run { time(); date(future = false); amount() } }
        val sure = found.any { it?.sure == true }
        val groups = mutableListOf<IntRange>()
        var complete = false
        pieces.forEachIndexed { index, range ->
            val hasAmount = found[index] != null && !(sure && found[index]!!.counts)
            if (groups.isNotEmpty() && !(complete && hasAmount)) {
                groups[groups.lastIndex] = groups.last().first..range.last
                complete = complete || hasAmount
            } else {
                groups += range
                complete = hasAmount
            }
        }
        return groups.map { line.substring(it).trim() }.take(SpokenTransaction.MOST)
    }

    private fun dateOf(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }

    private fun near(day: Int, month: Int, year: String, future: Boolean): LocalDate? {
        if (year.isNotEmpty()) return dateOf(year.toInt().let { if (it < 100) 2000 + it else it }, month, day)
        val years = listOf(today.year - 1, today.year, today.year + 1).mapNotNull { dateOf(it, month, day) }
        return if (future) years.firstOrNull { !it.isBefore(today) } else years.lastOrNull { !it.isAfter(today) }
    }

    private fun nearDay(day: Int, future: Boolean): LocalDate? {
        val months = (-2L..2L).map { today.withDayOfMonth(1).plus(it, ChronoUnit.MONTHS) }.mapNotNull { dateOf(it.year, it.monthValue, day) }
        return if (future) months.firstOrNull { !it.isBefore(today) } else months.lastOrNull { !it.isAfter(today) }
    }

    companion object {
        private const val NUMBER = "[0-9]{1,3}(?:[.,'][0-9]{3})+(?:[.,][0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?"
        /** Not "m", which is a million in English and a thousand of them in Indonesian. */
        private const val MILLION = "jt|juta|mio|million"
        private const val THOUSAND = "k|rb|rbu|ribu|thousand"
        private const val START = "(?<![\\p{L}\\p{N}])"
        private const val END = "(?![\\p{L}\\p{N}])"

        private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
        private fun words(vararg words: String) = regex("$START(?:${words.joinToString("|")})$END")

        private val CASH = setOf("cash", "tunai", "dompet", "wallet", "kas")
        /** In the names of many sources, so it says nothing about which one. */
        private val COMMON = setOf("bank", "card", "kartu", "account", "akun", "rekening", "tabungan", "savings", "my", "the", "and", "dan", "pay")
        private val INTO = setOf("into", "to", "ke")
        private val OUT_OF = setOf("from", "out of", "dari")
        private val WITH = setOf("paid with", "with", "using", "via", "by", "in", "on", "pakai", "pake", "lewat", "dengan", "di")

        private val SEPARATOR = regex("\\s*(?:[;\\n]|,(?=\\s))\\s*|\\s+(?:and|dan|sama|terus|lalu|then|plus|&|\\+)\\s+")
        /** A count is followed by what is counted. */
        private val COUNTED = Regex("\\s+\\p{L}{2,}")

        private val MONTHLY = words("(?:every|each|per) month", "monthly", "(?:tiap|setiap|per) bulan", "bulanan")
        private val SUBSCRIPTION = words("subscription", "subscribe", "langganan", "berlangganan")
        private val DUE = words("due(?: on| by)?", "jatuh tempo", "not paid yet", "unpaid", "belum dibayar", "belum bayar")
        private val REPAYS = words("repay", "repaid", "paid back", "pay back", "bayar (?:h?utang|pinjaman)", "lunas(?:i|in)?", "balikin", "mengembalikan")
        private val LENT = words("lent", "lend", "loaned", "(?:me)?minjam(?:kan|in)", "pinjam(?:kan|in)", "minjemin", "pinjemin", "(?:kasih|ngasih|beri) pinjam", "(?:ng|h)?utangin")
        private val BORROWED = words("borrowed", "borrow", "(?:me)?minjam", "pinjam", "minjem", "pinjem", "(?:ng|ber)?h?utang")
        private val INCOME = words(
            "salary", "paycheck", "wages?", "bonus", "received?", "got paid", "refund(?:ed)?", "earned", "income", "sold", "dividends?", "cashback", "commission",
            "gaji(?:an)?", "thr", "terima", "menerima", "diterima", "dapat", "dapet", "pemasukan", "pendapatan", "jual(?:an)?", "komisi", "dividen", "honor", "upah",
        )
        private val SPENT = words("bought", "buy", "spent", "paid for", "beli", "belanja", "bayar")
        private val MOVES = words(
            "transfer(?:red)?", "moved?", "top ?up", "withdr[ae]w", "deposit(?:ed)?", "pindah(?:kan|in)?", "tarik(?: tunai)?", "ambil tunai", "setor(?: tunai)?", "isi(?: saldo)?",
        )
        private val TOPS_UP = words("top ?up", "isi(?: saldo)?", "transfer(?:red)?", "deposit(?:ed)?", "setor(?: tunai)?")
        private val WITHDRAWS = words("withdr[ae]w", "tarik(?: tunai)?", "ambil tunai")

        private const val NAME = "\\p{L}[\\p{L}'.-]*(?:\\s+\\p{Lu}[\\p{L}'.-]*)?"
        private val PERSON = Regex("(?i:$START(?:to|from|ke|kepada|dari|sama|buat)\\s+)($NAME)")
        private val PAID_WITH = regex("$START(?:paid with|using|via|pakai|pake|lewat)\\s+(\\p{L}[\\p{L}\\p{N}]*(?:\\s+[\\p{L}\\p{N}]+)?)\\s*$")

        private val DAYS = listOf(
            words("day before yesterday", "(?:kemarin|kemaren) lusa") to -2L,
            words("yesterday", "last night", "kemarin", "kemaren", "semalam", "tadi malam") to -1L,
            words("today", "tonight", "this (?:morning|afternoon|evening)", "just now", "hari ini", "tadi(?: pagi| siang| sore)?", "barusan") to 0L,
            words("tomorrow", "besok") to 1L,
            words("lusa") to 2L,
        )
        /** Not "2 jam", which is how long it was, and not "jam 50rb", which is a watch. */
        private val CLOCK = regex(
            "(?<![\\p{L}\\p{N}.,:/])(?:(?<![0-9] )(jam|pukul|at|around)\\s+)?([01]?[0-9]|2[0-4])(?:([:.])([0-5][0-9]))?(?:\\s?(am|pm|a\\.m\\.|p\\.m\\.|pagi|siang|sore|malam)$END)?" +
                "(?![\\p{L}\\p{N}:%/]|[.,][0-9]|\\s?(?:$THOUSAND|$MILLION)$END)",
        )
        private val SURE_CLOCK = setOf("jam", "pukul")
        private val MORNING = words("breakfast", "this morning", "sarapan", "pagi", "subuh")
        private val EVENING = words("malam", "tadi malam", "semalam", "tonight", "last night", "evening", "dinner")
        private val AGO = regex("$START([0-9]{1,3}) (days?|weeks?|hari|minggu) (?:ago|(?:yang |yg )?lalu)$END")
        private val WEEKDAYS = listOf(
            setOf("monday", "senin"), setOf("tuesday", "selasa"), setOf("wednesday", "rabu"), setOf("thursday", "kamis"),
            setOf("friday", "jumat", "jum'at"), setOf("saturday", "sabtu"), setOf("sunday", "hari minggu"),
        )
        private val WEEKDAY = regex("$START(?:(last|next|on|hari|pada)\\s+)?(${WEEKDAYS.flatten().joinToString("|")})(?:\\s+(lalu|kemarin|kemaren|depan))?$END")

        /** By their first letters, in both languages. */
        private val MONTHS = listOf("jan", "feb", "mar", "apr", "may|mei", "jun", "jul", "aug|agu", "sep", "oct|okt", "nov", "dec|des")
        private const val MONTH = "jan(?:uary|uari)?|feb(?:ruary|ruari)?|mar(?:ch|et)?|apr(?:il)?|may|mei|june?|juni|july?|juli|aug(?:ust)?|agu(?:stus)?|agustus|sept?(?:ember)?|oct(?:ober)?|okt(?:ober)?|nov(?:ember)?|dec(?:ember)?|des(?:ember)?"
        private val ISO = regex("$START([0-9]{4})-([0-9]{2})-([0-9]{2})$END")
        private val DAY_MONTH = regex("$START(?:(?:on|the|pada|tgl|tanggal) )*([0-9]{1,2})(?:st|nd|rd|th)?(?: of)? ($MONTH)$END(?:,? (20[0-9]{2})$END)?")
        private val MONTH_DAY = regex("$START(?:on )?($MONTH) ([0-9]{1,2})(?:st|nd|rd|th)?(?![\\p{L}\\p{N}]|[.,][0-9])(?:,? (20[0-9]{2})$END)?")
        private val SLASHES = regex("$START(?:(?:on|tgl|tanggal) )?([0-9]{1,2})/([0-9]{1,2})(?:/((?:20)?[0-9]{2}))?(?![/\\p{L}\\p{N}])")
        private val DAY_ONLY = regex("$START(?:(?:on )?the ([0-9]{1,2})(?:st|nd|rd|th)|(?:pada )?(?:tgl|tanggal) ([0-9]{1,2}))$END")

        private fun monthOf(name: String): Int = MONTHS.indexOfFirst { month -> month.split('|').any { name.startsWith(it, ignoreCase = true) } } + 1

        private val TRIMMED = charArrayOf(' ', ',', '.', ';', ':', '-', '–', '(', ')', '=')
        /** Says that something was paid, which is known already. */
        private val LEADING = regex("^(?:i|we|saya|aku|gue|just|bought|buy|paid(?: for)?|pay|spent(?: on)?|got|beli|bayar|habis|for|on|untuk|buat|at|di|with|and|dan|the)(?=\\s|$)")
        private val TRAILING = regex("(?:^|\\s)(?:for|on|to|from|at|with|and|of|by|untuk|buat|di|ke|dari|dan|sama|pakai|pake|the)$")
    }
}
