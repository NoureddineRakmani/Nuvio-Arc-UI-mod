package com.nuvio.tv.ui.screens.search

import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import java.text.Normalizer

/**
 * Nuvio Mod: anime search lines show only titles that match the search. Anime search engines (Kitsu, MAL) answer any
 * word ("the bear" → dozens of anime with "the" in them), so an anime result stays only when every meaningful word of
 * the search is in its name: articles (le, la, the…) don't count, one wrong letter is allowed in words of 5+ letters,
 * and words written joined or apart both match ("dandadan" = "Dan Da Dan"). Only lines whose type the addon marks as
 * anime (`anime`, `anime.series`, `anime.movie`) are filtered: film and series lines are never touched.
 * Pure string work on one page of results (well under a millisecond). Also moves anime out of film/series lines
 * ([moveAnimeToAnimeLines]).
 */
object ModAnimeSearchFilter {
    private val IGNORED = setOf(
        "the", "a", "an", "of", "and", "in", "on", "to",
        "le", "la", "les", "l", "un", "une", "de", "des", "du", "d", "et"
    )

    fun isAnimeLine(apiType: String): Boolean {
        val t = apiType.trim().lowercase()
        return t == "anime" || t.startsWith("anime.")
    }

    fun apply(row: CatalogRow, query: String): CatalogRow {
        if (!isAnimeLine(row.apiType) || row.items.isEmpty()) return row
        val wanted = words(query).filter { it !in IGNORED }
        if (wanted.isEmpty()) return row
        val kept = row.items.filter { matches(wanted, it.name) }
        return if (kept.size == row.items.size) row else row.copy(items = kept)
    }

    internal fun matches(query: String, name: String): Boolean =
        matches(words(query).filter { it !in IGNORED }, name)

    private fun matches(wanted: List<String>, name: String): Boolean {
        val titleWords = words(name)
        if (titleWords.isEmpty()) return false
        if (wanted.size > 1 && wanted.joinToString("") in titleWords) return true // "dan da dan" = "Dandadan"
        return wanted.all { w ->
            titleWords.any { it == w } || isJoinedIn(w, titleWords) ||
                (w.length >= 5 && titleWords.any { it.length >= 4 && closeEnough(w, it) })
        }
    }

    /** True when [w] is several title words written together ("dandadan" from "dan", "da", "dan"). */
    private fun isJoinedIn(w: String, titleWords: List<String>): Boolean {
        for (start in titleWords.indices) {
            val sb = StringBuilder()
            for (i in start until titleWords.size) {
                sb.append(titleWords[i])
                if (sb.length > w.length) break
                if (sb.length == w.length) { if (sb.toString() == w && i > start) return true; break }
                if (!w.startsWith(sb)) break
            }
        }
        return false
    }

    /** At most one letter added, removed or changed. */
    private fun closeEnough(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; var j = 0; var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++edits > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    private val MARKS = Regex("\\p{Mn}+")
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    internal fun words(text: String): List<String> =
        Normalizer.normalize(text.lowercase().replace("œ", "oe").replace("æ", "ae"), Normalizer.Form.NFD).replace(MARKS, "")
            .split(SEPARATORS).filter { it.isNotEmpty() }

    /**
     * Anime found by a film or series line moves to the matching anime line (her ask 2026-12-12). The addon's own
     * keyword filter misses anime TMDB never tagged (Naruto OVA "The Cross Roads": no keywords at all), so the rule
     * here is the addon's own anime test: genre Animation (or Anime) and Japanese as original language ([languageOf]).
     * Nothing is lost: an item already in the anime line isn't added twice; while that line hasn't answered yet the item
     * waits (it would otherwise jump from one line to the other); with no anime line at all it stays where it was.
     * [rows] = the lines in order, null for a line that hasn't answered; [types] = each line's catalog type (known
     * before it answers); [settled] = no line will answer any more.
     */
    fun moveAnimeToAnimeLines(rows: List<CatalogRow?>, types: List<String?>, settled: Boolean, languageOf: (MetaPreview) -> String?): List<CatalogRow?> {
        val movieLine = types.indexOfFirst { it?.trim()?.lowercase() == "anime.movie" }
        val seriesLine = types.indexOfFirst { val t = it?.trim()?.lowercase(); t == "anime.series" || t == "anime" }
        if (movieLine < 0 && seriesLine < 0) return rows
        val moved = mutableMapOf<Int, MutableList<MetaPreview>>()
        val out = rows.toMutableList()
        rows.forEachIndexed { index, row ->
            if (row == null || isAnimeLine(row.apiType)) return@forEachIndexed
            val target = when (row.apiType.trim().lowercase()) { "movie" -> movieLine; "series", "tv" -> seriesLine; else -> -1 }
            if (target < 0) return@forEachIndexed
            val (anime, rest) = row.items.partition { isAnime(it, languageOf(it)) }
            if (anime.isEmpty()) return@forEachIndexed
            out[index] = row.copy(items = rest)
            if (rows[target] != null) moved.getOrPut(target) { mutableListOf() } += anime
            else if (settled) out[index] = row // the anime line never answered: keep them where they were
        }
        moved.forEach { (target, items) ->
            val line = out[target] ?: return@forEach
            val have = line.items.flatMap { listOfNotNull(it.id, it.imdbId, nameKey(it)) }.toMutableSet()
            val add = items.filter { item -> listOfNotNull(item.id, item.imdbId, nameKey(item)).none { it in have }.also { if (it) have += listOfNotNull(item.id, item.imdbId, nameKey(item)) } }
            if (add.isNotEmpty()) out[target] = line.copy(items = line.items + add)
        }
        return out
    }

    private val ANIMATION = setOf("animation", "anime")

    internal fun isAnime(item: MetaPreview, language: String?): Boolean =
        (language == "ja" || language == "jpn") && item.genres.any { it.trim().lowercase() in ANIMATION }

    private fun nameKey(item: MetaPreview): String? =
        words(item.name).joinToString(" ").takeIf { it.isNotEmpty() }?.let { "$it|${item.releaseInfo?.take(4).orEmpty()}" }
}
