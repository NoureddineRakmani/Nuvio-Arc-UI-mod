package com.nuvio.tv.ui.screens.home

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.ui.v2.components.v2GlassSource

/**
 * Nuvio Mod: the title's picture behind a page's glass, one way for every page (details, sources, Settings and the other
 * pages with the title's picture as background): Home's look (full strength, nothing over it), screen-sized, starting from
 * the copy Home already decoded when it is the same picture. Pages used to draw it each their own way (dimmed to 50-82 %,
 * shaded, smaller and late), so the glass over it was darker than Home's and changed when a page left.
 */
internal object ModPagePicture {
    /**
     * The request every page uses for [url]: Home's own (same address, size and memory key as Home's full-screen hero), so
     * the picture Home decoded is the one every page draws, at once and without a second decode or a swap. Home's copy
     * at another size (hero not full screen) is shown while the screen-size one is decoded.
     */
    fun request(context: Context, url: String?): ImageRequest {
        if (url.isNullOrBlank()) return ImageRequest.Builder(context).data(null).build()
        val width = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val height = context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
        return HeroImageRequests.backdrop(context, url, width, height)
            .apply { HeroImageRequests.backdropKey(url)?.let { placeholderMemoryCacheKey(it) } }
            .build()
    }

    /**
     * The picture already in memory for [url] (Home's copy, at screen size or Home's), read at once: drawn on a page's
     * first frame, where the normal load only answers a frame or more later (a black or grey first frame).
     */
    fun cached(context: Context, url: String?): coil3.Image? {
        if (url.isNullOrBlank()) return null
        val cache = coil3.SingletonImageLoader.get(context).memoryCache ?: return null
        val r = request(context, url)
        return (r.memoryCacheKey?.let { cache[coil3.memory.MemoryCache.Key(it, r.memoryCacheKeyExtras)]?.image }
            ?: r.placeholderMemoryCacheKey?.let { cache[it]?.image })
    }

    /** The picture filling the page, as the glass's background ([glassSource] false when an outer box already is). */
    @Composable
    fun Background(url: String?, modifier: Modifier = Modifier, glassSource: Boolean = true) {
        val context = LocalContext.current
        val request = remember(context, url) { request(context, url) }
        val now = remember(context, url) { cached(context, url) }
        val m = modifier.fillMaxSize().then(if (glassSource) Modifier.v2GlassSource() else Modifier)
        // From memory: drawn at once, nothing to load. Otherwise the normal load.
        if (now != null) androidx.compose.foundation.Image(painter = remember(now) { now.asPainter(context) }, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = m)
        else AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = m)
    }
}
