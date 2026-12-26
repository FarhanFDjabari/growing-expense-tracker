package dev.djabari.growingexpensetracker

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What has to follow every change of the data, whatever changed it: the widgets, the reminders and the automatic backup. */
class Upkeep @Inject constructor(
    @param:ApplicationContext private val context: Context, @param:AppScope private val scope: CoroutineScope,
    private val store: LedgerStore, private val interfaces: InterfaceStore, private val backup: AutoBackup,
    private val reminders: BillReminders,
) {
    /** After the language changed. */
    fun redraw() {
        store.book.value?.let { BudgetWidget.drawAll(context, it) }
    }

    fun start() {
        scope.launch { store.book.filterNotNull().collectLatest { BudgetWidget.drawAll(context, it) } }
        scope.launch { store.book.filterNotNull().collectLatest { reminders.follow(it, LocalDateTime.now()) } }
        scope.launch {
            // Also after a new folder was chosen. Several changes in a row become one file.
            combine(store.book.filterNotNull(), interfaces.saved.filterNotNull(), backup.state.map { it.folderName }.distinctUntilChanged(), ::Triple)
                .collectLatest { (book, saved, folder) ->
                    if (folder == null || !AutoBackup.isWorthSaving(book)) return@collectLatest
                    delay(3.seconds)
                    // A file that was started is also finished.
                    withContext(NonCancellable) { backup.save(Backup.export(book, saved.spec), LocalDate.now()) }
                }
        }
    }
}
