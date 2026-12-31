package dev.djabari.growingexpensetracker.ui

import android.content.res.AssetManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.Destination
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.follow
import dev.djabari.growingexpensetracker.ai.forBackup
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.data.Skip
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.payments.Currencies
import dev.djabari.growingexpensetracker.payments.InstalledApps
import dev.djabari.growingexpensetracker.payments.PaymentAccess
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.PICKS
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.spec.SavedInterface
import dev.djabari.growingexpensetracker.spec.ScreenSpec
import dev.djabari.growingexpensetracker.spec.TabIcon
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.layoutFor
import dev.djabari.growingexpensetracker.spec.pageOf
import dev.djabari.growingexpensetracker.spec.picks
import dev.djabari.growingexpensetracker.spec.validate
import dev.djabari.growingexpensetracker.spec.whereIs
import dev.djabari.growingexpensetracker.transfer.Archive
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.Csv
import dev.djabari.growingexpensetracker.transfer.ExcelExport
import dev.djabari.growingexpensetracker.transfer.SelectionCsv
import dev.djabari.growingexpensetracker.transfer.SqliteFile
import dev.djabari.growingexpensetracker.transfer.Workbook
import dev.djabari.growingexpensetracker.ui.design.Growth
import dev.djabari.growingexpensetracker.ui.design.Hold
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.LocalGrowth
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Tint
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.blurredUnder
import dev.djabari.growingexpensetracker.ui.design.grownFrom
import dev.djabari.growingexpensetracker.ui.design.ignoreTouches
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.design.rememberWay
import dev.djabari.growingexpensetracker.ui.form.BudgetForm
import dev.djabari.growingexpensetracker.ui.form.CategoryForm
import dev.djabari.growingexpensetracker.ui.form.CorrectBalanceSheet
import dev.djabari.growingexpensetracker.ui.form.Filled
import dev.djabari.growingexpensetracker.ui.form.LocalLineAssistant
import dev.djabari.growingexpensetracker.ui.form.QuickEntry
import dev.djabari.growingexpensetracker.ui.form.SourceForm
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.TransactionForm
import dev.djabari.growingexpensetracker.ui.form.rememberLineAssistant
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What covers the personal interface. */
private enum class Cover { CHAT, CONNECT, SETTINGS, LAYOUTS, PICK, ABOUT, REMINDERS, CURRENCIES, CLOUD, PAYMENT_SETTINGS, PAYMENTS }

/** What fills the whole screen. [depth] says whether the next one comes from the right or the left. */
private data class Stage(val name: Name, val depth: Int) {
    enum class Name { WELCOME, CURRENCY, PICK, IMPORT, LAYOUTS, SETTINGS, ABOUT, CHAT, CONNECT, REMINDERS, CURRENCIES, CLOUD, PAYMENT_SETTINGS, PAYMENTS, INTERFACE }
}

/**
 * The whole app. First the currency, because no amount means anything without it, then what the user needs, which decides
 * the first interface. After that the personal interface, with the chat always one tap away.
 */
@Composable
fun ExpenseTracker(
    book: Book, store: LedgerStore, saved: SavedInterface, interfaces: InterfaceStore, chat: AiChat, assistant: LineAssistant, nano: Nano, vault: KeyVault,
    backup: AutoBackup, cloud: CloudBackup, payments: PaymentInbox, reminders: BillReminders, quickEntry: QuickEntrySettings, attachments: AttachmentStore, today: LocalDate,
    /** Something outside the app, such as the widget, asked to add a transaction. */
    adding: Boolean = false, addingWith: Filled? = null, onAddingShown: () -> Unit = {},
    /** A reminder was tapped, or an assistant opened this. */
    showing: Destination? = null, onShown: () -> Unit = {},
    /** A widget with this budget was tapped. */
    showingBudget: Long? = null, onBudgetShown: () -> Unit = {},
    documents: Documents = AndroidDocuments, access: PaymentAccess = InstalledApps, reminderAccess: ReminderAccess = PhoneReminderAccess,
    cloudAccess: CloudAccess = PlayCloudAccess, attachmentPicker: AttachmentPicker = AndroidAttachmentPicker,
) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val context = LocalContext.current
    val words = remember(context) { Language.wordsOfLayouts(context) }
    fun read(layout: ReadyLayout) = layout.read(context.assets).translated(words)
    var welcomed by rememberSaveable { mutableStateOf(false) }
    var covers by rememberSaveable { mutableStateOf<List<Cover>>(arrayListOf()) }
    val hasKey by vault.hasKey.collectAsState()
    val lineAssistant = rememberLineAssistant(nano, assistant, vault)
    // Keeps where the user was while the chat covers it.
    val state = rememberSaveableStateHolder()
    val spec = remember(saved, book.sourceNames, book.budgetPostNames, book.categoryNames) {
        saved.spec?.withoutDeletedItems(book)?.takeIf { it.validate(book).isEmpty() }
    }

    fun open(cover: Cover) {
        covers = ArrayList(covers + cover)
    }
    fun back() {
        covers = ArrayList(covers.dropLast(1))
    }
    fun use(layout: InterfaceSpec) {
        scope.launch {
            val errors = interfaces.save(layout, book)
            check(errors.isEmpty()) { "The layout is invalid: $errors" }
            touch(Touch.DONE)
            covers = arrayListOf()
        }
    }
    // Someone who already has several, such as from an import, expects to see them.
    val usualCurrencies = if (book.currencies.size > 1) CurrencyMode.SEVERAL else CurrencyMode.SINGLE
    // Which layout it is has nothing to do with whether there are several.
    fun choose(layout: ReadyLayout) = use(read(layout).copy(currencies = spec?.currencies ?: usualCurrencies))
    // The first interface opens by itself, wherever it comes from.
    var isFirst by rememberSaveable { mutableStateOf(spec == null) }
    LaunchedEffect(spec != null) {
        if (spec != null && isFirst) covers = arrayListOf()
        isFirst = spec == null
    }

    // The file being imported. Not kept when Android closes the app: the user then simply opens it again.
    var importing by remember { mutableStateOf<OpenedFile?>(null) }
    var exported by remember { mutableStateOf<Boolean?>(null) }
    val openFile = documents.opener { importing = it }
    LaunchedEffect(importing == null) { if (importing == null) withContext(Dispatchers.IO) { SharedFiles.clearOpened(context) } }
    val saveFile = documents.saver("text/csv", { Csv.encode(Backup.export(book, spec, chat.desk.forBackup())) }) { exported = it }
    val cache = LocalContext.current.cacheDir
    // Android has no type for it, and would add the ending of another one.
    val saveDatabase = documents.saver("application/octet-stream", { SqliteFile(cache).write(Backup.tables(book, spec, chat.desk.forBackup())) }) { exported = it }
    // With attachments, the database is in a ZIP together with them.
    val saveArchive = documents.largeSaver(Archive.TYPE, { Archive.write(SqliteFile(cache).write(Backup.tables(book, spec, chat.desk.forBackup())), book, attachments, it) }) { exported = it }
    val resources = LocalResources.current
    val excel = { ExcelExport(book) { resources.getString(it) } }
    val saveExcel = documents.saver(Workbook.TYPE, { excel().everything() }) { exported = it }
    // Only some transactions. Android may close the app while the user chooses a place.
    var exportedIds by rememberSaveable { mutableStateOf(longArrayOf()) }
    var onSelectionSaved by remember { mutableStateOf({}) }
    val selectionSaved = { saved: Boolean ->
        Toast.makeText(context, if (saved) R.string.export_done else R.string.export_failed, Toast.LENGTH_SHORT).show()
        if (saved) onSelectionSaved()
    }
    val saveSelection = documents.saver("text/csv", { Csv.encode(SelectionCsv.write(book, exportedIds.toSet())) }, selectionSaved)
    val saveSelectionAsExcel = documents.saver(Workbook.TYPE, { excel().only(exportedIds.toSet()) }, selectionSaved)
    val export = { saveFile("expense-tracker-$today.csv") }
    val data = DataActions(export, { if (book.attachments.isEmpty()) saveDatabase("expense-tracker-$today.sqlite") else saveArchive("expense-tracker-$today.zip") }, { saveExcel("expense-tracker-$today.xlsx") }, openFile, { open(Cover.SETTINGS) }, exported) { exported = null }

    val chooseFolder = documents.folder { scope.launch { backup.useFolder(it) } }
    val backupState by backup.state.collectAsState()
    val cloudState by cloud.state.collectAsState()
    val isBackedUp = backupState.folderName != null || cloudState.folderName != null
    val tools = remember(attachments, attachmentPicker, isBackedUp) { AttachmentTools(attachments, attachmentPicker, isBackedUp) }
    val reminderSettings by reminders.settings.collectAsState()
    val quickSettings by quickEntry.state.collectAsState()
    val cloudPanel = @Composable {
        CloudPanel(
            cloud, cloudAccess, onSave = { withContext(Dispatchers.Default) { if (AutoBackup.isWorthSaving(book)) cloud.save(Backup.content(book, saved.spec, chat.desk.forBackup(), cache, attachments), today) } },
            onRestore = { open(Cover.CLOUD) },
        )
    }
    // The quick entry, with what it starts with.
    var quick by rememberSaveable { mutableStateOf<TransactionDraft?>(null) }
    var inForm by remember { mutableStateOf(false) }
    // A form to open in the interface, asked for from somewhere else.
    var asked by rememberSaveable { mutableStateOf<Place?>(null) }
    LaunchedEffect(adding) {
        if (adding) {
            covers = arrayListOf()
            asked = Place.Edit(Entity.TRANSACTION, null, filled = addingWith)
            onAddingShown()
        }
    }
    LaunchedEffect(showing) {
        if (showing != null) {
            covers = when (showing) {
                Destination.PAYMENTS_TO_CHECK -> arrayListOf(Cover.PAYMENTS)
                Destination.SETTINGS -> arrayListOf(Cover.SETTINGS)
                Destination.REMINDERS -> arrayListOf(Cover.SETTINGS, Cover.REMINDERS)
                Destination.CURRENCIES -> arrayListOf(Cover.SETTINGS, Cover.CURRENCIES)
                Destination.PAYMENT_NOTIFICATIONS -> arrayListOf(Cover.SETTINGS, Cover.PAYMENT_SETTINGS)
                else -> arrayListOf()
            }
            showing.feature?.let { asked = Place.Whole(it) }
            onShown()
        }
    }
    LaunchedEffect(showingBudget) {
        if (showingBudget != null) {
            // It may have been deleted since, and other apps can send any number.
            if (showingBudget in book.budgetPostNames) {
                covers = arrayListOf()
                asked = Place.History(book.transactionsOf(showingBudget, today), Subject(Entity.BUDGET, showingBudget))
            }
            onBudgetShown()
        }
    }

    val editEntry = { draft: TransactionDraft, origin: FoundOrigin ->
        covers = arrayListOf()
        asked = Place.Edit(Entity.TRANSACTION, null, draft = draft, origin = origin)
    }
    val found by payments.found.collectAsState()

    /** To the chat, or first to the key it needs. */
    fun describe() {
        covers = if (hasKey) arrayListOf(Cover.CHAT) else arrayListOf(Cover.CHAT, Cover.CONNECT)
    }
    /** Without an interface and a key, the chat has nothing to offer. */
    fun leaveConnecting() {
        if (spec == null) covers = arrayListOf() else back()
    }
    val whatQuestion = stringResource(R.string.example_what)
    val whatAnswer = stringResource(R.string.example_what_answer)
    val useFor = stringResource(R.string.use_for)
    val severalName = stringResource(R.string.several_currencies)
    val pickNames = PICKS.associateWith { it.pickTitle() }

    /** What is seen with these [covers]. */
    fun stageOf(covers: List<Cover>, imports: Boolean): Stage {
        val cover = covers.lastOrNull()
        return when {
            imports -> Stage(Stage.Name.IMPORT, covers.size + 3)
            // Also at the first start, on a new phone.
            cover == Cover.CLOUD -> Stage(Stage.Name.CLOUD, covers.size + 2)
            book.settings == null -> if (welcomed) Stage(Stage.Name.CURRENCY, 1) else Stage(Stage.Name.WELCOME, 0)
            cover == null -> if (spec == null) Stage(Stage.Name.PICK, 2) else Stage(Stage.Name.INTERFACE, 1)
            else -> Stage(
                when (cover) {
                    Cover.LAYOUTS -> Stage.Name.LAYOUTS
                    Cover.PICK -> Stage.Name.PICK
                    Cover.ABOUT -> Stage.Name.ABOUT
                    Cover.REMINDERS -> Stage.Name.REMINDERS
                    Cover.CURRENCIES -> Stage.Name.CURRENCIES
                    Cover.CLOUD -> Stage.Name.CLOUD
                    Cover.SETTINGS -> Stage.Name.SETTINGS
                    Cover.PAYMENT_SETTINGS -> Stage.Name.PAYMENT_SETTINGS
                    Cover.PAYMENTS -> Stage.Name.PAYMENTS
                    Cover.CHAT -> Stage.Name.CHAT
                    Cover.CONNECT -> Stage.Name.CONNECT
                },
                covers.size + 2,
            )
        }
    }
    val cover = covers.lastOrNull()
    val stage = stageOf(covers, importing != null)
    fun leave() {
        if (importing != null) importing = null else if (cover == Cover.CONNECT) leaveConnecting() else back()
    }
    val stageBefore = when {
        importing != null -> stageOf(covers, imports = false)
        cover == null -> null
        else -> stageOf(if (cover == Cover.CONNECT && spec == null) emptyList() else covers.dropLast(1), imports = false)
    }
    val onBack = if (covers.isEmpty()) null else ::back
    val rateKeeper = LocalRateKeeper.current
    // As soon as there is a second currency, wherever it came from.
    LaunchedEffect(book.currencies, today) { rateKeeper?.refresh() }
    // Ready before the form that needs it opens.
    LaunchedEffect(book.currencies) { withContext(Dispatchers.Default) { book.currencies.forEach(Currencies::marksOf) } }

    rememberWay(stage, stageBefore, "stage", ::leave).AnimatedContent(
        Modifier.background(palette.background), contentKey = { it.name },
        transitionSpec = { Motion.between(forward = targetState.depth > initialState.depth) },
    ) { shown ->
        // While one screen replaces another, both are here, and only the new one may react.
        val current = shown.name == stage.name
        // On its way out, a screen keeps its arrow. Otherwise the title would jump.
        val lastOnBack = remember { arrayOfNulls<() -> Unit>(1) }
        if (current) lastOnBack[0] = onBack
        // One that is only seen while swiping back has its arrow already.
        else if (lastOnBack[0] == null && shown.depth > 2) lastOnBack[0] = ::back
        val shownOnBack = lastOnBack[0]
        Box(Modifier.fillMaxSize().ignoreTouches(!current)) {
            when (shown.name) {
                Stage.Name.WELCOME -> WelcomeScreen(
                    onStart = { welcomed = true }, onRestore = openFile,
                    onCloud = { open(Cover.CLOUD) }.takeIf { cloudAccess.isAvailable(context) },
                )
                Stage.Name.CURRENCY -> CurrencyScreen { scope.launch { store.chooseCurrency(it.currencyCode, it.defaultFractionDigits) } }
                Stage.Name.IMPORT -> {
                    val file = remember { importing }
                    if (file != null) {
                        ImportScreen(
                            file, book, chat.desk, attachments, documents,
                            // With attachments, only this one has everything.
                            onExport = if (book.attachments.isEmpty()) export else data.exportDatabase,
                            onImport = {
                                scope.launch {
                                    // It says itself what is open afterwards. If the file has no layout, the first one is still to come.
                                    isFirst = false
                                    interfaces.replaceWith(it, store)
                                    // What was open is about the old data. The same IDs can now belong to something else.
                                    state.removeState("interface")
                                    isFirst = interfaces.saved.value?.spec == null
                                    store.addDueRepeats(today)
                                    val left = chat.desk.follow(it.settings).any { change -> change.result == SettingChange.Result.USER }
                                    touch(Touch.DONE)
                                    importing = null
                                    exported = null
                                    // Where the user can turn on what the file couldn't.
                                    covers = if (left) arrayListOf(Cover.SETTINGS) else arrayListOf()
                                }
                            },
                            onBack = { importing = null },
                        )
                    }
                }
                Stage.Name.PICK -> {
                    // Stays what it was while it leaves, although there is a layout by then.
                    val before = remember { spec }
                    PickScreen(
                        start = remember { before?.picks(::read) ?: setOf(Feature.HISTORY) },
                        startCurrencies = before?.currencies ?: usualCurrencies,
                        onDone = { picks, currencies ->
                            // The first layout can come from the AI. Here, the user came for one without it.
                            if (before == null && hasKey) {
                                chat.send(useFor.format((picks.map(pickNames::getValue) + listOfNotNull(severalName.takeIf { currencies == CurrencyMode.SEVERAL })).joinToString()))
                                open(Cover.CHAT)
                            } else use(layoutFor(picks, currencies, ::read))
                        },
                        onDescribe = if (before == null) ::describe else null,
                        onBack = if (before == null) null else shownOnBack,
                    )
                }
                Stage.Name.LAYOUTS -> LayoutPicker(::read, ::choose, onPick = { open(Cover.PICK) }, shownOnBack)
                Stage.Name.SETTINGS -> SettingsScreen(
                    vault, nano, chat, backup, chooseFolder, cloudPanel, quickEntry, onPayments = { open(Cover.PAYMENT_SETTINGS) }, data, store,
                    onOverview = {
                        chat.showOverview(whatQuestion, whatAnswer)
                        covers = arrayListOf(Cover.CHAT)
                    },
                    onAbout = { open(Cover.ABOUT) }, onReminders = { open(Cover.REMINDERS) }, onCurrencies = { open(Cover.CURRENCIES) },
                    ::back,
                )
                Stage.Name.ABOUT -> AboutScreen(::back)
                Stage.Name.CURRENCIES -> CurrenciesScreen(
                    book, store, spec?.currencies ?: usualCurrencies,
                    // Without a layout there is nothing that could show them.
                    onMode = if (spec == null) null else ({ scope.launch { interfaces.setCurrencies(it) } }), onBack = ::back,
                )
                Stage.Name.CLOUD -> CloudRestoreScreen(cloud, cloudAccess, onOpen = { importing = OpenedFile(it, cloud.attachments) }, onBack = ::back)
                Stage.Name.REMINDERS -> ReminderScreen(reminders, book, reminderAccess, ::back)
                Stage.Name.CHAT -> ChatScreen(
                    chat, spec, saved, book, hasKey,
                    onOpen = {
                        covers = arrayListOf()
                        asked = Place.Whole(it)
                    },
                    onPayments = { open(Cover.PAYMENT_SETTINGS) }, onReminders = { open(Cover.REMINDERS) }, onCurrencies = { open(Cover.CURRENCIES) }, onConnect = { open(Cover.CONNECT) },
                    onRecord = { line ->
                        covers = arrayListOf()
                        asked = Place.Edit(Entity.TRANSACTION, null, line = line)
                    },
                    onPick = { component, parameter, item -> scope.launch { interfaces.pick(component.id, parameter, item, book) } },
                    onLayout = ::choose, onLayouts = { open(Cover.LAYOUTS) }, onSettings = { open(Cover.SETTINGS) },
                    onBack = shownOnBack,
                    settingPanel = { setting ->
                        when (setting) {
                            AppSetting.FOLDER_BACKUP -> BackupPanel(backup, chooseFolder)
                            AppSetting.DRIVE_BACKUP -> if (cloudAccess.isAvailable(context)) cloudPanel() else NotHere()
                            AppSetting.GEMINI_NANO -> NanoPanel(nano) { NotHere() }
                            AppSetting.LANGUAGE -> LanguagePanel()
                            AppSetting.REMINDERS -> SettingLink(R.string.reminders, R.string.reminders_about, R.drawable.ic_bill) { open(Cover.REMINDERS) }
                            AppSetting.PAYMENTS_FROM_NOTIFICATIONS -> SettingLink(R.string.payments_title, R.string.payments_row, R.drawable.ic_money_out) { open(Cover.PAYMENT_SETTINGS) }
                            AppSetting.MAIN_CURRENCY -> SettingLink(R.string.currencies, R.string.currencies_about, R.drawable.ic_currencies) { open(Cover.CURRENCIES) }
                            else -> Unit
                        }
                    },
                )
                Stage.Name.CONNECT ->
                    ConnectAi(vault, onSaved = ::back, onSkip = ::leaveConnecting, onSettings = { open(Cover.SETTINGS) }, onBack = ::leaveConnecting)
                Stage.Name.PAYMENT_SETTINGS -> PaymentSettingsScreen(payments, access, ::back)
                Stage.Name.PAYMENTS -> FoundPaymentsScreen(payments, book, store, today, editEntry, ::back)
                Stage.Name.INTERFACE -> state.SaveableStateProvider("interface") {
                    // On its way out it may already be gone, after an import without a layout.
                    if (spec != null && book.settings != null) {
                        CompositionLocalProvider(LocalCurrencyMode provides spec.currencies, LocalLineAssistant provides lineAssistant, LocalAttachments provides tools) {
                            PersonalInterface(
                                spec, book, remember(book.settings, book.currencies) { Money.of(book) }, store, today, current,
                                onPick = { component, parameter, item -> scope.launch { interfaces.pick(component.id, parameter, item, book) } },
                                onChat = { open(Cover.CHAT) },
                                foundPayments = found.size, onPayments = { open(Cover.PAYMENTS) },
                                onBackupSettings = { open(Cover.SETTINGS) }.takeIf { backupState.needsUser || cloudState.needsUser },
                                onCurrencies = { open(Cover.CURRENCIES) },
                                onRemind = { open(Cover.REMINDERS) }.takeIf { !reminderSettings.on },
                                data, { ids, asExcel, done ->
                                    exportedIds = ids.toLongArray()
                                    onSelectionSaved = done
                                    if (asExcel) saveSelectionAsExcel("transactions-$today.xlsx") else saveSelection("transactions-$today.csv")
                                },
                                asked, onAskedShown = { asked = null },
                                onMerged = { from, into -> interfaces.replaceItem(ItemRef.Item(Entity.SOURCE, from), ItemRef.Item(Entity.SOURCE, into)) },
                                onQuick = {
                                    quickEntry.held()
                                    quick = it
                                },
                                knowsHold = quickSettings.knowsHold, onForm = { inForm = it },
                                onEntered = { origin, source ->
                                    scope.launch {
                                        payments.rememberSource(origin.app, source)
                                        payments.settle(origin.id)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    // Over any screen but a form, where the same can be written at the top.
    OnShake(quickSettings.shake && spec != null && book.settings != null && importing == null && cover != Cover.CONNECT && quick == null && (cover != null || !inForm)) {
        touch(Touch.DONE)
        quick = TransactionDraft.startingWith(book, today)
    }
    quick?.takeIf { book.settings != null }?.let { start ->
        CompositionLocalProvider(LocalLineAssistant provides lineAssistant) {
            QuickEntry(
                book, remember(book.settings, book.currencies) { Money.of(book) }, store, today, start,
                onAll = {
                    quick = null
                    covers = arrayListOf()
                    asked = Place.Edit(Entity.TRANSACTION, null, filled = it)
                },
                onDismiss = { quick = null },
            )
        }
    }
}

private sealed interface Place : Serializable {
    /** A screen of the interface spec. */
    data class Screen(val id: String) : Place

    /**
     * A complete built-in form. Without an [id] it adds a new item, for a transaction of [startKind] or with what
     * [draft] already holds.
     */
    data class Edit(
        val entity: Entity, val id: Long?, val startKind: Kind? = null, val draft: TransactionDraft? = null,
        val origin: FoundOrigin? = null,
        /** What the user wrote about it already. */
        val line: String = "",
        /** What they already have from the quick entry. */
        val filled: Filled? = null,
        /** Set if the transaction can only be this, because that is what was tapped. */
        val direction: Direction? = null,
        val kind: Kind? = null,
    ) : Place

    /** The transactions behind something that was tapped. [about] is the item, if it is one that can be edited. */
    data class History(val filter: TransactionFilter, val about: Subject?) : Place

    /** The app's own screen for all of a feature that the layout shows only in part. */
    data class Whole(val feature: Feature) : Place

}

/** A [place] the user went to, and the item it grew out of, if any. */
private data class Stop(val place: Place, val origin: String? = null) : Serializable

/** One of the [Stop]s on screen. Two of them are, while one replaces the other. */
private data class Shown(val key: String, val stop: Stop, val depth: Int, val tab: String)

/** The first stop is always the screen of a tab. */
private val List<Stop>.tab get() = (first().place as Place.Screen).id

/** Up to the first one that is about something that was deleted in the meantime. */
private fun List<Stop>.whileThere(spec: InterfaceSpec, book: Book): List<Stop> = takeWhile {
    when (val place = it.place) {
        is Place.Screen -> spec.screen(place.id) != null
        is Place.Edit -> place.id == null || Subject(place.entity, place.id) in book
        is Place.History -> place.about == null || place.about in book
        is Place.Whole -> true
    }
}

private operator fun Book.contains(item: Subject): Boolean = when (item.entity) {
    Entity.TRANSACTION -> item.id in details
    Entity.SOURCE -> item.id in sourceNames
    Entity.CATEGORY -> item.id in categoryNames
    Entity.BUDGET -> item.id in budgetPostNames
}

/** The add button is always there, so it needs no saved ID. */
private const val ADD_BUTTON = "add button"

/** Shows [spec]: its tabs, its screens and the way between them. [current] is false while something else replaces it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun PersonalInterface(
    spec: InterfaceSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate, current: Boolean,
    onPick: (ComponentSpec, Parameter, ItemRef) -> Unit, onChat: () -> Unit,
    /** How many payments wait to be checked. */
    foundPayments: Int, onPayments: () -> Unit,
    /** Set while the automatic backup fails. */
    onBackupSettings: (() -> Unit)?,
    onCurrencies: () -> Unit,
    /** Set while there are no reminders of bills. */
    onRemind: (() -> Unit)?,
    data: DataActions,
    /** Saves some transactions as a file. [done] is called once it is there. */
    onExport: (ids: Set<Long>, asExcel: Boolean, done: () -> Unit) -> Unit,
    /** A form to open now. */
    asked: Place?, onAskedShown: () -> Unit,
    /** A filled-in transaction was saved in its form. */
    onEntered: (FoundOrigin, source: Long) -> Unit,
    /** Two sources became one. */
    onMerged: suspend (from: Long, into: Long) -> Unit,
    /** Opens the quick entry, with what the screen is about. */
    onQuick: (TransactionDraft) -> Unit,
    /** Whether the user found out that the add button can be held. */
    knowsHold: Boolean,
    /** Whether a form is open, which the quick entry must not cover. */
    onForm: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val add = stringResource(R.string.add)
    val start = Stop(Place.Screen(spec.tabs.first().screen))
    // The first stop is a tab. The interface may have changed since the stops were remembered.
    var remembered by rememberSaveable { mutableStateOf<List<Stop>>(arrayListOf(start)) }
    val stops = remembered.takeIf { all -> all.all { it.place !is Place.Screen || spec.screen(it.place.id) != null } } ?: listOf(start)
    val place = stops.last().place
    val screen = (place as? Place.Screen)?.let { spec.screen(it.id) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // The source whose balance is being corrected.
    var correcting by rememberSaveable { mutableStateOf<Long?>(null) }
    var formsSaved by rememberSaveable { mutableIntStateOf(0) }
    // Whether the interface has a button of its own in view that does the same as the app's add button.
    var ownAddButton by remember { mutableStateOf(true) }
    // Keeps the scroll position and filters of the places below the current one.
    val state = rememberSaveableStateHolder()
    fun key(index: Int, all: List<Stop> = stops): String {
        val it = all[index].place
        // Only a form that is a tab starts again. Everything else stays as it was left.
        val turn = if (it is Place.Screen && spec.screen(it.id)?.form != null) formsSaved else 0
        return "${all.tab} $index ${(it as? Place.Edit)?.copy(draft = null) ?: it} $turn"
    }
    // What is open in the other tabs, by their first screen.
    var left by rememberSaveable { mutableStateOf<Map<String, List<Stop>>>(hashMapOf()) }
    fun leftIn(tab: String) = left[tab].orEmpty().whileThere(spec, book)

    // What was tapped, until it opens something in the same moment.
    val tapped = remember { arrayOfNulls<String>(1) }
    fun open(next: Place) {
        remembered = ArrayList(stops + Stop(next, tapped[0]))
        tapped[0] = null
    }
    fun back() {
        deleting = false
        state.removeState(key(stops.lastIndex))
        remembered = ArrayList(stops.dropLast(1))
    }
    /** Leaves the form of a deleted item, and the history that was opened for it. */
    fun leaveDeleted(item: Subject) {
        deleting = false
        val left = stops.dropLast(1).filterNot { (it.place as? Place.History)?.about == item }
        (left.size..stops.lastIndex).forEach { state.removeState(key(it)) }
        remembered = ArrayList(left)
    }
    fun merge(from: Long, into: Long) {
        scope.launch {
            if (store.mergeSource(from, into) is SaveResult.Saved) {
                touch(Touch.DONE)
                onMerged(from, into)
                leaveDeleted(Subject(Entity.SOURCE, from))
            }
        }
    }
    fun formDone() {
        // The form only closes after saving, so the newest transaction is the one from this form.
        (place as? Place.Edit)?.origin?.let { onEntered(it, store.book.value!!.ledger.transactions.maxBy { saved -> saved.id }.sourceId) }
        // A form that is a tab has nowhere to go back to, so it starts empty again.
        if (stops.size > 1) back() else formsSaved++
    }
    // The current tab was tapped, and has nothing open that could be closed.
    var toTop by remember { mutableStateOf(false) }
    /** A tab as the user left it, or from its start. The current one always starts again. */
    fun showTab(index: Int, asLeft: Boolean = true) {
        deleting = false
        tapped[0] = null
        toTop = false
        val tab = spec.tabs[index].screen
        val before = if (tab == stops.tab) stops else left[tab].orEmpty()
        val next = (if (asLeft && tab != stops.tab) leftIn(tab) else emptyList()).ifEmpty { listOf(Stop(Place.Screen(tab))) }
        (next.size..before.lastIndex).forEach { state.removeState(key(it, before)) }
        val others = left - tab - stops.tab
        left = HashMap(if (tab != stops.tab && stops.size > 1) others + (stops.tab to ArrayList(stops)) else others)
        remembered = ArrayList(next)
    }
    // Why the current screen was opened, until it has dealt with it.
    var arrival by remember { mutableStateOf<Arrival?>(null) }
    /** To all of a feature: the tab that shows it, or else a screen of its own. The one way there, from everywhere. */
    fun go(wanted: Arrival) {
        val home = spec.whereIs(wanted.feature)
        val tab = spec.tabs.indexOfFirst { it.screen == home.screen?.id }
        val target = if (home.screen != null) Place.Screen(home.screen.id) else Place.Whole(home.feature)
        arrival = Arrival(home.feature, home.filter ?: wanted.filter, wanted.searches)
        when {
            place == target -> Unit
            // Everything of that feature, whatever was open there.
            tab >= 0 -> showTab(tab, asLeft = false)
            else -> open(target)
        }
    }
    // Picked in a list, and only as long as that screen is there.
    val selection = rememberSelection()
    var deletingSelected by rememberSaveable { mutableStateOf(false) }
    var pickedOn by rememberSaveable { mutableStateOf<Place?>(null) }
    LaunchedEffect(place) {
        if (pickedOn != place) selection.leave()
        pickedOn = place
    }
    LaunchedEffect(book.ledger) { selection.keepOnly(book.ledger.transactions.map { it.id }.toSet()) }
    val shown = Shown(key(stops.lastIndex), stops.last(), stops.size, stops.tab)
    // Back closes what was opened, then returns to the first tab, and only then leaves the app.
    val before = when {
        !current -> null
        stops.size > 1 -> Shown(key(stops.lastIndex - 1), stops[stops.lastIndex - 1], stops.size - 1, stops.tab)
        stops.tab != listOf(start).tab -> leftIn(listOf(start).tab).ifEmpty { listOf(start) }.let { Shown(key(it.lastIndex, it), it.last(), it.size, it.tab) }
        else -> null
    }
    val way = rememberWay(shown, before, "place") { if (stops.size > 1) back() else showTab(0) }
    BackHandler(current && selection.isActive) { selection.clear() }
    LaunchedEffect(asked, current) {
        if (asked != null && current) {
            // A feature is wherever the layout has it.
            if (asked is Place.Whole) go(Arrival(asked.feature, TransactionFilter()))
            else if (place != asked) open(asked)
            onAskedShown()
        }
    }

    val titles = Feature.entries.associateWith { it.title() }
    val seeAll = stringResource(R.string.see_all)
    val quickName = stringResource(R.string.quick_entry)
    var skipping by rememberSaveable { mutableStateOf<Pair<Long, Skip>?>(null) }
    val actions = ScreenActions(
        link = { id ->
            val target = spec.screen(id)!!
            val icon = if (target.form == null) R.drawable.ic_open else R.drawable.ic_add
            // The add button of the app hides while this one is in view, so it can be held as well.
            val hold = target.form?.takeIf { it.entity == Entity.TRANSACTION && it.kind == null }
                ?.let { form -> Hold(quickName) { onQuick(TransactionDraft.startingWith(book, today).let { if (form.direction == null) it else it.withDirection(form.direction) }) } }
            Link(target.title, icon, target.icon(), hold) { open(Place.Screen(id)) }
        },
        addLink = { entity, startKind -> Link(add, R.drawable.ic_add, R.drawable.ic_add) { open(Place.Edit(entity, null, startKind)) } },
        whole = { feature, from, filter ->
            val home = spec.whereIs(feature)
            if (from == (home.screen?.id ?: home.feature.name)) null
            // Only a part of what is there, so its name would promise something else.
            else Link(if (home.filter != null) seeAll else home.screen?.title ?: titles.getValue(home.feature), R.drawable.ic_open, R.drawable.ic_open) { go(Arrival(feature, filter)) }
        },
        edit = { entity, id -> open(Place.Edit(entity, id)) },
        form = { spec.screen(it)?.form },
        history = { filter, about -> open(Place.History(filter, about)) },
        payBill = { scope.launch { touch(if (store.payBill(it, today) is SaveResult.Saved) Touch.DONE else Touch.REFUSED) } },
        skipBill = { id -> skipping = store.book.value?.skip(id)?.let { id to it } },
        repay = { loan, left ->
            val draft = TransactionDraft.startingWith(book, today).withLoan(loan.id, book).copy(sourceId = loan.sourceId, amount = money.toInput(left))
            open(Place.Edit(Entity.TRANSACTION, null, draft = draft, kind = Kind.REPAYMENT))
        },
        remind = onRemind,
        showIn = { code -> scope.launch { store.showIn(code) } },
        setCountLoans = { scope.launch { store.setCountLoansInTotals(it) } },
        pick = onPick,
        data = data,
    )
    val isForm = if (place is Place.Screen) screen?.form != null else place is Place.Edit
    LaunchedEffect(isForm) { onForm(isForm) }
    // Only where transactions are looked at, and filled in with what they are about.
    val newHere = when (place) {
        // On the first tab, unless the layout is about something else, such as only bills.
        is Place.Screen -> if ((place == start.place && spec.screens.any { it.addsAnything() }) || (screen != null && Feature.HISTORY.homeIn(screen) != null)) TransactionDraft.startingWith(book, today) else null
        is Place.Whole -> if (place.feature == Feature.HISTORY) TransactionDraft.startingWith(book, today) else null
        is Place.History -> TransactionDraft.startingWith(book, today).about(place.filter, book)
        is Place.Edit -> null
    }
    // Only the screens of the interface can have one.
    LaunchedEffect(place) { if (place is Place.History || place is Place.Whole) ownAddButton = false }

    val hasTabs = spec.tabs.size > 1
    // A list scrolls under the tabs. A form ends above them, because its buttons are at the bottom.
    val softEdge by animateFloatAsState(if (hasTabs && !isForm) 1f else 0f, Motion.screen(), label = "edge")

    SharedTransitionLayout {
        val transitions = this
        Scaffold(
            topBar = {
                Column {
                    val title = screen?.title ?: when (place) {
                        is Place.History -> historyTitle(place.filter, place.about, book)
                        is Place.Whole -> titles.getValue(place.feature)
                        else -> title(place)
                    }
                    if (selection.isActive) SelectionBar(
                        selection, book, money, onExport = { onExport(selection.ids, it, selection::clear) }, onDelete = { deletingSelected = true },
                    ) else AppBar(
                        title, if (stops.size > 1) ::back else null,
                        content = {
                            AnimatedContent(title to (stops.size > 1), transitionSpec = { Motion.fade() }, label = "title") { (text, isOpened) ->
                                ScreenTitle(text, isOpened)
                            }
                        },
                        actions = {
                            if (place is Place.Edit && place.id != null) {
                                IconAction(R.drawable.ic_delete, R.string.delete) { deleting = true }
                            }
                            (place as? Place.History)?.about?.let { item ->
                                IconAction(R.drawable.ic_edit, item.entity.editText()) { open(Place.Edit(item.entity, item.id)) }
                            }
                            if (!isForm) {
                                IconAction(R.drawable.ic_search, R.string.search) {
                                    // A new search looks at everything, whatever was filtered before.
                                    val home = spec.whereIs(Feature.HISTORY).screen
                                    val isThere = place == (home?.let { Place.Screen(it.id) } ?: Place.Whole(Feature.HISTORY))
                                    go(Arrival(Feature.HISTORY, if (isThere) null else TransactionFilter(), searches = true))
                                }
                            }
                            IconAction(R.drawable.ic_chat, R.string.chat, onChat)
                        },
                    )
                    if (!isForm) {
                        if (onBackupSettings != null) {
                            Notice(stringResource(R.string.auto_backup_failed_short), palette.danger, onBackupSettings)
                        }
                        if (book.withoutRate.isNotEmpty()) {
                            Notice(stringResource(R.string.rate_missing_short, book.withoutRate.joinToString()), palette.warning, onCurrencies)
                        }
                        if (foundPayments > 0) {
                            Notice(pluralStringResource(R.plurals.payments_waiting, foundPayments, foundPayments), palette.selected, onPayments)
                        }
                    }
                }
            },
            bottomBar = {
                // A form that was opened gets the whole height. One that is a tab keeps the way out.
                AnimatedVisibility(
                    hasTabs && !(isForm && stops.size > 1),
                    // Not clipped, because the soft edge is drawn above the tabs.
                    enter = expandVertically(Motion.screen(), clip = false) + fadeIn(Motion.screen()),
                    exit = shrinkVertically(Motion.screen(), clip = false) + fadeOut(Motion.screen()),
                ) {
                    TabBar(
                        spec.tabs.map { Tab(spec.screen(it.screen)!!.title, it.icon.drawable()) },
                        selected = spec.tabs.indexOfFirst { it.screen == stops.tab }.coerceAtLeast(0),
                        softEdge = { softEdge },
                        onSelect = { if (spec.tabs[it].screen == stops.tab && stops.size == 1 && !isForm) toTop = true else showTab(it) },
                    )
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    newHere != null && !ownAddButton && !selection.isActive, enter = scaleIn(Motion.screen()) + fadeIn(Motion.screen()),
                    exit = scaleOut(Motion.screen()) + fadeOut(Motion.screen()),
                ) {
                    CompositionLocalProvider(LocalGrowth provides Growth(transitions, this) {}) {
                        AddButton(
                            Modifier.grownFrom(ADD_BUTTON),
                            onClick = {
                                tapped[0] = ADD_BUTTON
                                open(Place.Edit(Entity.TRANSACTION, null, draft = newHere))
                            },
                            onHold = { newHere?.let(onQuick) },
                        )
                    }
                }
            },
        ) { insets ->
            val bottom = PaddingValues(bottom = insets.calculateBottomPadding())
            val direction = LocalLayoutDirection.current
            val others = PaddingValues(insets.calculateStartPadding(direction), insets.calculateTopPadding(), insets.calculateEndPadding(direction))
            way.AnimatedContent(
                // What grows stays below the title, which changes by itself.
                Modifier.blurredUnder(bottom.calculateBottomPadding()) { softEdge }.padding(others).consumeWindowInsets(others),
                contentKey = { it.key },
                transitionSpec = {
                    val forward = targetState.depth > initialState.depth
                    val grows = (if (forward) targetState else initialState).stop.origin != null
                    if (targetState.tab != initialState.tab || targetState.depth == initialState.depth || grows) Motion.fade() else Motion.between(forward)
                },
            ) { visible ->
                val visibility = this
                CompositionLocalProvider(LocalGrowth provides Growth(transitions, visibility) { tapped[0] = it }, LocalSkip provides actions.skipBill, LocalSelection provides selection) {
                    Box(
                        Modifier.fillMaxSize().grownFrom(visible.stop.origin).background(palette.background)
                            .ignoreTouches(visible.key != shown.key),
                    ) {
                        state.SaveableStateProvider(visible.key) {
                            val aboveTabs = Modifier.padding(bottom).consumeWindowInsets(bottom)
                            // With no tabs below it, a form goes to the edge of the screen, and its keypad keeps clear of the system's buttons.
                            val form = if (hasTabs && visible.depth == 1) aboveTabs else Modifier
                            when (val there = visible.stop.place) {
                                is Place.Edit -> BuiltInForm(there, book, money, store, today, ::formDone, form, ::merge, knowsHold)
                                is Place.History -> HistoryContent(
                                    there.filter, there.about, book, money, today, if (hasTabs) Modifier else aboveTabs,
                                    covered = if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                    onOpen = { open(Place.Edit(Entity.TRANSACTION, it)) }, onPay = actions.payBill, onTransfer = { open(Place.Edit(Entity.TRANSACTION, null, draft = TransactionDraft(today, direction = Direction.TRANSFER, sourceId = it), direction = Direction.TRANSFER)) }, onCorrect = { correcting = it },
                                    pageOf = spec::pageOf,
                                )
                                is Place.Whole -> ScreenContent(
                                    ScreenSpec(there.feature.name, "", null, there.feature.components.map { if (it.label == null) it else it.copy(label = there.feature.title()) }), book, money, today, actions,
                                    if (hasTabs) Modifier else aboveTabs, if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                    arrival.takeIf { visible.key == shown.key }, { arrival = null },
                                )
                                is Place.Screen -> {
                                    // On its way out it may already be gone from the interface.
                                    val content = spec.screen(there.id)
                                    when {
                                        content == null -> Unit
                                        content.form == null -> ScreenContent(
                                            content, book, money, today, actions, if (hasTabs) Modifier else aboveTabs,
                                            covered = if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                            arrival = arrival.takeIf { visible.key == shown.key }, onArrived = { arrival = null },
                                            toTop = toTop && visible.key == shown.key, onTop = { toTop = false },
                                        ) {
                                            if (visible.key == shown.key) ownAddButton = it
                                        }
                                        else -> PersonalForm(content, book, money, store, today, ::formDone, form)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    correcting?.takeIf { it in book.sourceNames }?.let { source ->
        CorrectBalanceSheet(source, book, money.of(book.currencyOf(source)), { correcting = null }) { actual ->
            correcting = null
            scope.launch { touch(if (store.correctBalance(source, actual, today) is SaveResult.Saved) Touch.DONE else Touch.REFUSED) }
        }
    }
    if (deletingSelected && selection.isActive) {
        DeleteSelectedDialog(
            selection.ids, book, store,
            onDeleted = {
                deletingSelected = false
                selection.clear()
            },
            onDismiss = { deletingSelected = false },
        )
    }
    skipping?.let { (id, skip) -> SkipDialog(id, skip, store, onSkipped = { skipping = null }, onDismiss = { skipping = null }) }
    if (deleting && place is Place.Edit && place.id != null) {
        DeleteDialog(place.entity, place.id, book, store, onDeleted = { leaveDeleted(Subject(place.entity, place.id)) }, onDismiss = { deleting = false })
    }
}

/** In place of the title while transactions are picked. */
@Composable
private fun SelectionBar(selection: Selection, book: Book, money: Money, onExport: (asExcel: Boolean) -> Unit, onDelete: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    AppBar(
        "", null, navigation = { IconAction(R.drawable.ic_close, R.string.cancel_selection, selection::clear) },
        content = { SelectionTitle(selection.ids, book, money) },
        actions = {
            IconAction(R.drawable.ic_select_all, R.string.select_all, selection::selectAll)
            Box {
                IconAction(R.drawable.ic_download, R.string.export_selected) { choosing = true }
                DropdownMenu(choosing, { choosing = false }) {
                    listOf(R.string.as_excel to true, R.string.as_csv to false).forEach { (text, asExcel) ->
                        DropdownMenuItem(
                            { Text(stringResource(text)) },
                            {
                                choosing = false
                                onExport(asExcel)
                            },
                        )
                    }
                }
            }
            IconAction(R.drawable.ic_delete, R.string.delete, onDelete)
        },
    )
}

/** Something that waits for the user, above every screen that isn't a form. */
@Composable
private fun Notice(text: String, tint: Tint, onOpen: () -> Unit) {
    Row(
        Modifier.padding(horizontal = Space.edge, vertical = 4.dp).clip(RoundedCornerShape(Radius.control))
            .background(tint.container).padding(start = Space.edge, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, Modifier.weight(1f), color = tint.content, style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onOpen) { Text(stringResource(R.string.check), color = tint.content) }
    }
}

/** Whether this is a form for ordinary transactions, like the one the app's own add button opens. */
private fun ScreenSpec.addsAnything(): Boolean =
    form?.entity == Entity.TRANSACTION && (form.kind == null || form.kind == Kind.DEFAULT)

@Composable
private fun title(place: Place) = stringResource(
    when {
        place is Place.Edit && place.direction == Direction.TRANSFER -> R.string.transfer
        place is Place.Edit && place.kind == Kind.REPAYMENT -> R.string.record_repayment
        place !is Place.Edit -> R.string.add_transaction
        place.id == null -> newItemTitle(place.entity)
        else -> place.entity.editText()
    },
)

private fun Entity.editText(): Int = when (this) {
    Entity.TRANSACTION -> R.string.edit_transaction
    Entity.SOURCE -> R.string.edit_source
    Entity.CATEGORY -> R.string.edit_category
    Entity.BUDGET -> R.string.edit_budget_post
}

@Composable
private fun BuiltInForm(
    place: Place.Edit, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit, modifier: Modifier,
    onMerge: (from: Long, into: Long) -> Unit, knowsHold: Boolean,
) {
    when (place.entity) {
        Entity.TRANSACTION -> TransactionForm(book, money, store, today, onDone, modifier, place.id, direction = place.direction, kind = place.kind, startKind = place.startKind, start = place.draft, startLine = place.line, filled = place.filled, lineHint = if (knowsHold) null else stringResource(R.string.hold_hint))
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier, place.id, onMerge = place.id?.let { id -> { into -> onMerge(id, into) } })
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier, place.id)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier, place.id)
    }
}

/**
 * A form screen of the interface spec. It only adds. A transaction is added often, so its form can be as short as the
 * interface wants. Everything else has the same complete form for adding and editing.
 */
@Composable
private fun PersonalForm(
    screen: ScreenSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit,
    modifier: Modifier,
) {
    val form = screen.form!!
    val items = screen.formItems()
    when (form.entity) {
        Entity.TRANSACTION ->
            TransactionForm(book, money, store, today, onDone, modifier, items = items, direction = form.direction, kind = form.kind)
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier)
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier)
    }
}

private fun TabIcon.drawable(): Int = when (this) {
    TabIcon.HOME -> R.drawable.ic_home
    TabIcon.HISTORY -> R.drawable.ic_history
    TabIcon.BUDGET -> R.drawable.ic_budget
    TabIcon.CHART -> R.drawable.ic_chart
    TabIcon.WALLET -> R.drawable.ic_wallet
    TabIcon.BILL -> R.drawable.ic_bill
    TabIcon.LOAN -> R.drawable.ic_loan
    TabIcon.SETTINGS -> R.drawable.ic_settings
}

/** The layouts are part of the app, so they can always be read. */
internal fun ReadyLayout.read(assets: AssetManager): InterfaceSpec =
    InterfaceSpec.parse(assets.open(file).bufferedReader().use { it.readText() })

@Composable
internal fun IconAction(@DrawableRes icon: Int, @StringRes text: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), stringResource(text)) }
}

/** Tapped, it opens the complete form. Held, the quick entry. */
@Composable
private fun AddButton(modifier: Modifier, onClick: () -> Unit, onHold: () -> Unit) {
    Surface(modifier, MaterialTheme.shapes.medium, palette.primary, palette.onPrimary, shadowElevation = 6.dp) {
        Box(
            Modifier.combinedClickable(role = Role.Button, onLongClickLabel = stringResource(R.string.quick_entry), onLongClick = onHold, onClick = onClick).size(56.dp),
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_transaction)) }
    }
}
