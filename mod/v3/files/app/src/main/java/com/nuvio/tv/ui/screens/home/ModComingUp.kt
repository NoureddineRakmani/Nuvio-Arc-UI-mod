package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.core.calendar.CalendarWatchTarget
import com.nuvio.tv.core.metadata.ModTitleWords
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope

// Nuvio Mod: Home's Coming up cards: opening an aired episode, and each card in its title's words. Kept out of Arc's HomeComingUp.kt.

// Nuvio Mod: one Coming up card opens at a time, however often it's pressed while its episode is looked up.
private var modComingUpOpening: kotlinx.coroutines.Job? = null

/**
 * Nuvio Mod: a Coming up card that has aired goes straight to its episode's streams. The card itself has no
 * episode id, so it comes from the Upcoming row's own card when there is one, else from the Calendar.
 */
internal fun HomeViewModel.modOpenComingUp(info: NextUpInfo, open: (com.nuvio.tv.core.calendar.CalendarWatchTarget?) -> Unit) {
    if (modComingUpOpening?.isActive == true) return
    modComingUpOpening = viewModelScope.launch {
        val upcoming = _uiState.value.upcomingItems.firstNotNullOfOrNull { item ->
            (item as? ContinueWatchingItem.NextUp)?.info?.takeIf {
                it.videoId.isNotBlank() && it.contentId == info.contentId && it.season == info.season && it.episode == info.episode
            }
        }
        val target = if (upcoming != null) {
            com.nuvio.tv.core.calendar.CalendarWatchTarget(
                contentId = upcoming.contentId, contentType = upcoming.contentType, name = upcoming.name,
                poster = upcoming.poster, backdrop = upcoming.backdrop, logo = upcoming.logo, videoId = upcoming.videoId,
                season = upcoming.season, episode = upcoming.episode, episodeTitle = upcoming.episodeTitle
            )
        } else {
            try {
                calendarComingUp?.modWatchTarget(info)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        open(target?.let { it.copy(backdrop = it.backdrop ?: info.backdrop, logo = it.logo ?: info.logo) })
    }
}
/**
 * Nuvio Mod: a Coming up card in its title's words (core/metadata/ModTitleWords): a French show's from its language's
 * addon, any other's from Arc's details for it (its Continue watching details), else the Calendar's. Episode names
 * change only for a title with its own language's addon: for the others the Calendar's are already in the right
 * language, and an addon often has only "Episode 76" for an episode not out yet. Dates and numbers stay the Calendar's.
 */
internal fun HomeViewModel.modComingUpWords(item: ContinueWatchingItem): ContinueWatchingItem {
    val next = item as? ContinueWatchingItem.NextUp ?: return item
    val info = next.info
    val summary = synchronized(cwMetaCache) { cwMetaCache["${info.contentType}:${info.contentId}"] }
    val own = com.nuvio.tv.core.metadata.ModTitleWords.peekOwn(info.contentId, summary?.id)
    val name = own?.name?.takeIf(String::isNotBlank) ?: summary?.name?.takeIf(String::isNotBlank)
    val episodeTitle = if (own != null && info.season > 0 && info.episode > 0) own.episode(null, info.season, info.episode)?.title?.takeIf(String::isNotBlank) else null
    if ((name == null || name == info.name) && (episodeTitle == null || episodeTitle == info.episodeTitle)) return item
    return next.copy(info = info.copy(name = name ?: info.name, episodeTitle = episodeTitle ?: info.episodeTitle))
}
