package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import com.nuvio.tv.updater.model.AppUpdate
import com.nuvio.tv.updater.ui.UpdateReleaseNotesDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Nuvio Mod: Settings > About > Changelog. In Arc's own release-notes window: Nuvio Arc's changelog of the Arc version
 * this build is made on (without Arc's download/install and licence sections), then, at the very end, the latest
 * "My changes" of PG Prime's releases (the installed one, or the newest older one that has some). Fetched only when
 * the row is pressed. A build with no release of its own (a test build) shows the newest release and says so.
 */
@Composable
internal fun ModChangelogRow(modifier: Modifier = Modifier) {
    val viewModel: ModChangelogViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsActionRow(
        title = stringResource(R.string.mod_changelog_title),
        subtitle = stringResource(R.string.mod_changelog_subtitle),
        value = if (state is ModChangelogState.Loading) stringResource(R.string.mod_changelog_loading) else BuildConfig.VERSION_NAME,
        onClick = { viewModel.open() },
        modifier = modifier
    )
    when (val s = state) {
        is ModChangelogState.Shown -> UpdateReleaseNotesDialog(update = s.notes, onDismiss = viewModel::close)
        is ModChangelogState.Failed -> androidx.compose.runtime.LaunchedEffect(s) {
            com.nuvio.tv.ui.components.ArcNotice.makeText(context, R.string.mod_changelog_failed, Toast.LENGTH_LONG).show() // Nuvio Mod: Arc 6 notice (drawn above pop-ups)
            viewModel.close()
        }
        else -> Unit
    }
}

internal sealed interface ModChangelogState {
    data object Idle : ModChangelogState
    data object Loading : ModChangelogState
    data class Shown(val notes: AppUpdate) : ModChangelogState
    data object Failed : ModChangelogState
}

@HiltViewModel
internal class ModChangelogViewModel @Inject constructor(
    private val gitHubReleaseApi: GitHubReleaseApi,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {
    private val _state = MutableStateFlow<ModChangelogState>(ModChangelogState.Idle)
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun open() {
        if (job?.isActive == true) return
        _state.value = ModChangelogState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                load()?.let { ModChangelogState.Shown(it) } ?: ModChangelogState.Failed
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ModChangelogState.Failed
            }
        }
    }

    fun close() {
        job?.cancel()
        _state.value = ModChangelogState.Idle
    }

    private suspend fun releases(owner: String, repo: String): List<GitHubReleaseDto>? {
        val response = gitHubReleaseApi.getReleases(owner = owner, repo = repo)
        if (!response.isSuccessful) return null
        return response.body().orEmpty().filter { !it.draft } // newest first
    }

    private suspend fun load(): AppUpdate? {
        val installed = BuildConfig.VERSION_NAME
        val ownRepo = !(BuildConfig.GITHUB_OWNER == ARC_OWNER && BuildConfig.GITHUB_REPO == ARC_REPO)
        val mine = if (ownRepo) releases(BuildConfig.GITHUB_OWNER, BuildConfig.GITHUB_REPO) ?: return null else emptyList()
        // The installed release, or for a build without one (test build) the newest.
        val at = mine.indexOfFirst { it.tagName == installed }
        val shownTag = (if (at >= 0) mine[at].tagName else mine.firstOrNull()?.tagName)
        val arcTag = shownTag?.let(::arcTagOf)
        val arc = releases(ARC_OWNER, ARC_REPO) ?: return null
        val arcRelease = arc.firstOrNull { it.tagName == arcTag } ?: arc.firstOrNull()
        val myChanges = mine.drop(maxOf(at, 0)).firstNotNullOfOrNull { myChangesOf(it.body.orEmpty()) }
        if (arcRelease == null && myChanges == null) return null

        val text = buildString {
            if (shownTag != installed) append("_").append(context.getString(R.string.mod_changelog_no_release, installed)).append("_\n\n")
            arcRelease?.let { append("# Nuvio Arc ").append(it.tagName.orEmpty()).append("\n\n").append(cleanArcNotes(it.body.orEmpty())) }
            myChanges?.let {
                if (arcRelease != null) append("\n\n---\n\n")
                append("# PG Prime\n\n").append(it)
            }
        }
        return AppUpdate(
            tag = shownTag ?: installed,
            title = "PG Prime ${shownTag ?: installed}",
            notes = text.trim(),
            releaseUrl = (if (at >= 0) mine[at] else mine.firstOrNull())?.htmlUrl ?: arcRelease?.htmlUrl,
            assetName = "", assetUrl = "", assetSizeBytes = null
        )
    }

    companion object {
        private const val ARC_OWNER = "ysosrs123"
        private const val ARC_REPO = "NuvioTV-Fork"
        private val COMMENTS = Regex("""<!--[\s\S]*?-->""")
        /** Arc's sections that are not for PG Prime users: its own APKs and its licence text. */
        private val DROPPED = Regex("""^#{1,3}\s*(download|install|licen[cs]e)""", RegexOption.IGNORE_CASE)

        /** "1.2.0-arc.4.mod.65" -> "1.2.0-arc.4" (CI writes ".mod." after a tag with "-", else "-mod."). */
        internal fun arcTagOf(version: String): String =
            version.substringBefore(".mod.").substringBefore("-mod.")

        /** The bullet list under "# My changes" in one of PG Prime's releases, or null. */
        internal fun myChangesOf(body: String): String? {
            val lines = body.replace(COMMENTS, "").lines()
            val start = lines.indexOfFirst { it.trim().equals("# My changes", ignoreCase = true) }
            if (start < 0) return null
            val section = lines.drop(start + 1).takeWhile { !it.startsWith("# ") && it.trim() != "---" }
            return section.joinToString("\n").trim().takeIf { it.isNotEmpty() }
        }

        /** Arc's notes without markers, its "experimental fork" disclaimer, and its download/install/licence sections. */
        internal fun cleanArcNotes(body: String): String {
            val out = mutableListOf<String>()
            var dropping = false
            for (line in body.replace(COMMENTS, "").lines()) {
                if (line.startsWith("#")) dropping = DROPPED.containsMatchIn(line)
                if (dropping || line.startsWith("Nuvio Arc is my experimental fork")) continue
                if (line.trim() == "---" && out.lastOrNull { it.isNotBlank() }?.trim() == "---") continue
                out += line
            }
            while (out.isNotEmpty() && (out.last().isBlank() || out.last().trim() == "---")) out.removeAt(out.lastIndex)
            while (out.isNotEmpty() && (out.first().isBlank() || out.first().trim() == "---")) out.removeAt(0)
            return out.joinToString("\n")
        }
    }
}
