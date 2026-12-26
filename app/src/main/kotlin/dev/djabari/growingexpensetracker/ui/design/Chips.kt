package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Chips next to each other. More than fit can be scrolled, from one edge of the screen to the other: the space at the
 * sides belongs to what scrolls. So this needs the whole width, without padding around it.
 */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.edge),
        Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
fun Chip(
    name: String, selected: Boolean, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    role: Role = Role.RadioButton, onClick: () -> Unit,
) {
    val touch = rememberTouch()
    Row(
        Modifier.height(44.dp).clip(CircleShape).background(if (selected) palette.selected.container else palette.panel)
            .selectable(selected, role = role) {
                // One that opens a menu hasn't chosen anything yet.
                if (role != Role.DropdownList) touch(Touch.CHOOSE)
                onClick()
            }
            .padding(start = if (leading == null) 16.dp else 8.dp, end = if (trailing == null) 16.dp else 10.dp),
        Arrangement.spacedBy(if (trailing == null) 8.dp else 4.dp), Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(name, color = if (selected) palette.selected.content else palette.ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        trailing?.invoke()
    }
}

/** One of a few, on the dark panel. Less than a row of chips, because it isn't what the panel is about. */
@Composable
fun <T> HeroSwitch(options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit) {
    val touch = rememberTouch()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.edge - 4.dp).selectableGroup()) {
        options.forEach { (option, name) ->
            val isSelected = option == selected
            // As high as everything that can be tapped, but what is seen is smaller.
            Box(
                Modifier.height(44.dp).clip(CircleShape).selectable(isSelected, role = Role.RadioButton) {
                    if (!isSelected) touch(Touch.CHOOSE)
                    onChange(option)
                }.padding(horizontal = 4.dp),
                Alignment.Center,
            ) {
                Text(
                    name, Modifier.background(if (isSelected) palette.onHero.copy(alpha = 0.16f) else Color.Transparent, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    if (isSelected) palette.onHero else palette.mutedOnHero, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
