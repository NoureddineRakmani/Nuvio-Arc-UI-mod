package com.nuvio.tv.ui.screens.search

import com.nuvio.tv.core.metadata.ModMetaRouting
import com.nuvio.tv.core.metadata.ModTitleWords
import com.nuvio.tv.core.metadata.ModTitleWords.withOwnPoster
import com.nuvio.tv.core.metadata.ModTitleWords.withWords
import com.nuvio.tv.domain.model.CatalogRow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Nuvio Mod: search results in each title's own language, by the rule every other screen uses ([ModTitleWords]): a title
 * whose original language has its own addon (French → PG Dex FR, Settings › TMDB) shows that addon's name, words and
 * poster; any other title stays as its search addon sent it. Unlike Home's rows (which show what is already kept and
 * never wait), a search row waits until its titles are settled, so a name never changes in front of the viewer.
 * Titles seen before are answered from memory; a new one is looked up once and kept on the box.
 */
object ModSearchWords {
    /** Longest a row waits for one title (ModTitleWords' own limit); a title not answered by then stays as sent. */
    private const val WAIT_MS = 6_000L

    /** Lookups running at once, across all rows (TMDB and the addons limit how fast an app may ask). */
    private val lookups = Semaphore(8)

    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface Deps {
        fun layoutPreferenceDataStore(): com.nuvio.tv.data.local.LayoutPreferenceDataStore
    }

    /** True when a custom poster service is on for Search (Settings › Layout › Custom Poster Source). */
    private suspend fun posterServiceOn(context: android.content.Context): Boolean = runCatching {
        val layout = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java).layoutPreferenceDataStore()
        com.nuvio.tv.core.poster.patternForScreen(
            layout.customPosterUrlPattern.first(), com.nuvio.tv.core.poster.CustomPosterScreen.SEARCH, layout.customPosterEnabledScreens.first()
        ).isNotBlank()
    }.getOrDefault(false)

    suspend fun inOwnLanguage(context: android.content.Context, row: CatalogRow): CatalogRow {
        val tmdb = ModTitleWords.settings() ?: return row
        if (!ModMetaRouting.routingOn(tmdb) || row.items.isEmpty()) return row
        val words = coroutineScope {
            row.items.map { item ->
                async {
                    val ids = arrayOf(item.id, item.imdbId)
                    // Known, with no addon of its own: nothing to ask. Known with one: kept words answer at once.
                    if (ModMetaRouting.languageOf(*ids) != null && !ModTitleWords.routed(tmdb, *ids)) return@async null
                    ModTitleWords.peekOwn(*ids)?.takeIf { it.posterAsked }?.let { return@async it }
                    if (ModTitleWords.knownMissing(*ids)) return@async ModTitleWords.peekOwn(*ids) // its addon had nothing a moment ago: no wait
                    withTimeoutOrNull(WAIT_MS) {
                        lookups.withPermit {
                            ModTitleWords.ensure(tmdb, item.apiType, item.imdbId?.takeIf(String::isNotBlank) ?: item.id, item.id, item.imdbId)
                        }
                    }
                }
            }.awaitAll()
        }
        if (words.none { it?.own == true }) return row
        val serviceOn = posterServiceOn(context)
        return row.copy(items = row.items.zip(words) { item, w -> if (w?.own == true) item.withWords(w).withOwnPoster(w, serviceOn) else item })
    }
}
