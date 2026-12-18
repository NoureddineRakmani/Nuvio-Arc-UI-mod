package com.nuvio.tv.ui.v2.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Nuvio Mod: the details page keeps its frosted glass while a trailer plays (Arc turns it plain).
 * The trailer joins the glass source but is not re-captured with every video frame: under the dark glass
 * the live update is not visible, and skipping it saves the cost of a blur per frame.
 */
object ModTrailerGlass {
    /** True while a details trailer is part of the glass source (keeps the glass frosted, not plain). */
    var live by mutableStateOf(false)
        private set

    @Composable
    fun Modifier.modTrailerGlassSource(playing: Boolean): Modifier {
        DisposableEffect(playing) { live = playing; onDispose { if (playing) live = false } }
        return if (playing) v2GlassSource() else this
    }
}
