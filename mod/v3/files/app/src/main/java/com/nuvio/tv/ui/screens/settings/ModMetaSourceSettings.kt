package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.metadata.ModSourceSettings
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Nuvio Mod: Settings > TMDB > Sources (core/metadata): stored per profile with Arc's TMDB settings. */
@HiltViewModel
class ModMetaSourceViewModel @Inject constructor(
    private val tmdbSettings: TmdbSettingsDataStore,
    addons: AddonRepository
) : ViewModel() {
    data class MetaAddon(val name: String, val baseUrl: String)

    val sources: StateFlow<ModSourceSettings> = tmdbSettings.settings.map { it.modSources }
        .stateIn(viewModelScope, SharingStarted.Eagerly, tmdbSettings.settings.value.modSources)

    /** Installed addons that give titles' information, in the installed order. */
    val metaAddons: StateFlow<List<MetaAddon>> = addons.getInstalledAddons()
        .map { list -> list.filter { a -> a.resources.any { it.name == "meta" } }.map { MetaAddon(it.displayName, it.baseUrl) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun update(change: (ModSourceSettings) -> ModSourceSettings) {
        viewModelScope.launch { tmdbSettings.updateModSources(change) }
    }

    /** The addon for titles originally in [language]: none -> each meta addon in turn -> none. */
    fun cycleLanguageAddon(language: String) = update { s ->
        val list = metaAddons.value
        val current = list.indexOfFirst { it.baseUrl == s.languageAddons[language] }
        val next = list.getOrNull(current + 1)
        s.copy(languageAddons = if (next == null) s.languageAddons - language else s.languageAddons + (language to next.baseUrl))
    }
}

/** The languages offered a dedicated addon (ISO 639-1 -> name string). Adding one is one line here. */
private val MOD_SOURCE_LANGUAGES = listOf("fr" to R.string.mod_sources_language_fr)

internal fun LazyListScope.modMetaSourceItems(tmdbEnabled: Boolean) {
    item(key = "mod_sources_series") {
        val vm: ModMetaSourceViewModel = hiltViewModel()
        val s by vm.sources.collectAsStateWithLifecycle()
        SettingsToggleRow(
            title = stringResource(R.string.mod_sources_series_title),
            subtitle = stringResource(R.string.mod_sources_series_subtitle),
            checked = s.seriesInfoFromAddon,
            enabled = tmdbEnabled,
            onToggle = { vm.update { it.copy(seriesInfoFromAddon = !it.seriesInfoFromAddon) } }
        )
    }
    item(key = "mod_sources_movies") {
        val vm: ModMetaSourceViewModel = hiltViewModel()
        val s by vm.sources.collectAsStateWithLifecycle()
        SettingsToggleRow(
            title = stringResource(R.string.mod_sources_movies_title),
            subtitle = stringResource(R.string.mod_sources_movies_subtitle),
            checked = s.movieInfoFromAddon,
            enabled = tmdbEnabled,
            onToggle = { vm.update { it.copy(movieInfoFromAddon = !it.movieInfoFromAddon) } }
        )
    }
    for ((language, nameRes) in MOD_SOURCE_LANGUAGES) {
        item(key = "mod_sources_language_$language") {
            val vm: ModMetaSourceViewModel = hiltViewModel()
            val s by vm.sources.collectAsStateWithLifecycle()
            val addons by vm.metaAddons.collectAsStateWithLifecycle()
            val chosen = addons.firstOrNull { it.baseUrl == s.languageAddons[language] }?.name
            SettingsActionRow(
                title = stringResource(R.string.mod_sources_language_title, stringResource(nameRes)),
                subtitle = stringResource(R.string.mod_sources_language_subtitle, stringResource(nameRes)),
                value = chosen ?: stringResource(R.string.mod_sources_language_none),
                enabled = tmdbEnabled,
                onClick = { vm.cycleLanguageAddon(language) }
            )
        }
    }
}
