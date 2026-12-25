package djabari.dev.growingexpensetracker.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.ai.AiChat
import djabari.dev.growingexpensetracker.ai.Gemini
import djabari.dev.growingexpensetracker.ai.KeyVault
import djabari.dev.growingexpensetracker.transfer.AutoBackup
import djabari.dev.growingexpensetracker.ui.design.Panel
import djabari.dev.growingexpensetracker.ui.design.Space
import djabari.dev.growingexpensetracker.ui.design.palette
import djabari.dev.growingexpensetracker.ui.form.SecretInput
import kotlinx.coroutines.launch

// The built-in screens around the AI. They aren't part of the interface spec.

/** The very first screen. */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onRestore: () -> Unit) {
    val window = LocalActivity.current?.window
    // The only screen that is dark in light mode, so the status bar needs light icons here.
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars ?: false
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = before }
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
        Column(Modifier.align(Alignment.BottomCenter)) {
            Button(
                onStart, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(palette.accent, palette.hero),
            ) { Text(stringResource(R.string.get_started), style = MaterialTheme.typography.titleMedium) }
            TextButton(onRestore, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.restore_from_file), color = palette.mutedOnHero)
            }
        }
    }
}

/** Asks for an API key. The app works without one, so it can always be skipped. */
@Composable
fun ConnectAi(vault: KeyVault, onSkip: () -> Unit, onSettings: () -> Unit, onBack: (() -> Unit)?) {
    BuiltInScreen(stringResource(R.string.connect_title), onBack, onSettings) {
        Text(stringResource(R.string.connect_intro), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
        KeyForm(vault, onSaved = {})
        WhatIsSent()
        TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.use_without_ai)) }
    }
}

/** The user's data, and the AI. */
@Composable
fun SettingsScreen(
    vault: KeyVault, chat: AiChat, backup: AutoBackup, onFolder: () -> Unit, onPayments: () -> Unit, onExport: () -> Unit, onImport: () -> Unit,
    exported: Boolean?, onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasKey by vault.hasKey.collectAsState()
    val state by chat.state.collectAsState()
    var replacing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    BuiltInScreen(stringResource(R.string.settings), onBack) {
        Panel(stringResource(R.string.your_data)) {
            Text(stringResource(R.string.your_data_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
            Column(Modifier.padding(horizontal = 4.dp)) {
                TextButton(onExport) { Text(stringResource(R.string.export_button)) }
                TextButton(onImport) { Text(stringResource(R.string.import_file)) }
            }
            if (exported != null) {
                Text(
                    stringResource(if (exported) R.string.export_done else R.string.export_failed),
                    Modifier.padding(horizontal = Space.edge).semantics { liveRegion = LiveRegionMode.Polite },
                    if (exported) palette.income.content else palette.danger.content,
                )
            }
        }
        BackupPanel(backup, onFolder)
        Panel(stringResource(R.string.payments_title)) {
            Text(stringResource(R.string.payments_row), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
            TextButton(onPayments, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.set_up)) }
        }
        SectionHeader(stringResource(R.string.ai_settings))
        if (hasKey && !replacing) {
            Panel(stringResource(R.string.key_saved)) {
                Text(stringResource(R.string.key_stored), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
                Column(Modifier.padding(horizontal = 4.dp)) {
                    TextButton({ replacing = true }) { Text(stringResource(R.string.replace_key)) }
                    TextButton({ removing = true }) { Text(stringResource(R.string.remove_key), color = palette.danger.content) }
                }
            }
        } else {
            KeyForm(vault, onSaved = { replacing = false })
        }
        WhatIsSent()
        if (state.messages.isNotEmpty()) {
            OutlinedButton({ deleting = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.delete_conversation), color = palette.danger.content)
            }
        }
    }
    if (removing) {
        Confirm(R.string.remove_key, R.string.remove_key_text, { removing = false }) { scope.launch { vault.remove() } }
    }
    if (deleting) {
        Confirm(R.string.delete_conversation, R.string.delete_conversation_text, { deleting = false }, chat::deleteConversation)
    }
}

@Composable
private fun BackupPanel(backup: AutoBackup, onFolder: () -> Unit) {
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
                    state.failed -> stringResource(R.string.auto_backup_failed)
                    last == null -> stringResource(R.string.auto_backup_waiting)
                    else -> stringResource(R.string.auto_backup_last, last.formatted())
                },
                Modifier.padding(horizontal = Space.edge, vertical = 4.dp),
                if (state.failed) palette.danger.content else palette.mutedInk,
            )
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
private fun KeyForm(vault: KeyVault, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    // Not rememberTextFieldState: Android would write the key down unencrypted when it closes the app.
    val input = remember { TextFieldState() }
    var tried by remember { mutableStateOf(false) }
    val key = input.text.trim().toString()
    val valid = Gemini.looksLikeKey(key)

    OutlinedButton({ browser.openUri(Gemini.KEY_PAGE) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.get_key))
    }
    SecretInput(stringResource(R.string.api_key), input, stringResource(R.string.api_key_error).takeIf { tried && !valid })
    Text(stringResource(R.string.key_stored), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
    Button(
        {
            tried = true
            if (valid) {
                scope.launch {
                    vault.save(key)
                    onSaved()
                }
            }
        },
        Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(R.string.connect), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun WhatIsSent() {
    Panel(stringResource(R.string.sent_title)) {
        Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sent_text), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.sent_warning), style = MaterialTheme.typography.bodyMedium)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BuiltInScreen(
    title: String, onBack: (() -> Unit)?, onSettings: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { if (onBack != null) IconAction(R.drawable.ic_back, R.string.back, onBack) },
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
