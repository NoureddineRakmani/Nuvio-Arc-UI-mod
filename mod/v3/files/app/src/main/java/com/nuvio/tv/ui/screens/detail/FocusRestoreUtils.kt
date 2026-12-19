package com.nuvio.tv.ui.screens.detail

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos

suspend fun FocusRequester.requestFocusAfterFrames(frames: Int = 2, stillOpen: () -> Boolean = { true }): Boolean { // Nuvio Mod: stillOpen
    repeat(frames.coerceAtLeast(0)) {
        withFrameNanos { }
    }
    repeat(4) { attempt ->
        if (!stillOpen()) return false // Nuvio Mod: a page closed meanwhile must not take focus from the screen under it
        val requested = runCatching { requestFocus() }.getOrDefault(false)
        if (requested) return true
        if (attempt < 3) {
            withFrameNanos { }
        }
    }
    return false
}
