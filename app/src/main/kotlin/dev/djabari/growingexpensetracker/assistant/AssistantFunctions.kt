package dev.djabari.growingexpensetracker.assistant

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionDeniedException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionStringValueConstraint
import calculation.Direction
import dagger.hilt.android.AndroidEntryPoint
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
    }

    /**
     * Takes back the last payment that was recorded with addTransaction, if that was within the last hour.
     *
     * @return Whether it was taken back.
     */
    @AppFunctionDeclaration(isEnabled = false, isDescribedByKDoc = true)
    suspend fun undoLastTransaction(): String = reply { undo() }

    /** Android calls the functions on the main thread. */
    private suspend fun reply(work: suspend Assistant.() -> Reply): String = withContext(Dispatchers.Default) {
        when (val reply = assistant.work()) {
            is Reply.Done -> reply.message
            is Reply.Refused -> throw when (reply.why) {
                Reply.Why.OFF -> AppFunctionDeniedException(reply.message)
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
                manager.setAppFunctionEnabled(AssistantService.FUNCTION_ID_ADD_TRANSACTION, state)
                manager.setAppFunctionEnabled(AssistantService.FUNCTION_ID_UNDO_LAST_TRANSACTION, state)
                return
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                // It throws several kinds, and none can be fixed here. The app checks its own switch as well.
                if (attempt < TRIES - 1) delay(5.seconds * (1 shl attempt))
            }
        }
    }

    private companion object {
        /** Over 5 minutes, because an emulator took more than 2. */
        const val TRIES = 7
    }
}
