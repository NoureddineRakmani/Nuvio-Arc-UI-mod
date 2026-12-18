package com.nuvio.tv.core.metadata

import com.nuvio.tv.core.tmdb.TmdbEnrichment
import com.nuvio.tv.core.tmdb.TmdbEpisodeEnrichment
import com.nuvio.tv.core.tmdb.TmdbHeroContent
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.TmdbSettings
import com.nuvio.tv.domain.model.Video

/**
 * Nuvio Mod: TMDB's information laid over an addon's, the one way every screen does it (see [MetaPick]). The receiver
 * holds what the addon gave; the result keeps, per field, the first source in the policy's order that has a value.
 */
object ModMetaMerge {

    /**
     * Which parts of a list item a screen takes from TMDB. Arc's screens differ here and the differences are kept:
     * the rows keep their own posters, Home's focused title has no country/language, the classic Home keeps the addon's
     * title. [text] false: the addon's words for this title aren't in yet and come first, so TMDB's would show, then be
     * replaced; its pictures (and an age rating the addon lacks) still apply.
     */
    data class Parts(
        val title: Boolean = true,
        val poster: Boolean = false,
        val countryAndLanguage: Boolean = false,
        val text: Boolean = true
    )

    fun MetaPreview.withTmdb(e: TmdbEnrichment, tmdb: TmdbSettings, parts: Parts = Parts()): MetaPreview {
        val pick = MetaPick.of(apiType, tmdb, id, imdbId)
        val t = parts.text
        return copy(
            name = if (parts.title && t) pick.text(MetaGroup.TEXT, e.localizedTitle, name) ?: name else name,
            description = if (t) pick.text(MetaGroup.TEXT, e.description, description) else description,
            genres = if (t) pick.list(MetaGroup.TEXT, e.genres, genres) else genres,
            background = pick.text(MetaGroup.ARTWORK, e.backdrop, background),
            logo = pick.text(MetaGroup.ARTWORK, e.logo, logo),
            poster = if (parts.poster) pick.text(MetaGroup.ARTWORK, e.poster, poster) else poster,
            runtime = if (t) pick.text(MetaGroup.FACTS, e.runtimeMinutes?.toString(), runtime) else runtime,
            status = if (t) pick.text(MetaGroup.FACTS, e.status, status) else status,
            ageRating = pick.text(MetaGroup.FACTS, e.ageRating, ageRating),
            country = if (parts.countryAndLanguage && t) pick.text(MetaGroup.FACTS, e.countries?.joinToString(", "), country) else country,
            language = if (parts.countryAndLanguage && t) pick.text(MetaGroup.FACTS, e.language, language) else language
        )
    }

    /**
     * An addon's full information laid over a list item (Home asks it when a title is focused). [pictures] false: it
     * was asked only for its words (the policy puts them first), so the item keeps its pictures and trailers; those stay
     * TMDB's/the catalog's as before (an addon logo shown, then TMDB's, would swap in front of the viewer).
     */
    fun MetaPreview.withAddonInfo(meta: Meta, seasonCount: Int?, pictures: Boolean): MetaPreview = copy(
        name = if (!pictures) meta.name.takeIf { it.isNotBlank() } ?: name else name, // asked for its words: its title is one of them
        background = if (pictures) meta.background ?: meta.landscapePoster ?: background else background,
        logo = if (pictures) meta.logo ?: logo else logo,
        description = meta.description?.takeIf { it.isNotBlank() } ?: description,
        imdbRating = if (pictures) meta.imdbRating ?: imdbRating else imdbRating,
        genres = meta.genres.ifEmpty { genres },
        runtime = meta.runtime ?: runtime,
        status = meta.status ?: status,
        ageRating = meta.ageRating ?: ageRating,
        language = meta.language ?: language,
        country = meta.country ?: country,
        seasonCount = seasonCount ?: this.seasonCount,
        trailerYtIds = if (pictures && meta.trailerYtIds.isNotEmpty()) meta.trailerYtIds else trailerYtIds,
        imdbId = imdbId ?: meta.imdbId
    )

    /** A title page's information. */
    fun Meta.withTmdb(e: TmdbEnrichment, tmdb: TmdbSettings): Meta {
        val pick = MetaPick.of(apiType, tmdb, id, imdbId)
        return copy(
            name = pick.text(MetaGroup.TEXT, e.localizedTitle, name) ?: name,
            description = pick.text(MetaGroup.TEXT, e.description, description),
            genres = pick.list(MetaGroup.TEXT, e.genres, genres),
            background = pick.text(MetaGroup.ARTWORK, e.backdrop, background),
            logo = pick.text(MetaGroup.ARTWORK, e.logo, logo),
            runtime = pick.text(MetaGroup.FACTS, e.runtimeMinutes?.toString(), runtime),
            status = pick.text(MetaGroup.FACTS, e.status, status),
            ageRating = pick.text(MetaGroup.FACTS, e.ageRating, ageRating),
            country = pick.text(MetaGroup.FACTS, e.countries?.joinToString(", "), country),
            language = pick.text(MetaGroup.FACTS, e.language, language)
        )
    }

    /** A title page's first, quick TMDB answer (shown before the full one). */
    fun Meta.withTmdbHero(h: TmdbHeroContent, tmdb: TmdbSettings): Meta {
        val pick = MetaPick.of(apiType, tmdb, id, imdbId)
        return copy(
            background = pick.text(MetaGroup.ARTWORK, h.backdrop, background),
            logo = pick.text(MetaGroup.ARTWORK, h.logo, logo),
            description = pick.text(MetaGroup.TEXT, h.description, description),
            genres = pick.list(MetaGroup.TEXT, h.genres, genres),
            runtime = pick.text(MetaGroup.FACTS, h.runtimeMinutes?.toString(), runtime)
        )
    }

    /** One episode (episodes only exist for series); [routed]: its show takes its words from its language's addon. */
    fun Video.withTmdb(ep: TmdbEpisodeEnrichment?, tmdb: TmdbSettings, routed: Boolean = false): Video {
        val pick = MetaPick(MetaKind.SERIES, tmdb, routed)
        return copy(
            title = pick.text(MetaGroup.EPISODE_TEXT, ep?.title, title) ?: title,
            overview = pick.text(MetaGroup.EPISODE_TEXT, ep?.overview, overview),
            thumbnail = pick.text(MetaGroup.EPISODE_ART, ep?.thumbnail, thumbnail),
            runtime = pick.value(MetaGroup.EPISODE_TEXT, ep?.runtimeMinutes, runtime)
        )
    }
}
