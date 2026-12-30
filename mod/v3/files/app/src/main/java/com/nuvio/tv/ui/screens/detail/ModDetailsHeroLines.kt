package com.nuvio.tv.ui.screens.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.domain.model.MDBListRatings
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.ui.components.MDBListRatingsRow
import com.nuvio.tv.ui.screens.home.ModHeroFlight
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.localizedGenreLabel
import com.nuvio.tv.ui.v2.components.ModLook
import com.nuvio.tv.ui.v2.components.NuvioActionPill

/*
 * Nuvio Mod: the details hero's own parts (Apple-style lines and buttons), kept out of Arc's HeroSection.kt so Arc's
 * changes to that file keep reaching us. HeroSection calls each with one line.
 */

/** IMDb/TMDB on the first line stay hidden until the page's final details are in, then fade in (they popped in). */
@Composable
internal fun modLineFinalAlpha(id: String): androidx.compose.runtime.State<Float> = // a State, read while drawing (Arc's rule)
    animateFloatAsState(if (ModDetailsComplete.isComplete(id)) 1f else 0f, tween(380), label = "modLineRatings")

/**
 * The first line's start, in Apple's order: date, duration, genres (IMDb/TMDB follow in Arc's code). Every "•" travels
 * with the word on its left, with the same space around it. Opened from Home, the words are Home's, so they glide in
 * without being swapped for the page's own wording.
 */
@Composable
internal fun RowScope.ModMetaLineStart(meta: Meta, yearText: String?, runtimeText: String?, maxGenres: Int,
    afterGenres: Boolean, finalAlpha: androidx.compose.runtime.State<Float>, divider: @Composable () -> Unit) {
    val context = LocalContext.current
    val style = MaterialTheme.typography.labelLarge
    val colour = NuvioTheme.extendedColors.textSecondary
    val fromHome = ModHeroFlight.openedFromHome(meta.id)
    val runtime = if (fromHome) ModHeroFlight.homeRuntimeFor(meta.id) else runtimeText?.takeIf { it.isNotBlank() }
    (if (fromHome) ModHeroFlight.homeDateFor(meta.id) else yearText)?.let { year ->
        Row(with(ModHeroFlight) { Modifier.modFlightPagePiece(ModHeroFlight.Piece.DATE) },
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = year, style = style, color = colour)
            if (runtime != null || meta.genres.isNotEmpty() || afterGenres) divider()
        }
    }
    runtime?.let { text ->
        Row(with(ModHeroFlight) { Modifier.modFlightPagePiece(ModHeroFlight.Piece.RUNTIME) }, // arrives from Home's duration, like the date
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = text, style = style, color = colour)
            if (meta.genres.isNotEmpty() || afterGenres) divider()
        }
    }
    val metaGenres = remember(meta.genres) { meta.genres.take(maxGenres).map { localizedGenreLabel(context, it) } }
    val genres = ModHeroFlight.homeGenresFor(meta.id)?.take(maxGenres) ?: metaGenres
    if (genres.isNotEmpty()) Row(
        modifier = Modifier.weight(1f, fill = false).then(with(ModHeroFlight) {
            Modifier.modFlightPagePiece(ModHeroFlight.Piece.GENRE).modFlightPageReveal(ModHeroFlight.Piece.GENRE, 3, duringGlide = true) // opens left to right
        }),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        genres.forEachIndexed { i, genre ->
            if (i > 0) divider()
            Text(text = genre, style = style, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (afterGenres) Box(Modifier.graphicsLayer { alpha = finalAlpha.value }) { divider() } // with the IMDb/TMDB after it
    }
}

/**
 * Age/status badge and MDBList ratings at the bottom of the description block. Room is kept while they load. The badge
 * and Home's ratings glide here from Home; the ratings then open out to the right.
 */
@Composable
internal fun ModDetailsRatingsLine(meta: Meta, mdbListRatings: MDBListRatings?, mdbListRatingOrder: List<String>, v2Hero: Boolean,
    divider: @Composable () -> Unit) {
    Column(modifier = if (v2Hero) with(ModHeroReserve) { Modifier.modLateRowRoom("ratings_under_desc", loading = mdbListRatings == null, shown = mdbListRatings?.isEmpty() == false || modRatingsBadge(meta) != null) } else Modifier.animateContentSize()) {
        val badge = modRatingsBadge(meta)
        val badgeFromHome = ModHeroFlight.homeBadgeFor(meta.id) != null
        var lastBadge by remember { mutableStateOf(badge) }
        if (badge != null) lastBadge = badge
        if (mdbListRatings?.isEmpty() == false || badge != null) Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(visible = badge != null,
                enter = if (badgeFromHome) EnterTransition.None else expandHorizontally(tween(380), expandFrom = Alignment.Start) + fadeIn(tween(380)),
                exit = ExitTransition.None) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
                    lastBadge?.let { (age, status) ->
                        // the "•" after the badge glides with it (it stood still while the badge moved)
                        Row(with(ModHeroFlight) { Modifier.modFlightPagePiece(ModHeroFlight.Piece.BADGE) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
                            if (age != null && status != null) com.nuvio.tv.ui.screens.home.HeroCombinedMetaBadge(leftText = age, rightText = status, textStyle = MaterialTheme.typography.labelMedium, contentColor = NuvioTheme.colors.TextPrimary)
                            else com.nuvio.tv.ui.screens.home.HeroMetaBadge(text = age ?: status.orEmpty(), textStyle = MaterialTheme.typography.labelMedium, contentColor = NuvioTheme.colors.TextPrimary)
                            if (mdbListRatings?.isEmpty() == false) divider()
                        }
                    }
                    Spacer(Modifier.width(0.dp)) // the row's spacing after the dot
                }
            }
            if (mdbListRatings?.isEmpty() == false) {
                // Home's icon size at first, the page's on landing (smaller than Arc's 24). The landing spot is the steady
                // outer box: inside, the icons re-centre as they shrink (the spot moved 1 px at a time).
                val icon = ModHeroFlight.ratingsIconSize(ModHeroFlight.RATINGS_HOME_ICON, ModHeroFlight.RATINGS_PAGE_ICON)
                MDBListRatingsRow(ratings = mdbListRatings, order = mdbListRatingOrder, iconSize = icon ?: 18.dp, modifier = with(ModHeroFlight) {
                    Modifier.modFlightPagePiece(ModHeroFlight.Piece.RATINGS).modRatingsKeepHeight(icon).modFlightPageReveal(ModHeroFlight.Piece.RATINGS, 3, duringGlide = true, ms = 380)
                })
            }
        }
    }
}

/** Every button of the details page in one shape (rounder, a bit flatter); icon-only buttons are square, label kept for
 *  accessibility. [press] and [keys] are Arc's click and long-press handling. */
@Composable
internal fun ModDetailActionPill(press: () -> Unit, modifier: Modifier, onFocused: () -> Unit, iconOnly: Boolean, description: String,
    keys: Modifier, enabled: Boolean, label: String, icon: @Composable () -> Unit) {
    NuvioActionPill(
        onClick = press,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocused() }
            .then(if (iconOnly) Modifier.width(45.dp).semantics { contentDescription = description } else Modifier)
            .then(keys),
        enabled = enabled,
        stationary = true,
        shape = RoundedCornerShape(ModLook.DETAIL_BUTTON_RADIUS),
        contentPadding = PaddingValues(horizontal = if (iconOnly) 14.dp else 22.dp, vertical = ModLook.DETAIL_BUTTON_PAD_V)
    ) {
        icon()
        if (!iconOnly) {
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
