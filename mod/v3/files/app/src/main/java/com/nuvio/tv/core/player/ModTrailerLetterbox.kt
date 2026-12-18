package com.nuvio.tv.core.player

import androidx.compose.runtime.mutableStateMapOf

/**
 * Nuvio Mod: remembers the black-bar zoom Arc's live detection measured for a trailer (TrailerPlayer), so the next
 * time it plays it starts already in place instead of sliding a few seconds in. (Measuring before the first play was
 * tried and dropped: frame grabs over the network returned the trailer's first frame, or took seconds per frame.)
 */
object ModTrailerLetterbox {
    /** Zoom per trailer address, as [LetterboxDetector.zoomFor] gives it. Read in composition. */
    private val zooms = mutableStateMapOf<String, Float>()
    private val order = ArrayDeque<String>()
    private const val MAX_REMEMBERED = 64

    fun known(url: String?): Float? = url?.let { zooms[it] }

    /** Main thread. */
    fun remember(url: String?, zoom: Float) {
        if (url.isNullOrBlank()) return
        if (!zooms.containsKey(url)) {
            order.addLast(url)
            while (order.size > MAX_REMEMBERED) zooms.remove(order.removeFirst())
        }
        zooms[url] = zoom
    }
}
