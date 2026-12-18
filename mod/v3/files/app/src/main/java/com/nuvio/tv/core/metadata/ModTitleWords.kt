package com.nuvio.tv.core.metadata

import android.content.Context
import android.util.LruCache
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.TmdbSettings
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.repository.MetaRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Nuvio Mod: the one owner of a title's WORDS (title, description, genres, facts, episode titles and summaries). A title
 * whose original language has its own addon (PG Dex FR for French titles, [ModSourceSettings.languageAddons]) takes them
 * from that addon only ([ensure]); any other title keeps the words of its usual addon as Arc last received them
 * ([record]), so Home can show them at once. Every screen asks here: Home, Continue watching, Coming up, the hero's
 * descriptions, the title page.
 *
 * Rules:
 *  - Arc's data is never changed where it is kept (Continue watching's saved details, Home's rows, the title page's
 *    answer): the words are laid over it where it is shown ([withWords]), so a saved copy is never in the wrong language.
 *  - A title's words are asked once ([ensure]): its language is learned from TMDB if not known yet ([ModMetaRouting]),
 *    then its language's addon is asked; the answer is kept in memory and on the box. Several screens asking at once
 *    share one request.
 *  - Words already kept are used at once ([peek], no waiting); a newer answer replaces them for the next time the
 *    title is shown, never in front of the viewer.
 */
object ModTitleWords {
    private const val TIMEOUT_MS = 6_000L
    private const val REFRESH_AFTER_MS = 24 * 60 * 60_000L

    data class Episode(val id: String, val season: Int?, val episode: Int?, val title: String?, val overview: String?, val runtime: Int?)

    data class Words(
        val name: String?, val description: String?, val genres: List<String>, val runtime: String?, val status: String?,
        val ageRating: String?, val country: String?, val language: String?, val episodes: List<Episode>, val savedAtMs: Long,
        /** From the title's own language's addon (else its usual addon's words, kept by [record]). */
        val own: Boolean = false,
        /** That addon's poster (the title's poster in its own language), laid on where lists are built ([withOwnPoster]). */
        val poster: String? = null,
        /** True once the poster was asked for (even if the addon had none): words kept before posters were are asked again once. */
        val posterAsked: Boolean = false
    ) {
        fun episode(id: String?, season: Int?, episode: Int?): Episode? =
            episodes.firstOrNull { id != null && it.id == id }
                ?: episodes.firstOrNull { season != null && episode != null && it.season == season && it.episode == episode }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun metaRepository(): MetaRepository
        fun tmdbService(): TmdbService
        fun tmdbMetadataService(): TmdbMetadataService
        fun tmdbApi(): com.nuvio.tv.data.remote.api.TmdbApi
        fun tmdbSettingsDataStore(): com.nuvio.tv.data.local.TmdbSettingsDataStore
    }

    /** The current source settings (Settings › TMDB), or null before the app is ready. */
    fun settings(): TmdbSettings? = deps?.tmdbSettingsDataStore()?.settings?.value

    private val memory = LruCache<String, Words>(600) // by every id the title is known by
    private val inFlight = HashMap<String, Deferred<Words?>>()
    /** Titles the language addon had nothing for (until when, ms): not asked again meanwhile, so no screen waits on it. */
    private val missing = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val MISSING_NOT_FOUND_MS = 24 * 60 * 60_000L
    private const val MISSING_NO_ANSWER_MS = 10 * 60_000L

    /** True when the title's language addon recently had nothing for it (not found, or no answer in time). */
    fun knownMissing(vararg ids: String?): Boolean {
        val now = System.currentTimeMillis()
        return ids.any { id -> id != null && (missing[id] ?: 0L) > now }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var dir: File? = null
    @Volatile private var appContext: Context? = null
    /** Fetched on first use: [init] runs before the app's dependency graph exists. */
    private val deps: Deps? by lazy { appContext?.let { EntryPointAccessors.fromApplication(it, Deps::class.java) } }
    private val _version = MutableStateFlow(0)
    /** Goes up when new words arrive, for screens that build their text again on their next change. */
    val version: StateFlow<Int> = _version

    fun init(context: Context) {
        dir = File(context.applicationContext.filesDir, "mod_title_words")
        appContext = context.applicationContext
        File(context.applicationContext.filesDir, "mod_meta_text").takeIf { it.isDirectory }?.let { old -> scope.async { old.deleteRecursively() } } // the store this replaced
        scope.async { preload() }
    }

    /** Everything kept on the box, read into memory once at start (off the main thread), so [peek] knows it. */
    private fun preload() {
        val files = dir?.listFiles { f -> f.name.endsWith(".json") } ?: return
        for (f in files.sortedBy { it.lastModified() }) runCatching {
            val o = JSONObject(f.readText())
            val ids = o.optJSONArray("ids") ?: return@runCatching
            val w = parse(o)
            (0 until ids.length()).map { ids.getString(it) }.forEach { if (memory.get(it) == null) memory.put(it, w) }
        }
        _version.value++
    }

    /**
     * Arc's answer from a title's usual addon ([meta]), kept as its words when the title doesn't take them from its
     * language's addon. A title that does ([routed]) only takes its language addon's words.
     */
    fun record(tmdb: TmdbSettings, meta: Meta, vararg ids: String?) {
        val all = (ids.toList() + meta.id).filterNotNull().filter(String::isNotBlank).distinct()
        if (all.isEmpty() || routed(tmdb, *all.toTypedArray())) return
        val words = meta.toWords(own = false)
        if (words.description.isNullOrBlank() && words.genres.isEmpty()) return
        val kept = peek(*all.toTypedArray())
        if (kept != null && kept.copy(savedAtMs = 0) == words.copy(savedAtMs = 0)) return
        remember(all, words)
        scope.async { writeDisk(all, words) }
    }

    /** The words of a title that takes them from its own language's addon, if in memory: for drawing, no waiting. */
    fun peekOwn(vararg ids: String?): Words? = peek(*ids)?.takeIf { it.own }

    /** The title's words if they are in memory (no disk, no network): for drawing. */
    fun peek(vararg ids: String?): Words? = ids.firstNotNullOfOrNull { id -> id?.takeIf(String::isNotBlank)?.let { memory.get(it) } }

    /** True when a title known by [ids] takes its words from its language's addon (its language is known and has one). */
    fun routed(tmdb: TmdbSettings, vararg ids: String?): Boolean = ModMetaRouting.addonFor(tmdb, *ids) != null

    /**
     * The title's words, asked if needed: memory, then the box, then (language learned first when unknown) its
     * language's addon. Null for a title whose language has no addon, or when nothing came within [TIMEOUT_MS].
     */
    suspend fun ensure(tmdb: TmdbSettings, type: String, lookupId: String, vararg ids: String?): Words? {
        val all = (ids.toList() + lookupId).filterNotNull().filter(String::isNotBlank).distinct()
        if (!ModMetaRouting.routingOn(tmdb)) return null
        val arr = all.toTypedArray()
        if (ModMetaRouting.languageOf(*arr) != null && !routed(tmdb, *arr)) return null // known, and no addon of its own
        // Words in hand are used at once; old ones (a day) are asked again in the background, for the next time.
        peek(*arr)?.takeIf { it.own && it.posterAsked }?.let { kept -> if (stale(kept)) fetchShared(tmdb, type, lookupId, all); return kept } // kept before posters were: asked again once
        if (knownMissing(*arr)) return peek(*arr)?.takeIf { it.own } // its addon had nothing for it a moment ago: what is kept, no wait
        val job = fetchShared(tmdb, type, lookupId, all)
        return try { job.await() } catch (e: kotlinx.coroutines.CancellationException) {
            if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == false) throw e
            peek(*all.toTypedArray())
        }
    }

    /** [ensure] started now, for screens that ask alongside their own loading and lay the words on later. */
    fun ensureAsync(scope: CoroutineScope, tmdb: TmdbSettings, type: String, lookupId: String, vararg ids: String?): Deferred<Words?> =
        if (!ModMetaRouting.routingOn(tmdb)) CompletableDeferred<Words?>().apply { complete(null) } /* not CompletableDeferred(null): that is "no parent", never completed */ else scope.async { ensure(tmdb, type, lookupId, *ids) }

    /** The answer of [ensureAsync]: null if there was none, or if that request was cancelled on its own. */
    suspend fun await(words: Deferred<Words?>?): Words? {
        if (words == null) return null
        return try { words.await() } catch (e: kotlinx.coroutines.CancellationException) {
            if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == false) throw e
            null
        }
    }

    private fun stale(w: Words) = System.currentTimeMillis() - w.savedAtMs > REFRESH_AFTER_MS

    /** One request per title at a time, shared by every screen asking. */
    private fun fetchShared(tmdb: TmdbSettings, type: String, lookupId: String, ids: List<String>): Deferred<Words?> {
        val key = ids.first()
        return synchronized(inFlight) {
            inFlight[key]?.takeIf { it.isActive } ?: scope.async { load(tmdb, type, lookupId, ids) }.also { created ->
                inFlight[key] = created
                created.invokeOnCompletion { synchronized(inFlight) { if (inFlight[key] === created) inFlight.remove(key) } }
            }
        }
    }

    private suspend fun load(tmdb: TmdbSettings, type: String, lookupId: String, ids: List<String>): Words? {
        val arr = ids.toTypedArray()
        val inMemory = peek(*arr)?.takeIf { it.own }
        val kept = inMemory ?: readDisk(ids)?.takeIf { it.own }?.also { remember(ids, it) }
        if (kept != null && inMemory == null && kept.posterAsked) return kept // from the box: at once (if old, the next ask refreshes it from memory)
        if (kept != null && !stale(kept) && kept.posterAsked) return kept
        val d = deps ?: return kept
        if (ModMetaRouting.languageOf(*arr) == null) learnLanguage(d, tmdb, type, ids)
        val url = ModMetaRouting.addonFor(tmdb, *arr) ?: return kept
        val start = android.os.SystemClock.elapsedRealtime()
        val answer = withTimeoutOrNull(TIMEOUT_MS) {
            d.metaRepository().getMeta(addonBaseUrl = url, type = type, id = lookupId).first { it !is NetworkResult.Loading }
        }
        val meta = (answer as? NetworkResult.Success)?.data
        if (meta == null) {
            val notFound = (answer as? NetworkResult.Error)?.code == NetworkResult.META_NOT_FOUND_CODE
            val until = System.currentTimeMillis() + if (notFound) MISSING_NOT_FOUND_MS else MISSING_NO_ANSWER_MS
            ids.forEach { missing[it] = until }
        }
        if (android.util.Log.isLoggable("ModTitleWords", android.util.Log.DEBUG)) {
            android.util.Log.d("ModTitleWords", "asked ms=${android.os.SystemClock.elapsedRealtime() - start} found=${meta != null}")
        }
        val words = meta?.toWords(own = true) ?: return kept
        remember(ids, words)
        writeDisk(ids, words)
        _version.value++
        return words
    }

    /**
     * Learns the title's original language: first from TMDB's short id lookup (IMDb or TVDB id → one small answer that
     * carries the language), else from TMDB's main answer (the one its screens fetch too: same cache).
     */
    private suspend fun learnLanguage(d: Deps, tmdb: TmdbSettings, type: String, ids: List<String>) {
        if (learnLanguageQuick(d, type, ids)) return
        try {
            val tmdbId = d.tmdbService().ensureTmdbId(ids.first(), type) ?: return
            val enrichment = d.tmdbMetadataService().fetchEnrichment(tmdbId, ContentType.fromString(type), tmdb.language) ?: return
            ModMetaRouting.remember(enrichment.language, *ids.toTypedArray(), "tmdb:$tmdbId")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Unit // unknown stays unknown: Arc's words
        }
    }

    /** TMDB's find answer for the title's IMDb or TVDB id, which carries its original language. True when learned. */
    private suspend fun learnLanguageQuick(d: Deps, type: String, ids: List<String>): Boolean {
        val tv = type.equals("series", true) || type.equals("tv", true)
        for (id in ids) {
            val (external, source) = when {
                id.startsWith("tt") -> id.substringBefore(':') to "imdb_id"
                id.startsWith("tvdb:") -> id.removePrefix("tvdb:").substringBefore(':') to "tvdb_id"
                else -> continue
            }
            if (external.isBlank()) continue
            val found = try {
                d.tmdbApi().findByExternalId(external, d.tmdbService().apiKey(), source).body()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: continue
            val hit = (if (tv) found.tvResults else found.movieResults)?.firstOrNull() ?: continue
            val language = hit.originalLanguage?.takeIf(String::isNotBlank) ?: continue
            ModMetaRouting.remember(language, *ids.toTypedArray(), "tmdb:${hit.id}")
            return true
        }
        return false
    }

    private fun remember(ids: List<String>, w: Words) = ids.forEach { memory.put(it, w) }

    // ---- Laid over Arc's data where it is shown ----------------------------------------------------------------

    /** This title (Arc's) with [w]'s words where [w] has some; ids, episode list, pictures and dates stay Arc's. */
    fun Meta.withWords(w: Words?): Meta {
        if (w == null) return this
        return copy(
            name = w.name.orIf(name) ?: name, description = w.description.orIf(description),
            genres = w.genres.ifEmpty { genres }, runtime = w.runtime.orIf(runtime), status = w.status.orIf(status),
            ageRating = w.ageRating.orIf(ageRating), country = w.country.orIf(country), language = w.language.orIf(language),
            videos = if (w.episodes.isEmpty()) videos else videos.map { it.withWords(w) }
        )
    }

    /** An episode keeps its id and everything else; only its title, summary and duration come from the matching one. */
    fun Video.withWords(w: Words?): Video {
        val e = w?.episode(id, season, episode) ?: return this
        return copy(title = e.title.orIf(title) ?: title, overview = e.overview.orIf(overview), runtime = e.runtime ?: runtime)
    }

    /** A list item (Home's rows and hero) with [w]'s words; pictures untouched. */
    fun MetaPreview.withWords(w: Words?): MetaPreview {
        if (w == null) return this
        return copy(
            name = w.name.orIf(name) ?: name, description = w.description.orIf(description), genres = w.genres.ifEmpty { genres },
            runtime = w.runtime.orIf(runtime), status = w.status.orIf(status), ageRating = w.ageRating.orIf(ageRating),
            country = w.country.orIf(country), language = w.language.orIf(language)
        )
    }

    /**
     * A list item with the poster of its own language's addon ([Words.poster], e.g. PG Dex FR's for a French title), also
     * as its fallback picture. With a custom poster service on for that screen ([serviceOn], Settings › Layout), that
     * service's picture stays and the own poster only becomes its fallback. (Addons send their own fallback field too, so
     * that field says nothing about a service being on.)
     * Laid on only where a list is built, before it is drawn (Search), never on a card already on screen.
     */
    fun MetaPreview.withOwnPoster(w: Words?, serviceOn: Boolean = false): MetaPreview {
        val own = w?.takeIf { it.own }?.poster?.takeIf(String::isNotBlank) ?: return this
        return if (serviceOn) copy(rawPosterUrl = own) else copy(poster = own, rawPosterUrl = own)
    }

    private fun String?.orIf(fallback: String?): String? = this?.takeIf { it.isNotBlank() } ?: fallback

    // ---- Kept on the box: one small file per title -------------------------------------------------------------

    private fun Meta.toWords(own: Boolean) = Words(
        name, description, genres, runtime, status, ageRating, country, language,
        videos.map { Episode(it.id, it.season, it.episode, it.title.takeIf(String::isNotBlank), it.overview, it.runtime) },
        System.currentTimeMillis(), own, poster.takeIf { own }, posterAsked = own // the own-language poster
    )

    private fun fileFor(id: String): File? = dir?.let { d ->
        File(d, MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) } + ".json")
    }

    private suspend fun readDisk(ids: List<String>): Words? = withContext(Dispatchers.IO) {
        ids.firstNotNullOfOrNull { id -> fileFor(id)?.takeIf(File::isFile)?.let { f -> runCatching { parse(JSONObject(f.readText())) }.getOrNull() } }
    }

    private suspend fun writeDisk(ids: List<String>, w: Words) = withContext(Dispatchers.IO) {
        val text = json(w).put("ids", JSONArray(ids)).toString()
        for (id in ids) runCatching {
            val f = fileFor(id) ?: return@runCatching
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            tmp.renameTo(f)
        }
    }

    private fun json(w: Words) = JSONObject().apply {
        put("name", w.name); put("description", w.description); put("genres", JSONArray(w.genres)); put("runtime", w.runtime)
        put("status", w.status); put("ageRating", w.ageRating); put("country", w.country); put("language", w.language)
        put("savedAt", w.savedAtMs); put("own", w.own); put("poster", w.poster); put("posterAsked", w.posterAsked)
        put("episodes", JSONArray(w.episodes.map { e ->
            JSONObject().apply { put("id", e.id); put("s", e.season); put("e", e.episode); put("t", e.title); put("o", e.overview); put("r", e.runtime) }
        }))
    }

    private fun parse(o: JSONObject): Words {
        fun JSONObject.s(k: String) = if (isNull(k)) null else optString(k).takeIf { it.isNotEmpty() }
        fun JSONObject.i(k: String) = if (isNull(k) || !has(k)) null else optInt(k)
        val g = o.optJSONArray("genres")
        val eps = o.optJSONArray("episodes")
        return Words(
            o.s("name"), o.s("description"), (0 until (g?.length() ?: 0)).map { g!!.getString(it) }, o.s("runtime"), o.s("status"),
            o.s("ageRating"), o.s("country"), o.s("language"),
            (0 until (eps?.length() ?: 0)).map { eps!!.getJSONObject(it) }.map { e -> Episode(e.optString("id"), e.i("s"), e.i("e"), e.s("t"), e.s("o"), e.i("r")) },
            o.optLong("savedAt"), o.optBoolean("own"), o.s("poster"), o.optBoolean("posterAsked")
        )
    }
}
