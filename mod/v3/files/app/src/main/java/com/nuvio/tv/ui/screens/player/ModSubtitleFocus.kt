package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/**
 * Nuvio Mod: where the row with [key] is in a list's [rows] (the same block the list draws), or -1. Counting rows by hand
 * goes wrong as soon as one is added; this follows whatever the list holds. No row is drawn here.
 */
internal fun modRowIndex(key: Any?, rows: LazyListScope.() -> Unit): Int = RowKeys().apply(rows).keys.indexOf(key)

private class RowKeys : LazyListScope {
    val keys = mutableListOf<Any?>()

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        keys += key
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit
    ) {
        repeat(count) { keys += key?.invoke(it) }
    }

    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) {
        keys += key
    }
}

/** Nuvio Mod: asks for focus each frame until it is taken (the row may be built a few frames later); gives up after [frames]. */
internal suspend fun FocusRequester.modRequestUntilTaken(frames: Int = 30) {
    repeat(frames) {
        if (runCatching { requestFocus() }.getOrDefault(false)) return
        withFrameNanos { }
    }
}
