package dev.djabari.growingexpensetracker.summary

import android.content.res.AssetManager
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.toArgb
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.summary.Summary.Total
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.DarkPalette
import dev.djabari.growingexpensetracker.ui.design.LightPalette
import dev.djabari.growingexpensetracker.ui.design.Palette
import java.io.Writer
import java.security.MessageDigest
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Base64
import java.util.Locale
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * A [Summary] as one HTML file that needs nothing else: no internet, no fonts, no pictures. All of it can be read without its
 * script, which adds searching, filtering and other exchange rates (assets/summary/page.js).
 *
 * Names and notes are the user's own, and may come from an import. So every one of them is escaped, and the page only allows the one
 * script whose hash it names, and no connection to anything.
 */
internal class SummaryPage(private val summary: Summary, private val words: SummaryWords, private val money: Money, private val today: LocalDate, private val assets: AssetManager) {
    private lateinit var out: Writer

    fun write(to: Writer) {
        out = to
        val script = asset("page.js")
        val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(script.toByteArray()))
        val period = words.period(summary)
        raw("<!DOCTYPE html>\n<html lang=\"${words.locale.toLanguageTag()}\">\n<head>\n<meta charset=\"utf-8\">\n")
        raw("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; script-src 'sha256-$hash'; base-uri 'none'; form-action 'none'\">\n")
        raw("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n<meta name=\"color-scheme\" content=\"light dark\">\n<meta name=\"robots\" content=\"noindex\">\n")
        raw("<title>${words[R.string.summary].safe()} · ${period.safe()}</title>\n<style>\n:root{${colors(LightPalette)}}\n@media (prefers-color-scheme:dark){:root{${colors(DarkPalette)}}}\n${asset("page.css")}</style>\n</head>\n")
        raw("<body data-main=\"${summary.main.safe()}\" data-money=\"${formats().safe()}\">\n")
        raw("<header><h1>${words[R.string.summary].safe()}</h1><p>${period.safe()}</p></header>\n<main>\n")
        totals()
        chart()
        accounts()
        categories(Direction.EXPENSE)
        categories(Direction.INCOME)
        loans()
        rates()
        raw("</main>\n<footer><ul>")
        words.notes(summary).forEach { raw("<li>${it.safe()}</li>") }
        raw("</ul><p>${words[R.string.summary_made, words.date(today)].safe()}</p></footer>\n<script>$script</script>\n</body>\n</html>\n")
        out.flush()
    }

    // ---------- What it is about ----------

    private fun totals() {
        raw("<section class=\"totals\"><dl>")
        fun item(@StringRes name: Int, total: Total, kind: String = "") = raw("<div class=\"$kind\"><dt>${words[name].safe()}</dt><dd>${amount(total)}</dd></div>")
        item(R.string.summary_worth_start, summary.atStart)
        item(R.string.income, summary.income, "in")
        item(R.string.expenses, summary.expenses, "out")
        if (summary.otherChanges.parts.any { it.value != 0L }) item(R.string.summary_other, summary.otherChanges)
        item(R.string.summary_worth_end, summary.atEnd, "end")
        raw("</dl></section>\n")
    }

    private fun chart() {
        val parts = summary.parts
        val isEmpty = parts.all { part -> (part.income.parts.values + part.expenses.parts.values).all { it == 0L } }
        if (parts.size < 2 || isEmpty) return
        // The largest of both share the height of the chart.
        val up = parts.maxOf { it.income.amount }
        val down = parts.maxOf { it.expenses.amount }
        val largest = up + down
        raw("<section class=\"chart\"><h2>${words[R.string.income_and_expenses].safe()}</h2>")
        raw("<p class=\"key\"><span class=\"in\">${words[R.string.income].safe()}</span><span class=\"out\">${words[R.string.expenses].safe()}</span></p><div class=\"bars\" data-scale style=\"--up:${share(up, largest)};--down:${share(down, largest)}\">")
        parts.forEach { part ->
            val year = if (summary.dividedInto == Summary.Parts.MONTHS && (part == parts.first() || part.first.monthValue == 1)) "${part.first.year}" else ""
            raw("<button type=\"button\" aria-pressed=\"false\" data-from=\"${part.first}\" data-to=\"${part.last}\" data-name=\"${words.name(part, summary.dividedInto).safe()}\">")
            raw("<i class=\"in\" ${data(part.income)} style=\"--size:${share(part.income.amount, largest)}\"></i><i class=\"out\" ${data(part.expenses)} style=\"--size:${share(part.expenses.amount, largest)}\"></i>")
            raw("<span>${words.short(part, summary.dividedInto).safe()}<small>$year</small></span></button>")
        }
        val hint = when (summary.dividedInto) {
            Summary.Parts.DAYS -> R.string.summary_per_day
            Summary.Parts.MONTHS -> R.string.summary_per_month
            Summary.Parts.YEARS -> R.string.summary_per_year
        }
        raw("</div><p class=\"hint\" aria-live=\"polite\">${words[hint].safe()}</p></section>\n")
    }

    private fun categories(direction: Direction) {
        val categories = summary.categories(direction)
        if (categories.isEmpty()) return
        val kind = if (direction == Direction.INCOME) "in" else "out"
        val largest = categories.first().total.amount
        val all = categories.sumOf { it.total.amount }
        raw("<section class=\"categories $kind\"><h2>${words.byCategory(direction).safe()}</h2><ul data-scale data-share>")
        categories.forEach { category ->
            raw("<li><button type=\"button\" aria-pressed=\"false\" data-category=\"${category.id}\" data-type=\"${if (direction == Direction.INCOME) "income" else "expense"}\">")
            raw("<span class=\"name\">${category.name.safe()}</span>${amount(category.total)}<span class=\"bar\"><i class=\"$kind\" ${data(category.total)} style=\"--size:${share(category.total.amount, largest)}\"></i></span>")
            raw("<small class=\"share\">${percent(category.total.amount, all)}</small></button></li>")
        }
        raw("</ul></section>\n")
    }

    private fun loans() {
        if (summary.loans.isEmpty()) return
        raw("<section class=\"loans\"><h2>${words[R.string.loans].safe()}</h2>")
        listOf(true to R.string.owed_to_you, false to R.string.you_owe).forEach { (isLent, name) ->
            val some = summary.loans.filter { it.isLent == isLent }
            if (some.isEmpty()) return@forEach
            raw("<h3>${words[name].safe()}</h3><ul>")
            some.forEach { loan ->
                val own = money.of(loan.currency)
                raw("<li><span class=\"name\">${loan.name.safe()}</span><b>${own.format(loan.left).safe()}</b><small>${words.about(loan, own.format(loan.amount)).safe()}</small></li>")
            }
            raw("</ul>")
        }
        raw("</section>\n")
    }

    private fun rates() {
        if (summary.rates.isEmpty()) return
        raw("<section class=\"rates needs-script\"><h2>${words[R.string.summary_rates].safe()}</h2>")
        summary.rates.forEach { (currency, rate) ->
            raw("<label>1 ${currency.safe()} = <input inputmode=\"decimal\" autocomplete=\"off\" data-currency=\"${currency.safe()}\" data-rate=\"${rate?.toPlainString().orEmpty()}\" value=\"${rate?.let(words::rate).orEmpty()}\"> ${summary.main.safe()}</label>")
        }
        raw("<p class=\"hint\">${words[R.string.summary_rates_change].safe()}</p></section>\n")
    }

    // ---------- Every account ----------

    private fun accounts() {
        // The longest amount, so that all of them have their column, and none is broken in the middle.
        val longest = summary.accounts.maxOfOrNull { account -> money.of(account.currency).let { own -> listOf(account.opening, account.moneyIn, account.moneyOut, account.closing).maxOf { own.format(it).length } } } ?: 0
        raw("<section class=\"accounts\" style=\"--wide:$longest\"><h2>${words[R.string.accounts].safe()}</h2>\n")
        controls()
        summary.accounts.forEach(::account)
        raw("<p class=\"none\" hidden>${words[R.string.summary_no_match].safe()}</p></section>\n")
    }

    private fun controls() {
        raw("<div class=\"controls needs-script\"><input type=\"search\" autocomplete=\"off\" placeholder=\"${words[R.string.search_history].safe()}\" aria-label=\"${words[R.string.search].safe()}\">")
        raw("<div class=\"chips\">")
        listOf("" to R.string.all, "income" to R.string.income, "expense" to R.string.expenses, "transfer" to R.string.summary_transfers).forEach { (type, name) ->
            raw("<button type=\"button\" data-type=\"$type\" aria-pressed=\"${type.isEmpty()}\">${words[name].safe()}</button>")
        }
        raw("</div><div class=\"selects\">")
        select("account", R.string.account, R.string.all_accounts, summary.accounts.map { it.id to it.name })
        val used = (summary.categories(Direction.EXPENSE) + summary.categories(Direction.INCOME)).distinctBy { it.id }.sortedBy { it.name.lowercase() }
        select("category", R.string.category, R.string.rule_every, used.map { it.id to it.name })
        raw("</div><div class=\"result\"><p aria-live=\"polite\" data-one=\"${words.transactions(1).safe()}\" data-more=\"${words.transactions(2).safe()}\"></p><button type=\"button\" class=\"clear\" hidden>${words[R.string.summary_all].safe()}</button>")
        raw("<button type=\"button\" class=\"unfold\" data-fold=\"${words[R.string.summary_fold].safe()}\">${words[R.string.summary_unfold].safe()}</button></div></div>\n")
    }

    private fun select(name: String, @StringRes label: Int, @StringRes all: Int, options: List<Pair<Long, String>>) {
        raw("<select name=\"$name\" aria-label=\"${words[label].safe()}\"><option value=\"\">${words[all].safe()}</option>")
        options.forEach { (id, text) -> raw("<option value=\"$id\">${text.safe()}</option>") }
        raw("</select>")
    }

    private fun account(account: Summary.Account) {
        val own = money.of(account.currency)
        fun number(@StringRes name: Int, amount: Long, kind: String) = raw("<span class=\"$kind\"><small>${words[name].safe()}</small>${own.format(amount).safe()}</span>")
        raw("<details data-account=\"${account.id}\" data-currency=\"${account.currency.safe()}\"><summary><span class=\"name\">${account.name.safe()}</span>")
        number(R.string.summary_start, account.opening, "start")
        number(R.string.summary_in, account.moneyIn, "in")
        number(R.string.summary_out, account.moneyOut, "out")
        number(R.string.summary_end, account.closing, "end")
        raw("</summary>\n")
        if (account.lines.isEmpty()) raw("<p class=\"empty\">${words[R.string.summary_nothing].safe()}</p>")
        account.lines.groupBy { YearMonth.from(it.date) }.forEach { (month, lines) ->
            raw("<section class=\"month\"><h3>${words.month(month.atDay(1)).safe()}</h3><ul>\n")
            lines.forEach { line(it, own) }
            raw("</ul></section>\n")
        }
        raw("</details>\n")
    }

    private fun line(line: Summary.Line, own: Money) {
        val category = line.category?.let { " data-category=\"$it\"" }.orEmpty()
        raw("<li data-id=\"${line.id}\" data-date=\"${line.date}\" data-type=\"${line.type.name.lowercase()}\"$category data-amount=\"${line.amount}\"><time datetime=\"${line.date}\">${words.day(line.date).safe()}</time>")
        raw("<span class=\"name\">${line.title.safe()}</span>")
        if (line.about.isNotEmpty()) raw("<span class=\"about\">${line.about.safe()}</span>")
        raw("<b class=\"${if (line.amount < 0) "out" else "in"}\">${if (line.amount < 0) "" else "+"}${own.plain(line.amount).safe()}</b><span class=\"left\">${own.plain(line.balance).safe()}</span></li>\n")
    }

    // ---------- Numbers ----------

    private fun amount(total: Total) = "<b ${data(total)}>${money.format(total.amount).safe()}</b>"

    /** What the script needs to convert it with another rate. */
    private fun data(total: Total): String = "data-parts=\"${total.parts.filterValues { it != 0L }.entries.joinToString(" ") { "${it.key}:${it.value}" }.safe()}\""

    /** What isn't 0 can always be seen. */
    private fun share(part: Long, of: Long): String = if (of <= 0 || part <= 0) "0" else "%.4f".format(Locale.ROOT, (part.toDouble() / of).coerceIn(0.015, 1.0))
    private fun percent(part: Long, of: Long): String = NumberFormat.getPercentInstance(words.locale).format(if (of <= 0) 0.0 else part.toDouble() / of).safe()

    /** How the script writes an amount of each currency, the same way as [Money]. */
    private fun formats(): String = buildJsonObject {
        put("decimals", money.decimals)
        putJsonObject("currencies") {
            (listOf(summary.main) + summary.accounts.map { it.currency }).distinct().forEach { code ->
                val own = money.of(code)
                val (before, after) = own.withSymbol("#").split('#')
                putJsonObject(code) {
                    put("before", before)
                    put("after", after)
                    put("least", minOf(own.decimals, own.usualDecimals))
                    put("hides", own.hidesEmptyDecimals)
                }
            }
        }
    }.toString()

    private fun colors(palette: Palette): String = mapOf(
        "background" to palette.background, "panel" to palette.panel, "quiet" to palette.quiet, "line" to palette.line, "ink" to palette.ink, "muted" to palette.mutedInk,
        "primary" to palette.primary, "hero" to palette.hero, "on-hero" to palette.onHero, "muted-on-hero" to palette.mutedOnHero,
        "chosen" to palette.selected.container, "on-chosen" to palette.selected.content, "in" to palette.income.content, "out" to palette.expense,
    ).entries.joinToString(";") { (name, color) -> "--$name:#%06x".format(color.toArgb() and 0xFFFFFF) }

    private fun asset(name: String) = assets.open("summary/$name").bufferedReader().use { it.readText() }
    private fun raw(html: String) = out.write(html)

    companion object {
        const val TYPE = "text/html"

        /** For the text of an element and for a value in double quotes. */
        internal fun String.safe(): String = buildString(length) {
            for (char in this@safe) when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                // HTML has no way to write these.
                in '\u0000'..'\u0008', '\u000b', '\u000c', in '\u000e'..'\u001f', '\u007f' -> append(' ')
                else -> append(char)
            }
        }
    }
}
