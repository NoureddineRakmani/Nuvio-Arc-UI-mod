package com.nuvio.tv.ui.screens.home

import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.ImageResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Nuvio Mod: Home's big picture requests, kept running past Arc's first-try time limit. Arc cancelled a picture that
 * took longer than 2 s and asked again from scratch a second later; on a busy start the decode alone takes 2-4 s, so it
 * was cancelled and redone, up to 8.8 s for one card (trace 2026-12-09). Now a later try joins the request still under
 * way. A request is cancelled only when nobody waits for it any more because the viewer left the card (not on a
 * time limit).
 */
internal object ModHeroDecode {
    private class Entry(val result: Deferred<ImageResult>, val waiters: AtomicInteger = AtomicInteger())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inFlight = HashMap<String, Entry>()

    /** The picture of [request] (one identity per [key]), or null if it isn't ready within [timeoutMs]. */
    suspend fun execute(context: android.content.Context, request: ImageRequest, key: String, timeoutMs: Long): ImageResult? {
        val entry = synchronized(inFlight) {
            inFlight[key]?.takeIf { it.result.isActive } ?: Entry(scope.async { context.imageLoader.execute(request) }).also { created ->
                inFlight[key] = created
                created.result.invokeOnCompletion { synchronized(inFlight) { if (inFlight[key] === created) inFlight.remove(key) } }
            }
        }
        entry.waiters.incrementAndGet()
        var left = true // the caller went away (cancelled), as opposed to the time limit or an answer
        try {
            val result = try {
                withTimeoutOrNull(timeoutMs) { entry.result.await() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // The request was cancelled by its last other waiter while this one joined: no picture yet, try again.
                if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive != false) null else throw e
            }
            left = false
            return result
        } finally {
            if (entry.waiters.decrementAndGet() == 0 && left) entry.result.cancel()
        }
    }
}
