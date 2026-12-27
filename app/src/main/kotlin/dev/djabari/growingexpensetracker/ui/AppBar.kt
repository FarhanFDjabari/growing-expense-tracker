package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import dev.djabari.growingexpensetracker.R

/** The bar at the top of every screen. Its size isn't a choice: see [ScreenTitle]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppBar(
    title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {},
    navigation: @Composable () -> Unit = { if (onBack != null) IconAction(R.drawable.ic_back, R.string.back, onBack) },
    /** The title, for a bar that stays while the title changes. */
    content: @Composable () -> Unit = { ScreenTitle(title, isOpened = onBack != null) },
) {
    TopAppBar(
        title = content,
        navigationIcon = navigation,
        actions = actions,
    )
}

/** Large where the user starts, such as on a tab, and smaller on whatever was opened from there, next to the arrow back. */
@Composable
internal fun ScreenTitle(text: String, isOpened: Boolean) {
    Text(
        text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = if (isOpened) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
    )
}
