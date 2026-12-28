package dev.djabari.growingexpensetracker.ui

import android.os.Build
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.lock.AppLock
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.form.SwitchRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Null where there is no lock, such as in a test of something else. */
val LocalAppLock = staticCompositionLocalOf<AppLock?> { null }

/**
 * Shows [content] only while the app is unlocked. Locked, it isn't there at all, so no dialog can stand above the lock and
 * no screen reader can read it. What was entered comes back afterwards, as it does after turning the phone.
 *
 * With the lock on, it is also covered as soon as something else is in front. Android can be told not to keep a picture for
 * the list of recent apps, but at first that list shows the app itself, still running.
 */
@Composable
fun LockGate(lock: AppLock, content: @Composable () -> Unit) {
    val isLocked by lock.isLocked.collectAsState()
    val kept = rememberSaveableStateHolder()
    val isOn by lock.isOn.collectAsState()
    if (isLocked) LockScreen(lock) else Box {
        kept.SaveableStateProvider("unlocked", content)
        if (isOn && isBehind()) {
            Box(Modifier.matchParentSize().background(palette.background).testTag(COVER), Alignment.Center) { Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(48.dp), palette.primary) }
        }
    }
}

internal const val COVER = "cover"

/** Whether something other than this app has the focus. A dialog or menu of the app takes it from the window below, too, so all of them are asked. */
@Composable
private fun isBehind(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val hasFocus = LocalWindowInfo.current.isWindowFocused
    var isElsewhere by remember { mutableStateOf(false) }
    LaunchedEffect(hasFocus) {
        isElsewhere = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@LaunchedEffect
        // Nothing says when a dialog loses it. Between two windows of the app, nobody has it for a moment.
        while (!hasFocus) {
            delay(150)
            isElsewhere = WindowInspector.getGlobalWindowViews().none { it.hasWindowFocus() }
        }
    }
    return isElsewhere || !state.isAtLeast(Lifecycle.State.RESUMED)
}

/** Asks by itself when it is opened. After a no it waits for the button, because asking again at once would never end. */
@Composable
private fun LockScreen(lock: AppLock) {
    val activity = LocalActivity.current as ComponentActivity
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    fun ask() {
        if (asking) return
        asking = true
        scope.launch {
            try {
                if (lock.phone.ask(activity)) lock.open() else refused = true
            } finally {
                asking = false
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!refused) ask()
                // Coming back later is a new try. The phone's own screen for the PIN also covers this one.
                Lifecycle.Event.ON_STOP -> if (!asking) refused = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(
        Modifier.fillMaxSize().background(palette.background).systemBarsPadding().verticalScroll(rememberScrollState()).padding(32.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(48.dp), palette.primary)
        Text(stringResource(R.string.locked), Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
        Button(::ask, Modifier.heightIn(min = 48.dp), enabled = !asking, shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.unlock)) }
    }
}

/** In the settings. Turning it on or off asks first, so nobody else can do either. */
@Composable
internal fun LockPanel(lock: AppLock) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val scope = rememberCoroutineScope()
    val isOn by lock.isOn.collectAsState()
    var isMissing by remember { mutableStateOf(false) }
    Panel(stringResource(R.string.lock)) {
        SwitchRow(
            stringResource(R.string.lock_use), isOn,
            { wanted ->
                isMissing = !lock.phone.isSecure()
                if (!isMissing) scope.launch { if (lock.phone.ask(activity)) lock.turn(wanted) }
            },
            Modifier.padding(horizontal = Space.edge),
        )
        Text(stringResource(R.string.lock_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
        if (isMissing) Text(stringResource(R.string.lock_missing), Modifier.padding(horizontal = Space.edge).padding(top = 8.dp), palette.danger.content, style = MaterialTheme.typography.bodyMedium)
    }
}
