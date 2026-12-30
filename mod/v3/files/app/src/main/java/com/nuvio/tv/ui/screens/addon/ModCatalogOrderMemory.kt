package com.nuvio.tv.ui.screens.addon

/**
 * Nuvio Mod: the catalogue order page as last shown, kept while the app runs, so the page opens with its list on the
 * first frame instead of empty while Arc reads it again from storage (same idea as the search page's collections,
 * ModSearchCollections). Arc's reading still runs and replaces it if anything changed.
 */
internal object ModCatalogOrderMemory {
    @Volatile var last: CatalogOrderUiState? = null
}
