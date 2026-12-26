package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
