package com.nuvio.tv.ui.screens.home

import coil3.imageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Nuvio Mod: the one owner of Home's big pictures prepared ahead (catalog cards beside the focus, the cards Up/Down land
 * on and the ones right of them, Continue watching / Coming up neighbours). All go through [heroPicture]:
 * - the card on screen comes first ([visible]): nothing new starts while its picture loads (several decodes beside it
 *   made it take 2-4 s after start, trace 2026-12-09);
 * - newest asked first, each picture once, kept when the focus moves on; only the oldest beyond [PICTURES_KEPT] are
 *   dropped (before, they lived in per-card jobs that moving on cancelled, served oldest first: 17 of 56 from disk);
 * - [WORKERS] at a time: one could not keep up with ~3 cards a second, a decode taking ~0.55 s during a slide;
 * - under the hero's own request key (ModHeroDecode), so a card reached while its picture is loading joins that load.
 */
internal object ModHomePrepare {
    private val visibleNow = MutableStateFlow(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The picture of the card on screen: no preparation starts while it loads. */
    suspend fun <T> visible(block: suspend () -> T): T {
        visibleNow.update { it + 1 }
        try { return block() } finally { visibleNow.update { it - 1 } }
    }

    /** Puts the Home picture [url] (and its [logo]) in the queue, decoded when Arc's memory rule allows it. */
    fun heroPicture(context: android.content.Context, url: String, logo: String?, warmDecode: Boolean = true) {
        val width = HeroImageRequests.width
        val height = HeroImageRequests.height
        if (width <= 0 || height <= 0) return
        val decode = warmDecode && WarmRoom.ok(context, width, height)
        val request = HeroImageRequests.backdrop(context, url, width, height)
        if (!decode) request.memoryCachePolicy(coil3.request.CachePolicy.DISABLED).decoderFactory(coil3.decode.BlackholeDecoder.Factory())
        val key = if (decode) "$url@${width}x$height" else "$url@disk"
        val queuedAt = HeroSceneTrace.now()
        picture(key) {
            val start = HeroSceneTrace.now()
            val result = if (decode) ModHeroDecode.execute(context, request.build(), key, Long.MAX_VALUE)
                else context.imageLoader.execute(request.build())
            HeroSceneTrace.image(null, heroTransferUrl(url, width), width, height, start, result as? coil3.request.SuccessResult,
                stage = "mod-prepared waitedMs=${start - queuedAt} warm=$decode")
            logo?.takeIf(String::isNotBlank)?.let {
                val logoRequest = HeroImageRequests.logo(context, it)
                if (!decode) logoRequest.memoryCachePolicy(coil3.request.CachePolicy.DISABLED).decoderFactory(coil3.decode.BlackholeDecoder.Factory())
                context.imageLoader.execute(logoRequest.build())
            }
        }
    }

    /** Arc's room check for decoded pictures (low memory, RAM, cache size), read at most every 5 s: callers run on the UI thread. */
    private object WarmRoom {
        @Volatile private var checkedAt = 0L
        @Volatile private var room = false
        fun ok(context: android.content.Context, width: Int, height: Int): Boolean {
            val now = android.os.SystemClock.elapsedRealtime()
            if (checkedAt == 0L || now - checkedAt > 5_000) {
                val manager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                val info = android.app.ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                val cache = context.imageLoader.memoryCache
                room = !info.lowMemory && canWarmDecodedHero(manager.isLowRamDevice, info.totalMem, cache?.maxSize ?: 0, width, height)
                checkedAt = now
            }
            return room
        }
    }

    // ---- The queue ---------------------------------------------------------------------------------------------------

    private const val PICTURES_KEPT = 10 // the five around a card, the row change's four, plus one
    private const val WORKERS = 2
    private class Pending(val key: String, val block: suspend () -> Unit)
    private val pending = ArrayDeque<Pending>() // newest last
    private val known = HashSet<String>() // waiting or under way
    private val waiting = MutableStateFlow(0)

    /** Prepares [key] with [block] unless already waiting or under way; asked again while waiting, it moves to the front. */
    private fun picture(key: String, block: suspend () -> Unit) {
        synchronized(pending) {
            if (key in known) {
                val i = pending.indexOfFirst { it.key == key }
                if (i >= 0) pending.addLast(pending.removeAt(i))
            } else {
                known += key
                pending.addLast(Pending(key, block))
            }
            while (pending.size > PICTURES_KEPT) {
                known -= pending.removeFirst().key
                HeroSceneTrace.event("mod-prep-dropped", null)
            }
            waiting.value = pending.size
        }
    }

    init {
        repeat(WORKERS) {
            scope.launch {
                while (true) {
                    waiting.first { it > 0 }
                    visibleNow.first { it == 0 }
                    // Picked once the card on screen is shown, so it is the newest at that moment.
                    val next = synchronized(pending) { pending.removeLastOrNull().also { waiting.value = pending.size } } ?: continue
                    try {
                        next.block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Unit // a picture that fails here is asked again by the hero itself
                    } finally {
                        synchronized(pending) { known -= next.key }
                    }
                }
            }
        }
    }
}
