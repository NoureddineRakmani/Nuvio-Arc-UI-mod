package com.nuvio.tv.ui.screens.search

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.SearchHistoryDataStore
import com.nuvio.tv.data.local.WatchedSeriesStateHolder
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.CatalogRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsController
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds


/** Nuvio Mod: with [ModSearchOnConfirm] on, typing asks no addon; confirming (OK, voice, a recent search) asks once. */
private const val BASE = "https://a.example.test"

private data class ModAnswer(val titles: List<String>, val afterMs: Long = 0, val error: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
class ModSearchOnConfirmTest {

    private val mainDispatcher = StandardTestDispatcher()
    private val speed = SearchCatalogSpeed(mainDispatcher.scheduler.timeSource)

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        ModSearchOnConfirm.on = true
    }

    @After
    fun tearDown() {
        ModSearchOnConfirm.on = false
        Dispatchers.resetMain()
    }

    @Test
    fun `typing letter by letter asks no addon`() = runTest {
        val repo = ScriptedCatalogRepository { _, query -> ModAnswer(listOf("Dix $query")) }
        val viewModel = newViewModel(listOf(addon(BASE, "movies", "series")), repo)

        for (typed in listOf("di", "dix", "dix p", "dix pou", "dix pour cent")) {
            viewModel.onEvent(SearchEvent.QueryChanged(typed))
            advanceTimeBy(1_000)
            runCurrent()
        }
        advanceUntilIdle()

        assertTrue(repo.requests.isEmpty())
    }

    @Test
    fun `confirming asks each catalog once for the whole query`() = runTest {
        val repo = ScriptedCatalogRepository { _, query -> ModAnswer(listOf("Dix $query")) }
        val viewModel = newViewModel(listOf(addon(BASE, "movies", "series")), repo)

        viewModel.onEvent(SearchEvent.QueryChanged("dix pour cent"))
        advanceTimeBy(1_000)
        viewModel.onEvent(SearchEvent.SubmitSearch)
        advanceUntilIdle()

        assertEquals(listOf("movies" to "dix pour cent", "series" to "dix pour cent"), repo.requests.sortedBy { it.first })
        assertTrue(viewModel.uiState.value.catalogRows.any { row -> row.items.any { it.name == "Dix dix pour cent" } })
    }

    private fun newViewModel(
        addons: List<Addon>,
        catalogRepository: CatalogRepository,
        history: SearchHistoryDataStore = mockk(relaxed = true)
    ): SearchViewModel {
        val layoutPreferences = mockk<LayoutPreferenceDataStore>()
        every { layoutPreferences.discoverLocation } returns flowOf(com.nuvio.tv.domain.model.DiscoverLocation.OFF)
        every { layoutPreferences.posterCardWidthDp } returns flowOf(126)
        every { layoutPreferences.posterLabelsEnabled } returns flowOf(true)
        every { layoutPreferences.catalogAddonNameEnabled } returns flowOf(true)
        every { layoutPreferences.posterCardHeightDp } returns flowOf(189)
        every { layoutPreferences.posterCardCornerRadiusDp } returns flowOf(12)
        every { layoutPreferences.catalogTypeSuffixEnabled } returns flowOf(true)
        every { layoutPreferences.hideUnreleasedContent } returns flowOf(false)

        every { history.recentSearches } returns flowOf(emptyList())

        val watchProgress = mockk<WatchProgressRepository>()
        every { watchProgress.observeWatchedMovieIds() } returns flowOf(emptySet())

        val watchedSeries = mockk<WatchedSeriesStateHolder>()
        every { watchedSeries.fullyWatchedSeriesIds } returns MutableStateFlow(emptySet())

        return SearchViewModel(
            modCollectionsDataStore = io.mockk.mockk(relaxed = true), // Nuvio Mod: the mod's extra dependency
            addonRepository = FixedAddonRepository(addons),
            catalogRepository = catalogRepository,
            metaRepository = mockk(relaxed = true),
            discoverSelectionDataStore = mockk(relaxed = true),
            layoutPreferenceDataStore = layoutPreferences,
            searchHistoryDataStore = history,
            watchProgressRepository = watchProgress,
            watchedSeriesStateHolder = watchedSeries,
            posterOptions = mockk<PosterOptionsController>(relaxed = true),
            serverCatalog = mockk { every { searchAddons } returns flowOf(emptyList()) },
            catalogSpeed = speed,
            context = mockk<Context>(relaxed = true)
        )
    }

    private class FixedAddonRepository(private val addons: List<Addon>) : AddonRepository {
        override fun getInstalledAddons(): Flow<List<Addon>> = flowOf(addons)
        override suspend fun fetchAddon(baseUrl: String): NetworkResult<Addon> = error("unused")
        override suspend fun addAddon(url: String) = error("unused")
        override suspend fun removeAddon(url: String) = error("unused")
        override suspend fun setAddonOrder(urls: List<String>) = error("unused")
        override suspend fun setAddonEnabled(url: String, enabled: Boolean) = error("unused")
    }

    private class ScriptedCatalogRepository(
        private val script: (catalogId: String, query: String) -> ModAnswer
    ) : CatalogRepository {
        /** Catalog id and query of every request, in the order they went out. */
        val requests = mutableListOf<Pair<String, String>>()

        override fun getCatalog(
            addonBaseUrl: String,
            addonId: String,
            addonName: String,
            catalogId: String,
            catalogName: String,
            type: String,
            skip: Int,
            skipStep: Int,
            extraArgs: Map<String, String>,
            supportsSkip: Boolean,
            posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
        ): Flow<NetworkResult<CatalogRow>> = flow {
            val query = extraArgs["search"].orEmpty()
            requests += catalogId to query
            emit(NetworkResult.Loading)
            val answer = script(catalogId, query)
            delay(answer.afterMs)
            if (answer.error) {
                emit(NetworkResult.Error("down"))
            } else {
                emit(
                    NetworkResult.Success(
                        CatalogRow(
                            addonId = addonId,
                            addonName = addonName,
                            addonBaseUrl = addonBaseUrl,
                            catalogId = catalogId,
                            catalogName = catalogName,
                            type = ContentType.MOVIE,
                            items = answer.titles.map { title ->
                                MetaPreview(
                                    id = "id_${title.hashCode()}",
                                    type = ContentType.MOVIE,
                                    name = title,
                                    poster = null,
                                    posterShape = PosterShape.POSTER,
                                    background = null,
                                    logo = null,
                                    description = null,
                                    releaseInfo = null,
                                    imdbRating = null,
                                    genres = emptyList()
                                )
                            }
                        )
                    )
                )
            }
        }

        override suspend fun clearCaches() = Unit
    }

    private fun addon(baseUrl: String, vararg catalogIds: String): Addon = Addon(
        id = "addon_$baseUrl",
        name = baseUrl,
        version = "1",
        description = null,
        logo = null,
        baseUrl = baseUrl,
        catalogs = catalogIds.map { id ->
            CatalogDescriptor(
                type = ContentType.MOVIE,
                id = id,
                name = id,
                extra = listOf(CatalogExtra(name = "search"))
            )
        },
        types = listOf(ContentType.MOVIE),
        resources = emptyList()
    )
}
