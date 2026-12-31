package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.BudgetCycle
import calculation.Kind
import calculation.Ledger
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.ai.needsUser
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.transfer.Answer
import dev.djabari.growingexpensetracker.transfer.AttachmentSource
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.BackupProblem
import dev.djabari.growingexpensetracker.transfer.BackupResult
import dev.djabari.growingexpensetracker.transfer.Csv
import dev.djabari.growingexpensetracker.transfer.ForeignDatabase
import dev.djabari.growingexpensetracker.transfer.ForeignDatabaseResult
import dev.djabari.growingexpensetracker.transfer.ForeignField
import dev.djabari.growingexpensetracker.transfer.ForeignFile
import dev.djabari.growingexpensetracker.transfer.ForeignMapping
import dev.djabari.growingexpensetracker.transfer.ForeignQuestions
import dev.djabari.growingexpensetracker.transfer.ForeignRemark
import dev.djabari.growingexpensetracker.transfer.ForeignResult
import dev.djabari.growingexpensetracker.transfer.Import
import dev.djabari.growingexpensetracker.transfer.LeftOut
import dev.djabari.growingexpensetracker.transfer.RowType
import dev.djabari.growingexpensetracker.transfer.SqliteFile
import dev.djabari.growingexpensetracker.transfer.Workbook
import dev.djabari.growingexpensetracker.transfer.fetch
import dev.djabari.growingexpensetracker.transfer.withoutAttachments
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.AmountInput
import dev.djabari.growingexpensetracker.ui.form.Choice
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a file turned out to be. */
private sealed interface Opened {
    data class Failed(val result: BackupResult.Broken) : Opened
    data class Restore(val import: Import) : Opened
    data class Foreign(val file: ForeignFile, val questions: ForeignQuestions, val settings: Settings) : Opened
    data class Database(val result: ForeignDatabaseResult) : Opened
    data object NeedsCurrency : Opened
}

/**
 * What the user has answered about a table from another app. It outlives the questions on screen, so going back from
 * the summary loses nothing. Reading the file happens in the background, because it takes long for years of records.
 */
private class Matching(private val file: ForeignFile, first: ForeignQuestions, current: Book, val money: Money, private val scope: CoroutineScope) {
    val header get() = file.header
    var questions by mutableStateOf(first)
        private set
    var working by mutableStateOf(false)
        private set
    /** Until the file is read again, the questions belong to the column before. */
    var outdated by mutableStateOf(false)
        private set
    val mapping get() = questions.mapping

    /** What was typed as the limit of each budget. Starts with the limits the user already has for the same names. */
    val limits = mutableStateMapOf<String, String>().apply {
        current.ledger.budgets.filter { it.cycle == BudgetCycle.MONTHLY }.forEach {
            put(current.budgetPostNames.getValue(it.id).lowercase(), money.toInput(it.limit))
        }
    }

    private var settled = first.mapping
    private var reading: Job? = null

    fun answer(mapping: ForeignMapping) {
        questions = questions.copy(mapping = mapping)
        settled = mapping
    }

    fun choose(field: ForeignField, column: Int?) {
        val columns = if (column == null) mapping.columns - field else mapping.columns + (field to column)
        // The choice is seen at once. What it means for the rest follows.
        questions = questions.copy(mapping = mapping.copy(columns = columns), examples = questions.examples - field)
        outdated = true
        work {
            val new = withContext(Dispatchers.Default) { file.questions(file.withColumns(columns, before = settled)) }
            questions = new
            settled = new.mapping
            outdated = false
        }
    }

    fun convert(onDone: (ForeignResult) -> Unit) = work {
        val budgets = questions.budgets.mapNotNull { name ->
            money.parse(limits[name.lowercase()].orEmpty())?.takeIf { it in 1..Ledger.MAX_AMOUNT }?.let { name to it }
        }
        withContext(Dispatchers.Default) { file.convert(mapping.copy(budgetLimits = budgets.toMap())) }?.let(onDone)
    }

    private fun work(block: suspend () -> Unit) {
        reading?.cancel()
        working = true
        reading = scope.launch {
            block()
            working = false
        }
    }
}

/**
 * Imports a file: this app's own export, or a table from another app. Nothing changes before the user has seen what
 * is in it and what it replaces.
 */
@Composable
fun ImportScreen(file: OpenedFile, current: Book, desk: SettingsDesk, attachments: AttachmentStore, documents: Documents, onExport: () -> Unit, onImport: (Import) -> Unit, onBack: () -> Unit) {
    val folder = LocalContext.current.cacheDir
    val opened by produceState<Opened?>(null, file) { value = withContext(Dispatchers.Default) { open(file.bytes, current, folder) } }
    var foreign by remember { mutableStateOf<ForeignResult?>(null) }
    val scope = rememberCoroutineScope()
    val files = (opened as? Opened.Restore)?.let { remember(it) { Restoring(it.import, attachments, file.files) } }
    val matching = (opened as? Opened.Foreign)?.let { remember(it) { Matching(it.file, it.questions, current, Money.of(it.settings), scope) } }
    // The summary starts at its top, not where the questions were scrolled to.
    key(foreign != null) {
        BuiltInScreen(stringResource(R.string.import_title), onBack = { if (foreign != null) foreign = null else onBack() }) {
            when (val content = opened) {
                null -> Text(stringResource(R.string.reading_file), color = palette.mutedInk)
                is Opened.Failed -> Failed(content.result)
                Opened.NeedsCurrency -> Message(stringResource(R.string.import_needs_currency))
                is Opened.Restore -> Summary(content.import, emptyList(), current, onExport, onImport, files) {
                    files?.let { AttachmentsPanel(it, documents) }
                    SetUp(content.import.settings, desk)
                }
                is Opened.Database -> Summary(content.result.import, emptyList(), current, onExport, onImport) { DatabaseNotes(content.result) }
                is Opened.Foreign -> {
                    val result = foreign
                    if (result == null) MatchingQuestions(matching!!) { foreign = it }
                    else Summary(Import(result.book, null), result.leftOut, current, onExport, onImport) { StartingBalances(result, matching!!.money) }
                }
            }
        }
    }
}

private fun open(bytes: ByteArray?, current: Book, folder: File): Opened {
    val unreadable = Opened.Failed(BackupResult.Broken(BackupResult.Problem.UNREADABLE))
    if (bytes == null) return unreadable
    if (Workbook.isOne(bytes)) return Opened.Failed(BackupResult.Broken(BackupResult.Problem.EXCEL))
    val table = if (SqliteFile.isOne(bytes)) {
        val tables = SqliteFile(folder).read(bytes, ForeignDatabase.TABLES + Backup.TABLES) ?: return unreadable
        if (ForeignDatabase.isOne(tables)) return ForeignDatabase(tables).read(current.settings)?.let { Opened.Database(it) } ?: Opened.NeedsCurrency
        Backup.fromTables(tables) ?: return unreadable
    } else {
        Csv.read(Csv.decode(bytes)) ?: return unreadable
    }
    val header = table.rows.firstOrNull() ?: return unreadable
    if (Backup.isBackup(table)) {
        return when (val result = Backup.read(table)) {
            is BackupResult.Ready -> Opened.Restore(result.import)
            is BackupResult.Broken -> Opened.Failed(result)
        }
    }
    if (header.size < 2 || table.rows.size < 2) return unreadable
    val settings = current.settings ?: return Opened.NeedsCurrency
    val file = ForeignFile(table, settings)
    return Opened.Foreign(file, file.questions(file.guess()), settings)
}

@Composable
private fun Failed(result: BackupResult.Broken) {
    val line = result.line ?: 0
    Message(
        when (result.problem) {
            BackupResult.Problem.UNREADABLE -> stringResource(R.string.import_unreadable)
            BackupResult.Problem.EXCEL -> stringResource(R.string.import_excel)
            BackupResult.Problem.TOO_NEW -> stringResource(R.string.import_too_new)
            BackupResult.Problem.MISSING_SETTINGS -> stringResource(R.string.import_no_settings)
            BackupResult.Problem.BAD_VALUE -> stringResource(R.string.import_bad_value, line, result.detail)
            BackupResult.Problem.BREAKS_RULE -> stringResource(R.string.import_breaks_rule, line, result.detail)
        },
    )
}

@Composable
private fun Message(text: String) {
    Panel(stringResource(R.string.import_nothing_changed)) {
        Text(text, Modifier.padding(horizontal = Space.edge), style = MaterialTheme.typography.bodyLarge)
    }
}

// ---------- Matching columns ----------

@Composable
private fun MatchingQuestions(matching: Matching, onDone: (ForeignResult) -> Unit) {
    val questions = matching.questions
    val mapping = matching.mapping
    Text(stringResource(R.string.match_text), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
    val columns = matching.header.mapIndexed { index, name -> index to name.ifEmpty { stringResource(R.string.column_number, index + 1) } }
    // Few files have these, so they are only shown when they are needed.
    val (more, usual) = remember { ForeignField.entries.partition { it >= ForeignField.BUDGET } }
    var showMore by rememberSaveable(matching) { mutableStateOf(more.any { it in mapping.columns }) }
    (if (showMore) usual + more else usual).forEach { field ->
        if (field == ForeignField.BUDGET) {
            Text(stringResource(R.string.match_more), Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        val needed = field == ForeignField.DATE || field == ForeignField.AMOUNT
        val chosen = mapping.columns[field]
        Choice<Int?>(
            field.text(),
            if (needed) columns else listOf(null to stringResource(R.string.not_in_file)) + columns,
            chosen, { matching.choose(field, it) },
            stringResource(R.string.choose_column).takeIf { needed && chosen == null },
        )
        val examples = questions.examples[field].orEmpty()
        if (examples.isNotEmpty()) Hint(stringResource(R.string.for_example, examples.joinToString(" · ")), maxLines = 2)
        if (!matching.outdated) Questions(field, matching)
    }

    if (!showMore) {
        OutlinedButton({ showMore = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.match_more)) }
    }
    Button(
        { matching.convert(onDone) }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = !matching.working && mapping.dateOrder != null && mapping.numberStyle != null && questions.tooMany.isEmpty(),
        shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(if (matching.working) R.string.reading_file else R.string.next), style = MaterialTheme.typography.titleMedium) }
}

/** What has to be known about the column chosen for [field], directly below it. */
@Composable
private fun Questions(field: ForeignField, matching: Matching) {
    val questions = matching.questions
    val mapping = matching.mapping
    val isChosen = field in mapping.columns
    if (field in questions.tooMany) return Problem(stringResource(R.string.too_many_values))
    when (field) {
        ForeignField.DATE -> when {
            !isChosen -> Unit
            questions.dates.isEmpty() -> Problem(stringResource(R.string.no_dates_here))
            // Asked whenever the file fits more than one order, with a date from the file as the example.
            questions.dates.size > 1 -> Choice(
                stringResource(R.string.which_date),
                questions.dates.map { (order, text, date) -> order to "$text → ${date.formatted()}" },
                mapping.dateOrder, { matching.answer(mapping.copy(dateOrder = it)) },
                stringResource(R.string.please_choose).takeIf { mapping.dateOrder == null },
            )
        }
        ForeignField.AMOUNT -> when {
            !isChosen -> Unit
            !questions.hasAmounts -> Problem(stringResource(R.string.no_amounts_here))
            questions.amounts.isNotEmpty() -> Choice(
                stringResource(R.string.which_amount),
                questions.amounts.map { (style, text, read) -> style to "$text → $read" },
                mapping.numberStyle, { matching.answer(mapping.copy(numberStyle = it)) },
                stringResource(R.string.please_choose).takeIf { mapping.numberStyle == null },
            )
        }
        ForeignField.TYPE -> if (isChosen) {
            Meanings(mapping.types, RowType.entries.map { it to it.text() }) { matching.answer(mapping.copy(types = it)) }
        } else if (ForeignField.AMOUNT in mapping.columns) {
            Panel(label = null) {
                SwitchRow(
                    stringResource(R.string.all_expenses), mapping.allExpenses, { matching.answer(mapping.copy(allExpenses = it)) },
                    Modifier.padding(horizontal = Space.edge),
                )
                Hint(stringResource(R.string.all_expenses_text))
            }
        }
        // A repayment belongs to one loan, and a file can't say which.
        ForeignField.KIND -> Meanings(mapping.kinds, (Kind.entries - Kind.REPAYMENT).map { it to it.text() }) { matching.answer(mapping.copy(kinds = it)) }
        ForeignField.PAID ->
            Meanings(mapping.paid, listOf(true to stringResource(R.string.paid), false to stringResource(R.string.unpaid))) { matching.answer(mapping.copy(paid = it)) }
        ForeignField.REPEAT -> Meanings(
            mapping.repeats, listOf(null to stringResource(R.string.does_not_repeat)) + RepeatEvery.entries.map { it to it.text() },
        ) { matching.answer(mapping.copy(repeats = it)) }
        ForeignField.BUDGET -> if (questions.budgets.isNotEmpty()) {
            Hint(stringResource(R.string.budget_limits_text))
            questions.budgets.forEach { name ->
                val typed = matching.limits[name.lowercase()].orEmpty()
                key(name) {
                    AmountInput(
                        stringResource(R.string.limit_each_month, name), matching.money, typed, { matching.limits[name.lowercase()] = it },
                        stringResource(R.string.limit_error).takeIf { typed.isNotEmpty() && (matching.money.parse(typed) ?: 0) !in 1..Ledger.MAX_AMOUNT },
                    )
                }
            }
        }
        else -> Unit
    }
}

/** What each value in a column stands for, with a proposal. */
@Composable
private fun <T> Meanings(values: Map<String, T>, options: List<Pair<T, String>>, onChange: (Map<String, T>) -> Unit) {
    values.forEach { (value, meaning) ->
        Choice(
            stringResource(R.string.type_means, value.ifEmpty { stringResource(R.string.empty_value) }), options, meaning,
            { onChange(values + (value to it)) },
        )
    }
}

@Composable
private fun Hint(text: String, maxLines: Int = Int.MAX_VALUE) {
    Text(text, Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall, maxLines = maxLines)
}

@Composable
private fun RowType.text() = stringResource(
    when (this) {
        RowType.INCOME -> R.string.income
        RowType.EXPENSE -> R.string.expense
        RowType.TRANSFER -> R.string.transfer
        RowType.SKIP -> R.string.leave_out
    },
)

@Composable
private fun Problem(text: String) {
    Text(text, Modifier.padding(horizontal = 4.dp), palette.danger.content)
}

@Composable
private fun ForeignField.text() = stringResource(
    when (this) {
        ForeignField.DATE -> R.string.date
        ForeignField.AMOUNT -> R.string.amount
        ForeignField.TYPE -> R.string.income_or_expense
        ForeignField.CATEGORY -> R.string.category
        ForeignField.SOURCE -> R.string.source
        ForeignField.DESTINATION -> R.string.destination_column
        ForeignField.TITLE -> R.string.title_column
        ForeignField.NOTES -> R.string.notes
        ForeignField.BUDGET -> R.string.budget_post
        ForeignField.KIND -> R.string.kind
        ForeignField.PAID -> R.string.paid_or_unpaid
        ForeignField.DUE_DATE -> R.string.due_date
        ForeignField.REPEAT -> R.string.repeats
        ForeignField.PERSON -> R.string.person
    },
)

// ---------- Summary ----------

@Composable
private fun Summary(
    import: Import, leftOut: List<Pair<Int, LeftOut>>, current: Book, onExport: () -> Unit, onImport: (Import) -> Unit, files: Restoring? = null, more: @Composable () -> Unit = {},
) {
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val replaces = !current.isEmpty()
    Contents(stringResource(R.string.in_this_file), import.book)
    more()
    if (leftOut.isNotEmpty()) {
        Panel(pluralStringResource(R.plurals.lines_left_out, leftOut.size, leftOut.size)) {
            Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(4.dp)) {
                leftOut.take(SHOWN).forEach { (line, reason) ->
                    Text(stringResource(R.string.line_reason, line, reason.text()), style = MaterialTheme.typography.bodyMedium)
                }
                if (leftOut.size > SHOWN) Text(pluralStringResource(R.plurals.and_more, leftOut.size - SHOWN, leftOut.size - SHOWN), color = palette.mutedInk)
            }
        }
    }
    if (replaces) {
        Contents(stringResource(R.string.this_is_lost), current)
        OutlinedButton(onExport, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.export_first)) }
    }
    Button(
        {
            importing = true
            // The files first. If one can't be had, nothing has changed yet.
            if (files == null) onImport(import) else scope.launch { files.fetch()?.let(onImport) ?: run { importing = false } }
        },
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = !importing && !import.book.isEmpty() && files?.isSearching != true, shape = MaterialTheme.shapes.medium,
        colors = if (replaces) ButtonDefaults.buttonColors(palette.danger.content, palette.danger.container) else ButtonDefaults.buttonColors(),
    ) {
        Text(stringResource(if (replaces) R.string.replace_everything else R.string.import_button), style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * The attachments an export or backup names. Some are still on this phone, and the others come [from] where the backup is,
 * or from a folder the user chooses. What can't be found anywhere is left out, but only after the user has seen that.
 */
private class Restoring(private val import: Import, private val store: AttachmentStore, from: AttachmentSource?) {
    val all = import.book.attachments
    private val sources = mutableListOf<AttachmentSource>().apply { if (from != null) add(from) }
    private val foundIn = mutableMapOf<String, AttachmentSource>()
    var missing by mutableStateOf(emptySet<String>())
        private set
    var isSearching by mutableStateOf(all.isNotEmpty())
        private set
    /** Why a place couldn't be searched, or a file not be fetched. */
    var problem by mutableStateOf<BackupProblem?>(null)
        private set
    /** How many are there already, while they are fetched. */
    var fetched by mutableStateOf<Int?>(null)
        private set

    suspend fun search(also: AttachmentSource? = null) {
        if (all.isEmpty()) return
        isSearching = true
        problem = null
        // The user chose it because the others don't have everything.
        if (also != null) sources.add(0, also)
        val here = withContext(Dispatchers.IO) { all.filter(store::has) }.map { it.hash }.toSet()
        sources.forEach { source ->
            val wanted = all.filter { it.hash !in here && it.hash !in foundIn }
            if (wanted.isNotEmpty()) when (val answer = source.find(wanted)) {
                is Answer.Good -> answer.value.forEach { foundIn[it] = source }
                is Answer.Bad -> problem = answer.why
            }
        }
        missing = all.map { it.hash }.toSet() - here - foundIn.keys
        isSearching = false
    }

    /** What to import once every file is on this phone, or null if one couldn't be fetched. */
    suspend fun fetch(): Import? {
        problem = null
        val wanted = all.filter { it.hash !in missing }
        var done = 0
        fetched = done
        for (source in sources) {
            val (which, why) = source.fetch(wanted.filter { foundIn[it.hash] === source }, store) { fetched = ++done } ?: continue
            // A damaged one must not keep the rest from being restored, but the user has to know that it is left out.
            if (why == BackupProblem.GONE) {
                foundIn -= which.hash
                missing = missing + which.hash
            }
            problem = why
            fetched = null
            return null
        }
        return import.copy(book = import.book.withoutAttachments(missing))
    }

    /** Whether it is about a connection, so trying again can help. */
    val canRetry get() = problem != null && sources.isNotEmpty()
    /** How many come from somewhere else. */
    val toFetch get() = foundIn.size
}

@Composable
private fun AttachmentsPanel(files: Restoring, documents: Documents) {
    if (files.all.isEmpty()) return
    val scope = rememberCoroutineScope()
    LaunchedEffect(files) { files.search() }
    val choose = documents.attachments { scope.launch { files.search(it) } }
    Panel(stringResource(R.string.attachments)) {
        val inside = Modifier.padding(horizontal = Space.edge)
        val missing = files.missing.size
        val fetched = files.fetched
        when {
            files.isSearching -> Text(stringResource(R.string.attachments_searching), inside, palette.mutedInk)
            fetched != null -> Text(stringResource(R.string.attachments_fetching, fetched, files.toFetch), inside, palette.mutedInk)
            missing == 0 -> Text(stringResource(R.string.attachments_all), inside)
            else -> Text(pluralStringResource(R.plurals.attachments_missing, files.all.size, missing, files.all.size), inside, palette.danger.content)
        }
        if (files.problem != null) Text(stringResource(if (files.problem == BackupProblem.FULL) R.string.attachment_no_room else R.string.attachments_failed), inside.padding(top = 4.dp), palette.danger.content)
        if (!files.isSearching && fetched == null) Column(Modifier.padding(horizontal = 4.dp)) {
            if (files.canRetry) TextButton({ scope.launch { files.search() } }) { Text(stringResource(R.string.retry)) }
            if (missing > 0) TextButton(choose) { Text(stringResource(R.string.attachments_folder)) }
        }
    }
}

/** What comes along with the data, and what the user has to turn on again: a permission or an account can't be in a file. */
@Composable
private fun SetUp(settings: List<Wish>, desk: SettingsDesk) {
    if (settings.isEmpty()) return
    val (theirs, ours) = remember(settings) { settings.partition(desk::needsUser) }
    Panel(stringResource(R.string.settings)) {
        ours.forEach { ItemRow(it.setting.text(), value = it.valueText()) }
        if (theirs.isNotEmpty()) Hint(stringResource(R.string.import_turn_on, theirs.map { it.setting.text() }.distinct().joinToString()))
    }
}

@Composable
private fun StartingBalances(result: ForeignResult, money: Money) {
    Panel(stringResource(R.string.starting_balances)) {
        result.book.sourceNames.values.forEach { ItemRow(it, value = money.format(result.startingBalances[it] ?: 0)) }
        Hint(stringResource(if (result.startingBalances.isEmpty()) R.string.starting_balances_missing else R.string.starting_balances_text))
    }
}

/** What isn't exactly as it was, so nothing gets lost without the user knowing. */
@Composable
private fun DatabaseNotes(result: ForeignDatabaseResult) {
    val money = Money.of(result.import.book)
    Panel(stringResource(R.string.balances_after)) {
        val book = result.import.book
        book.sourceNames.forEach { (id, name) -> ItemRow(name, value = money.of(book.currencyOf(id)).format(book.ledger.balance(id))) }
        Hint(
            if (result.different.isEmpty()) stringResource(R.string.balances_match)
            else stringResource(R.string.balances_differ, result.different.joinToString()),
        )
        if (book.ledger.budgets.isNotEmpty()) Hint(
            if (result.differentBudgets.isEmpty()) stringResource(R.string.budgets_match)
            else stringResource(R.string.budgets_differ, result.differentBudgets.joinToString()),
        )
    }
    if (result.remarks.isEmpty()) return
    Panel(stringResource(R.string.not_the_same)) {
        Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(12.dp)) {
            ForeignRemark.entries.forEach { remark ->
                val about = result.remarks[remark] ?: return@forEach
                val names = about.filter { it.isNotBlank() }.distinct()
                Column {
                    Text(stringResource(remark.text(), about.size), style = MaterialTheme.typography.bodyMedium)
                    if (names.isNotEmpty()) {
                        val more = if (names.size > SHOWN) ", …" else ""
                        Text(names.take(SHOWN).joinToString() + more, color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private fun ForeignRemark.text(): Int = when (this) {
    ForeignRemark.WITHOUT_AMOUNT -> R.string.remark_no_amount
    ForeignRemark.INCOME_BUDGETS -> R.string.remark_income_budgets
    ForeignRemark.ARCHIVED_BUDGETS -> R.string.remark_archived
    ForeignRemark.BUDGET_PERIODS -> R.string.remark_periods
    ForeignRemark.CATEGORY_LIMITS -> R.string.remark_limits
    ForeignRemark.UNKNOWN_CURRENCY -> R.string.remark_no_currency
    ForeignRemark.NOT_ACCEPTED -> R.string.remark_refused
    ForeignRemark.SUBCATEGORIES -> R.string.remark_subcategories
    ForeignRemark.GOALS -> R.string.remark_goals
    ForeignRemark.INTERVALS -> R.string.remark_intervals
    ForeignRemark.BUDGET_FILTERS -> R.string.remark_budget_filters
    ForeignRemark.LOAN_CURRENCIES -> R.string.remark_loan_currencies
}

private const val SHOWN = 10

private fun Book.isEmpty() =
    ledger.sources.isEmpty() && ledger.categories.isEmpty() && ledger.budgets.isEmpty() && ledger.transactions.isEmpty()

@Composable
private fun Contents(label: String, book: Book) {
    Panel(label) {
        ItemRow(stringResource(R.string.transactions), value = "${book.ledger.transactions.size}")
        ItemRow(stringResource(R.string.sources), value = "${book.ledger.sources.size}")
        ItemRow(stringResource(R.string.categories), value = "${book.ledger.categories.size}")
        ItemRow(stringResource(R.string.budget_posts), value = "${book.ledger.budgets.size}")
        if (book.attachments.isNotEmpty()) ItemRow(stringResource(R.string.attachments), value = "${book.attachments.size}")
        book.settings?.let { ItemRow(stringResource(R.string.currency), value = book.currencies.joinToString()) }
    }
}

@Composable
private fun LeftOut.text() = stringResource(
    when (this) {
        LeftOut.NO_DATE -> R.string.left_no_date
        LeftOut.NO_AMOUNT -> R.string.left_no_amount
        LeftOut.ZERO -> R.string.left_zero
        LeftOut.SKIPPED -> R.string.left_skipped
        LeftOut.NO_DESTINATION -> R.string.left_no_destination
        LeftOut.NO_DUE_DATE -> R.string.left_no_due_date
        LeftOut.WRONG_DIRECTION -> R.string.left_wrong_direction
        LeftOut.NOT_ACCEPTED -> R.string.amount_too_large
    },
)
