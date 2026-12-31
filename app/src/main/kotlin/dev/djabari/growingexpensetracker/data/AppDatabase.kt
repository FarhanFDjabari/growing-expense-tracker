package dev.djabari.growingexpensetracker.data

import androidx.room3.AutoMigration
import androidx.room3.ColumnInfo
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Update
import androidx.room3.Upsert
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import calculation.BudgetCycle
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import java.time.LocalDate
import java.time.LocalTime

// Balances, totals, debts and net worth are never stored. calculation.Ledger works them out.
// Amounts are whole numbers in minor units (cents).

@Entity(tableName = "sources")
data class SourceRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val openingBalance: Long,
    /** Added in version 9. Before, everything was in the one of the settings. */
    @ColumnInfo(defaultValue = "") val currency: String,
)

@Entity(tableName = "categories")
data class CategoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
)

@Entity(tableName = "budget_posts")
data class BudgetPostRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val spendingLimit: Long,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val cycle: BudgetCycle,
    val rule: RuleType,
    /** Added in version 9. */
    @ColumnInfo(defaultValue = "") val currency: String,
    /** The IDs of the sources it counts, with spaces between them. Null means all. Added in version 13. */
    val sourceIds: String?,
)

enum class RuleType { EVERY, ONLY, EXCEPT, CHOSEN }

/** A category named by a budget post's ONLY or EXCEPT rule. */
@Entity(tableName = "budget_post_categories", primaryKeys = ["budgetPostId", "categoryId"])
data class BudgetPostCategoryRow(val budgetPostId: Long, val categoryId: Long)

@Entity(tableName = "transactions")
data class TransactionRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val amount: Long,
    val direction: Direction,
    val kind: Kind,
    val sourceId: Long,
    val date: LocalDate,
    val categoryId: Long?,
    val toSourceId: Long?,
    val loanId: Long?,
    val budgetPostId: Long?,
    val dueDate: LocalDate?,
    val paid: Boolean,
    // The fields below belong to the app. The calculation core doesn't know them.
    val notes: String,
    val person: String?,
    val repeatEvery: RepeatEvery?,
    val repeatStart: LocalDate?,
    val repeatNext: LocalDate?,
    /** The first transaction of the series this one was copied from. Added in version 2. */
    val repeatSeries: Long?,
    /** What a transfer to a source in another currency brought there. Added in version 9. */
    val arrived: Long?,
    /** Added in version 11, so older ones have none. */
    val time: LocalTime?,
    /** The IDs of the budget posts that don't count it, with spaces between them. Added in version 13. */
    @ColumnInfo(defaultValue = "") val outsideBudgets: String,
    /** Added in version 14. */
    @ColumnInfo(defaultValue = "0") val skipped: Boolean,
    /** What [Attachment.toText] makes of them. The files are in the [AttachmentStore]. Added in version 15. */
    @ColumnInfo(defaultValue = "") val attachments: String,
)

/** App-wide settings. There is one row, created when the currency is chosen. Added in version 2. */
@Entity(tableName = "settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    val currency: String,
    /** Kept with the code, so an Android update that changes a currency can't change what stored amounts mean. */
    val decimals: Int,
    val countLoansInTotals: Boolean,
)

/** What 1 US dollar was in this currency on that day, from a public table. Added in version 9. */
@Entity(tableName = "rates")
data class RateRow(
    @PrimaryKey val currency: String,
    /** As text, because it isn't a whole number. */
    val perDollar: String,
    val date: LocalDate,
)

/** A rate the user entered: 1 [currency] is [rate] [other]. Added in version 9. */
@Entity(tableName = "own_rates", primaryKeys = ["currency", "other"])
data class OwnRateRow(val currency: String, val other: String, val rate: String)

/** The user's interface as JSON. One row, or none before a layout is chosen. Added in version 3. */
@Entity(tableName = "interface")
data class InterfaceRow(
    @PrimaryKey val id: Int = 1,
    val json: String,
    /** The interface before the last change made in the chat, for undo. Added in version 4. */
    val previousJson: String?,
)

/** The conversation with the AI. Only on this device. Added in version 4. */
@Entity(tableName = "chat_messages")
data class ChatMessageRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val fromUser: Boolean,
    val text: String,
    val outcome: ChangeOutcome?,
    /** What the change added, moved and so on, as JSON. */
    val changes: String?,
    /** What the user told about a payment, for the form it belongs in. Added in version 10. */
    val line: String?,
    /** Whether everything the app can do is shown with it. What that is gets worked out when it is seen. Added in version 8. */
    @ColumnInfo(defaultValue = "0") val overview: Boolean,
    /** What became of the settings the user wanted changed, as JSON. Added in version 12. */
    val settings: String?,
)

/** A payment found in a notification, until the user saves or dismisses it, or for 3 days. Only on this device. Added in version 6. */
@Entity(tableName = "found_payments")
data class FoundPaymentRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    /** The package name of the app that showed it. */
    val app: String,
    val appName: String,
    val text: String,
    /** With a point as the decimal separator. */
    val amount: String,
    val income: Boolean,
    /** Who was paid, or who paid. */
    val name: String?,
    val date: LocalDate,
    /** In milliseconds. */
    val time: Long,
    /** Added in version 9. */
    @ColumnInfo(defaultValue = "") val currency: String,
    /** What the user called the account and the category, if they said it to an assistant. Added in version 16. */
    @ColumnInfo(defaultValue = "") val account: String = "",
    @ColumnInfo(defaultValue = "") val category: String = "",
)

@Dao
interface PaymentDao {
    @Query("SELECT * FROM found_payments ORDER BY time DESC, id DESC")
    suspend fun all(): List<FoundPaymentRow>

    @Query("SELECT COUNT(*) FROM found_payments WHERE app = :app AND text = :text AND time >= :since")
    suspend fun countSince(app: String, text: String, since: Long): Int

    @Insert suspend fun insert(row: FoundPaymentRow): Long

    @Query("DELETE FROM found_payments WHERE id = :id")
    suspend fun delete(id: Long)

    /** Returns how many there were. */
    @Query("DELETE FROM found_payments WHERE time < :time")
    suspend fun deleteBefore(time: Long): Int
}

/** What became of a change the AI made. */
enum class ChangeOutcome { APPLIED, UNDONE, DECLINED }

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY id")
    suspend fun messages(): List<ChatMessageRow>

    @Insert suspend fun insert(row: ChatMessageRow): Long
    @Update suspend fun update(row: ChatMessageRow)

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}

@Dao
interface InterfaceDao {
    @Query("SELECT * FROM interface")
    suspend fun get(): InterfaceRow?

    @Upsert suspend fun save(row: InterfaceRow)
}

/** Dates are stored as text such as 2026-12-24. */
object DateConverter {
    @ColumnTypeConverter
    fun toText(date: LocalDate): String = date.toString()

    @ColumnTypeConverter
    fun toDate(text: String): LocalDate = LocalDate.parse(text)

    @ColumnTypeConverter
    fun toText(time: LocalTime?): String? = time?.toString()

    @ColumnTypeConverter
    fun toTime(text: String?): LocalTime? = text?.let(LocalTime::parse)
}

/** Only [LedgerStore] may use this, because it checks every change first. */
@Dao
interface LedgerDao {
    @Query("SELECT * FROM sources ORDER BY id")
    suspend fun sources(): List<SourceRow>

    @Query("SELECT * FROM categories ORDER BY id")
    suspend fun categories(): List<CategoryRow>

    @Query("SELECT * FROM budget_posts ORDER BY id")
    suspend fun budgetPosts(): List<BudgetPostRow>

    @Query("SELECT * FROM budget_post_categories")
    suspend fun budgetPostCategories(): List<BudgetPostCategoryRow>

    @Query("SELECT * FROM transactions ORDER BY id")
    suspend fun transactions(): List<TransactionRow>

    @Query("SELECT * FROM settings")
    suspend fun settings(): SettingsRow?

    @Query("SELECT * FROM rates") suspend fun rates(): List<RateRow>
    @Query("SELECT * FROM own_rates") suspend fun ownRates(): List<OwnRateRow>
    @Query("DELETE FROM rates") suspend fun deleteRates()
    @Query("DELETE FROM own_rates") suspend fun deleteOwnRates()
    @Insert suspend fun insertRates(rows: List<RateRow>)
    @Insert suspend fun insertOwnRates(rows: List<OwnRateRow>)

    @Insert suspend fun insert(row: SettingsRow)
    @Update suspend fun update(row: SettingsRow)

    @Insert suspend fun insert(row: SourceRow): Long
    @Insert suspend fun insert(row: CategoryRow): Long
    @Insert suspend fun insert(row: BudgetPostRow): Long
    @Insert suspend fun insert(rows: List<BudgetPostCategoryRow>)
    @Insert suspend fun insert(row: TransactionRow): Long
    @Insert suspend fun insertTransactions(rows: List<TransactionRow>)

    // Only to change how many decimals amounts are stored with.
    @Query("UPDATE sources SET openingBalance = openingBalance * :up / :down") suspend fun scaleSources(up: Long, down: Long)
    @Query("UPDATE budget_posts SET spendingLimit = spendingLimit * :up / :down") suspend fun scaleBudgetPosts(up: Long, down: Long)
    @Query("UPDATE transactions SET amount = amount * :up / :down, arrived = arrived * :up / :down") suspend fun scaleTransactions(up: Long, down: Long)

    @Query("UPDATE sources SET currency = :code WHERE currency = ''") suspend fun nameSourceCurrency(code: String)
    @Query("UPDATE budget_posts SET currency = :code WHERE currency = ''") suspend fun nameBudgetCurrency(code: String)

    // Only to replace everything with an imported file.
    @Query("DELETE FROM settings") suspend fun deleteSettings()
    @Query("DELETE FROM sources") suspend fun deleteSources()
    @Query("DELETE FROM categories") suspend fun deleteCategories()
    @Query("DELETE FROM budget_posts") suspend fun deleteBudgetPosts()
    @Query("DELETE FROM budget_post_categories") suspend fun deleteBudgetPostCategories()
    @Query("DELETE FROM transactions") suspend fun deleteTransactions()

    @Update suspend fun update(row: SourceRow)
    @Update suspend fun update(row: CategoryRow)
    @Update suspend fun update(row: BudgetPostRow)
    @Update suspend fun update(row: TransactionRow)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun deleteSource(id: Long)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("DELETE FROM budget_posts WHERE id = :id")
    suspend fun deleteBudgetPost(id: Long)

    @Query("DELETE FROM budget_post_categories WHERE budgetPostId = :budgetPostId")
    suspend fun deleteBudgetPostCategories(budgetPostId: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: Long)
}

/**
 * On newer phones a currency such as IDR was stored without decimals, so cents couldn't be recorded. Every amount
 * keeps its value: 45000 becomes 45000.00.
 *
 * Budgets now count by category on their own. An expense is only assigned to a budget that counts chosen ones, and
 * no budget did that before.
 */
class ToVersion7 : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("UPDATE transactions SET budgetPostId = NULL")
        addDecimals(connection)
    }

    private suspend fun addDecimals(connection: SQLiteConnection) {
        val amounts = listOf("sources" to "openingBalance", "budget_posts" to "spendingLimit", "transactions" to "amount")
        suspend fun exists(query: String) = connection.prepare("SELECT EXISTS ($query)").use { it.step() && it.getLong(0) == 1L }
        if (!exists("SELECT 1 FROM settings WHERE decimals = 0")) return
        // An amount this large would be more than the Ledger accepts, and then nothing could be opened anymore.
        if (amounts.any { (table, column) -> exists("SELECT 1 FROM $table WHERE abs($column) > ${Ledger.MAX_AMOUNT / 100}") }) return
        amounts.forEach { (table, column) -> connection.execSQL("UPDATE $table SET $column = $column * 100") }
        connection.execSQL("UPDATE settings SET decimals = 2")
    }
}

/** Until now, every amount was in the currency of the settings. */
class ToVersion9 : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) = listOf("sources", "budget_posts", "found_payments").forEach {
        connection.execSQL("UPDATE $it SET currency = coalesce((SELECT currency FROM settings), '')")
    }
}

/** Transactions that were filled in inside the chat. Since then, that happens in the form. */
@DeleteColumn(tableName = "chat_messages", columnName = "entries")
class ToVersion10 : AutoMigrationSpec

@Database(
    version = 16,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7, spec = ToVersion7::class),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9, spec = ToVersion9::class),
        AutoMigration(from = 9, to = 10, spec = ToVersion10::class),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
    ],
    entities = [
        SourceRow::class,
        CategoryRow::class,
        BudgetPostRow::class,
        BudgetPostCategoryRow::class,
        TransactionRow::class,
        SettingsRow::class,
        RateRow::class,
        OwnRateRow::class,
        InterfaceRow::class,
        ChatMessageRow::class,
        FoundPaymentRow::class,
    ],
)
@ColumnTypeConverters(DateConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun interfaceDao(): InterfaceDao
    abstract fun chatDao(): ChatDao
    abstract fun paymentDao(): PaymentDao
}
