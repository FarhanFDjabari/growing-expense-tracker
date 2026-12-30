package dev.djabari.growingexpensetracker.assistant

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionDeniedException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionStringValueConstraint
import androidx.core.net.toUri
import calculation.Direction
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.Destination
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.ui.read
import java.time.LocalDate
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * What Android offers to assistants in the name of this app. The comments of the functions are what an assistant reads, so
 * they say what happens and nothing about how. [Assistant] does the work.
 *
 * A build step makes AssistantService from this class, which is what the manifest names.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(serviceName = "AssistantService", appFunctionXmlFileName = "assistant_functions")
abstract class AssistantFunctions : AppFunctionService() {
    @Inject internal lateinit var assistant: Assistant

    /**
     * Records money that the user has spent or received in their expense tracker.
     *
     * @param amount The amount in digits, such as 45000 or 12.5, with a point only before decimals.
     * @param type Whether it was spent (expense) or received (income).
     * @param note What it was for, in the user's words, such as "lunch".
     * @param category The name of the user's category, if they said one.
     * @param account The name of the account, card or wallet it was paid from or received in, if they said one.
     * @param currency The three-letter code of the currency, such as IDR, if they said one.
     * @param date The day it happened, if it wasn't today.
     * @return What was recorded, or that the payment waits in the app because an account or category isn't clear.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun addTransaction(
        amount: String, @AppFunctionStringValueConstraint(enumValues = [EXPENSE, INCOME]) type: String, note: String? = null, category: String? = null,
        account: String? = null, currency: String? = null, date: LocalDate? = null,
    ): String = reply {
        val direction = when (type.trim().lowercase()) {
            EXPENSE -> Direction.EXPENSE
            INCOME -> Direction.INCOME
            else -> throw AppFunctionInvalidArgumentException("The type has to be $EXPENSE or $INCOME.")
        }
        add(AssistantEntry(amount, direction, note, category, account, currency, date))
    }.message

    /**
     * Changes one setting of the user's expense tracker. Settings that need a permission, a folder or an account aren't
     * changed. For those, the result has the place in the app where the user can do it.
     *
     * @param setting What to change: reminders (notifications about unpaid bills), reminder_days_before (how many days before
     * a bill is due they start), reminder_time, shake (shaking the phone opens the quick entry), decimals (of amounts),
     * count_loans (whether money lent and borrowed counts in totals), folder_backup and drive_backup (automatic backups),
     * folder_backup_every and drive_backup_every (how often they start a new file), gemini_nano (the AI on the phone),
     * payments_from_notifications, language, or main_currency.
     * @param value The new value: on or off. For reminder_days_before: 0, 1, 3, 7. For reminder_time: 08:00, 09:00, 12:00, 18:00,
     * 20:00. For decimals: 0, 1, 2, 3, 4. For folder_backup_every and drive_backup_every: day, week, month, year. For language:
     * english, indonesian, phone. For main_currency: choose.
     * @return What became of it.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun changeSetting(
        @AppFunctionStringValueConstraint(
            enumValues = [
                "folder_backup", "folder_backup_every", "drive_backup", "drive_backup_every", "gemini_nano", "reminders", "reminder_days_before", "reminder_time",
                "shake", "decimals", "count_loans", "payments_from_notifications", "language", "main_currency",
            ],
        ) setting: String,
        value: String,
    ): SettingResult = reply { change(setting, value) }.let { SettingResult(it.message, it.open?.intent(this)) }

    /**
     * Opens a screen of the user's expense tracker, where they can look at their money themselves.
     *
     * @param screen The screen: history (all transactions), bills (bills and subscriptions), budgets, accounts, loans (money lent
     * and borrowed), charts (net worth and spending), categories, payments_to_check (found, but not saved yet), settings,
     * reminders, currencies, or payment_notifications (the apps whose notifications are read).
     * @return What opens it.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun openScreen(
        @AppFunctionStringValueConstraint(
            enumValues = [
                "history", "bills", "budgets", "accounts", "loans", "charts", "categories", "payments_to_check", "settings", "reminders", "currencies",
                "payment_notifications",
            ],
        ) screen: String,
    ): PendingIntent = reply { open(screen) }.open!!.intent(this)

    /**
     * Shows a part on a screen of the user's expense tracker, such as the budgets at the top of the start screen. A part that is
     * on another screen moves there. The rest of the layout stays as it is.
     *
     * @param part What to show: net_worth (one number), income_and_expenses (of this month), budgets, accounts, bills (the next
     * ones), recent_transactions, loans (money lent and borrowed), net_worth_chart, spending_summary, spending_by_category,
     * income_by_category, or categories.
     * @param screen Where to show it, if the user said it: start (the first tab), history, budgets, accounts, charts, bills, or
     * loans. If there is none, what belongs there gets a new tab.
     * @param position Whether it goes to the top or the bottom of the screen, if the user said it.
     * @param below The part it goes directly below, if the user said one.
     * @return What became of it.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun showPart(
        @AppFunctionStringValueConstraint(
            enumValues = [
                "net_worth", "income_and_expenses", "budgets", "accounts", "bills", "recent_transactions", "loans", "net_worth_chart", "spending_summary",
                "spending_by_category", "income_by_category", "categories",
            ],
        ) part: String,
        @AppFunctionStringValueConstraint(enumValues = ["start", "history", "budgets", "accounts", "charts", "bills", "loans"]) screen: String? = null,
        @AppFunctionStringValueConstraint(enumValues = ["top", "bottom"]) position: String? = null,
        @AppFunctionStringValueConstraint(
            enumValues = [
                "net_worth", "income_and_expenses", "budgets", "accounts", "bills", "recent_transactions", "loans", "net_worth_chart", "spending_summary",
                "spending_by_category", "income_by_category", "categories",
            ],
        ) below: String? = null,
    ): String = reply { showPart(part, screen, position, below) }.message

    /**
     * Takes a part away from a screen of the user's expense tracker. Nothing the user recorded is deleted.
     *
     * @param part What to take away, such as budgets, or bills for the next ones.
     * @param screen The screen it is on, if the user said it. start is the first tab.
     * @return What became of it.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun hidePart(
        @AppFunctionStringValueConstraint(
            enumValues = [
                "net_worth", "income_and_expenses", "budgets", "accounts", "bills", "recent_transactions", "loans", "net_worth_chart", "spending_summary",
                "spending_by_category", "income_by_category", "categories",
            ],
        ) part: String,
        @AppFunctionStringValueConstraint(enumValues = ["start", "history", "budgets", "accounts", "charts", "bills", "loans"]) screen: String? = null,
    ): String = reply { hidePart(part, screen) }.message

    /**
     * Replaces the whole layout of the user's expense tracker with a ready-made one. Nothing the user recorded is deleted.
     *
     * @param layout The new layout: basic (what was spent, and the accounts), bills (only bills and subscriptions), budgets
     * (income, expenses, budgets and accounts), or full (a tab for everything, with charts and loans).
     * @return What became of it.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun chooseLayout(
        @AppFunctionStringValueConstraint(enumValues = ["basic", "bills", "budgets", "full"]) layout: String,
    ): String = reply { chooseLayout(layout) }.message

    /**
     * Takes back the last payment, setting or part of the layout that an assistant added or changed in the user's expense tracker,
     * if that was within the last hour.
     *
     * @return What was taken back.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun undoLastChange(): String = reply { undo() }.message

    /** Android calls the functions on the main thread. */
    private suspend fun reply(work: suspend Assistant.() -> Reply): Reply.Done = withContext(Dispatchers.Default) {
        when (val reply = assistant.work()) {
            is Reply.Done -> reply
            is Reply.Refused -> throw when (reply.why) {
                Reply.Why.OFF, Reply.Why.LOCKED -> AppFunctionDeniedException(reply.message)
                Reply.Why.NOT_READY -> AppFunctionNotSupportedException(reply.message)
                Reply.Why.INVALID -> AppFunctionInvalidArgumentException(reply.message)
                Reply.Why.NOT_FOUND -> AppFunctionElementNotFoundException(reply.message)
            }
        }
    }

    private companion object {
        const val EXPENSE = "expense"
        const val INCOME = "income"
    }
}

/** What became of changing a setting. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SettingResult(
    /** Whether it was changed. */
    val message: String,
    /** Where the user can do it themselves in the app, if only they can. */
    val openApp: PendingIntent? = null,
)

/** Opens the app there. It can't be changed by who gets it. */
private fun Destination.intent(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0,
    // The data tells two of them apart, which the extra doesn't.
    Intent(context, MainActivity::class.java).setAction(MainActivity.SHOW).setData("screen:$name".toUri()).putExtra(MainActivity.DESTINATION, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

class AssetLayouts(private val context: Context) : Layouts {
    override fun read(layout: ReadyLayout): InterfaceSpec = layout.read(context.assets)
    override fun words(): Map<String, String> = Language.wordsOfLayouts(Language.localized(context))
}

class AndroidFunctionList(private val context: Context) : FunctionList {
    private val manager by lazy { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) AppFunctionManager.getInstance(context) else null }
    override val isAvailable: Boolean get() = manager != null

    override suspend fun offer(on: Boolean) {
        val manager = manager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
        val state = if (on) AppFunctionManager.APP_FUNCTION_STATE_ENABLED else AppFunctionManager.APP_FUNCTION_STATE_DISABLED
        // For some time after an installation, Android doesn't know the functions yet.
        repeat(TRIES) { attempt ->
            try {
                functions().forEach { manager.setAppFunctionEnabled(it, state) }
                return
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                // It throws several kinds, and none can be fixed here. The app checks its own switch as well.
                if (attempt < TRIES - 1) delay(5.seconds * (1 shl attempt))
            }
        }
    }

    companion object {
        /** All of them, because one switch is for everything. */
        @RequiresApi(Build.VERSION_CODES.BAKLAVA)
        fun functions() = AssistantService.run { 
            listOf(
                FUNCTION_ID_ADD_TRANSACTION, FUNCTION_ID_CHANGE_SETTING, FUNCTION_ID_OPEN_SCREEN, FUNCTION_ID_SHOW_PART, FUNCTION_ID_HIDE_PART, FUNCTION_ID_CHOOSE_LAYOUT,
                FUNCTION_ID_UNDO_LAST_CHANGE,
            )
        }

        /** Over 5 minutes, because an emulator took more than 2. */
        private const val TRIES = 7
    }
}
