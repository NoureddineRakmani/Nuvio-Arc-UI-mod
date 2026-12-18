package com.nuvio.tv.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.screens.detail.ModHeroReserve
import androidx.compose.ui.unit.toSize
import com.nuvio.tv.core.performance.DetailEntryTrace
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Nuvio Mod: opening a title from Home, its logo and text block move from where they are on Home to
 * where they are on the title's page, instead of disappearing and reappearing (Nuvio v2 only).
 *
 * How: both screens show the same picture, so Home stays visible underneath a see-through page.
 * The move starts on the press: Home's own logo glides toward where the page's logo sat last time.
 * When the page's top block is laid out, the page's logo takes over at exactly that point and finishes
 * the move to its real place; the block under it (buttons, ratings, description) rises with it while
 * fading in. Home's texts leave with the logo from the press and fade out, as do Home's rows. If the page takes too long, the move is called off and
 * the page appears as before. The first title after the app starts has no "last time": it waits for
 * the page.
 *
 * The page's top block is stacked from the bottom, so when something under the logo appears mid-move
 * (buttons, ratings, a credit line), the logo is pushed up. The move follows the logo's live place and
 * glides such a shift out ([drift]) instead of letting the logo and block jump.
 *
 * Arc's files only carry one-line calls to this file.
 */
internal object ModHeroFlight {
    /** How long after the press the page's top block may take before the move is called off. */
    private const val WAIT_MS = 1200L
    /** How long the move lasts. */
    private const val FLIGHT_MS = 225 // Nuvio Mod: was 500, 400, 300 (2026-12-04: her faster ask). A title page is there 0.32-0.43 s after the press (logs): shorter would land first
    /** Home's texts and rows are gone by this point of the move (they leave with the logo, from the press). */
    private const val HOME_GONE_AT = 0.5f
    /** Home's lines under the title (genre, age rating...) are gone by this point, before the description glides over them. */
    private const val HOME_LINES_GONE_AT = 0.3f
    /** The page's buttons and lines appear from this point, once the description has nearly reached its place. */
    private const val PAGE_LINES_FROM = 0.8f
    /** Each of the page's lines rises into place over this, one after the other ([LATE_STAGGER_MS] apart). */
    private const val LATE_MS = 215 // Nuvio Mod: was 380, 285
    private const val LATE_STAGGER_MS = 34 // Nuvio Mod: was 60, 45
    private const val LATE_LINES = 5
    private const val LATE_TOTAL_MS = LATE_MS + LATE_STAGGER_MS * (LATE_LINES - 1)
    private val lateIn = Animatable(0f)
    /** The move's time (0..1, linear), beside [progress] (eased): what ends exactly as the move lands follows this. */
    private val glideTime = Animatable(0f)
    /** Ratings and genres opening out (time, 0..1 linear): from the moment the page's copies can be seen, over [REVEAL_MS]. */
    private val revealT = Animatable(0f)
    private const val REVEAL_MS = 255 // Nuvio Mod: was 450, 340
    /** Once the page is there, Home's texts hand over to the page's (cross-fade) over this. */
    private const val HANDOFF_MS = 145 // Nuvio Mod: was 260, 195
    /** How long a shift of the page's layout takes to be glided out. */
    private const val DRIFT_MS = 145 // Nuvio Mod: was 260, 195
    /** Home is kept on screen (under the page) for the whole move. */
    private const val HOME_HOLD_MS = (WAIT_MS + HANDOFF_MS + DRIFT_MS + 150).toInt()

    private enum class Phase { Idle, Flying, Returning }
    private var phase by mutableStateOf(Phase.Idle)
    /** A move is on screen, either way. */
    private val moving: Boolean get() = phase != Phase.Idle
    /** Nuvio Mod: an opening runs (the page's own parts only change then; on the way back the page shows as it is). */
    private val opening: Boolean get() = phase == Phase.Flying
    /** Nuvio Mod: a glide (either way) is on screen: Home is drawn under the page (ModHomeLayer). */
    val glideRunning: Boolean get() = phase != Phase.Idle
    /** The page's logo is laid out and has taken over from Home's. */
    private var pageReady by mutableStateOf(false)
    private val progress = Animatable(0f)
    private val handoff = Animatable(0f)
    /** The part of a layout shift not glided out yet: the target is the live place + this. */
    private val drift = Animatable(Offset.Zero, Offset.VectorConverter)
    private var itemId: String? = null
    private var flightId = 0
    private var job: Job? = null
    /** Animations need a frame clock: the UI dispatcher's. */
    private val scope by lazy { CoroutineScope(AndroidUiDispatcher.Main + SystemSpeed) }
    /**
     * Nuvio Mod: the glide slows down with the box's animation speed (Developer options: slow-motion checks) but never
     * speeds up: at her 0.5× it lasted 0.25 s, less than a title page takes to be built (~0.3 s), so the logo landed on
     * a guess and then jumped (Le Meilleur Pâtissier). Read at each press.
     */
    /** The box's own animation speed (Compose's transitions follow it; [SystemSpeed] never goes under 1). */
    private var rawSpeed = 1f
    private object SystemSpeed : androidx.compose.ui.MotionDurationScale {
        var factor = 1f
        override val scaleFactor: Float get() = factor
    }

    /** Home's logo as drawn (root px) and its box's corner, kept up to date while Home shows one. */
    private var homeLogo: Rect? = null
    private var homeNode: Offset? = null
    /** The flight: Home's logo when the card was pressed, and the page's logo box (live). */
    private var from: Rect? = null
    private var fromNode: Offset? = null
    private var liveSlot by mutableStateOf<Rect?>(null)
    // Nuvio Mod: a change of the page's logo slot, held back in the same frame it is laid out (the glide used to show the
    // logo at the new slot for a frame or more before [fly]'s follow added the matching drift: the title jumped).
    private var slotComp by mutableStateOf(Offset.Zero)
    // Nuvio Mod: the page's logo box rule (width, bottom padding, max height in px), learned from its layout ([modLogoBox]).
    private var boxW = 0; private var boxPad = 0; private var boxMaxH = 0
    private var pageLogoBoxOuterH: Float? = null // Nuvio Mod: the logo box's laid-out height (h - cut), from [modLogoBox]
    // Nuvio Mod: transparent bottom share of Home's logo pictures, measured off the main thread when Home shows them.
    private val homeLogoEmpty = java.util.Collections.synchronizedMap(java.util.WeakHashMap<coil3.Image, Float>())
    /** Where the page's logo box ended last time: the first aim of the next move. */
    private var lastSlot: Rect? = null
    // Nuvio Mod: a title shown as text on Home (no logo picture), and how the page writes its text title.
    private var homeTitleText: String? = null
    private var pageTitleStyle: TextStyle? = null
    private var pageTitlePadPx = 0f
    private var titleMaxW = 0
    /** The move under way is a text title's: what is learned about logo boxes is left alone. */
    private var flightIsText = false
    /** For keeping [lastSlot] on the device (so the first glide after the app starts has an aim too). */
    private var appContext: android.content.Context? = null

    /**
     * Parts shown on both screens (description, ratings row): each glides from its place on Home to its place
     * on the page, from the press; when the page is there, Home's copy cross-fades into the page's at the
     * same moving spot (the page's description wraps to its own width, its ratings row shows all ratings).
     */
    /** [belowDescription]: laid out under the page's description, so its place depends on the description's height. */
    enum class Piece(val belowDescription: Boolean) { DESCRIPTION(false), RATINGS(true), DATE(false), GENRE(false), RUNTIME(false), BADGE(true) } // Nuvio Mod: date/genre line above the description, ratings (and the age/status badge on their left) under it
    /** Learned places are kept under these names (her order: buttons, genre line, badges, description, ratings). */
    private val Piece.key get() = name + "_v4"

    private class PieceState {
        var homeCoords: LayoutCoordinates? = null
        var pageCoords: LayoutCoordinates? = null
        /** Home's copy when the card was pressed (root px), and where the move aims (the page's copy once known). */
        var from: Offset? = null
        var aim: Offset? = null
        var lastAim: Offset? = null
        /** How far below its box the page's copy draws its content (px), so both copies line up while they cross. */
        var pageInsetY = 0f
        val drift = Animatable(Offset.Zero, Offset.VectorConverter)
        var driftJob: Job? = null
        /** How much bigger the page's copy is than Home's (both copies are scaled alike as they glide). */
        var growX = 1f
        var growY = 1f
        /** Home's text and style, and the page's style, for pieces whose size is measured. */
        var homeText: String? = null
        var homeStyle: TextStyle? = null
        var pageStyle: TextStyle? = null
        /** Home's copy's width when the move started (px): the part of the page's copy shown before it opens out. */
        var homeWidth = 0f
        var homeHeight = 0f
        /** Home's whole genre list, as the page writes it (the genre piece only). */
        var homeFullText: String? = null
        /** Nuvio Mod: Home's copy at the end of the last move, for the way back. */
        var backFrom: Offset? = null
        var backHomeWidth = 0f
    }
    private val pieces = Piece.entries.associateWith { PieceState() }
    /** Home's description when the card was pressed (to know the page's description size before it opens). */
    private var homeDescription: String? = null
    /** To measure a description as the title page lays it out (captured on Home). */
    private var measurer: TextMeasurer? = null
    private var descStyle: TextStyle? = null
    private var density: Density? = null
    /**
     * Some catalogs give the page a different description first (another line long) and the final one with the
     * full details. While the page's text differs from Home's, its box keeps the height predicted from Home's
     * text (which the final one has), for at most [DESC_HOLD_MS] after the press, so the block doesn't move.
     */
    private var descHold by mutableStateOf<Float?>(null)
    private var descHoldId: String? = null
    private var descHoldText: String? = null
    private var descHoldJob: Job? = null
    private const val DESC_HOLD_MS = 1500L

    private fun clearDescHold() {
        descHoldJob?.cancel()
        descHoldJob = null
        descHold = null
        descHoldId = null
        descHoldText = null
    }

    /** The latest title page's logo box top and description box height (px), to learn the block's bottom line. */
    private var pageLogoTop: Float? = null
    private var pageDescHeight: Float? = null

    /** The page's block under the logo, before and inside its own move (to read where its parts are laid out). */
    private var pageBlockOuter: LayoutCoordinates? = null
    private var pageBlockInner: LayoutCoordinates? = null

    // ---- Home ------------------------------------------------------------------------------

    /** On Home's logo picture: remembers where it is drawn; glides until the page's logo takes over. */
    @Composable
    fun Modifier.modFlightHomeLogo(image: coil3.Image): Modifier = modFlightHomeTitle(image, null)

    /** Nuvio Mod: on Home's title shown as text (no logo picture): glides to the page's text title the same way. */
    @Composable
    fun Modifier.modFlightHomeTextTitle(text: String): Modifier = modFlightHomeTitle(null, text)

    @Composable
    private fun Modifier.modFlightHomeTitle(image: coil3.Image?, text: String?): Modifier {
        if (LocalV2Appearance.current == null) return this
        pageTitleStyle = com.nuvio.tv.ui.components.titleStyle(androidx.tv.material3.MaterialTheme.typography.displayMedium) // the page's text title (HeroSection)
        pageTitlePadPx = with(LocalDensity.current) { com.nuvio.tv.ui.theme.NuvioTheme.spacing.sm.toPx() } // and the space under it
        appContext = LocalContext.current.applicationContext
        measurer = rememberTextMeasurer()
        descStyle = androidx.tv.material3.MaterialTheme.typography.bodyMedium
        pieces.getValue(Piece.DATE).pageStyle = androidx.tv.material3.MaterialTheme.typography.labelLarge // the page's date line
        pieces.getValue(Piece.GENRE).pageStyle = androidx.tv.material3.MaterialTheme.typography.labelLarge // and its genres
        pieces.getValue(Piece.RUNTIME).pageStyle = androidx.tv.material3.MaterialTheme.typography.labelLarge // Nuvio Mod: and its duration
        density = LocalDensity.current
        run { // Nuvio Mod: Home's line colour against the page's (HeroSection MetaInfoRow: textSecondary at DETAIL_LINES)
            val h = com.nuvio.tv.ui.theme.NuvioTheme.colors.TextSecondary
            val pc = com.nuvio.tv.ui.theme.NuvioTheme.extendedColors.textSecondary
            val hb = (h.red + h.green + h.blue) / 3f
            val pb = (pc.red + pc.green + pc.blue) / 3f * com.nuvio.tv.ui.v2.components.ModLook.DETAIL_LINES
            lineDim = if (hb > 0f) (pb / hb).coerceIn(0.2f, 1f) else 1f
        }
        rowGapPx = with(LocalDensity.current) { com.nuvio.tv.ui.theme.NuvioTheme.spacing.sm.toPx() } // Nuvio Mod: the page's ratings row spacing
        DisposableEffect(Unit) { onDispose { homeLogo = null; homeNode = null } }
        return onGloballyPositioned { c ->
            val pos = c.positionInRoot()
            if (image != null) {
                if (homeLogoImage !== image && !homeLogoEmpty.containsKey(image)) scope.launch { emptyBottomOf(image)?.let { homeLogoEmpty[image] = it } } // Nuvio Mod: ready before OK
                homeLogoImage = image // Nuvio Mod: measured at the press (see [arm])
                homeTitleText = null
            } else {
                homeLogoImage = null
                homeTitleText = text
            }
            if (phase == Phase.Returning && !homeBack) homeBack = true // Nuvio Mod: Home is laid out again: the way back can start
            homeNode = pos
            homeLogo = if (image != null) fitStart(c.size.toSize(), image.width.toFloat(), image.height.toFloat())?.translate(pos)
                else Rect(pos, c.size.toSize()) // a text title: its box is the text's own size
        }.graphicsLayer {
            if (!moving) return@graphicsLayer
            if (pageReady) { alpha = 0f; return@graphicsLayer }
            val src = from ?: return@graphicsLayer
            val node = fromNode ?: return@graphicsLayer
            val r = flightRect() ?: return@graphicsLayer
            val k = r.width / src.width
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = k
            scaleY = k
            translationX = r.left - node.x - k * (src.left - node.x)
            translationY = r.top - node.y - k * (src.top - node.y)
        }
    }

    private fun homeAlpha(): Float = (1f - progress.value / HOME_GONE_AT).coerceIn(0f, 1f)

    /** On Home's rows: fade out as the move goes. */
    fun Modifier.modFlightHomeForeground(): Modifier = graphicsLayer {
        alpha = if (moving) homeAlpha() else 1f
    }

    /** Nuvio Mod: on Home's rows: they slide down off the screen as the move goes (and back up on the way back). */
    fun Modifier.modFlightHomeRows(): Modifier = graphicsLayer {
        if (moving) translationY = (1f - homeAlpha()) * size.height
    }

    /** How far Home's texts under the logo have moved with it (its bottom-left corner). */
    private fun homeTextShift(): Offset? {
        val src = from ?: return null
        val r = flightRect() ?: return null
        return Offset(r.left - src.left, r.bottom - src.bottom)
    }

    /**
     * Nuvio Mod: Home's copies stay whole under the page's while those fade in on top, and leave only once the page's
     * are nearly opaque. A plain cross-fade (one out while the other comes in) dimmed every piece at its middle.
     */
    private fun homeCover(): Float = if (!pageReady) 1f else ((1f - handoff.value) / HOME_COVER_LAST).coerceIn(0f, 1f)
    private const val HOME_COVER_LAST = 0.15f

    /** On Home's texts under the logo: leave as one piece with the logo; hand over to the page's when it's there. */
    fun Modifier.modFlightHomeText(): Modifier = graphicsLayer {
        if (!moving) return@graphicsLayer
        alpha = homeCover()
        // Nuvio Mod: faded without an offscreen layer: that layer is cut to this block's frame, and the date and genre
        // glide out of it (they vanished mid-glide).
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        val shift = homeTextShift() ?: return@graphicsLayer
        translationX = shift.x
        translationY = shift.y
    }

    /** On Home's lines under the title, except the gliding pieces: gone before the description glides over them. */
    fun Modifier.modFlightHomeLeaving(): Modifier = graphicsLayer {
        if (moving) alpha = (1f - progress.value / HOME_LINES_GONE_AT).coerceIn(0f, 1f)
    }

    /** On Home's copy of a [piece]; [movesWithLogo] when it sits inside [modFlightHomeText]; [text]: the description's. */
    fun Modifier.modFlightHomePiece(piece: Piece, movesWithLogo: Boolean, text: String? = null, style: TextStyle? = null, fullText: String? = null): Modifier {
        val st = pieces.getValue(piece)
        return onGloballyPositioned {
            st.homeCoords = it
            st.homeText = text
            st.homeFullText = fullText
            st.homeStyle = style
            if (piece == Piece.DESCRIPTION) homeDescription = text
        }.graphicsLayer {
            if (!moving) return@graphicsLayer
            // Nuvio Mod: the description's copies can't line up word for word (bigger font), so it cross-fades; the others,
            // which line up, stay whole under the page's.
            if (!movesWithLogo && pageReady) alpha = if (piece == Piece.DESCRIPTION) 1f - handoff.value else homeCover()
            if (piece == Piece.DATE || piece == Piece.RUNTIME || piece == Piece.GENRE) alpha *= 1f + (lineDim - 1f) * progress.value // Nuvio Mod: the page's look by the handover
            val start = st.from ?: return@graphicsLayer
            val pos = piecePos(st) ?: return@graphicsLayer
            val parent = if (movesWithLogo) homeTextShift() ?: Offset.Zero else Offset.Zero
            translationX = pos.x - start.x - parent.x
            translationY = pos.y - start.y - parent.y + st.pageInsetY * progress.value
            if (st.growX != 1f || st.growY != 1f) { // grows to the page's text size as it glides
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = 1f + (st.growX - 1f) * progress.value
                scaleY = 1f + (st.growY - 1f) * progress.value
            }
        }
    }

    /** Where a piece is drawn right now (root px). */
    private fun piecePos(st: PieceState): Offset? {
        val start = st.from ?: return null
        val aim = st.aim ?: return null
        val pos = lerp(start, aim + st.drift.value, progress.value)
        // Nuvio Mod: Home writes the type ("Série •") between the duration and the genres, the page doesn't. The genres
        // close that gap while the type fades ([GAP_CLOSED_AT]), then keep the page's distance from the duration (scaled
        // with it), so the line glides as one piece instead of squeezing up to the very end.
        if (st === pieces.getValue(Piece.GENRE) && moving) {
            val a = listOf(Piece.RUNTIME, Piece.DATE).map { pieces.getValue(it) }.firstOrNull { it.from != null && it.aim != null }
            if (a != null) {
                val af = a.from!!
                val aa = a.aim!!
                val ap = piecePos(a) ?: return pos
                val p = progress.value
                val sc = (1f + (a.growX - 1f) * p) / a.growX // the line's size now, against the page's
                val relPage = ((aim + st.drift.value) - (aa + a.drift.value)) * sc
                val e = FastOutSlowInEasing.transform((p / GAP_CLOSED_AT).coerceIn(0f, 1f))
                return ap + lerp(start - af, relPage, e)
            }
        }
        return pos
    }
    /**
     * Nuvio Mod: Home's rating icons are bigger than the page's. While a move runs, both copies of the ratings row draw
     * their icons at the same in-between size (Home's at the press, the page's on landing), so they match when they
     * cross-fade and the row shrinks all along the glide. Null when no move runs (each screen uses its own size).
     */
    fun ratingsIconSize(home: androidx.compose.ui.unit.Dp, page: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp? =
        if (moving && pieces.getValue(Piece.RATINGS).from != null) androidx.compose.ui.unit.lerp(home, page, progress.value.coerceIn(0f, 1f)) else null
    /** Nuvio Mod: on the page's ratings row: while its icons are bigger than the page's ([icon]), it reports the height it has at the page's size, so the block doesn't move. */
    fun Modifier.modRatingsKeepHeight(icon: androidx.compose.ui.unit.Dp?): Modifier = layout { m, c ->
        val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
        val extra = if (icon != null) (icon - RATINGS_PAGE_ICON).roundToPx().coerceAtLeast(0) else 0
        val h = (p.height - extra).coerceAtLeast(0)
        layout(p.width, h) { p.place(0, (h - p.height) / 2) }
    }
    /** Nuvio Mod: Home's rating icon size, for the page's copy. */
    val RATINGS_HOME_ICON = androidx.compose.ui.unit.Dp(24f)
    val RATINGS_PAGE_ICON = androidx.compose.ui.unit.Dp(18f)

    /** Nuvio Mod: by this point of the move the genres have closed the type's gap (the type is gone at [HOME_LINES_GONE_AT]). */
    private const val GAP_CLOSED_AT = 0.45f
    /** Nuvio Mod: how bright the page's genre line is against Home's (its colour and dimming): Home's copy dims to it as it glides. */
    private var lineDim = 1f

    /**
     * Nuvio Mod: the learned places are the last title's; along a line, where the duration, genres and ratings
     * land depends on the widths before them (date, duration, badge), which differ per title. So they are placed
     * from the line's start with Home's own words measured as the page writes them; otherwise they glided to the
     * last title's spot and then slid back as the page showed (up to 80 px).
     */
    private fun predictLineAims(ctx: android.content.Context?) {
        val m = measurer ?: return
        val d = density ?: return
        val date = pieces.getValue(Piece.DATE)
        val ps = date.pageStyle ?: return
        val gap = with(d) { androidx.compose.ui.unit.Dp(6f).toPx() } // the page line's spacing (HeroSection MetaInfoRow)
        val dot = m.measure("•", ps).size.width.toFloat()
        fun after(text: String?) = text?.takeIf { it.isNotBlank() }?.let { m.measure(it, ps).size.width + gap + dot + gap }
        val lineStart = date.aim?.takeIf { date.from != null && heldDate != null }?.x
        if (lineStart != null) {
            var x = lineStart + (after(heldDate) ?: 0f)
            val rt = pieces.getValue(Piece.RUNTIME)
            if (heldRuntime != null) { rt.aim = rt.aim?.copy(x = x); x += after(heldRuntime) ?: 0f }
            val g = pieces.getValue(Piece.GENRE)
            g.aim = g.aim?.copy(x = x)
        }
        // The ratings row: the badge first (Home's width; same text size on both screens), then a dot, then the ratings.
        val rowStart = (ctx?.let { ModHeroReserve.point(it, ROW_START_KEY) })?.x ?: return
        val badge = pieces.getValue(Piece.BADGE)
        val ratingsX = rowStart + if (badge.from != null && heldBadgeWidth > 0f) { badge.aim = badge.aim?.copy(x = rowStart); heldBadgeWidth + rowGapPx + dot + rowGapPx } else 0f // Nuvio Mod: the badge alone (Home's piece also holds its "•")
        val r = pieces.getValue(Piece.RATINGS)
        r.aim = r.aim?.copy(x = ratingsX)
    }
    private const val ROW_START_KEY = "ROW_START_v4"
    private var homeBadgeOnly: LayoutCoordinates? = null
    private var heldBadgeWidth = 0f
    /** Nuvio Mod: on Home's age/status badge itself (its piece also holds the "•" after it): its width, for [predictLineAims]. */
    fun Modifier.modFlightHomeBadgeOnly(): Modifier = onGloballyPositioned { homeBadgeOnly = it }
    /** Nuvio Mod: the page of [id] was opened from Home's big picture: its line keeps Home's date, duration and genres. */
    fun openedFromHome(id: String): Boolean = heldId == id
    private var rowGapPx = 0f

    /** Called when a Home card opens [id]'s page and Home's big picture is that title's: the move starts now. */
    fun arm(id: String) {
        val logo = homeLogo ?: run { DetailEntryTrace.mark("mod_flight_skip_no_home_logo"); return }
        val node = homeNode ?: return
        job?.cancel()
        val token = ++flightId
        appContext?.let { rawSpeed = runCatching { android.provider.Settings.Global.getFloat(it.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) }
        SystemSpeed.factor = rawSpeed.coerceAtLeast(1f)
        from = logo
        fromNode = node
        itemId = id
        pageReady = false
        val ctx = appContext
        pageDescHeight = 0f // a page without a description reports none
        val desc = pieces.getValue(Piece.DESCRIPTION).homeCoords?.takeIf { it.isAttached }?.let { homeDescription }
        heldId = id
        heldDescription = desc
        // Nuvio Mod: only from Home's copies on screen now (a copy that left keeps the last title's text: Star Academy got
        // another show's duration).
        fun shown(p: Piece) = pieces.getValue(p).homeCoords?.isAttached == true
        heldGenres = pieces.getValue(Piece.GENRE).homeFullText?.takeIf { shown(Piece.GENRE) }?.split(" • ")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
        heldDate = pieces.getValue(Piece.DATE).homeText?.takeIf { shown(Piece.DATE) && it.isNotBlank() }
        heldRuntime = pieces.getValue(Piece.RUNTIME).homeText?.takeIf { shown(Piece.RUNTIME) && it.isNotBlank() }
        pieces.getValue(Piece.BADGE).let { b -> // Home's age rating and status, if Home shows them for this title
            val shown = b.homeCoords?.isAttached == true
            heldAge = b.homeText?.takeIf { shown && it.isNotBlank() }
            heldStatus = b.homeFullText?.takeIf { shown && it.isNotBlank() }
            heldBadgeWidth = homeBadgeOnly?.takeIf { shown && it.isAttached }?.size?.width?.toFloat() ?: 0f
        }
        // The logo's transparent bottom, from Home's picture: the page knows it from its first layout
        // (measured on the page only, it came after the first layout on a title's first visit and the logo moved down).
        heldLogoEmpty = null
        homeLogoImage?.let { img -> scope.launch { emptyBottomOf(img)?.let { if (heldId == id) heldLogoEmpty = it } } }
        measureGrow()
        flightIsText = homeLogoImage == null && homeTitleText != null
        val aim = if (flightIsText) predictTextSlot(ctx, desc)
            else (lastSlot ?: ctx?.let { ModHeroReserve.logoSlot(it) })?.let { slot -> predictLogoSlot(ctx, slot, desc) }
        // Learned places of the parts under the title are kept from the logo box's top: for a text title, from where a
        // logo box of the last height would start above the same block.
        val pieceTop = if (flightIsText) aim?.let { a -> a.bottom + pageTitlePadPx - (pageLogoBoxOuterH ?: (a.height + pageTitlePadPx)) } else aim?.top
        clearDescHold()
        val held = if (ctx != null && !desc.isNullOrBlank() && ModHeroReserve.number(ctx, "bottom_line") != null) predictDescHeight(ctx, desc) else null
        if (held != null && held > 0f) {
            descHold = held
            descHoldId = id
            descHoldText = desc
            descHoldJob = scope.launch {
                kotlinx.coroutines.delay(DESC_HOLD_MS)
                descHold = null
            }
        }
        val descH = ctx?.let { predictDescHeight(it, desc) }
        for ((piece, st) in pieces) {
            st.driftJob?.cancel()
            st.driftJob = null
            st.from = st.homeCoords?.takeIf { it.isAttached }?.positionInRoot()
            st.homeWidth = st.homeCoords?.takeIf { it.isAttached }?.size?.width?.toFloat() ?: 0f
            st.homeHeight = st.homeCoords?.takeIf { it.isAttached }?.size?.height?.toFloat() ?: 0f
            // Kept as an offset from the logo box's top (parts under the description: from its bottom); the parts between have a fixed size.
            val rel = st.lastAim ?: ctx?.let { ModHeroReserve.point(it, piece.key) }
            val under = if (piece.belowDescription) descH ?: 0f else 0f
            st.aim = st.from?.let { start -> if (rel != null && pieceTop != null) Offset(rel.x, pieceTop + under + rel.y) else start }
        }
        predictLineAims(ctx)
        // No aim yet: the target is the logo's own place, so it holds still until the page is there.
        liveSlot = aim ?: logo
        phase = Phase.Flying
        DetailEntryTrace.mark("mod_flight_armed")
        job = scope.launch {
            try {
                fly(waitForPage = aim == null)
            } finally {
                if (flightId == token) reset()
            }
        }
    }

    /**
     * Nuvio Mod: a correction of where something lands is shared out over the rest of the glide, so it keeps going one
     * way and slows into the right place (it used to aim at the old place, then turn towards the new one).
     */
    private suspend fun Animatable<Offset, androidx.compose.animation.core.AnimationVector2D>.glideOut() {
        val p0 = progress.value
        val d0 = value
        if (p0 >= 0.9f || !progress.isRunning && p0 > 0f) { animateTo(Offset.Zero, tween(DRIFT_MS, easing = FastOutSlowInEasing)); return }
        snapshotFlow { progress.value }.first { p -> snapTo(if (p >= 1f) Offset.Zero else d0 * ((1f - p) / (1f - p0)).coerceIn(0f, 1f)); p >= 1f }
    }

    private suspend fun fly(waitForPage: Boolean) = coroutineScope {
        progress.snapTo(0f)
        lateIn.snapTo(0f)
        glideTime.snapTo(0f)
        revealT.snapTo(0f)
        handoff.snapTo(0f)
        drift.snapTo(Offset.Zero)
        slotComp = Offset.Zero
        for (st in pieces.values) st.drift.snapTo(Offset.Zero)
        // Each frame once the page is there: aim each piece at the page's copy; a change is glided out.
        val track = launch {
            while (true) {
                withFrameNanos { }
                if (!pageReady) continue
                for (st in pieces.values) {
                    if (st.from == null) continue
                    val live = pagePieceLayoutPos(st) ?: continue
                    val aim = st.aim
                    if (aim == null || aim == live) { st.aim = live; continue }
                    st.driftJob?.cancel()
                    st.drift.snapTo(st.drift.value + (aim - live))
                    st.aim = live
                    st.driftJob = launch { st.drift.glideOut() }
                }
            }
        }
        val follow = launch {
            var last = liveSlot?.topLeft
            snapshotFlow { liveSlot?.topLeft }.collectLatest { now ->
                val before = last
                if (now == null || before == null || now == before) { if (now != null) last = now; return@collectLatest }
                DetailEntryTrace.mark("mod_flight_shift_dy_${(now.y - before.y).toInt()}")
                // Aim where it was a moment ago, then glide to the new place. Nuvio Mod: [slotComp] already held it there
                // since the layout; it moves into the drift here (same sum, so nothing moves) and glides out.
                drift.snapTo(drift.value + (before - now))
                slotComp -= (before - now)
                last = now
                drift.glideOut()
            }
        }
        val move = launch {
            if (waitForPage) snapshotFlow { pageReady }.first { it }
            DetailEntryTrace.mark("mod_flight_start")
            launch { glideTime.animateTo(1f, tween(FLIGHT_MS, easing = androidx.compose.animation.core.LinearEasing)) }
            progress.animateTo(1f, tween(FLIGHT_MS, easing = FastOutSlowInEasing))
        }
        // The page's lines rise in one after the other once the description has nearly landed.
        val late = launch {
            snapshotFlow { progress.value >= PAGE_LINES_FROM }.first { it }
            lateIn.animateTo(1f, tween(LATE_TOTAL_MS, easing = androidx.compose.animation.core.LinearEasing))
        }
        if (withTimeoutOrNull(WAIT_MS) { snapshotFlow { pageReady }.first { it } } == null) {
            DetailEntryTrace.mark("mod_flight_timeout")
            late.cancel()
            follow.cancel()
            move.cancel()
            track.cancel()
            return@coroutineScope
        }
        DetailEntryTrace.mark("mod_flight_page_ready")
        // The page's copies can't be seen before the page is built (~0.2 s in), so the opening starts then.
        val reveal = launch { revealT.animateTo(1f, tween(REVEAL_MS, easing = androidx.compose.animation.core.LinearEasing)) }
        val hand = launch { handoff.animateTo(1f, tween(HANDOFF_MS, easing = FastOutSlowInEasing)) }
        move.join()
        hand.join()
        // A late shift finishes gliding before the page takes over.
        snapshotFlow { drift.isRunning || drift.value != Offset.Zero }.first { !it }
        for (st in pieces.values) st.driftJob?.join()
        late.join()
        reveal.join()
        follow.cancel()
        track.cancel()
        val top = liveSlot?.top?.takeIf { !flightIsText } // Nuvio Mod: places are learned from logo boxes only
        for ((piece, st) in pieces) {
            val aim = st.aim ?: continue
            if (st.from == null || top == null) continue
            val under = if (piece.belowDescription) pageDescHeight ?: 0f else 0f
            val rel = Offset(aim.x, aim.y - top - under)
            st.lastAim = rel
            appContext?.let { ModHeroReserve.savePoint(it, piece.key, rel) }
        }
        // Nuvio Mod: where the ratings row starts (the badge, or the ratings when there is none), for [predictLineAims].
        val rowStart = (pieces.getValue(Piece.BADGE).takeIf { it.from != null } ?: pieces.getValue(Piece.RATINGS).takeIf { it.from != null && pieces.getValue(Piece.BADGE).pageCoords?.isAttached != true })?.aim
        if (rowStart != null) appContext?.let { ModHeroReserve.savePoint(it, ROW_START_KEY, Offset(rowStart.x, 0f)) }
        if (!flightIsText) { // Nuvio Mod: a text title's box says nothing about the next logo's
            lastSlot = liveSlot
            val ctx = appContext
            val kept = liveSlot
            if (ctx != null && kept != null) com.nuvio.tv.ui.screens.detail.ModHeroReserve.saveLogoSlot(ctx, kept)
            learnBottomLine()
        }
        // Nuvio Mod: Home's places, for the way back (Home comes back laid out the same).
        backId = itemId
        backFrom = from
        backFromNode = fromNode
        for (st in pieces.values) { st.backFrom = st.from; st.backHomeWidth = st.homeWidth }
        DetailEntryTrace.mark("mod_flight_end")
    }

    // ---- The way back (Nuvio Mod, her try 2026-12-03) -------------------------------------------

    private var pageLogoCoords: LayoutCoordinates? = null
    private var shownPageId: String? = null
    private var backId: String? = null
    private var backFrom: Rect? = null
    private var backFromNode: Offset? = null
    /** Home's logo is laid out again after Back (the page stays on screen ~0.2 s while Home is rebuilt). */
    private var homeBack by mutableStateOf(false)

    /**
     * Back from the title page that flew in from Home, while that page is still on screen: the opening played
     * backwards. Home's logo and texts start where the page's are and glide back to their places, Home's rows slide back
     * up. Called just before the page is closed; false (nothing changes) when it can't start from the page as shown
     * (another title, the opening still running, the page scrolled down).
     */
    private const val RETURN_WAIT_MS = 1500L
    private const val RETURN_STEP_MS = 33f
    /** Nuvio Mod: the way back is quicker than the opening (her ask: "it's a back animation, it can go faster"). */
    private const val RETURN_MS = 90f // her ask: faster again (was 180, then 110)

    fun armReturn(): Boolean {
        if (phase != Phase.Idle) return false
        val id = backId ?: return false
        if (shownPageId != id) return false
        val logo = pageLogoCoords?.takeIf { it.isAttached } ?: return false
        val slot = Rect(logo.positionInRoot(), logo.size.toSize())
        if (slot.top < 0f) return false
        val homeFrom = backFrom ?: return false
        job?.cancel()
        val token = ++flightId
        for (st in pieces.values) {
            st.driftJob?.cancel()
            st.driftJob = null
            st.from = st.backFrom
            st.homeWidth = st.backHomeWidth
            st.aim = st.from?.let { pagePieceLayoutPos(st) ?: it }
        }
        from = homeFrom
        fromNode = backFromNode
        liveSlot = slot
        slotComp = Offset.Zero
        itemId = null
        pageReady = false
        homeBack = homeLogo != null // Nuvio Mod: Home kept alive (ModHomeLayer): already laid out, the way back starts now
        phase = Phase.Returning
        job = scope.launch {
            try {
                drift.snapTo(Offset.Zero)
                for (st in pieces.values) st.drift.snapTo(Offset.Zero)
                progress.snapTo(1f)
                // Home's first frame is drawn where the page's things were; the way back starts from there.
                if (withTimeoutOrNull(RETURN_WAIT_MS) { snapshotFlow { homeBack }.first { it } } == null) return@launch
                // Nuvio Mod: frame by frame, at most [RETURN_STEP_MS] per frame: Home's first frames are slow (0.34 s in a
                // log) and a timed glide was 70% done before the next frame showed.
                var t = 0f
                var last = withFrameNanos { it }
                while (t < RETURN_MS) {
                    val now = withFrameNanos { it }
                    t += ((now - last) / 1_000_000f).coerceAtMost(RETURN_STEP_MS)
                    last = now
                    progress.snapTo(1f - FastOutSlowInEasing.transform((t / RETURN_MS).coerceAtMost(1f)))
                }
            } finally {
                if (flightId == token) reset()
            }
        }
        return true
    }

    /** Home -> title page while a move runs: Home stays on screen under the page. */
    fun homeHold(fromRoute: String, toRoute: String, homeRoute: String): ExitTransition? =
        if (phase == Phase.Flying && !pageReady && fromRoute == homeRoute && toRoute.startsWith("detail/")) {
            fadeOut(animationSpec = tween(durationMillis = 1, delayMillis = HOME_HOLD_MS))
        } else null

    // ---- Title page ------------------------------------------------------------------------

    // Home's description and genres for the title that last flew in: its page shows them until its final details
    // are in (ModDetailsComplete), since the addon's first details often word them differently than Home (TMDB).
    private var heldId: String? = null
    private var heldDescription: String? = null
    private var heldGenres: List<String>? = null
    fun homeDescriptionFor(id: String): String? = heldDescription?.takeIf { id == heldId && it.isNotBlank() }
    fun homeGenresFor(id: String): List<String>? = heldGenres?.takeIf { id == heldId }
    private var heldDate: String? = null
    private var heldRuntime: String? = null
    fun homeDateFor(id: String): String? = heldDate?.takeIf { id == heldId }
    fun homeRuntimeFor(id: String): String? = heldRuntime?.takeIf { id == heldId }
    private var heldAge: String? = null
    private var heldStatus: String? = null
    /** Nuvio Mod: Home's age rating and status badge for [id] (null when Home showed none for it). */
    fun homeBadgeFor(id: String): Pair<String?, String?>? = if (id == heldId && (heldAge != null || heldStatus != null)) heldAge to heldStatus else null
    private var homeLogoImage: coil3.Image? = null
    private var heldLogoEmpty by mutableStateOf<Float?>(null)
    /** Nuvio Mod: the transparent bottom share of Home's logo picture for [id] (same picture as the page's). */
    fun homeLogoEmptyFor(id: String): Float? = heldLogoEmpty?.takeIf { id == heldId }

    /** In the title page's destination: calls the move off when this page isn't the title flying in. */
    @Composable
    fun Host(id: String?, closed: Boolean = false) {
        androidx.compose.runtime.SideEffect { shownPageId = id } // Nuvio Mod: the page the way back would start from
        // Nuvio Mod: the page was closed (Back during the opening): end its glide in this same frame, not when the
        // page finally leaves the screen after the opening's animation.
        if (closed && id != null && id == itemId) androidx.compose.runtime.SideEffect { if (id == itemId) cancel() }
        LaunchedEffect(id) {
            if (phase != Phase.Idle && (id == null || id != itemId)) cancel()
            if (descHoldId != null && id != descHoldId) clearDescHold()
        }
        DisposableEffect(id) {
            onDispose {
                if (id != null && id == itemId) cancel()
                if (id != null && id == descHoldId) clearDescHold()
                if (id == shownPageId) forgetPage() // Nuvio Mod: not if a newer page is already shown
            }
        }
    }

    /** Nuvio Mod: lets go of the closed page's places, so its screen isn't kept in memory until the next page opens. */
    private fun forgetPage() {
        pageLogoCoords = null
        pageBlockOuter = null
        pageBlockInner = null
        for (st in pieces.values) st.pageCoords = null
    }

    private fun cancel() {
        job?.cancel()
        reset()
    }

    private fun reset() {
        phase = Phase.Idle
        pageReady = false
        itemId = null
        from = null
        fromNode = null
        liveSlot = null
        slotComp = Offset.Zero
        for (st in pieces.values) {
            st.driftJob?.cancel()
            st.driftJob = null
            st.from = null
            st.aim = null
        }
    }

    /** Nuvio Mod: sets the logo slot; a move is held back in this same frame by [slotComp] (see [fly]'s follow). */
    private fun moveSlot(new: Rect) {
        val old = liveSlot
        if (old != null && old.topLeft != new.topLeft) slotComp += old.topLeft - new.topLeft
        liveSlot = new
    }

    /** Where the logo picture is drawn right now (root px): from Home's logo to the page's, live. */
    private fun flightRect(): Rect? {
        val src = from ?: return null
        val slot = liveSlot ?: return null
        val dst = fitStart(slot.size, src.width, src.height) ?: return null
        val d = drift.value + slotComp
        val target = Rect(Offset(slot.left + d.x + dst.left, slot.top + d.y + dst.top), dst.size)
        return lerp(src, target, progress.value)
    }

    /** The page's own background and picture: see-through until Home's texts and rows have faded. */
    fun pageAlpha(): Float = when (phase) {
        Phase.Idle -> 1f
        Phase.Flying -> if (pageReady && handoff.value >= 1f) 1f else 0f
        Phase.Returning -> 1f // Nuvio Mod: the page stays as it is until it is removed (0 showed a black frame)
    }

    /** The page's background colour, drawn through [pageAlpha]. */
    fun Modifier.modFlightPageBackground(color: Color): Modifier = drawBehind {
        val a = pageAlpha()
        if (a > 0f) drawRect(color, alpha = a)
    }

    /** On the box that holds the page's logo: takes over from Home's logo mid-move and lands in place. */
    fun Modifier.modFlightPageLogo(): Modifier = onGloballyPositioned { c ->
        pageLogoTop = c.positionInRoot().y
        pageLogoCoords = c // Nuvio Mod: where the way back starts
        if (phase == Phase.Flying) {
            moveSlot(Rect(c.positionInRoot(), c.size.toSize()))
            if (!pageReady) DetailEntryTrace.mark("mod_flight_first_layout")
            pageReady = true
        }
    }.graphicsLayer {
        if (!opening) return@graphicsLayer
        if (!pageReady) { alpha = 0f; return@graphicsLayer }
        val src = from ?: return@graphicsLayer
        val slot = liveSlot ?: return@graphicsLayer
        val r = flightRect() ?: return@graphicsLayer
        val dst = fitStart(size, src.width, src.height) ?: return@graphicsLayer
        if (dst.width <= 0f) return@graphicsLayer
        val k = r.width / dst.width
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = k
        scaleY = k
        translationX = r.left - slot.left - k * dst.left
        translationY = r.top - slot.top - k * dst.top
    }

    /**
     * Nuvio Mod: on the page's title shown as text: takes over from Home's text title like the logo does. Learns the
     * width the page gives it, so the next text title's place is known at the press ([predictTextSlot]).
     */
    fun Modifier.modFlightPageTextTitle(): Modifier = layout { measurable, constraints ->
        if (constraints.hasBoundedWidth && constraints.maxWidth != titleMaxW) {
            titleMaxW = constraints.maxWidth
            appContext?.let { ModHeroReserve.saveNumber(it, "title_maxw", constraints.maxWidth.toFloat()) }
        }
        val p = measurable.measure(constraints)
        layout(p.width, p.height) { p.place(0, 0) }
    }.modFlightPageLogo()

    /**
     * Nuvio Mod: where the page's text title will be: the block under it ends on the learned bottom line, the description
     * box is measured from Home's text, and the title is measured as the page writes it (style, width, 2 lines).
     */
    private fun predictTextSlot(ctx: android.content.Context?, desc: String?): Rect? {
        if (ctx == null) return null
        val text = homeTitleText ?: return null
        val m = measurer ?: return null
        val style = pageTitleStyle ?: return null
        val maxW = titleMaxW.takeIf { it > 0 } ?: ModHeroReserve.number(ctx, "title_maxw")?.toInt() ?: return null
        val left = (lastSlot ?: ModHeroReserve.logoSlot(ctx))?.left ?: return null
        val v3 = ModHeroReserve.number(ctx, "bottom_line_v3") ?: return null
        val d = predictDescHeight(ctx, desc) ?: return null
        val size = m.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(maxWidth = maxW)).size
        val bottom = v3 - d - pageTitlePadPx
        return Rect(Offset(left, bottom - size.height), Size(size.width.toFloat(), size.height.toFloat()))
    }

    /** How far the page's block under the logo is moved with the logo (its bottom-left corner). */
    private fun pageBlockShift(): Offset? {
        val src = from ?: return null
        val slot = liveSlot ?: return null
        val r = flightRect() ?: return null
        val dst = fitStart(slot.size, src.width, src.height) ?: return null
        return Offset(r.left - (slot.left + dst.left), r.bottom - (slot.top + dst.bottom))
    }

    /** On the block under the page's logo: moves with the logo's bottom-left corner while Home's texts hand over. */
    fun Modifier.modFlightPageBlock(): Modifier = onGloballyPositioned { pageBlockOuter = it }.graphicsLayer {
        if (!opening) return@graphicsLayer
        alpha = if (pageReady) handoff.value else 0f
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha // Nuvio Mod: no layer cut to the block's frame (the pieces glide in from outside it)
        val shift = pageBlockShift() ?: return@graphicsLayer
        translationX = shift.x
        translationY = shift.y
    }.onGloballyPositioned { pageBlockInner = it }

    /** On the page's buttons and lines (not the gliding pieces): they appear as the description lands, not under it. */
    fun Modifier.modFlightPageLate(order: Int = 0, fromAbove: Boolean = false): Modifier = graphicsLayer {
        if (!opening) return@graphicsLayer
        val t = lateT(order)
        alpha = t
        translationY = (1f - t) * LATE_RISE.toPx() * (if (fromAbove) -1f else 1f) // Nuvio Mod: [fromAbove] comes down instead
    }

    /** With [modFlightPageLate] of the same [order]: the line also opens from left to right as it moves in (diagonal entrance). */
    fun Modifier.modFlightPageWipe(order: Int): Modifier = drawWithContent {
        if (!opening) { drawContent(); return@drawWithContent }
        clipRect(right = size.width * lateT(order)) { this@drawWithContent.drawContent() }
    }

    /** How far the [order]th late line is into its entrance (0..1, eased). */
    private fun lateT(order: Int): Float {
        val ms = lateIn.value * LATE_TOTAL_MS - order.coerceIn(0, LATE_LINES - 1) * LATE_STAGGER_MS
        return FastOutSlowInEasing.transform((ms / LATE_MS).coerceIn(0f, 1f))
    }

    /**
     * On the page's copy of a [piece] that shows more than Home's (all ratings, all genres): only the part Home
     * showed is visible while it glides; the rest then opens out from left to right, as if from behind a window.
     */
    fun Modifier.modFlightPageReveal(piece: Piece, order: Int, duringGlide: Boolean = false, fromMiddle: Boolean = false, ms: Int = REVEAL_MS): Modifier = drawWithContent {
        val st = pieces.getValue(piece)
        if (!opening || st.from == null || st.homeWidth <= 0f) { drawContent(); return@drawWithContent }
        val iconShrink = if (piece == Piece.RATINGS) ((RATINGS_HOME_ICON - (ratingsIconSize(RATINGS_HOME_ICON, RATINGS_PAGE_ICON) ?: RATINGS_HOME_ICON)).toPx() * 0.75f * 3f) else 0f // Nuvio Mod
        val start = (st.homeWidth * st.growX - iconShrink).coerceIn(0f, size.width)
        // [duringGlide]: opens while it glides, from when the page shows, over [ms] (at most [REVEAL_MS]); otherwise after, in its turn.
        val t = if (duringGlide) FastOutSlowInEasing.transform((revealT.value * REVEAL_MS / ms.coerceIn(1, REVEAL_MS)).coerceIn(0f, 1f)) else lateT(order)
        val hidden = size.width - start
        if (!fromMiddle) {
            clipRect(right = start + hidden * t) { this@drawWithContent.drawContent() }
        } else {
            // [fromMiddle]: the hidden part opens from its middle outwards.
            val mid = start + hidden / 2f
            val half = hidden / 2f * t
            clipRect(right = start) { this@drawWithContent.drawContent() }
            if (half > 0f) clipRect(left = mid - half, right = mid + half) { this@drawWithContent.drawContent() }
        }
    }



    /** How far below its place a late line starts its rise. */
    val LATE_RISE = 10.dp

    /** Where the page's copy of a piece is laid out (root px), leaving out the block's own move. */
    private fun pagePieceLayoutPos(st: PieceState): Offset? {
        val outer = pageBlockOuter?.takeIf { it.isAttached } ?: return null
        val inner = pageBlockInner?.takeIf { it.isAttached } ?: return null
        val c = st.pageCoords?.takeIf { it.isAttached } ?: return null
        return outer.positionInRoot() + inner.localPositionOf(c, Offset.Zero)
    }

    /**
     * On the page's copy of a [piece] (inside [modFlightPageBlock]): starts on Home's copy and glides to its place.
     * [contentInsetY]: how far below this box its content is drawn (Home's copy has none).
     */
    fun Modifier.modFlightPagePiece(piece: Piece, contentInsetY: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f)): Modifier {
        val st = pieces.getValue(piece)
        return onGloballyPositioned { st.pageCoords = it }.graphicsLayer {
            st.pageInsetY = contentInsetY.toPx()
            // Nuvio Mod: Home's ratings are centred in a taller box than the page's: their numbers were 3 dp apart (seen doubled).
            if (piece == Piece.RATINGS && st.homeHeight > 0f) st.pageInsetY = ((st.pageCoords?.size?.height ?: 0).toFloat() - st.homeHeight) / 2f
            if (!opening || !pageReady) return@graphicsLayer
            if (st.from == null) return@graphicsLayer // Home didn't show it: it comes in with the block
            val live = pagePieceLayoutPos(st) ?: return@graphicsLayer
            val pos = piecePos(st) ?: return@graphicsLayer
            val parent = pageBlockShift() ?: Offset.Zero
            translationX = pos.x - live.x - parent.x
            translationY = pos.y - live.y - parent.y - st.pageInsetY * (1f - progress.value)
            if (st.growX != 1f || st.growY != 1f) { // starts at Home's text size and grows with Home's copy
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = (1f + (st.growX - 1f) * progress.value) / st.growX
                scaleY = (1f + (st.growY - 1f) * progress.value) / st.growY
            }
        }
    }

    /**
     * How much bigger the page's description is than Home's (across: its longest line; down: its line height).
     * Both copies have the same lines, so scaled alike they cover each other while they cross-fade.
     */
    private fun measureGrow() {
        for (st in pieces.values) { st.growX = 1f; st.growY = 1f }
        measureDescGrow(pieces.getValue(Piece.DESCRIPTION).homeCoords?.takeIf { it.isAttached }?.let { homeDescription })
        // One-line pieces: their text in Home's style against the page's.
        val m = measurer ?: return
        for (piece in listOf(Piece.DATE, Piece.GENRE, Piece.RUNTIME)) {
            val st = pieces.getValue(piece)
            val text = st.homeText?.takeIf { it.isNotBlank() } ?: continue
            val hs = st.homeStyle ?: continue
            val ps = st.pageStyle ?: continue
            val h = m.measure(text, hs).size
            val p = m.measure(text, ps).size
            if (h.width <= 0 || h.height <= 0) continue
            st.growX = (p.width.toFloat() / h.width).coerceIn(0.5f, 2f)
            st.growY = (p.height.toFloat() / h.height).coerceIn(0.5f, 2f)
        }
    }

    private fun measureDescGrow(text: String?) {
        val st = pieces.getValue(Piece.DESCRIPTION)
        if (text.isNullOrBlank()) return
        val m = measurer ?: return
        val page = descStyle ?: return
        val home = homeDescStyle ?: return
        val shaped = homeShaped(text) ?: return
        val h = m.measure(shaped, home)
        val p = m.measure(shaped, page)
        if (h.size.width <= 0 || h.lineCount == 0 || p.lineCount != h.lineCount) return
        st.growX = (p.size.width.toFloat() / h.size.width).coerceIn(0.5f, 2f)
        st.growY = ((p.size.height.toFloat() / p.lineCount) / (h.size.height.toFloat() / h.lineCount)).coerceIn(0.5f, 2f)
    }

    // ---- The page's description size, known before the page opens ------------------------------

    /**
     * The block under the page's logo is stacked from the bottom and only the description changes its height,
     * so the logo box's top = a bottom line (learned) - the description box's height (measured from Home's text
     * as the page lays it out: same style, width and line limit; a cut-off one is narrower and adds its frame).
     */
    private fun learnLogoBox(w: Int, pad: Int, maxH: Int) {
        boxW = w; boxPad = pad; boxMaxH = maxH
        val ctx = appContext ?: return
        ModHeroReserve.saveNumber(ctx, "logo_box_w", w.toFloat())
        ModHeroReserve.saveNumber(ctx, "logo_box_pad", pad.toFloat())
        ModHeroReserve.saveNumber(ctx, "logo_box_maxh", maxH.toFloat())
    }

    /**
     * Nuvio Mod: the new title's logo box height, from Home's logo picture (same picture as the page's), by the page's
     * rule in [modLogoBox]. The old prediction kept the previous title's logo height (off by up to 52 px, measured).
     */
    /** Nuvio Mod: (laid-out box height h - cut, logo area height h - padding) in px, as [modLogoBox] will make them. */
    private fun predictLogoBoxHeight(ctx: android.content.Context): Pair<Float, Float>? {
        val img = homeLogoImage ?: return null
        if (img.width <= 0 || img.height <= 0) return null
        val w = boxW.takeIf { it > 0 } ?: ModHeroReserve.number(ctx, "logo_box_w")?.toInt() ?: return null
        val pad = if (boxW > 0) boxPad else ModHeroReserve.number(ctx, "logo_box_pad")?.toInt() ?: return null
        val maxH = boxMaxH.takeIf { it > 0 } ?: ModHeroReserve.number(ctx, "logo_box_maxh")?.toInt() ?: return null
        val aspect = img.width.toFloat() / img.height
        val h = minOf(maxH, (w / aspect).toInt() + pad)
        val empty = homeLogoEmpty[img] ?: 0f
        return (h - ((h - pad) * empty.coerceIn(0f, 0.6f)).toInt()).toFloat() to (h - pad).toFloat()
    }

    private fun predictLogoSlot(ctx: android.content.Context?, slot: Rect, text: String?): Rect {
        if (ctx == null) return slot
        val v3 = ModHeroReserve.number(ctx, "bottom_line_v3")
        val lb = predictLogoBoxHeight(ctx)
        if (v3 != null && lb != null) {
            val desc = predictDescHeight(ctx, text)
            if (desc != null) {
                // Position from the box's laid-out height; size = the logo's own area inside it (box minus its bottom
                // padding), which is what the page's logo node measures (a too tall guess made the title shrink on arrival).
                val top = v3 - desc - lb.first
                DetailEntryTrace.mark("mod_flight_predicted_dy_${(top - slot.top).toInt()}")
                return Rect(Offset(slot.left, top), androidx.compose.ui.geometry.Size(slot.width, lb.second))
            }
        }
        val bottom = ModHeroReserve.number(ctx, "bottom_line") ?: return slot
        val box = predictDescHeight(ctx, text) ?: return slot
        val top = bottom - box
        DetailEntryTrace.mark("mod_flight_predicted_dy_${(top - slot.top).toInt()}")
        return Rect(Offset(slot.left, top), slot.size)
    }

    private fun predictDescHeight(ctx: android.content.Context, text: String?): Float? {
        if (text.isNullOrBlank()) return 0f
        val width = ModHeroReserve.number(ctx, "desc_width")?.toInt() ?: return null
        val lines = ModHeroReserve.number(ctx, "desc_lines")?.toInt() ?: return null
        val (h, cut) = measureDescription(text, width, lines) ?: return null
        val extra = ModHeroReserve.number(ctx, "desc_extra_$cut") ?: return null
        return h + extra
    }

    /** The description's text height (px) in a box [width] wide (a cut-off text is 24 dp narrower), and whether it is cut off. */
    private fun measureDescription(text: String, width: Int, lines: Int): Pair<Float, Boolean>? {
        val m = measurer ?: return null
        val style = descStyle ?: return null
        val d = density ?: return null
        // Shaped like Home's, the page's lines are set by the text itself and the box fits the longest one.
        val shaped = homeShaped(text)
        if (shaped != null) return m.measure(shaped, style, TextOverflow.Ellipsis, maxLines = lines).let { it.size.height.toFloat() to it.hasVisualOverflow }
        // Same rule as Arc's SynopsisDescription: cut off or not is decided at the framed width; a text that fits is drawn at the full one.
        fun at(w: Int) = m.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = w.coerceAtLeast(1)))
        val framed = at(width - with(d) { DESC_FRAME.roundToPx() })
        return if (framed.hasVisualOverflow) framed.size.height.toFloat() to true else at(width).size.height.toFloat() to false
    }

    /** What the page's description box adds around its text, left and right (the frame of a cut-off one). */
    val DESC_FRAME = 24.dp

    /** Home's description style and the width it wraps at (px), as Home lays it out. */
    private var homeDescStyle: TextStyle? = null
    private var homeDescMaxWidth = 0
    private val shapedCache = object : java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 24
    }

    /** On Home's description: remembers its style and the width it wraps at. */
    fun Modifier.modFlightHomeDescShape(style: TextStyle): Modifier = layout { measurable, constraints ->
        if (homeDescStyle != style || (constraints.hasBoundedWidth && constraints.maxWidth != homeDescMaxWidth)) shapedCache.clear()
        homeDescStyle = style
        if (constraints.hasBoundedWidth) homeDescMaxWidth = constraints.maxWidth
        val p = measurable.measure(constraints)
        layout(p.width, p.height) { p.place(0, 0) }
    }

    /**
     * [text] broken into lines at the very words Home breaks it (Home's text is smaller, and letters don't scale
     * evenly between sizes, so a scaled width alone can't match), or null before Home has shown a description.
     */
    fun homeShaped(text: String): String? {
        shapedCache[text]?.let { return it }
        val m = measurer ?: return null
        val style = homeDescStyle ?: return null
        val w = homeDescMaxWidth.takeIf { it > 0 } ?: return null
        val r = m.measure(text, style, constraints = Constraints(maxWidth = w))
        val shaped = (0 until r.lineCount).joinToString("\n") { text.substring(r.getLineStart(it), r.getLineEnd(it, visibleEnd = true)).trimEnd() }
        shapedCache[text] = shaped
        return shaped
    }

    /** The page's description box width for [shaped] text: its longest line plus the frame. */
    @Composable
    fun pageDescBoxWidth(shaped: String): androidx.compose.ui.unit.Dp {
        val m = androidx.compose.ui.text.rememberTextMeasurer()
        val style = androidx.tv.material3.MaterialTheme.typography.bodyMedium
        val px = remember(shaped, style) { m.measure(shaped, style).size.width }
        return with(LocalDensity.current) { px.toDp() } + 2.dp + DESC_FRAME // 2 dp: rounding room, so no line wraps again
    }

    /** On the page's description box: learns its width, line limit and what the box adds around the text. */
    @Composable
    fun Modifier.modFlightDescBox(text: String, lines: Int, cut: Boolean): Modifier {
        val ctx = LocalContext.current.applicationContext
        val density = LocalDensity.current
        val hold = descHold
        val holding = hold != null && text.trim() != descHoldText?.trim()
        if (holding) androidx.compose.runtime.LaunchedEffect(Unit) { DetailEntryTrace.mark("mod_flight_desc_held") }
        return onSizeChanged { size ->
            pageDescHeight = size.height.toFloat()
            if (holding) return@onSizeChanged // a held box teaches nothing
            ModHeroReserve.saveNumber(ctx, "desc_width", size.width.toFloat())
            ModHeroReserve.saveNumber(ctx, "desc_lines", lines.toFloat())
            val (h, c) = measureDescription(text, size.width, lines) ?: return@onSizeChanged
            if (c == cut) ModHeroReserve.saveNumber(ctx, "desc_extra_$c", size.height - h)
        }.then(if (holding && hold != null) Modifier.height(with(density) { hold.toDp() }) else Modifier)
    }

    /** Logo box top + description box height = the block's bottom line (same for every title); learned when a glide ends. */
    private fun learnBottomLine() {
        val ctx = appContext ?: return
        val top = pageLogoTop ?: return
        val h = pageDescHeight ?: return
        ModHeroReserve.saveNumber(ctx, "bottom_line", top + h)
        pageLogoBoxOuterH?.let { ModHeroReserve.saveNumber(ctx, "bottom_line_v3", top + it + h) } // Nuvio Mod: without the logo box's own height
    }

    /** Where a picture of [w] x [h] is drawn in a box of [box] with "fit, centred vertically, at the start". */
    /** Details title logo: the box takes the logo's own shape (width = [widthFraction] of the space, height at most
     *  [maxHeight] incl. [bottomPad]), so a wide logo leaves no empty band under it. Unknown shape: the full height. */
    fun Modifier.modLogoBox(aspect: Float?, maxHeight: androidx.compose.ui.unit.Dp, widthFraction: Float, bottomPad: androidx.compose.ui.unit.Dp, emptyBottom: Float = 0f): Modifier =
        layout { measurable, constraints ->
            val w = (constraints.maxWidth * widthFraction).toInt()
            val pad = bottomPad.roundToPx()
            val maxH = maxHeight.roundToPx()
            if (w != boxW || pad != boxPad || maxH != boxMaxH) learnLogoBox(w, pad, maxH)
            val known = aspect != null && aspect > 0f
            val h = if (known) minOf(maxH, (w / aspect!!).toInt() + pad) else maxH
            val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
            // The picture fills the box's height (it has the logo's shape, or is limited by height), so its
            // transparent bottom rows are this tall on screen: the line below moves up over them.
            val cut = if (known) ((h - pad) * emptyBottom.coerceIn(0f, 0.6f)).toInt() else 0
            pageLogoBoxOuterH = (h - cut).toFloat()
            layout(w, h - cut) { p.place(0, 0) }
        }

    private val logoEmptyBottom = java.util.concurrent.ConcurrentHashMap<String, Float>()
    fun knownLogoEmptyBottom(url: String?): Float? = url?.let { logoEmptyBottom[it] } // Nuvio Mod: null = not measured yet
    /** Share of the logo picture's height that is fully transparent at its bottom (measured once per logo). */
    suspend fun measureLogoEmptyBottom(url: String, image: coil3.Image?): Float? {
        logoEmptyBottom[url]?.let { return it }
        return emptyBottomOf(image ?: return null)?.also { logoEmptyBottom[url] = it }
    }

    private suspend fun emptyBottomOf(image: coil3.Image): Float? {
        val bmp = (image as? coil3.BitmapImage)?.bitmap ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val b = if (bmp.config == android.graphics.Bitmap.Config.HARDWARE) bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return@withContext null else bmp
            val w = b.width; val h = b.height
            if (w <= 0 || h <= 0) return@withContext null
            val row = IntArray(w)
            var empty = 0
            for (y in h - 1 downTo 0) {
                b.getPixels(row, 0, w, 0, y, w, 1)
                if (row.any { (it ushr 24) > 24 }) break
                empty++
            }
            if (b !== bmp) b.recycle()
            empty.toFloat() / h
        }
    }


    private fun fitStart(box: Size, w: Float, h: Float): Rect? {
        if (w <= 0f || h <= 0f || box.width <= 0f || box.height <= 0f) return null
        val scale = minOf(box.width / w, box.height / h)
        val dw = w * scale
        val dh = h * scale
        return Rect(Offset(0f, (box.height - dh) / 2f), Size(dw, dh))
    }
}
