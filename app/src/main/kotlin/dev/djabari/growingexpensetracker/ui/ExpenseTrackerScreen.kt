package dev.djabari.growingexpensetracker.ui

import android.content.res.AssetManager
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.payments.Currencies
import dev.djabari.growingexpensetracker.payments.InstalledApps
import dev.djabari.growingexpensetracker.payments.PaymentAccess
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.PICKS
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.spec.SavedInterface
import dev.djabari.growingexpensetracker.spec.layoutFor
import dev.djabari.growingexpensetracker.spec.picks
import dev.djabari.growingexpensetracker.spec.validate
import dev.djabari.growingexpensetracker.transfer.Archive
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.Backup
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.Csv
import dev.djabari.growingexpensetracker.transfer.ExcelExport
import dev.djabari.growingexpensetracker.transfer.SelectionCsv
import dev.djabari.growingexpensetracker.transfer.SqliteFile
import dev.djabari.growingexpensetracker.transfer.Workbook
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.ignoreTouches
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.form.Filled
import dev.djabari.growingexpensetracker.ui.form.LocalLineAssistant
import dev.djabari.growingexpensetracker.ui.form.LocalReceipts
import dev.djabari.growingexpensetracker.ui.form.QuickEntry
import dev.djabari.growingexpensetracker.ui.form.ReceiptTools
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.rememberLineAssistant
import dev.djabari.growingexpensetracker.ui.navigation.Cover
import dev.djabari.growingexpensetracker.ui.navigation.Place
import dev.djabari.growingexpensetracker.ui.navigation.Screens
import dev.djabari.growingexpensetracker.ui.navigation.Stage
import dev.djabari.growingexpensetracker.ui.navigation.Where
import dev.djabari.growingexpensetracker.ui.navigation.rememberScreens
import dev.djabari.growingexpensetracker.ui.navigation.stages
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    receipts: ReceiptTools? = null,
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
    // Goes up when all data is replaced. What was open is about the old data then, and the same IDs can belong to something else.
    var generation by rememberSaveable { mutableIntStateOf(0) }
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
    val data = DataActions(export, { if (book.attachments.isEmpty()) saveDatabase("expense-tracker-$today.sqlite") else saveArchive("expense-tracker-$today.zip") }, { saveExcel("expense-tracker-$today.xlsx") }, openFile, { open(Cover.SETTINGS) }, { open(Cover.SUMMARY) }, exported) { exported = null }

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

    val stages = stages(covers, importing != null, welcomed, book.settings != null, spec != null)
    fun leave() {
        if (importing != null) importing = null else if (covers.lastOrNull() == Cover.CONNECT) leaveConnecting() else back()
    }
    val rateKeeper = LocalRateKeeper.current
    // As soon as there is a second currency, wherever it came from.
    LaunchedEffect(book.currencies, today) { rateKeeper?.refresh() }
    // Ready before the form that needs it opens.
    LaunchedEffect(book.currencies) { withContext(Dispatchers.Default) { book.currencies.forEach(Currencies::marksOf) } }

    fun keyOf(stage: Stage) = if (stage.name == Stage.Name.INTERFACE) "${stage.name} $generation" else "${stage.name} ${stage.depth}"
    val screens = rememberScreens(stages, { _, stage -> Where(keyOf(stage), stage.depth) }) { stage, _ ->
        // While one screen replaces another, both are here, and only the new one may react.
        val current = stage == stages.last()
        Box(Modifier.fillMaxSize().ignoreTouches(!current)) {
            when (stage.name) {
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
                                    generation++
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
                        onBack = if (before == null) null else ::back,
                    )
                }
                Stage.Name.LAYOUTS -> LayoutPicker(::read, ::choose, onPick = { open(Cover.PICK) }, ::back)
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
                    onBack = ::back,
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
                Stage.Name.SUMMARY -> SummaryScreen(book, documents, today, ::back)
                Stage.Name.PAYMENTS -> FoundPaymentsScreen(payments, book, store, today, editEntry, ::back)
                // On its way out it may already be gone, after an import without a layout.
                Stage.Name.INTERFACE ->
                    if (spec != null && book.settings != null) {
                        CompositionLocalProvider(LocalCurrencyMode provides spec.currencies, LocalLineAssistant provides lineAssistant, LocalAttachments provides tools, LocalReceipts provides receipts) {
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
    Screens(screens, Modifier.background(palette.background), ::moveStage, ::leave)
    // Over any screen but a form, where the same can be written at the top.
    OnShake(quickSettings.shake && spec != null && book.settings != null && importing == null && covers.lastOrNull() != Cover.CONNECT && quick == null && (covers.isNotEmpty() || !inForm)) {
        touch(Touch.DONE)
        quick = TransactionDraft.startingWith(book, today)
    }
    quick?.takeIf { book.settings != null }?.let { start ->
        CompositionLocalProvider(LocalLineAssistant provides lineAssistant, LocalAttachments provides tools, LocalReceipts provides receipts) {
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

private fun moveStage(from: Where, to: Where) = Motion.between(forward = to.depth > from.depth)

/** The layouts are part of the app, so they can always be read. */
internal fun ReadyLayout.read(assets: AssetManager): InterfaceSpec =
    InterfaceSpec.parse(assets.open(file).bufferedReader().use { it.readText() })

@Composable
internal fun IconAction(@DrawableRes icon: Int, @StringRes text: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), stringResource(text)) }
}
