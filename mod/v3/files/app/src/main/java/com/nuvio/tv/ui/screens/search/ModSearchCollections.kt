package com.nuvio.tv.ui.screens.search

import android.content.Context
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.Options
import kotlinx.coroutines.launch
import com.nuvio.tv.domain.model.Collection

/**
 * Nuvio Mod: collections are shown on the search page, not on Home. Home still reads them when the
 * app starts; this keeps that list so the search page has it on its first frame, and downloads the
 * folder cover pictures in the background so they are stored before Search opens (as they were
 * when Home drew them). Focus GIFs are left to load on focus; folder contents are not touched.
 */
internal object ModSearchCollections {
    @Volatile var last: List<Collection>? = null
    /** Recent searches, read by Home when the app starts, so the search page has them on its first frame. */
    @Volatile var recentSearches: List<String>? = null
    private val warmed = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun visible(list: List<Collection>): List<Collection> = list.filter { it.folders.isNotEmpty() }

    fun keep(list: List<Collection>, context: Context) {
        last = list
        val urls = list.asSequence()
            .flatMap { it.folders.asSequence() }
            .mapNotNull { folder -> folder.coverImageUrl?.takeIf { it.isNotBlank() } }
            .filter { warmed.add(it) }
            .toList()
        if (urls.isEmpty()) return
        val appContext = context.applicationContext
        // Not while the app starts: Home's own pictures go first. Arc only loaded these once a
        // collection row was scrolled to.
        val wait = WARM_AFTER_START_MS -
            (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())
        warmScope.launch {
            if (wait > 0) kotlinx.coroutines.delay(wait)
            val loader = appContext.imageLoader
            val disk = loader.diskCache
            urls.forEach { url ->
                // Already on the box (every start after the first): nothing to do, the tile reads it when drawn.
                if (runCatching { disk?.openSnapshot(url)?.use { true } }.getOrNull() == true) return@forEach
                // Downloaded to the box only, one at a time: the fetch writes the file, nothing is decoded
                // (2026-12-10 trace: decoding these on every start cost ~30 s of decode time and held up Home's pictures).
                runCatching {
                    loader.execute(
                        ImageRequest.Builder(appContext).data(url)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .decoderFactory(StoreOnly)
                            .build()
                    )
                }
            }
        }
    }

    /** Skips the decode: the downloaded file is already on disk when a decoder is asked for. */
    private object StoreOnly : Decoder.Factory {
        private val nothing by lazy { android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ALPHA_8).asImage() }
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder =
            object : Decoder { override suspend fun decode() = DecodeResult(nothing, isSampled = false) }
    }

    private val warmScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private const val WARM_AFTER_START_MS = 10_000L
}
