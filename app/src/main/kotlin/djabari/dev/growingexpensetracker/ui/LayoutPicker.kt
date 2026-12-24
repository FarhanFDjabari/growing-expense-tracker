package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.spec.ReadyLayout

/** Chooses a ready-made layout. [onCancel] is null while there is nothing to go back to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutPicker(onChoose: (ReadyLayout) -> Unit, onCancel: (() -> Unit)?) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.choose_layout)) },
                navigationIcon = { if (onCancel != null) TextButton(onCancel) { Text(stringResource(R.string.back)) } },
            )
        },
    ) { insets ->
        Column(
            Modifier.padding(insets).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp),
        ) {
            ReadyLayout.entries.forEach { layout ->
                val (name, text) = when (layout) {
                    ReadyLayout.BASIC -> R.string.layout_basic to R.string.layout_basic_text
                    ReadyLayout.BUDGETS -> R.string.layout_budgets to R.string.layout_budgets_text
                    ReadyLayout.FULL -> R.string.layout_full to R.string.layout_full_text
                }
                Section(stringResource(name), onClick = { onChoose(layout) }) { EmptyText(stringResource(text)) }
            }
        }
    }
}
