package com.nuvio.tv.core.player

/**
 * Nuvio Mod: when the release held after Back ([PlayerExitSlot]) runs. Releasing the media session and the player has to
 * happen on the screen thread and waits on Android's media services, which right after playback can take from 10 ms to
 * almost a second (log 2026-12-11: 344 ms and 919 ms on one Back). Run on a timer or when the player's screen went, it
 * landed in the first frames of the page returned to: black, then a frozen page. It now waits until that page is up and
 * the screen thread is calm: [CALM_FRAMES] frames in a row without a long frame, and no page still waiting for its
 * content ([pageWaiting]). Whatever needs the decoder or the audio output first still runs it at once ([PlayerExitSlot.runNow]).
 *
 * Screen thread only.
 */
internal object ModExitRelease {
    private const val CALM_FRAMES = 12
    private const val CALM_FRAME_NS = 25_000_000L
    /** Longest wait, for a screen that never settles (an animation drawing every frame is calm too). */
    private const val CAP_NS = 4_000_000_000L

    /** Pages shown but still waiting for their content (the details page while it loads); each one marks itself. */
    private val busyPages = HashSet<Any>()

    /** [page] is shown and still waiting for its content ([waiting]), or not any more (also when it goes). */
    fun pageWaiting(page: Any, waiting: Boolean) {
        if (waiting) busyPages += page else busyPages -= page
    }

    fun whenCalm(run: () -> Unit) {
        val choreographer = android.view.Choreographer.getInstance()
        val startedAt = System.nanoTime()
        choreographer.postFrameCallback(object : android.view.Choreographer.FrameCallback {
            private var last = 0L
            private var calm = 0

            override fun doFrame(frameTimeNanos: Long) {
                // When this runs, not the frame time: a long frame or a blocked screen thread delays it.
                val now = System.nanoTime()
                calm = if (last != 0L && now - last <= CALM_FRAME_NS && busyPages.isEmpty()) calm + 1 else 0
                last = now
                if (calm >= CALM_FRAMES || now - startedAt >= CAP_NS) run() else choreographer.postFrameCallback(this)
            }
        })
    }
}
