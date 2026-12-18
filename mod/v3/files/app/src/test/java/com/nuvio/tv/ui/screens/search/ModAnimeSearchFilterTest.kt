package com.nuvio.tv.ui.screens.search

import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// Nuvio Mod: cases from the 2026-12-12 measured anime searches.
class ModAnimeSearchFilterTest {
    private fun item(name: String) = MetaPreview(
        id = name, type = ContentType.SERIES, name = name, poster = null, posterShape = PosterShape.POSTER,
        background = null, logo = null, description = null, releaseInfo = null, imdbRating = null, genres = emptyList()
    )

    private fun row(rawType: String, vararg names: String) = CatalogRow(
        addonId = "a", addonName = "A", addonBaseUrl = "u", catalogId = "search.x", catalogName = "X",
        type = ContentType.SERIES, rawType = rawType, items = names.map(::item)
    )

    @Test fun animeLinesOnly() {
        assertTrue(ModAnimeSearchFilter.isAnimeLine("anime.series"))
        assertTrue(ModAnimeSearchFilter.isAnimeLine("anime.movie"))
        assertTrue(ModAnimeSearchFilter.isAnimeLine("anime"))
        assertFalse(ModAnimeSearchFilter.isAnimeLine("series"))
        assertFalse(ModAnimeSearchFilter.isAnimeLine("movie"))
    }

    @Test fun filmAndSeriesLinesAreNeverTouched() {
        val series = row("series", "Solo Leveling", "One Piece")
        assertSame(series, ModAnimeSearchFilter.apply(series, "silo"))
        val movies = row("movie", "Anything")
        assertSame(movies, ModAnimeSearchFilter.apply(movies, "les bronzés font du ski"))
    }

    @Test fun animeJunkForOtherSearchesIsDropped() {
        val anime = row("anime.series", "Solo Leveling", "One Piece", "Les Misérables: Shoujo Cosette")
        assertEquals(emptyList<String>(), ModAnimeSearchFilter.apply(anime, "silo").items.map { it.name })
        assertEquals(emptyList<String>(), ModAnimeSearchFilter.apply(anime, "les bronzés font du ski").items.map { it.name })
        assertEquals(emptyList<String>(), ModAnimeSearchFilter.apply(anime, "la villa des coeurs brises").items.map { it.name })
    }

    @Test fun realAnimeMatchesAreKept() {
        assertTrue(ModAnimeSearchFilter.matches("naruto", "Naruto Shippuden"))
        assertTrue(ModAnimeSearchFilter.matches("one piece", "One Piece"))
        assertTrue(ModAnimeSearchFilter.matches("attack on titan", "Attack on Titan: The Final Season"))
        assertTrue(ModAnimeSearchFilter.matches("frieren", "Frieren: Beyond Journey's End"))
        assertTrue(ModAnimeSearchFilter.matches("dandadan", "Dan Da Dan"))
        assertTrue(ModAnimeSearchFilter.matches("dan da dan", "Dandadan"))
        assertTrue(ModAnimeSearchFilter.matches("pokemon", "Pokémon"))
        assertTrue(ModAnimeSearchFilter.matches("la villa des coeurs brises", "La Villa des Cœurs Brisés"))
    }

    @Test fun oneWrongLetterInLongWords() {
        assertTrue(ModAnimeSearchFilter.matches("jujutsu kaisn", "Jujutsu Kaisen"))
        assertTrue(ModAnimeSearchFilter.matches("evangellion", "Neon Genesis Evangelion"))
        assertFalse(ModAnimeSearchFilter.matches("silo", "Solo Leveling"))
    }

    @Test fun onlyArticlesFiltersNothing() {
        val anime = row("anime.series", "The Rising of the Shield Hero")
        assertSame(anime, ModAnimeSearchFilter.apply(anime, "the"))
    }
}

// Nuvio Mod: anime in film/series lines moves to the anime lines (Naruto OVA "The Cross Roads", 2026-12-12).
class ModAnimeLinesMoveTest {
    private fun item(id: String, name: String, genres: List<String>, year: String = "2009") = MetaPreview(
        id = id, type = ContentType.MOVIE, name = name, poster = null, posterShape = PosterShape.POSTER,
        background = null, logo = null, description = null, releaseInfo = year, imdbRating = null, genres = genres
    )
    private fun row(rawType: String, vararg items: MetaPreview) = CatalogRow(
        addonId = rawType, addonName = "A", addonBaseUrl = "u", catalogId = "search.$rawType", catalogName = rawType,
        type = ContentType.MOVIE, rawType = rawType, items = items.toList()
    )
    private val ova = item("tt6163076", "Naruto OVA 6: The Cross Roads", listOf("Animation", "Action"))
    private val drama = item("tt0050751", "Secret of Naruto", listOf("Drama"), "1957")
    private val cartoon = item("tt1", "Some Western Cartoon", listOf("Animation"))
    private val lang = mapOf("tt6163076" to "ja", "tt0050751" to "ja", "tt1" to "en")
    private fun move(rows: List<CatalogRow?>, settled: Boolean = false) =
        ModAnimeSearchFilter.moveAnimeToAnimeLines(rows, rows.mapIndexed { i, r -> r?.rawType ?: if (i == 1) "anime.movie" else null }, settled) { lang[it.id] }

    @Test fun japaneseAnimationMovesToTheAnimeFilmLine() {
        val out = move(listOf(row("movie", ova, drama, cartoon), row("anime.movie", item("tt2", "Boruto", listOf("Animation"), "2015"))))
        assertEquals(listOf("Secret of Naruto", "Some Western Cartoon"), out[0]!!.items.map { it.name })
        assertEquals(listOf("Boruto", "Naruto OVA 6: The Cross Roads"), out[1]!!.items.map { it.name })
    }

    @Test fun notAddedTwice() {
        val out = move(listOf(row("movie", ova), row("anime.movie", ova.copy(id = "mal:1", imdbId = "tt6163076"))))
        assertEquals(0, out[0]!!.items.size)
        assertEquals(1, out[1]!!.items.size)
    }

    @Test fun waitsForTheAnimeLineThenStaysIfItNeverAnswers() {
        val waiting = move(listOf(row("movie", ova, drama), null))
        assertEquals(listOf("Secret of Naruto"), waiting[0]!!.items.map { it.name })
        val settled = move(listOf(row("movie", ova, drama), null), settled = true)
        assertEquals(2, settled[0]!!.items.size)
    }

    @Test fun noAnimeLineNothingMoves() {
        val rows = listOf(row("movie", ova))
        assertSame(rows, move(rows))
    }

    @Test fun emptyAnimeLineReceivesTheMovedTitles() {
        val out = move(listOf(row("movie", ova), row("anime.movie")))
        assertEquals(listOf("Naruto OVA 6: The Cross Roads"), out[1]!!.items.map { it.name })
    }
}
