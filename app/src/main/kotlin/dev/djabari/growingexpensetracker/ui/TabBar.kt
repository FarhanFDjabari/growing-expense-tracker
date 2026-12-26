package dev.djabari.growingexpensetracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.design.softEdge

class Tab(val title: String, val icon: Int)

/**
 * The tabs, as part of the screen instead of a bar of their own: solid icons, and one quiet pill that moves to the
 * chosen one. A finger can also slide along them. The title is at the top of every screen, so the icons need no names.
 * Holding one shows its name. If two tabs have the same icon, all names are shown.
 *
 * With a [softEdge], from 0 to 1, a screen that goes on under the tabs fades out instead of ending at a line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabBar(tabs: List<Tab>, selected: Int, softEdge: () -> Float, onSelect: (Int) -> Unit) {
    val named = tabs.distinctBy { it.icon }.size < tabs.size
    val touch = rememberTouch()
    val now by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl

    BoxWithConstraints(
        Modifier.fillMaxWidth().softEdge(palette.background, softEdge)
            // A touch between the tabs must not reach what is under them.
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding().padding(horizontal = Space.edge)
            .height(if (named) 68.dp else 60.dp).selectableGroup()
            .pointerInput(tabs.size, mirrored) {
                detectHorizontalDragGestures { change, _ ->
                    val along = (change.position.x / size.width).let { if (mirrored) 1 - it else it }
                    val under = (along * tabs.size).toInt().coerceIn(tabs.indices)
                    if (under != now) {
                        touch(Touch.CHOOSE)
                        select(under)
                    }
                }
            },
    ) {
        val cell = maxWidth / tabs.size
        val pill = minOf(cell - 4.dp, if (named) 84.dp else 68.dp)
        val at by animateDpAsState(cell * selected + (cell - pill) / 2, Motion.screen(), label = "pill")
        Box(
            Modifier.align(Alignment.CenterStart).offset { IntOffset(at.roundToPx(), 0) }.size(pill, if (named) 56.dp else 44.dp)
                .background(palette.quiet, CircleShape),
        )
        Row(Modifier.fillMaxHeight()) {
            tabs.forEachIndexed { index, tab ->
                val color by animateColorAsState(if (index == selected) palette.ink else palette.mutedInk, Motion.screen(), label = "tab")
                TooltipBox(
                    TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text(tab.title) } },
                    state = rememberTooltipState(), enableUserInput = !named,
                ) {
                    Column(
                        Modifier.width(cell).fillMaxHeight()
                            // The pill already answers the touch.
                            .selectable(
                                index == selected, remember { MutableInteractionSource() }, indication = null, role = Role.Tab,
                            ) {
                                if (index != selected) touch(Touch.CHOOSE)
                                onSelect(index)
                            }
                            .semantics { contentDescription = tab.title },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Icon(painterResource(tab.icon), null, Modifier.size(24.dp), color)
                        if (named) {
                            Text(
                                tab.title, Modifier.padding(horizontal = 4.dp), color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
