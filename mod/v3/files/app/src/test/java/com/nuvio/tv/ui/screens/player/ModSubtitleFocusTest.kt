package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import org.junit.Assert.assertEquals
import org.junit.Test

/** Nuvio Mod: the subtitle panel finds its focus row in the rows it draws, whatever rows are above it. */
class ModSubtitleFocusTest {
    private fun rows(extra: Int = 0): LazyListScope.() -> Unit = {
        repeat(extra) { item(key = "extra$it") {} }
        item(key = "subtitle_off") {}
        items(items = List(12) { "en$it" }, key = { "inline:$it" }) {}
        items(items = listOf("fr", "es"), key = { "language:$it" }) {}
    }

    @Test fun findsASubtitleFarDown() = assertEquals(10, modRowIndex("inline:en9", rows()))
    @Test fun followsRowsAddedAbove() = assertEquals(13, modRowIndex("inline:en9", rows(extra = 3)))
    @Test fun findsALanguageAfterThem() = assertEquals(14, modRowIndex("language:es", rows()))
    @Test fun unknownRowIsMinusOne() = assertEquals(-1, modRowIndex("inline:gone", rows()))
}
