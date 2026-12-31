package dev.djabari.growingexpensetracker

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.ai.forBackup
import dev.djabari.growingexpensetracker.assistant.Assistant
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.quick.QuickEntryWidget
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.BackupProblem
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.UploadService
import dev.djabari.growingexpensetracker.ui.SharedFiles
import dev.djabari.growingexpensetracker.widget.BudgetWidget
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What has to follow every change of the data, whatever changed it: the widgets, the reminders and the automatic backup. */
class Upkeep @Inject constructor(
    @param:ApplicationContext private val context: Context, @param:AppScope private val scope: CoroutineScope,
    private val store: LedgerStore, private val interfaces: InterfaceStore, private val backup: AutoBackup,
    private val cloud: CloudBackup, private val reminders: BillReminders, private val lock: AppLock,
    private val quickEntry: QuickEntrySettings, private val desk: SettingsDesk, private val assistant: Assistant, private val attachments: AttachmentStore,
) {
    /** After the language changed. */
    fun redraw() {
        QuickEntryWidget.drawAll(context)
        store.book.value?.let { BudgetWidget.drawAll(context, it, lock.isOn.value) }
    }

    fun start() {
        assistant.start()
        scope.launch { combine(store.book.filterNotNull(), lock.isOn, ::Pair).collectLatest { (book, hidden) -> BudgetWidget.drawAll(context, book, hidden) } }
        // What a reminder said before the lock was on.
        scope.launch { lock.isOn.drop(1).filter { it }.collect { NotificationManagerCompat.from(context).cancelAll() } }
        scope.launch { store.book.filterNotNull().collectLatest { reminders.follow(it, LocalDateTime.now()) } }
        scope.launch {
            // The file of a deleted attachment is deleted as soon as nothing has it any more, also by an import.
            SharedFiles.clear(context)
            var before: Set<String>? = null
            store.book.filterNotNull().collect { book ->
                val now = book.attachments.map { it.hash }.toSet()
                val last = before
                if (last == null) attachments.sweep(now, System.currentTimeMillis()) else attachments.delete(last - now)
                before = now
            }
        }
        // A backup has them as well.
        val settings = combine(reminders.settings, quickEntry.state.map { it.shake }, ::Pair).distinctUntilChanged()
        scope.launch {
            // Also after a new folder was chosen. Several changes in a row become one file.
            combine(store.book.filterNotNull(), interfaces.saved.filterNotNull(), backup.state.map { it.folderName }.distinctUntilChanged(), settings) { book, saved, folder, _ -> Triple(book, saved, folder) }
                .collectLatest { (book, saved, folder) ->
                    if (folder == null || !AutoBackup.isWorthSaving(book)) return@collectLatest
                    delay(3.seconds)
                    // A file that was started is also finished.
                    withContext(NonCancellable) { backup.save(Backup.content(book, saved.spec, desk.forBackup(), context.cacheDir, attachments), LocalDate.now()) }
                }
        }
        scope.launch {
            combine(store.book.filterNotNull(), interfaces.saved.filterNotNull(), cloud.state.map { it.folderName }.distinctUntilChanged(), settings) { book, saved, account, _ -> Triple(book, saved, account) }
                .collectLatest { (book, _, account) ->
                    if (account == null) UploadService.cancel(context) else if (AutoBackup.isWorthSaving(book)) UploadService.schedule(context)
                }
        }
    }

    /** Called by Android once there is a connection, which may be long after the app was closed. */
    suspend fun saveToCloud(): BackupProblem? {
        store.load()
        interfaces.load()
        val book = store.book.value ?: return null
        return if (AutoBackup.isWorthSaving(book)) cloud.save(Backup.content(book, interfaces.saved.value?.spec, desk.forBackup(), context.cacheDir, attachments), LocalDate.now()) else null
    }
}
