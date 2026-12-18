package com.nuvio.tv.ui.screens.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta

/**
 * Nuvio Mod: the title page's age rating | status badge (left of the ratings, as on Home).
 * Opened from Home, Home's badge stays for the whole visit (it glided in; the page's own can differ or come late);
 * otherwise the page's, in Home's words. Shown once the final details are in, so it doesn't change in front of the viewer.
 */
@Composable
internal fun modRatingsBadge(meta: Meta): Pair<String?, String?>? {
    com.nuvio.tv.ui.screens.home.ModHeroFlight.homeBadgeFor(meta.id)?.let { return it }
    if (!ModDetailsComplete.isComplete(meta.id)) return null
    val context = LocalContext.current
    val isSeries = meta.type == ContentType.SERIES || meta.type == ContentType.TV
    return remember(meta.ageRating, meta.status, isSeries) {
        val age = meta.ageRating?.trim()?.takeIf { it.isNotBlank() }
        val status = com.nuvio.tv.ui.screens.home.heroStatusLabel(meta.status, isSeries) { context.getString(it) }
        if (age == null && status == null) null else age to status
    }
}
