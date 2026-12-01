package com.khovakrishnapilato.pixelpaper.ui.components

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * The item that is being opened or closed. Only its tile takes part in the transition: a grid where every tile
 * did would measure all of them twice.
 */
@Stable
class OpenedItem {
    var id by mutableLongStateOf(NONE)

    companion object {
        const val NONE = -1L
    }
}

val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalOpenedItem = compositionLocalOf { OpenedItem() }

@Composable
fun Modifier.sharedItem(id: Long): Modifier {
    val scope = LocalSharedScope.current ?: return this
    val visibility = LocalNavAnimatedContentScope.current
    return with(scope) {
        this@sharedItem.sharedElement(rememberSharedContentState("item-$id"), visibility)
    }
}
