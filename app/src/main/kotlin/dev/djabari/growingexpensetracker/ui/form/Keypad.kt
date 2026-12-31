package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import kotlin.math.abs
import kotlinx.coroutines.launch

// Amounts are only ever typed on the app's own keypad: it calculates, and always has the right decimal mark.

/** What was typed, and below it the result if it is a calculation. */
@Composable
internal fun TypedAmount(
    typed: String, money: Money, wrong: Boolean, onKey: (Char) -> Unit, negative: Boolean = false,
    /** What is there without typing anything. */
    placeholder: Long? = null,
    /** Set while the keypad is hidden. Then the amount itself opens it. */
    onOpen: (() -> Unit)? = null,
) {
    val result = money.typedAmount(typed, negative)
    val openModifier = if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.change_amount), onClick = onOpen)
    Column(Modifier.fillMaxWidth().then(openModifier)) {
        // The text lines up with other labels, and the icon with the edge of what is below it, like those at the top of the screen.
        // As high as the largest amount, so a longer one doesn't move everything below it.
        val height = with(LocalDensity.current) { MaterialTheme.typography.displayMedium.lineHeight.toDp() }
        Row(Modifier.heightIn(min = height).padding(start = Space.edge + 4.dp, end = Space.edge - ICON_MARGIN), verticalAlignment = Alignment.CenterVertically) {
            val shown = when {
                typed.isNotEmpty() -> money.withSymbol(money.display(typed))
                placeholder != null -> money.format(placeholder)
                else -> money.withSymbol("0")
            }
            BigAmount(
                if (negative) "−$shown" else shown, MaterialTheme.typography.displayMedium,
                Modifier.weight(1f), if (typed.isEmpty()) palette.mutedInk else palette.ink,
            )
            if (onOpen != null) {
                Box(Modifier.size(ICON_BUTTON), Alignment.Center) { Icon(painterResource(R.drawable.ic_edit), null, tint = palette.mutedInk) }
            } else {
                val clear = stringResource(R.string.clear)
                Box(
                    Modifier.size(ICON_BUTTON).clip(CircleShape).combinedClickable(
                        role = Role.Button, onLongClickLabel = clear, onLongClick = { repeat(typed.length) { onKey(Calculator.BACK) } },
                    ) { onKey(Calculator.BACK) },
                    Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_backspace), stringResource(R.string.delete_digit), tint = palette.mutedInk) }
            }
        }
        val below = when {
            wrong -> stringResource(R.string.quick_amount_error)
            Calculator.isCalculation(typed) && result != null -> "= ${money.format(result)}"
            else -> ""
        }
        // Always there, so nothing jumps while typing.
        Text(
            below, Modifier.padding(horizontal = Space.edge + 4.dp), if (wrong) palette.danger.content else palette.mutedInk,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** What a finger needs, and the space around the icon in it. */
private val ICON_BUTTON = 48.dp
private val ICON_MARGIN = 12.dp

/** The height of a key, and the space between keys and around what belongs to them. */
private val KEY_HEIGHT = 52.dp
private val KEY_GAP = 8.dp

/**
 * The bottom of a form: its keypad, if it is open, and the button that saves. A panel of its own, so what scrolls above it
 * isn't cut off by the keys. It reaches the edge of the screen and keeps its content clear of the system's buttons and
 * the phone's keyboard.
 */
@Composable
internal fun FormBottom(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = Radius.panel, topEnd = Radius.panel)).background(palette.panel)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(horizontal = Space.edge, vertical = 12.dp),
        content = content,
    )
}

/** The key that turns an amount below zero and back. */
private const val SIGN = "±"

/** On a panel, without space around it. [signed] is for amounts that may be below zero. */
@Composable
internal fun Keypad(money: Money, signed: Boolean = false, onPress: (keys: String) -> Unit) {
    // Whole currencies have no use for a point.
    val last = listOf(if (money.decimals == 0) "00" else ".", "0", if (signed) SIGN else "000", "+")
    val names = mapOf(
        "÷" to stringResource(R.string.key_divide), "×" to stringResource(R.string.key_multiply),
        "−" to stringResource(R.string.key_subtract), "+" to stringResource(R.string.key_add), "." to stringResource(R.string.key_point), SIGN to stringResource(R.string.key_sign),
    )
    Column(verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
        listOf(listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"), listOf("1", "2", "3", "−"), last).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                row.forEach { key ->
                    val operator = key in listOf("÷", "×", "−", "+")
                    Box(
                        Modifier.weight(1f).height(KEY_HEIGHT).clip(MaterialTheme.shapes.small)
                            .background(if (operator) palette.quiet else palette.background)
                            .combinedClickable(role = Role.Button) { onPress(key) }
                            .semantics { names[key]?.let { contentDescription = it } },
                        Alignment.Center,
                    ) {
                        // Where a point separates thousands, it would be misleading here.
                        Text(if (key == ".") money.decimalMark.toString() else key, color = if (operator) palette.primary else palette.ink, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

/**
 * A sheet with the app's own keypad. The phone's keyboard may still be leaving when it opens. The sheet stays where it is
 * then, or its keys would move away from under the finger.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KeypadSheet(
    onDismiss: () -> Unit,
    state: SheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    content: @Composable ColumnScope.() -> Unit,
) = ModalBottomSheet(
    onDismiss, sheetState = state, containerColor = palette.panel,
    contentWindowInsets = { WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical) }, content = content,
)

/** What a sheet for an amount consists of: the amount, the keypad, and the button that ends it. */
@Composable
internal fun AmountKeys(
    typed: String, negative: Boolean, money: Money, onType: (String) -> Unit, onNegative: ((Boolean) -> Unit)?, placeholder: Long? = null,
    button: @Composable () -> Unit,
) {
    val touch = rememberTouch()
    TypedAmount(typed, money, wrong = false, { onType(money.press(typed, it)) }, negative, placeholder)
    Column(Modifier.padding(horizontal = Space.edge, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        Keypad(money, signed = onNegative != null) { keys ->
            touch(Touch.KEY)
            if (keys == SIGN) onNegative?.invoke(!negative) else onType(keys.fold(typed, money::press))
        }
        button()
    }
}

/** As wide as what it is in. */
@Composable
internal fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, MaterialTheme.shapes.medium,
    ) { Text(text, style = MaterialTheme.typography.titleMedium) }
}

/**
 * An amount in a form. Tapping it opens the keypad. [text] is what [Money.parse] reads, and [signed] allows amounts below
 * zero.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AmountInput(label: String, money: Money, text: String, onChange: (String) -> Unit, error: String?, signed: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val amount = money.parse(text, allowNegative = signed)
    Column {
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(palette.panel)
                .clickable(role = Role.Button) { open = true }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.Center,
        ) {
            val quiet = if (error != null) palette.danger.content else palette.mutedInk
            Text(label, color = quiet, style = if (amount == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall)
            if (amount != null) Text(money.format(amount), style = MaterialTheme.typography.bodyLarge)
        }
        if (error != null) {
            Text(error, Modifier.padding(start = 16.dp, top = 4.dp), palette.danger.content, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (!open) return
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    var typed by rememberSaveable { mutableStateOf(amount?.let { money.toInput(abs(it)) }.orEmpty()) }
    var negative by rememberSaveable { mutableStateOf((amount ?: 0) < 0) }
    // Every key counts at once, so closing the sheet in any way loses nothing.
    fun change(newTyped: String, newNegative: Boolean) {
        typed = newTyped
        negative = newNegative
        onChange(money.typedAmount(newTyped, newNegative)?.let(money::toInput).orEmpty())
    }
    KeypadSheet({ open = false }, sheet) {
        Text(label, Modifier.padding(horizontal = Space.edge + 4.dp), palette.mutedInk, style = MaterialTheme.typography.titleSmall)
        AmountKeys(typed, negative, money, { change(it, negative) }, if (signed) ({ change(typed, it) }) else null) {
            MainButton(stringResource(R.string.done)) { scope.launch { sheet.hide() }.invokeOnCompletion { open = false } }
        }
    }
}
