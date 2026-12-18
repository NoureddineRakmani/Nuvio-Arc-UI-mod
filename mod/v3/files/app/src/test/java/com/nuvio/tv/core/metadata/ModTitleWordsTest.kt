package com.nuvio.tv.core.metadata

import com.nuvio.tv.core.metadata.ModTitleWords.withOwnPoster
import com.nuvio.tv.core.metadata.ModTitleWords.withWords
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Nuvio Mod: a title's words are laid over Arc's data; the title, its ids, episodes and pictures stay Arc's. */
class ModTitleWordsTest {

    private fun ep(id: String, season: Int?, episode: Int?, title: String, overview: String? = null, runtime: Int? = null) =
        Video(id = id, title = title, released = "2026-01-0$episode", thumbnail = "thumb-$id", season = season,
            episode = episode, overview = overview, runtime = runtime)

    private fun meta(videos: List<Video>) = Meta(
        id = "tt5875444", type = ContentType.SERIES, name = "The Villa", poster = "poster", posterShape = PosterShape.POSTER,
        background = "bg", logo = "logo", description = "English words", releaseInfo = "2016", imdbRating = 6f,
        genres = listOf("Reality"), runtime = "40", director = emptyList(), cast = emptyList(), videos = videos,
        country = null, awards = null, language = null, links = emptyList()
    )

    private fun words(name: String?, description: String?, episodes: List<ModTitleWords.Episode> = emptyList(), genres: List<String> = emptyList()) =
        ModTitleWords.Words(name, description, genres, null, null, null, null, null, episodes, savedAtMs = 0, own = true)

    private val arc = meta(listOf(ep("tt5875444:11:62", 11, 62, "Episode 62"), ep("tt5875444:11:63", 11, 63, "Episode 63", "EN 63", 40)))

    @Test fun noWordsLeavesArcsTitleUntouched() {
        assertSame(arc, arc.withWords(null))
    }

    @Test fun wordsReplaceTextButNotIdsPicturesOrEpisodeList() {
        val out = arc.withWords(words("La Villa des cœurs brisés", "Mots français", genres = listOf("Téléréalité")))
        assertEquals("La Villa des cœurs brisés", out.name)
        assertEquals("Mots français", out.description)
        assertEquals(listOf("Téléréalité"), out.genres)
        assertEquals(arc.id, out.id)
        assertEquals(arc.background, out.background)
        assertEquals(arc.videos, out.videos) // no episodes in the words: Arc's stay as they are
    }

    @Test fun episodesMatchedByIdThenBySeasonAndNumber() {
        val out = arc.withWords(words(null, null, listOf(
            ModTitleWords.Episode("tt5875444:11:62", 11, 62, "Épisode 62 (même id)", null, null),
            ModTitleWords.Episode("other:11:63", 11, 63, "Épisode 63 (même numéro)", "FR 63", null)
        )))
        assertEquals(listOf("tt5875444:11:62", "tt5875444:11:63"), out.videos.map { it.id }) // ids stay Arc's
        assertEquals("Épisode 62 (même id)", out.videos[0].title)
        assertEquals("Épisode 63 (même numéro)", out.videos[1].title)
        assertEquals("FR 63", out.videos[1].overview)
        assertEquals(40, out.videos[1].runtime) // none in the words: Arc's stays
        assertEquals("thumb-tt5875444:11:63", out.videos[1].thumbnail) // pictures stay Arc's
        assertEquals("The Villa", out.name) // no title in the words: Arc's stays
    }

    @Test fun noLanguageAddonAnswersAtOnceWithNoWords() = kotlinx.coroutines.runBlocking {
        // Regression: CompletableDeferred(null) is "no parent", never completed, and hung every caller.
        val words = ModTitleWords.ensureAsync(this, com.nuvio.tv.domain.model.TmdbSettings(), "series", "tt5875444", "tt5875444")
        assertEquals(true, words.isCompleted)
        assertEquals(null, ModTitleWords.await(words))
    }

    @Test fun blankWordsDoNotEraseArcs() {
        val out = arc.withWords(words(" ", "", listOf(ModTitleWords.Episode("x", 11, 63, " ", " ", null))))
        assertEquals("The Villa", out.name)
        assertEquals("English words", out.description)
        assertEquals("Episode 63", out.videos[1].title)
        assertEquals("EN 63", out.videos[1].overview)
    }

    // ---- Nuvio Mod: the own language's poster -------------------------------------------------------------------

    private fun preview(poster: String?, raw: String? = null) = MetaPreview(
        id = "tt0078907", type = ContentType.MOVIE, name = "French Fried Vacation", poster = poster,
        posterShape = PosterShape.POSTER, background = "bg", logo = null, description = null, releaseInfo = "1979",
        imdbRating = null, genres = emptyList(), rawPosterUrl = raw
    )

    private fun ownPoster(poster: String?, own: Boolean = true) =
        ModTitleWords.Words("Les Bronzés font du ski", null, emptyList(), null, null, null, null, null, emptyList(),
            savedAtMs = 0, own = own, poster = poster, posterAsked = true)

    @Test fun ownPosterReplacesTheListPoster() {
        // Addons (AIOMetadata) send their own fallback field: it must not stop the swap.
        val out = preview("en-poster", raw = "en-poster-raw").withOwnPoster(ownPoster("fr-poster"))
        assertEquals("fr-poster", out.poster)
        assertEquals("fr-poster", out.rawPosterUrl)
        assertEquals("bg", out.background) // other pictures stay
    }

    @Test fun customPosterServiceStaysAndOwnPosterBecomesItsFallback() {
        val out = preview("service-poster", raw = "en-poster").withOwnPoster(ownPoster("fr-poster"), serviceOn = true)
        assertEquals("service-poster", out.poster)
        assertEquals("fr-poster", out.rawPosterUrl)
    }

    @Test fun noOwnPosterOrNotOwnWordsLeaveThePosterAlone() {
        val item = preview("en-poster")
        assertSame(item, item.withOwnPoster(null))
        assertSame(item, item.withOwnPoster(ownPoster(null)))
        assertSame(item, item.withOwnPoster(ownPoster(" ")))
        assertSame(item, item.withOwnPoster(ownPoster("fr-poster", own = false)))
    }
}
