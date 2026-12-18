package com.nuvio.tv.ui.screens.search

/**
 * Nuvio Mod: Search runs when the query is confirmed (keyboard OK, voice, a recent search), not at every letter. Each
 * run asks every search addon and then each result's language and words, so a run per letter mostly fetched titles
 * nobody was looking for. Switched on by the app at start ([com.nuvio.tv.modstart.ModStartProvider]); left off elsewhere, so
 * Arc's own Search tests keep testing Arc's search-as-you-type.
 */
object ModSearchOnConfirm {
    @Volatile var on: Boolean = false

    /**
     * Nuvio Mod (her ask 2026-12-12): no grey placeholder rows. Lines keep their order, a line shows only once it has
     * this search's results (nothing, and no room, before that), and one loading sweep on the search field
     * ([SearchUiState.modLinesLoading]) says lines are still coming. Same switch-on as [on].
     */
    @Volatile var noPlaceholders: Boolean = false
}
