package dev.djabari.growingexpensetracker.ui

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AiChat
import dev.djabari.growingexpensetracker.ai.AiService
import dev.djabari.growingexpensetracker.ai.AiSetup
import dev.djabari.growingexpensetracker.ai.Gateway
import dev.djabari.growingexpensetracker.ai.Gemini
import dev.djabari.growingexpensetracker.ai.KeyVault
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.nano.NanoStatus
import dev.djabari.growingexpensetracker.quick.QuickEntryTile
import dev.djabari.growingexpensetracker.quick.QuickEntryWidget
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.HeroSwitch
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.Choice
import dev.djabari.growingexpensetracker.ui.form.SecretInput
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import dev.djabari.growingexpensetracker.ui.form.TextInput
import kotlinx.coroutines.launch

// The built-in screens around the AI. They aren't part of the interface spec.

/** The very first screen. */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onRestore: () -> Unit, /** Null without Google Play services. */ onCloud: (() -> Unit)?) {
    val window = LocalActivity.current?.window
    // The only screen that is dark in light mode, so the status bar and the phone's buttons need light icons here.
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val statusBefore = bars?.isAppearanceLightStatusBars ?: false
        val buttonsBefore = bars?.isAppearanceLightNavigationBars ?: false
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = statusBefore
            bars?.isAppearanceLightNavigationBars = buttonsBefore
        }
    }
    Box(Modifier.fillMaxSize().background(palette.hero).safeDrawingPadding().padding(24.dp)) {
        Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())) {
            // The launcher icon has empty space around it. Without the offset it wouldn't line up with the text.
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(200.dp).offset(x = (-60).dp))
            Text(stringResource(R.string.welcome_title), color = palette.onHero, style = MaterialTheme.typography.displaySmall)
            Text(
                stringResource(R.string.welcome_text), Modifier.padding(top = 12.dp, bottom = 136.dp),
                color = palette.mutedOnHero, style = MaterialTheme.typography.bodyLarge,
            )
        }
        val activity = LocalActivity.current
        if (activity != null) {
            Box(Modifier.align(Alignment.TopStart).offset(x = -Space.edge)) {
                HeroSwitch(Language.entries.map { it to it.ownName }, Language.shown(activity)) { Language.choose(activity, it) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter)) {
            Button(
                onStart, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(palette.accent, palette.hero),
            ) { Text(stringResource(R.string.get_started), style = MaterialTheme.typography.titleMedium) }
            TextButton(onRestore, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.restore_from_file), color = palette.mutedOnHero)
            }
            if (onCloud != null) TextButton(onCloud, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.restore_from_cloud), color = palette.mutedOnHero)
            }
        }
    }
}

/** Asks for an API key. The app works without one, so it can always be skipped. */
@Composable
fun ConnectAi(vault: KeyVault, onSaved: () -> Unit, onSkip: () -> Unit, onSettings: () -> Unit, onBack: (() -> Unit)?) {
    BuiltInScreen(stringResource(R.string.connect_title), onBack, onSettings) {
        Text(stringResource(R.string.connect_intro), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        var service by rememberSaveable { mutableStateOf(AiService.GEMINI) }
        KeyForm(vault, service, { service = it }, onSaved)
        WhatIsSent(service)
        TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.use_without_ai)) }
    }
}

/** The user's data, and the AI. */
@Composable
fun SettingsScreen(
    vault: KeyVault, nano: Nano, chat: AiChat, backup: AutoBackup, onFolder: () -> Unit, cloud: @Composable () -> Unit, quickEntry: QuickEntrySettings, onPayments: () -> Unit, data: DataActions,
    store: LedgerStore,
    onOverview: () -> Unit,
    onAbout: () -> Unit,
    onReminders: () -> Unit,
    onCurrencies: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasKey by vault.hasKey.collectAsState()
    val state by chat.state.collectAsState()
    var replacing by rememberSaveable { mutableStateOf(false) }
    var changingModel by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    BuiltInScreen(stringResource(R.string.settings), onBack) {
        Panel(null) {
            ItemRow(stringResource(R.string.example_what), details = stringResource(R.string.about_overview), onClick = onOverview) { IconTile(R.drawable.ic_help) }
        }
        LanguagePanel()
        LocalAppLock.current?.let { LockPanel(it) }
        LocalAssistant.current?.takeIf { it.isAvailable }?.let { AssistantPanel(it) }
        Panel(stringResource(R.string.quick_entry)) {
            val quick by quickEntry.state.collectAsState()
            Text(stringResource(R.string.quick_entry_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
            SwitchRow(stringResource(R.string.quick_entry_shake), quick.shake, quickEntry::openByShaking, Modifier.padding(horizontal = Space.edge))
            Text(stringResource(R.string.quick_entry_shake_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
            val context = LocalContext.current
            Text(stringResource(R.string.quick_entry_outside), Modifier.padding(horizontal = Space.edge).padding(top = 12.dp), palette.mutedInk)
            Column(Modifier.padding(horizontal = 4.dp)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) TextButton({ QuickEntryTile.offer(context) }) { Text(stringResource(R.string.add_tile)) }
                if (remember(context) { QuickEntryWidget.canOffer(context) }) TextButton({ QuickEntryWidget.offer(context) }) { Text(stringResource(R.string.add_widget)) }
            }
        }
        DataPanel(stringResource(R.string.your_data), data)
        BackupPanel(backup, onFolder)
        cloud()
        Panel(null) { ItemRow(stringResource(R.string.reminders), details = stringResource(R.string.reminders_about), onClick = onReminders) { IconTile(R.drawable.ic_bill) } }
        val book by store.book.collectAsState()
        book?.takeIf { it.settings != null }?.let {
            Panel(null) { ItemRow(stringResource(R.string.currencies), value = it.currencies.joinToString(), details = stringResource(R.string.currencies_about), onClick = onCurrencies) { IconTile(R.drawable.ic_currencies) } }
        }
        DecimalsPanel(store)
        book?.takeIf { it.settings != null }?.let { CountLoansSwitch(it) { count -> scope.launch { store.setCountLoansInTotals(count) } } }
        Panel(stringResource(R.string.payments_title)) {
            Text(stringResource(R.string.payments_row), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
            TextButton(onPayments, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.set_up)) }
        }
        SectionHeader(stringResource(R.string.ai_settings))
        NanoPanel(nano)
        val setup by vault.setup.collectAsState()
        var service by rememberSaveable { mutableStateOf(setup.service) }
        if (hasKey && !replacing) {
            Panel(stringResource(R.string.key_saved, setup.service.text())) {
                Text(stringResource(R.string.key_stored), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
                if (setup.service != AiService.GEMINI) {
                    Text(stringResource(R.string.model_now, setup.model), Modifier.padding(horizontal = Space.edge, vertical = 4.dp))
                }
                Column(Modifier.padding(horizontal = 4.dp)) {
                    if (setup.service != AiService.GEMINI) {
                        TextButton({ changingModel = true }) { Text(stringResource(R.string.change_model)) }
                    }
                    TextButton({
                        service = setup.service
                        replacing = true
                    }) { Text(stringResource(R.string.replace_key)) }
                    TextButton({ removing = true }) { Text(stringResource(R.string.remove_key), color = palette.danger.content) }
                }
            }
        } else {
            KeyForm(vault, service, { service = it }, onSaved = { replacing = false })
        }
        WhatIsSent(if (hasKey && !replacing) setup.service else service)
        if (changingModel) {
            ModelDialog(setup, onDismiss = { changingModel = false }) {
                changingModel = false
                scope.launch { vault.useModel(it) }
            }
        }
        if (state.messages.isNotEmpty()) {
            OutlinedButton({ deleting = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.delete_conversation), color = palette.danger.content)
            }
        }
        Panel(null) { ItemRow(stringResource(R.string.about), details = stringResource(R.string.about_about), onClick = onAbout) }
    }
    if (removing) {
        Confirm(R.string.remove_key, R.string.remove_key_text, { removing = false }) { scope.launch { vault.remove() } }
    }
    if (deleting) {
        Confirm(R.string.delete_conversation, R.string.delete_conversation_text, { deleting = false }, chat::deleteConversation)
    }
}

/** Export, import, and what became of the last export. */
class DataActions(
    val export: () -> Unit, val exportDatabase: () -> Unit, val exportExcel: () -> Unit, val import: () -> Unit, val settings: () -> Unit, val summary: () -> Unit,
    /** Whether the last export was saved. Null if there was none. */
    val exported: Boolean?, val onExportShown: () -> Unit,
)

/** What the user can do with everything they recorded. [onMore] opens the rest of the app's settings, where this isn't already in them. */
@Composable
internal fun DataPanel(label: String, data: DataActions, onMore: (() -> Unit)? = null) {
    val left by rememberUpdatedState(data.onExportShown)
    DisposableEffect(Unit) { onDispose { left() } }
    Panel(label) {
        ItemRow(stringResource(R.string.summary), details = stringResource(R.string.summary_about), onClick = data.summary) { IconTile(R.drawable.ic_chart) }
        Text(stringResource(R.string.your_data_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
        Column(Modifier.padding(horizontal = 4.dp)) {
            TextButton(data.export) { Text(stringResource(R.string.export_button)) }
            TextButton(data.exportDatabase) { Text(stringResource(R.string.export_database)) }
            TextButton(data.exportExcel) { Text(stringResource(R.string.export_excel)) }
            TextButton(data.import) { Text(stringResource(R.string.import_file)) }
            if (onMore != null) TextButton(onMore) { Text(stringResource(R.string.more_settings)) }
        }
        if (data.exported != null) {
            Text(
                stringResource(if (data.exported) R.string.export_done else R.string.export_failed),
                Modifier.padding(horizontal = Space.edge).semantics { liveRegion = LiveRegionMode.Polite },
                if (data.exported) palette.income.content else palette.danger.content,
            )
        }
    }
}

/** The app starts again in the language that is chosen, on the same screen. */
@Composable
internal fun LanguagePanel() {
    val activity = LocalActivity.current ?: return
    val chosen = remember(activity) { Language.chosen(activity) }
    Panel(stringResource(R.string.language)) {
        ChipRow {
            Chip(stringResource(R.string.language_phone), chosen == null) { Language.choose(activity, null) }
            Language.entries.forEach { Chip(it.ownName, it == chosen) { Language.choose(activity, it) } }
        }
    }
}

/** How exact amounts are. Not there before a currency was chosen. */
@Composable
private fun DecimalsPanel(store: LedgerStore) {
    val scope = rememberCoroutineScope()
    val book by store.book.collectAsState()
    val settings = book?.settings ?: return
    var refused by remember(settings) { mutableStateOf(false) }
    val money = remember(settings) { Money.of(settings) }
    Panel(stringResource(R.string.decimals)) {
        Text(
            stringResource(R.string.decimals_text), Modifier.padding(horizontal = Space.edge).padding(bottom = 8.dp), palette.mutedInk,
        )
        ChipRow {
            Settings.DECIMALS.forEach { count ->
                Chip(if (count == 0) stringResource(R.string.no_decimals) else "0${money.decimalMark}${"0".repeat(count)}", count == settings.decimals) {
                    scope.launch { refused = !store.setDecimals(count) }
                }
            }
        }
        if (refused) {
            Text(
                stringResource(R.string.decimals_refused), Modifier.padding(horizontal = Space.edge).padding(top = 8.dp),
                palette.danger.content, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun BackupPanel(backup: AutoBackup, onFolder: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state by backup.state.collectAsState()
    val folder = state.folderName
    Panel(stringResource(R.string.auto_backup)) {
        val last = state.last
        Text(
            if (folder == null) stringResource(R.string.auto_backup_off) else stringResource(R.string.auto_backup_on, folder),
            Modifier.padding(horizontal = Space.edge), palette.mutedInk,
        )
        if (folder != null) {
            Text(
                when {
                    state.problem != null -> stringResource(R.string.auto_backup_failed)
                    last == null -> stringResource(R.string.auto_backup_waiting)
                    else -> stringResource(R.string.auto_backup_last, last.formatted())
                },
                Modifier.padding(horizontal = Space.edge, vertical = 4.dp),
                if (state.problem != null) palette.danger.content else palette.mutedInk,
            )
            BackupFrequency(state.every) { scope.launch { backup.startNew(it) } }
        }
        Column(Modifier.padding(horizontal = 4.dp)) {
            TextButton(onFolder) { Text(stringResource(if (folder == null) R.string.choose_folder else R.string.change_folder)) }
            if (folder != null) TextButton({ scope.launch { backup.turnOff() } }) { Text(stringResource(R.string.turn_off)) }
        }
        Text(
            stringResource(R.string.android_backup), Modifier.padding(horizontal = Space.edge),
            palette.mutedInk, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun AiService.text() = stringResource(
    when (this) {
        AiService.GEMINI -> R.string.service_gemini
        AiService.OPENROUTER -> R.string.service_openrouter
        AiService.OTHER -> R.string.service_other
    },
)

/** The key and where it belongs. They are always entered together, so a key never goes to another service's address. */
@Composable
private fun KeyForm(vault: KeyVault, service: AiService, onService: (AiService) -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    // Not rememberTextFieldState: Android would write the key down unencrypted when it closes the app.
    val input = remember(service) { TextFieldState() }
    var tried by remember(service) { mutableStateOf(false) }
    var model by rememberSaveable(service) { mutableStateOf(if (service == AiService.OPENROUTER) Gateway.SUGGESTED.first() else "") }
    var address by rememberSaveable(service) { mutableStateOf("") }
    val key = input.text.trim().toString()
    val setup = AiSetup(
        service, if (service == AiService.GEMINI) "" else model.trim(), if (service == AiService.OTHER) AiSetup.chatAddress(address) else "",
    )
    val goodKey = AiSetup.looksLikeKey(key)
    val goodModel = service == AiService.GEMINI || AiSetup.looksLikeModel(setup.model)
    val goodAddress = service != AiService.OTHER || AiSetup.looksLikeAddress(setup.address)

    Choice(stringResource(R.string.service), AiService.entries.map { it to it.text() }, service, onService)
    Text(
        stringResource(
            when (service) {
                AiService.GEMINI -> R.string.service_gemini_text
                AiService.OPENROUTER -> R.string.service_openrouter_text
                AiService.OTHER -> R.string.service_other_text
            },
        ),
        Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodySmall,
    )
    if (service != AiService.OTHER) {
        val gemini = service == AiService.GEMINI
        OutlinedButton({ browser.openUri(if (gemini) Gemini.KEY_PAGE else Gateway.KEY_PAGE) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(if (gemini) R.string.get_key else R.string.get_openrouter_key))
        }
    }
    if (service == AiService.OTHER) {
        TextInput(
            stringResource(R.string.address), address, { address = it }, stringResource(R.string.address_error).takeIf { tried && !goodAddress },
            KeyboardType.Uri,
        )
        Text(
            stringResource(R.string.address_hint), Modifier.padding(horizontal = 4.dp), palette.mutedInk,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (service != AiService.GEMINI) ModelInput(service, model, { model = it }, wrong = tried && !goodModel)
    SecretInput(stringResource(R.string.api_key), input, stringResource(R.string.api_key_error).takeIf { tried && !goodKey })
    Text(stringResource(R.string.key_stored), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
    Button(
        {
            tried = true
            if (goodKey && goodModel && goodAddress) {
                scope.launch {
                    vault.save(key, setup)
                    onSaved()
                }
            }
        },
        Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(R.string.connect), style = MaterialTheme.typography.titleMedium) }
}

/** Any model by its ID, and for OpenRouter a few good ones to tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelInput(service: AiService, model: String, onChange: (String) -> Unit, wrong: Boolean) {
    val browser = LocalUriHandler.current
    TextInput(stringResource(R.string.model), model, onChange, stringResource(R.string.model_error).takeIf { wrong })
    if (service == AiService.OPENROUTER) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Gateway.SUGGESTED.forEach { suggested ->
                FilterChip(suggested == model.trim(), { onChange(suggested) }, { Text(suggested.substringAfter('/')) }, shape = CircleShape)
            }
        }
        TextButton({ browser.openUri(Gateway.MODELS_PAGE) }) { Text(stringResource(R.string.all_models)) }
    }
}

@Composable
private fun ModelDialog(setup: AiSetup, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var model by rememberSaveable { mutableStateOf(setup.model) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_model)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { ModelInput(setup.service, model, { model = it }, wrong = false) }
        },
        confirmButton = {
            TextButton({ onChoose(model.trim()) }, enabled = AiSetup.looksLikeModel(model.trim())) { Text(stringResource(R.string.use)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Only on phones that may have it. Whether they really do is only known once it is on, because asking starts Google's library. */
@Composable
internal fun NanoPanel(nano: Nano, /** Shown instead of nothing on a phone that can't have it. */ whenMissing: @Composable () -> Unit = {}) {
    val state by nano.state.collectAsState()
    if (!nano.isLikely && state == Nano.State()) return whenMissing()
    // Android may have downloaded it in the meantime.
    LaunchedEffect(nano) { if (!state.isReady) nano.check() }
    Panel(stringResource(R.string.nano_title)) {
        Text(stringResource(R.string.nano_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
        SwitchRow(stringResource(R.string.nano_use), state.on, { if (it) nano.turnOn() else nano.turnOff() }, Modifier.padding(horizontal = Space.edge))
        val now = when (state.status) {
            null -> if (state.on) stringResource(R.string.nano_checking) else null
            NanoStatus.READY -> stringResource(R.string.nano_ready)
            NanoStatus.DOWNLOADABLE -> stringResource(if (state.downloadFailed) R.string.nano_download_failed else R.string.nano_downloadable)
            NanoStatus.DOWNLOADING -> if (state.megabytes > 0) stringResource(R.string.nano_downloaded, state.megabytes) else stringResource(R.string.nano_downloading)
            NanoStatus.NOT_AVAILABLE -> stringResource(R.string.nano_not_available)
        }
        if (now != null) Text(now, Modifier.padding(horizontal = Space.edge, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
        if (state.on && state.status == NanoStatus.DOWNLOADABLE) TextButton(nano::download, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.nano_download)) }
        Text(stringResource(R.string.nano_google), Modifier.padding(horizontal = Space.edge).padding(top = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WhatIsSent(service: AiService) {
    Panel(stringResource(R.string.sent_title, service.text())) {
        Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sent_text), style = MaterialTheme.typography.bodyMedium)
            val more = when (service) {
                AiService.GEMINI -> R.string.sent_warning
                AiService.OPENROUTER -> R.string.sent_openrouter
                AiService.OTHER -> R.string.sent_other
            }
            Text(stringResource(more), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Confirm(title: Int, text: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton({
                onDismiss()
                onConfirm()
            }) { Text(stringResource(title), color = palette.danger.content) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun BuiltInScreen(
    title: String, onBack: (() -> Unit)?, onSettings: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            AppBar(
                title, onBack,
                actions = { if (onSettings != null) IconAction(R.drawable.ic_settings, R.string.settings, onSettings) },
            )
        },
    ) { insets ->
        Column(
            Modifier.padding(insets).consumeWindowInsets(insets).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = Space.edge, vertical = 8.dp),
            Arrangement.spacedBy(Space.gap), content = content,
        )
    }
}

/** How often a new backup starts, and so how far back the older ones go. */
@Composable
internal fun BackupFrequency(every: RepeatEvery, onChange: (RepeatEvery) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.backup_new), Modifier.padding(horizontal = Space.edge), palette.ink)
        ChipRow { RepeatEvery.entries.forEach { Chip(it.text(), it == every) { onChange(it) } } }
        Text(
            stringResource(
                when (every) {
                    RepeatEvery.DAY -> R.string.backup_days
                    RepeatEvery.WEEK -> R.string.backup_weeks
                    RepeatEvery.MONTH -> R.string.backup_months
                    RepeatEvery.YEAR -> R.string.backup_years
                },
            ),
            Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall,
        )
    }
}
