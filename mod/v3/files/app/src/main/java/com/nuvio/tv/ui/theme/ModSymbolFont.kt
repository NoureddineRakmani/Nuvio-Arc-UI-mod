package com.nuvio.tv.ui.theme

/**
 * Nuvio Mod: the app's fonts have no symbols such as ★ (the episode cards' rating), so the first one drawn makes Android
 * load its symbol font from the box's storage, on the screen thread: 648 ms in the page's first frame (trace 2026-12-11).
 * Measuring the symbols once on a background thread when the app starts loads that font there instead; every screen then
 * finds it ready.
 */
internal object ModSymbolFont {
    /** The symbols the app draws in text, outside its own fonts. */
    private const val SYMBOLS = "★"

    fun warm() {
        Thread({
            runCatching { android.graphics.Paint().measureText(SYMBOLS) }
        }, "ModSymbolFont").apply {
            priority = Thread.MIN_PRIORITY
            isDaemon = true
        }.start()
    }
}
