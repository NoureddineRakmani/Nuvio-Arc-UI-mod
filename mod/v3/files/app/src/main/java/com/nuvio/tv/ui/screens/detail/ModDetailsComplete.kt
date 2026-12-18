package com.nuvio.tv.ui.screens.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Nuvio Mod: Arc shows a title page twice: first with the addon's details, then (~0.5 s later) again with
 * TMDB's (status badge, translated countries, language). Parts that change between the two wait for the
 * second pass and then appear once, complete, instead of being replaced in front of the viewer. If the
 * second pass takes longer than [HOLD_MS], they show what they have.
 *
 * MetaDetailsViewModel calls [waitFor] when it shows the first pass and [done] after the second, once per visit
 * (a later answer updates them in place instead of hiding them again);
 * HeroSection asks [isComplete].
 */
internal object ModDetailsComplete {
    private const val HOLD_MS = 1200L
    private val waiting = mutableStateListOf<String>()
    private val scope by lazy { CoroutineScope(AndroidUiDispatcher.Main) }

    fun waitFor(vararg ids: String?) {
        val keys = ids.filterNotNull().filter { it.isNotBlank() }
        for (id in keys) if (id !in waiting) waiting.add(id)
        scope.launch {
            delay(HOLD_MS)
            done(*keys.toTypedArray())
        }
    }

    fun done(vararg ids: String?) {
        for (id in ids) if (id != null) waiting.remove(id)
    }

    fun isComplete(id: String): Boolean = id !in waiting
}

/** Nuvio Mod: a part that appears late fades in instead of popping; with [rise], it also rises a little into place. */
@Composable
internal fun Modifier.modFadeIn(ms: Int = 220, rise: Boolean = false, fromAbove: Boolean = false): Modifier {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(if (rise) 380 else ms, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    return graphicsLayer {
        this.alpha = alpha.value
        if (rise) translationY = (1f - alpha.value) * com.nuvio.tv.ui.screens.home.ModHeroFlight.LATE_RISE.toPx() * (if (fromAbove) -1f else 1f) // [fromAbove]: comes down
    }
}
