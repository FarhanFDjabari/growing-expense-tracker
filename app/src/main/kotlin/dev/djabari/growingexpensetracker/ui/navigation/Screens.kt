package dev.djabari.growingexpensetracker.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay

/** Where a screen is among the open ones, which decides how it moves. */
internal data class Where(
    /** Its state is kept under this, for as long as it is open. */
    val key: String,
    val depth: Int,
    val tab: String = "",
    /** Whether it grew out of the item that opened it. */
    val grew: Boolean = false,
)

private data object WhereKey : NavMetadataKey<Where>

private val Scene<*>.where: Where get() = metadata[WhereKey]!!

/**
 * The open screens of one stack, each with its scroll position, filters and what was typed, also while another stack is
 * shown. What was closed forgets them.
 *
 * Navigation 3 keeps [content] as it was when the stack last changed. The data changes more often, so the screens always
 * get the latest one.
 */
@Composable
internal fun <T : Any> rememberScreens(stack: List<T>, where: (index: Int, T) -> Where, content: @Composable (T, Where) -> Unit): List<NavEntry<T>> {
    val latest by rememberUpdatedState(content)
    val places = stack.mapIndexed(where)
    val entries = remember(stack, places) {
        stack.zip(places) { item, place -> NavEntry(item, place.key, metadata { put(WhereKey, place) }) { latest(it, place) } }
    }
    val states = rememberSaveableStateHolderNavEntryDecorator<T>()
    val screens = rememberDecoratedNavEntries(entries, remember(states) { listOf(states) })
    // The same list as long as nothing in it changed.
    return remember(screens) { screens }
}

/**
 * Shows the last of the [screens]. While the user swipes back, the one before it follows the finger, so they see where they
 * get to before they let go. Android sends the movement of the finger from version 14 on. [motion] is how one replaces the
 * other, in both directions.
 */
@Composable
internal fun <T : Any> Screens(screens: List<NavEntry<T>>, modifier: Modifier, motion: (from: Where, to: Where) -> ContentTransform, onBack: () -> Unit) {
    val back by rememberUpdatedState(onBack)
    val move: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform = remember(motion) { { motion(initialState.where, targetState.where) } }
    // Around it, because a new modifier would make Navigation 3 look at all screens again.
    Box(modifier, propagateMinConstraints = true) {
        NavDisplay(
            screens, transitionSpec = move, popTransitionSpec = move, predictivePopTransitionSpec = remember(move) { { move() } },
            onBack = remember { { back() } },
        )
    }
}
