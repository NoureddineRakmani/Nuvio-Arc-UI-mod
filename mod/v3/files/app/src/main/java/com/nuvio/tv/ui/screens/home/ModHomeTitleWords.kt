package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.core.metadata.ModTitleWords

/*
 * Nuvio Mod: Home's cards and hero shown with the title's words (core/metadata/ModTitleWords), laid on where Arc's
 * details are handed out; Arc's own saved details stay as Arc made them.
 */

/** Continue watching: waits for the title's words the first time (as Arc waits for its details), then from memory. */
internal suspend fun CwMetaSummary.modWithTitleWords(home: HomeViewModel, type: String, contentId: String): CwMetaSummary {
    val words = ModTitleWords.peekOwn(contentId, id) ?: ModTitleWords.ensure(home.currentTmdbSettings, type, contentId, contentId, id)
    return modWithWords(words)
}

/** The same, from memory only (no waiting): for text built while drawing. */
internal fun CwMetaSummary.modWithKeptWords(contentId: String): CwMetaSummary = modWithWords(ModTitleWords.peekOwn(contentId, id))

private fun CwMetaSummary.modWithWords(w: ModTitleWords.Words?): CwMetaSummary {
    if (w == null || !w.own) return this
    fun String?.or(fallback: String?) = this?.takeIf { it.isNotBlank() } ?: fallback
    return copy(
        name = w.name.or(name) ?: name, description = w.description.or(description), genres = w.genres.ifEmpty { genres },
        language = w.language.or(language), country = w.country.or(country), status = w.status.or(status),
        runtime = w.runtime.or(runtime), ageRating = w.ageRating.or(ageRating),
        videos = if (w.episodes.isEmpty()) videos else videos.map { v ->
            val e = w.episode(v.id, v.season, v.episode) ?: return@map v
            v.copy(title = e.title.or(v.title), overview = e.overview.or(v.overview), runtime = e.runtime ?: v.runtime)
        }
    )
}
