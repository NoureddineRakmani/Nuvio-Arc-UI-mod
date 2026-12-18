package com.nuvio.tv.core.metadata

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.nuvio.tv.core.metadata.ModMetaMerge.withAddonInfo
import com.nuvio.tv.core.metadata.ModMetaMerge.withTmdb
import com.nuvio.tv.core.tmdb.TmdbEnrichment
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.TmdbSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Nuvio Mod: where a title's information comes from (core/metadata). */
class ModMetaSourcesTest {

    private val fr = "https://example.test/pg-dex-fr"
    private val tmdb = TmdbSettings(enabled = true)
    private val tmdbFr = tmdb.copy(modSources = ModSourceSettings(languageAddons = mapOf("fr" to fr)))

    private fun enrichment(
        title: String? = "TMDB title", description: String? = "TMDB words", genres: List<String> = listOf("Drama"),
        logo: String? = "tmdb-logo", runtime: Int? = 50, ageRating: String? = "TV-MA", language: String? = "en"
    ) = TmdbEnrichment(
        localizedTitle = title, description = description, genres = genres, backdrop = "tmdb-bg", logo = logo,
        poster = "tmdb-poster", directorMembers = emptyList(), writerMembers = emptyList(), castMembers = emptyList(),
        releaseInfo = null, rating = null, runtimeMinutes = runtime, director = emptyList(), writer = emptyList(),
        productionCompanies = emptyList(), networks = emptyList(), ageRating = ageRating, status = "Ended",
        countries = null, language = language, collectionId = null, collectionName = null
    )

    private fun preview(id: String, type: ContentType, rawType: String = type.toApiString(), description: String? = "Addon words") = MetaPreview(
        id = id, type = type, rawType = rawType, name = "Addon title", poster = "addon-poster", posterShape = PosterShape.POSTER,
        background = "addon-bg", logo = "addon-logo", description = description, releaseInfo = null, imdbRating = null,
        genres = listOf("Reality"), runtime = "35"
    )

    private fun meta(id: String, description: String? = "Mots de l'addon") = Meta(
        id = id, type = ContentType.SERIES, name = "Titre addon", poster = null, posterShape = PosterShape.POSTER,
        background = "addon-bg", logo = "addon-logo", description = description, releaseInfo = null, imdbRating = 7f,
        genres = listOf("Food"), runtime = "1h59min", director = emptyList(), cast = emptyList(), videos = emptyList(),
        country = null, awards = null, language = null, links = emptyList()
    )

    @Test fun animeCountsAsSeries() {
        assertEquals(MetaKind.SERIES, MetaKind.of("anime"))
        assertEquals(MetaKind.SERIES, MetaKind.of("tv"))
        assertEquals(MetaKind.MOVIE, MetaKind.of("movie"))
    }

    @Test fun languageCodes() {
        assertEquals("fr", ModLanguages.iso2("fra"))
        assertEquals("fr", ModLanguages.iso2("fre"))
        assertEquals("fr", ModLanguages.iso2("fr-FR"))
        assertEquals("en", ModLanguages.iso2("EN"))
        assertNull(ModLanguages.iso2(""))
    }

    @Test fun seriesTakeTheAddonsWordsAndTmdbsPictures() {
        val r = preview("tt-series", ContentType.SERIES).withTmdb(enrichment(), tmdb)
        assertEquals("Addon words", r.description)
        assertEquals(listOf("Reality"), r.genres)
        assertEquals("35", r.runtime)
        assertEquals("tmdb-logo", r.logo)
        assertEquals("TV-MA", r.ageRating) // the addon had none: TMDB fills it
    }

    @Test fun moviesTakeTmdbsWordsFirst() {
        val r = preview("tt-movie", ContentType.MOVIE).withTmdb(enrichment(), tmdb)
        assertEquals("TMDB words", r.description)
        assertEquals(listOf("Drama"), r.genres)
    }

    @Test fun tmdbFillsWhatTheAddonLacks() {
        val r = preview("tt-empty", ContentType.SERIES, description = " ").withTmdb(enrichment(), tmdb)
        assertEquals("TMDB words", r.description)
    }

    @Test fun aTmdbToggleOffKeepsTheAddons() {
        val r = preview("tt-movie2", ContentType.MOVIE).withTmdb(enrichment(), tmdb.copy(useBasicInfo = false, useArtwork = false))
        assertEquals("Addon words", r.description)
        assertEquals("addon-logo", r.logo)
    }

    @Test fun animeFromItsOwnTypeNotTheEnum() {
        val r = preview("kitsu:1", ContentType.UNKNOWN, rawType = "anime").withTmdb(enrichment(), tmdb)
        assertEquals("Addon words", r.description)
    }

    @Test fun aFrenchMovieTakesItsLanguagesAddonFirst() {
        ModMetaRouting.remember("fr", "tt-french-movie")
        val routed = preview("tt-french-movie", ContentType.MOVIE).withTmdb(enrichment(language = "fr"), tmdbFr)
        assertEquals("Addon words", routed.description)
        assertEquals(fr, ModMetaRouting.addonFor(tmdbFr, "tt-french-movie"))
        // Without an addon for French, Arc's order: TMDB first.
        val plain = preview("tt-french-movie", ContentType.MOVIE).withTmdb(enrichment(language = "fr"), tmdb)
        assertEquals("TMDB words", plain.description)
        assertNull(ModMetaRouting.addonFor(tmdb, "tt-french-movie"))
    }

    @Test fun wordsWaitForTheAddonWhenItComesFirst() {
        val r = preview("tt-wait", ContentType.SERIES, description = null)
            .withTmdb(enrichment(), tmdb, ModMetaMerge.Parts(text = false))
        assertNull(r.description) // TMDB's would show, then be replaced by the addon's
        assertEquals("tmdb-logo", r.logo)
        assertEquals("TV-MA", r.ageRating)
    }

    @Test fun anAddonAskedForItsWordsLeavesThePictures() {
        val r = preview("tt-words", ContentType.SERIES).withAddonInfo(meta("tt-words"), seasonCount = 3, pictures = false)
        assertEquals("Mots de l'addon", r.description)
        assertEquals("Titre addon", r.name)
        assertEquals("addon-logo", r.logo) // unchanged: the item's own (TMDB/catalog) picture stays
        assertEquals("addon-bg", r.background)
        assertEquals(3, r.seasonCount)
    }

    @Test fun titlePageSeries() {
        val r = meta("tt-page").withTmdb(enrichment(), tmdb)
        assertEquals("Mots de l'addon", r.description)
        assertEquals("tmdb-logo", r.logo)
        assertEquals("1h59min", r.runtime)
    }

    @Test fun settingsRoundTrip() {
        val s = ModSourceSettings(seriesInfoFromAddon = false, movieInfoFromAddon = true, languageAddons = mapOf("fr" to fr))
        val p = mutablePreferencesOf()
        ModSourceSettings.Prefs.write(p, s)
        assertEquals(s, ModSourceSettings.Prefs.read(p))
        assertEquals(ModSourceSettings(), ModSourceSettings.Prefs.read(mutablePreferencesOf()))
    }
}
