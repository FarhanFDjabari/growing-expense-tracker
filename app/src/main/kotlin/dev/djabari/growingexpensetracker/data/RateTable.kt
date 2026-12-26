package dev.djabari.growingexpensetracker.data

import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.Currency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** What 1 US dollar is in every currency, on [date]. */
data class RateTable(val date: LocalDate, val perDollar: Map<String, BigDecimal>) {
    companion object {
        /** Null if [json] isn't such a table. Only what is money on this phone is kept: the table also has metals and coins. */
        fun parse(json: String): RateTable? {
            val money = Currency.getAvailableCurrencies().map { it.currencyCode }.toSet()
            return try {
                val table = Json.parseToJsonElement(json).jsonObject
                val date = LocalDate.parse((table["date"] as JsonPrimitive).content)
                val rates = (table["usd"] as JsonObject).entries.mapNotNull { (code, value) ->
                    val rate = (value as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
                    if (rate != null && code.uppercase() in money) code.uppercase() to rate else null
                }.toMap()
                RateTable(date, rates).takeIf { rates.isNotEmpty() }
            } catch (_: SerializationException) {
                null
            } catch (_: RuntimeException) {
                // Not the fields this app knows, or not a date.
                null
            }
        }
    }
}

fun interface RateSource {
    /** Null without a connection. */
    suspend fun latest(): RateTable?
}

/**
 * The free table of github.com/fawazahmed0/exchange-api, which needs no key. It is always the whole table, so nobody learns
 * which currencies someone uses. The second address is the one the project gives for when the first can't be reached.
 */
object PublicRates : RateSource {
    private val ADDRESSES = listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json",
        "https://latest.currency-api.pages.dev/v1/currencies/usd.min.json",
    )
    private const val MOST_BYTES = 1_000_000

    override suspend fun latest(): RateTable? = withContext(Dispatchers.IO) { ADDRESSES.firstNotNullOfOrNull { get(it)?.let(RateTable::parse) } }

    private fun get(address: String): String? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode == HttpURLConnection.HTTP_OK) connection.inputStream.use { it.readNBytesUpTo(MOST_BYTES) } else null
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private fun java.io.InputStream.readNBytesUpTo(most: Int): String? {
        val bytes = java.io.ByteArrayOutputStream()
        val part = ByteArray(8_192)
        while (true) {
            val count = read(part)
            if (count < 0) return bytes.toString("UTF-8")
            bytes.write(part, 0, count)
            if (bytes.size() > most) return null
        }
    }
}

/** Keeps the table of [store] up to date. It is only downloaded for someone who has more than one currency. */
class RateKeeper(private val store: LedgerStore, private val source: RateSource, private val clock: Clock = Clock.systemUTC()) {
    private val oneAtATime = Mutex()
    private var tried: Instant? = null

    /**
     * Once the table is a day old, at most once an hour. With [now], because the user asked or is choosing another currency,
     * at once. Returns whether there is a table of today or yesterday.
     */
    suspend fun refresh(now: Boolean = false): Boolean = oneAtATime.withLock {
        val book = store.book.value ?: return@withLock false
        val today = LocalDate.now(clock)
        fun isFresh() = (store.book.value?.rates?.date ?: LocalDate.MIN) >= today.minusDays(1)
        val isDue = (book.rates.date ?: LocalDate.MIN) < today && tried?.let { Duration.between(it, clock.instant()) < PAUSE } != true
        if (if (now) isFresh() && !isDue else book.currencies.size < 2 || !isDue) return@withLock isFresh()
        tried = clock.instant()
        source.latest()?.let { store.saveRates(it.perDollar, it.date) }
        isFresh()
    }

    private companion object {
        val PAUSE: Duration = Duration.ofHours(1)
    }
}
