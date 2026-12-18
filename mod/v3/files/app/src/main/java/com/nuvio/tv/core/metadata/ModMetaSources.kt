package com.nuvio.tv.core.metadata

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.domain.model.TmdbSettings
import com.nuvio.tv.domain.model.isSeriesLikeType

/*
 * Nuvio Mod: where a title's information comes from.
 *
 * Arc lays TMDB over whatever the metadata addon gave, everywhere, one copy of that rule per screen. Here every screen
 * asks one place: a value is taken from the sources in the order the policy gives for its kind of title and group of
 * fields; the next source only fills what the first left empty. A new source is added to [MetaSource] and [MetaPick];
 * screens don't change.
 *
 * Her setup: the metadata addon (PG Dex = AIOMetadata) picks TVDB for series and TMDB for films, in English; a second
 * one (PG Dex FR) answers in French. Titles originally in a language that has its own addon take their words from it
 * (French shows in French); otherwise series take the addon's words and films TMDB's (Arc's way). Pictures stay TMDB
 * first. Arc's TMDB toggles ("Basic info", "Details", "Artwork", "Episodes") keep their meaning: TMDB takes part in
 * that group or not. The settings live with Arc's TMDB settings, per profile.
 */

enum class MetaKind {
    MOVIE, SERIES;

    companion object {
        /** From the addon's own type ("series", "tv", "anime"…): the enum turns "anime" into UNKNOWN. */
        fun of(apiType: String?): MetaKind = if (isSeriesLikeType(apiType)) SERIES else MOVIE
    }
}

enum class MetaGroup {
    /** Title, description, genres. */
    TEXT,
    /** Duration, status, age rating, country, language. */
    FACTS,
    /** Episode titles, summaries, durations. */
    EPISODE_TEXT,
    /** Logo, background, poster. */
    ARTWORK,
    /** Episode pictures. */
    EPISODE_ART
}

enum class MetaSource { ADDON, TMDB }

/** Settings > TMDB > Sources (stored per profile with Arc's TMDB settings). */
data class ModSourceSettings(
    val seriesInfoFromAddon: Boolean = true,
    val movieInfoFromAddon: Boolean = false,
    /** Original language (ISO 639-1) -> the metadata addon (its base URL) that answers in it. */
    val languageAddons: Map<String, String> = emptyMap()
) {
    /** The addon a title in [language] takes its words from, if one is set for that language. */
    fun addonForLanguage(language: String?): String? = ModLanguages.iso2(language)?.let { languageAddons[it] }

    fun infoFromAddon(kind: MetaKind, routed: Boolean): Boolean =
        routed || if (kind == MetaKind.SERIES) seriesInfoFromAddon else movieInfoFromAddon

    fun order(kind: MetaKind, group: MetaGroup, routed: Boolean): List<MetaSource> = when (group) {
        MetaGroup.TEXT, MetaGroup.FACTS, MetaGroup.EPISODE_TEXT ->
            if (infoFromAddon(kind, routed)) listOf(MetaSource.ADDON, MetaSource.TMDB) else listOf(MetaSource.TMDB, MetaSource.ADDON)
        MetaGroup.ARTWORK, MetaGroup.EPISODE_ART -> listOf(MetaSource.TMDB, MetaSource.ADDON)
    }

    /** The addon's information is wanted as soon as such a title is shown, since its words come first. */
    fun needsAddonInfoEarly(kind: MetaKind, routed: Boolean): Boolean = infoFromAddon(kind, routed)

    /** Read/written by Arc's TMDB settings store (one line each there). */
    object Prefs {
        private val series = booleanPreferencesKey("mod_series_info_from_addon")
        private val movies = booleanPreferencesKey("mod_movie_info_from_addon")
        private val languages = stringPreferencesKey("mod_language_addons")

        fun read(p: Preferences): ModSourceSettings {
            val d = ModSourceSettings()
            return ModSourceSettings(
                seriesInfoFromAddon = p[series] ?: d.seriesInfoFromAddon,
                movieInfoFromAddon = p[movies] ?: d.movieInfoFromAddon,
                languageAddons = p[languages]?.split('\n')?.mapNotNull { line ->
                    val lang = line.substringBefore('=', "").trim()
                    val url = line.substringAfter('=', "").trim()
                    if (lang.isNotEmpty() && url.isNotEmpty()) lang to url else null
                }?.toMap().orEmpty()
            )
        }

        fun write(p: MutablePreferences, s: ModSourceSettings) {
            p[series] = s.seriesInfoFromAddon
            p[movies] = s.movieInfoFromAddon
            p[languages] = s.languageAddons.entries.joinToString("\n") { "${it.key}=${it.value}" }
        }
    }
}

/**
 * Picks each value for one title from TMDB and the addon in the policy's order. A group TMDB is switched off for
 * (Arc's TMDB toggles) takes the addon's only. [routed]: the title's words come from its language's addon.
 */
class MetaPick(
    val kind: MetaKind,
    private val tmdb: TmdbSettings,
    private val routed: Boolean = false
) {
    private val sources = tmdb.modSources

    fun tmdbTakesPart(group: MetaGroup): Boolean = when (group) {
        MetaGroup.TEXT -> tmdb.useBasicInfo
        MetaGroup.FACTS -> tmdb.useDetails
        MetaGroup.EPISODE_TEXT, MetaGroup.EPISODE_ART -> tmdb.useEpisodes
        MetaGroup.ARTWORK -> tmdb.useArtwork
    }

    fun <T> value(group: MetaGroup, fromTmdb: T?, fromAddon: T?, has: (T) -> Boolean = { true }): T? {
        for (source in sources.order(kind, group, routed)) {
            val v = when (source) {
                MetaSource.ADDON -> fromAddon
                MetaSource.TMDB -> if (tmdbTakesPart(group)) fromTmdb else null
            }
            if (v != null && has(v)) return v
        }
        return fromAddon
    }

    fun text(group: MetaGroup, fromTmdb: String?, fromAddon: String?): String? = value(group, fromTmdb, fromAddon) { it.isNotBlank() }

    fun <T> list(group: MetaGroup, fromTmdb: List<T>, fromAddon: List<T>): List<T> = value(group, fromTmdb, fromAddon) { it.isNotEmpty() } ?: fromAddon

    companion object {
        /** For a title known by [ids] (its id, IMDb id…): routed when its remembered language has an addon. */
        fun of(apiType: String?, tmdb: TmdbSettings, vararg ids: String?) =
            MetaPick(MetaKind.of(apiType), tmdb, ModMetaRouting.addonFor(tmdb, *ids) != null)
    }
}
