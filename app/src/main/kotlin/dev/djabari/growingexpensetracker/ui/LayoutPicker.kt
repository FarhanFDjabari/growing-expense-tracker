package dev.djabari.growingexpensetracker.ui

import android.content.res.AssetManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette

/** Chooses a ready-made layout. [onCancel] is null while there is nothing to go back to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutPicker(assets: AssetManager, onChoose: (ReadyLayout) -> Unit, onPick: () -> Unit, onCancel: (() -> Unit)?) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.choose_layout), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { if (onCancel != null) IconAction(R.drawable.ic_back, R.string.back, onCancel) },
            )
        },
    ) { insets ->
        Column(
            Modifier.padding(insets).verticalScroll(rememberScrollState()).padding(horizontal = Space.edge, vertical = 8.dp),
            Arrangement.spacedBy(Space.gap),
        ) {
            // Exactly what is needed fits better than any of the others.
            Panel(null) {
                ItemRow(stringResource(R.string.pick_title), details = stringResource(R.string.pick_about), onClick = onPick) { IconTile(R.drawable.ic_check) }
            }
            ReadyLayout.entries.forEach { layout ->
                val (name, text) = when (layout) {
                    ReadyLayout.BASIC -> R.string.layout_basic to R.string.layout_basic_text
                    ReadyLayout.BILLS -> R.string.layout_bills to R.string.layout_bills_text
                    ReadyLayout.BUDGETS -> R.string.layout_budgets to R.string.layout_budgets_text
                    ReadyLayout.FULL -> R.string.layout_full to R.string.layout_full_text
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).background(palette.panel)
                        .clickable { onChoose(layout) }.padding(Space.edge),
                    Arrangement.spacedBy(Space.edge), Alignment.CenterVertically,
                ) {
                    Preview(remember(layout) { layout.read(assets) })
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(name), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(text), color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** The first screen of [spec] in miniature. Drawn from the spec, so it always shows the real layout. */
@Composable
private fun Preview(spec: InterfaceSpec) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.size(84.dp, 140.dp).clip(shape).background(palette.background).border(1.dp, palette.line, shape)) {
        Column(Modifier.weight(1f).clipToBounds().padding(8.dp), Arrangement.spacedBy(5.dp)) {
            spec.screen(spec.tabs.first().screen)!!.components.forEach {
                when (it.type) {
                    ComponentType.NET_WORTH_CARD -> Block(24.dp, palette.hero)
                    ComponentType.ACTION_BUTTON -> Block(9.dp, palette.primary)
                    ComponentType.INCOME_EXPENSE_SUMMARY -> Block(20.dp)
                    ComponentType.BUDGET_CARD -> Block(18.dp, bar = true)
                    ComponentType.TRANSACTION_LIST -> repeat(4) { Block(8.dp) }
                    else -> Block(26.dp)
                }
            }
        }
        if (spec.tabs.size > 1) {
            Row(
                Modifier.fillMaxWidth().background(palette.panel).padding(vertical = 5.dp),
                Arrangement.SpaceEvenly, Alignment.CenterVertically,
            ) {
                spec.tabs.forEachIndexed { index, _ ->
                    Box(Modifier.size(6.dp).background(if (index == 0) palette.accent else palette.line, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Block(height: Dp, color: Color = palette.panel, bar: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(5.dp)).background(color), Alignment.BottomStart) {
        if (bar) Box(Modifier.padding(5.dp).fillMaxWidth(0.6f).height(4.dp).background(palette.primary, CircleShape))
    }
}
