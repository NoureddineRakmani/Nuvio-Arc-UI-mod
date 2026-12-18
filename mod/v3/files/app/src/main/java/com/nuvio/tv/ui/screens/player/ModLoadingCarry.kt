package com.nuvio.tv.ui.screens.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import android.os.SystemClock
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis

// Nuvio Mod: kept out of Arc's LoadingOverlay.kt.

/**
 * Nuvio Mod: what one loading screen hands to the next when they follow each other (the sources page's, then the
 * player's, within [HANDOFF_MS]): the picture and logo it showed and when its logo's breathing started. A later
 * launch starts fresh.
 */
internal object ModLoadingCarry {
    private const val HANDOFF_MS = 1500L
    private const val PULSE_HALF_MS = 2000L
    class Start(val picture: coil3.Image?, val logo: coil3.Image?, val pulseStartMs: Long)

    var picture: coil3.Image? = null
    var logo: coil3.Image? = null
    private var pulseStartMs = 0L
    private var shown = 0
    private var endedAtMs = 0L

    fun begin(): Start {
        val now = android.os.SystemClock.uptimeMillis()
        val follows = shown > 0 || now - endedAtMs <= HANDOFF_MS
        if (!follows) { picture = null; logo = null; pulseStartMs = now }
        shown++
        return Start(picture, logo, pulseStartMs)
    }

    fun end() {
        shown = (shown - 1).coerceAtLeast(0)
        endedAtMs = android.os.SystemClock.uptimeMillis()
    }

    /** Arc's breathing (1 to 1.04 and back, 2 s each way), from [startMs] so a following screen goes on from there. */
    @Composable
    fun rememberPulse(startMs: Long): androidx.compose.runtime.State<Float> =
        androidx.compose.runtime.produceState(pulseAt(startMs), startMs) {
            while (true) androidx.compose.runtime.withFrameMillis { value = pulseAt(startMs) }
        }

    private fun pulseAt(startMs: Long): Float {
        val t = ((android.os.SystemClock.uptimeMillis() - startMs) % (2 * PULSE_HALF_MS)).toFloat() / PULSE_HALF_MS
        val k = if (t <= 1f) t else 2f - t
        return 1f + 0.04f * k
    }
}
