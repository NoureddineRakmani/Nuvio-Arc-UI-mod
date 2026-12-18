package com.nuvio.tv.ui.navigation

import androidx.navigation.NavController
import androidx.navigation.compose.LocalOwnersProvider // Nuvio Mod: ModHomeLayer
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.navigation.compose.currentBackStackEntryAsState
import com.nuvio.tv.core.performance.DetailEntryTrace
import com.nuvio.tv.ui.screens.calendar.openCalendarWatchTarget
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HeroBackdropState
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.ui.screens.home.ModDetailSeed
import com.nuvio.tv.ui.screens.home.ModHeroFlight
import com.nuvio.tv.ui.screens.home.ModStreamSeed
import com.nuvio.tv.ui.screens.home.modOpenComingUp
import com.nuvio.tv.ui.screens.home.modShownHeroFor
import com.nuvio.tv.ui.components.canStream

/*
 * Nuvio Mod: what the mod adds to the way Home opens other pages. Kept here, out of NuvioNavHost.kt,
 * so Arc's own navigation file only carries one-line calls to these.
 */

/**
 * Nuvio Mod: if Home's big picture is this title's, hand it to the details page (the decoded picture
 * itself, so the page never opens on a dark screen). Returns the picture's address, for the page to
 * know its backdrop at once.
 */
internal fun modOfferHeroToDetail(itemId: String, itemType: String): String? {
    val hero = modShownHeroFor(itemId)
    ModDetailSeed.offer(itemId, itemType, hero?.second)
    if (hero != null) ModHeroFlight.arm(itemId) // the logo and text block glide to their place on the page
    else com.nuvio.tv.core.performance.DetailEntryTrace.mark("mod_flight_skip_hero_not_this_title")
    return hero?.first
}

/** Nuvio Mod: Home's way into a details page (as in NuvioNavHost), opened on one episode. */
private fun NavController.modOpenDetailOnEpisode(itemId: String, itemType: String, season: Int?, episode: Int?) {
    DetailEntryTrace.begin()
    val heroArtwork = HeroBackdropState.consumeArtworkForTitle(itemId, itemType)
    val modHeroUrl = modOfferHeroToDetail(itemId, itemType)
    navigate(
        Screen.Detail.createRoute(
            itemId = itemId,
            itemType = itemType,
            addonBaseUrl = "",
            heroBackdropUrl = modHeroUrl ?: heroArtwork?.backdropUrl, // Nuvio Mod: the picture Home shows first (the card's stored one can be another)
            heroLogoUrl = heroArtwork?.logoUrl,
            returnFocusSeason = season,
            returnFocusEpisode = episode
        )
    )
}

/**
 * Nuvio Mod: a Home "Coming up" card carries no episode id. Look the episode up and open its streams
 * (out or not by its air date: premium sources can have episodes early); if no episode id is found,
 * open the show's page on that episode. Returns false for any other card, which Arc then handles.
 * Trace marks: mod_comingup_S<s>E<e>_out_<bool>, then mod_comingup_streams / mod_comingup_no_episode_id.
 */
internal fun NavController.modOpenComingUpCard(item: ContinueWatchingItem, homeViewModel: HomeViewModel): Boolean {
    val info = (item as? ContinueWatchingItem.NextUp)?.info?.takeIf { it.comingUpKey != null && it.videoId.isBlank() }
        ?: return false
    DetailEntryTrace.begin()
    DetailEntryTrace.mark("mod_comingup_S${info.season}E${info.episode}_out_${info.hasAired}")
    val series = info.contentType.equals("series", ignoreCase = true)
    homeViewModel.modOpenComingUp(info) { target ->
        if (currentDestination?.route != Screen.Home.route) return@modOpenComingUp
        if (target?.videoId != null) {
            DetailEntryTrace.mark("mod_comingup_streams")
            ModStreamSeed.offerFromHome(target.contentId)
            openCalendarWatchTarget(target)
        } else {
            DetailEntryTrace.mark("mod_comingup_no_episode_id")
            modOpenDetailOnEpisode(
                info.contentId, info.contentType,
                season = info.season.takeIf { series && it > 0 },
                episode = info.episode.takeIf { series && info.season > 0 }
            )
        }
    }
    return true
}

/**
 * Nuvio Mod: true when Back closed this page before its first frame. The navigation library only builds a
 * new page on the frame after it is opened, and still builds it then even if it was closed meanwhile
 * (~100 ms of work, measured): a Back right after OK waited for a page nobody would see. Home is still
 * on screen under the opening page, so drawing nothing here shows Home at once. Decided once, on the
 * page's first composition; a page that was built keeps its normal life.
 */
@androidx.compose.runtime.Composable
internal fun modPageClosedBeforeBuilt(navController: NavController, entry: androidx.navigation.NavBackStackEntry): Boolean =
    androidx.compose.runtime.remember(entry) { navController.currentBackStack.value.none { it.id == entry.id } }

/**
 * Nuvio Mod: Arc's Scout host, with its read of the current page in a scope of its own. In NuvioNavHost the read
 * sat next to the NavHost, so every page change ran the code that declares all pages again; the NavHost builds its
 * page list anew when that code runs (remember(route, startDestination, builder) in navigation-compose 2.8.8),
 * which made every page on screen (Home, the details page) compose again. Same Scout behaviour.
 */
@androidx.compose.runtime.Composable
internal fun ModScoutAskHost(navController: androidx.navigation.NavHostController) {
    val entry = navController.currentBackStackEntryAsState().value
    com.nuvio.tv.ui.scout.ScoutAskHost(
        isPlayerShowing = entry?.destination?.route?.startsWith("player/") == true
    )
}

/**
 * Nuvio Mod: whether Home is on screen right now (composed). While a page opens from Home, Home is kept under it
 * for the glide; a page closed in that time can stop drawing at once since Home is right there. After a normal
 * Back Home is rebuilt a frame later, so the closing page keeps drawing until then (no empty frame).
 */
internal object ModHomePresence {
    @Volatile var composed = false
        private set

    /**
     * Set by Home's rows: puts focus on Home's current card through its own row (the row's entry picks the card).
     * Arc's shared content focus target is attached twice (the page area and Home's rows), so asking it lands a
     * second time on the row's first card.
     */
    @Volatile var focusCurrentCard: (() -> Unit)? = null

    @androidx.compose.runtime.Composable
    fun Mark() {
        androidx.compose.runtime.DisposableEffect(Unit) {
            composed = true
            onDispose { composed = false }
        }
    }
}

/**
 * Nuvio Mod: a page closed while Home is still under it (Back during the opening) hands focus straight to Home's
 * current card. Otherwise focus stays in the closed page, unseen, until it is removed (~1 s), then falls on the
 * top menu (traced: the redirect from there landed on the row's first card).
 */
@androidx.compose.runtime.Composable
internal fun ModFocusHomeWhenClosed(closed: Boolean) {
    androidx.compose.runtime.LaunchedEffect(closed) {
        if (closed && ModHomePresence.composed) ModHomePresence.focusCurrentCard?.invoke()
    }
}

/**
 * Nuvio Mod: true once [entry] is no longer in the navigation (its page was closed). A page closed during its
 * opening stayed on screen until the opening's animation ended (Home is held under it for the glide, and
 * Compose's SeekableTransitionState runs an interrupted animation to its end): up to ~1 s with nothing
 * happening, so a second Back landed on Home. The page uses this to stop drawing and to end its glide at once.
 */
@androidx.compose.runtime.Composable
internal fun modPageClosed(navController: NavController, entry: androidx.navigation.NavBackStackEntry?): Boolean {
    if (entry == null) return false
    val stack = navController.currentBackStack.collectAsState()
    return androidx.compose.runtime.remember(entry) {
        androidx.compose.runtime.derivedStateOf { stack.value.none { it.id == entry.id } }
    }.value
}

/**
 * Nuvio Mod: Back on the details page opened from Home acts when pressed, not when released.
 * Only for the plain page (no streams/trailer/comment open: those keep Arc's Back). The rest of the
 * press (repeats while held, and the release) is swallowed, so it can't reach Home (where a long
 * Back opens the menu). Checked in MainActivity.
 */
internal object ModBackOnPress {
    /**
     * Set by MainActivity. The navigation is read at the press itself: MainActivity and the top menu only learn of a
     * new page on the next frame (0.1-0.3 s while a page opens), and a Back in that gap went to Home's own Back.
     */
    @Volatile var nav: NavController? = null
    // Set by the details page: whether something is open over it that Back would close first, and which page it is.
    @Volatile private var idleOwner: Any? = null
    @Volatile private var idle = false
    @Volatile private var swallowing = false

    fun page(owner: Any?, isIdle: Boolean) { idleOwner = owner; idle = isIdle }

    /** True when [event] is handled here: MainActivity drops it. */
    fun handle(event: android.view.KeyEvent): Boolean {
        if (event.keyCode != android.view.KeyEvent.KEYCODE_BACK) return false
        val freshDown = event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (swallowing && !freshDown) {
            if (event.action == android.view.KeyEvent.ACTION_UP) swallowing = false
            return true
        }
        swallowing = false // a new press: a lost release (window change) must not eat it
        if (!freshDown) return false
        val nav = nav ?: return false
        val top = nav.currentBackStackEntry ?: return false
        if (top.destination.route?.startsWith("detail/") != true) return false
        if (nav.previousBackStackEntry?.destination?.route != Screen.Home.route) return false
        // A page not built yet has nothing open over it.
        if (idleOwner === top && !idle) return false
        swallowing = true
        com.nuvio.tv.ui.screens.home.ModHeroFlight.armReturn() // Nuvio Mod: the opening played backwards
        nav.popBackStack() // what the page's own Back does here (Home is right under it)
        return true
    }
}

/**
 * Nuvio Mod: Home cards open on OK going down, not on its release (saves the time the button is held).
 * The rest of that press (repeats while held, and the release) is swallowed, so it can't also press
 * whatever has focus on the page that just opened (e.g. a long press on Play). Checked in MainActivity.
 */
internal object ModOpenOnPress {
    @Volatile private var swallowing = false

    fun opened() { swallowing = true }

    /** True when [event] belongs to the press that opened a page: MainActivity drops it. */
    fun swallow(event: android.view.KeyEvent): Boolean {
        if (!swallowing) return false
        val code = event.keyCode
        if (code != android.view.KeyEvent.KEYCODE_DPAD_CENTER && code != android.view.KeyEvent.KEYCODE_ENTER &&
            code != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) return false
        if (event.action == android.view.KeyEvent.ACTION_UP) swallowing = false
        return true
    }
}

/**
 * Nuvio Mod: Home kept alive under a title page opened from it. Home's destination hands its content to [Host], which
 * draws it behind navigation with Home's own entry (same view model, lifecycle, saved state), so the page opens over a
 * Home that stays built and Back finds it ready: it used to be rebuilt on Back, one ~0.25 s frame (log) during which
 * the way-back glide stood still. Under any other page (Settings, Search, Library, Calendar… her ask 2026-12-10: leaving
 * them showed a black frame while Home was rebuilt) Home fades out as navigation's own fade did and stays built, not drawn;
 * only the player lets it go (its memory goes to playback).
 * While a page covers it, Home is not drawn (except under a glide) and can't take focus; its lifecycle is the entry's
 * (CREATED under a page), so its trailer and work pause as before.
 */
internal object ModHomeLayer {
    private class Registered(val entry: androidx.navigation.NavBackStackEntry, val content: androidx.compose.runtime.State<@androidx.compose.runtime.Composable () -> Unit>)
    private var registered by androidx.compose.runtime.mutableStateOf<Registered?>(null)
    private const val FADE_MS = 180

    /** In Home's destination, instead of drawing Home there. */
    @androidx.compose.runtime.Composable
    fun Slot(entry: androidx.navigation.NavBackStackEntry, content: @androidx.compose.runtime.Composable () -> Unit) {
        val latest = androidx.compose.runtime.rememberUpdatedState(content)
        androidx.compose.runtime.remember(entry) { registered = Registered(entry, latest); 0 }
    }

    /** Behind navigation (composed before it). [inset]: the root routes' start padding (rootComposable). */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    fun Host(nav: androidx.navigation.NavHostController, inset: androidx.compose.ui.unit.Dp) {
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val reg = registered ?: return
        val life by reg.entry.lifecycle.currentStateAsState()
        if (life == androidx.lifecycle.Lifecycle.State.DESTROYED) return
        val top = nav.currentBackStackEntryAsState().value
        val onTop = top === reg.entry
        val underPage = top?.destination?.route?.startsWith("detail/") == true && nav.previousBackStackEntry === reg.entry
        // Another page than a title, right over Home: Home fades out as navigation's own fade did (deeper pages: hidden).
        val fade = androidx.compose.animation.core.animateFloatAsState(if (onTop || underPage) 1f else 0f,
            androidx.compose.animation.core.tween(if (onTop || underPage) 0 else FADE_MS), label = "modHomeLayer")
        val onPlayer = top?.destination?.route?.startsWith("player/") == true
        // Back from the player to a page: Home is rebuilt (hidden) once that page is up and calm and the player's release
        // has run, not while the page is built (one ~0.6 s frame, trace 2026-12-11). Going to Home builds it at once.
        var afterPlayer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(onPlayer, onTop) {
            if (onPlayer) afterPlayer = true
            else if (afterPlayer && !onTop) {
                kotlinx.coroutines.suspendCancellableCoroutine<Unit> { done ->
                    com.nuvio.tv.core.player.PlayerExitSlot.shared.afterRelease {
                        com.nuvio.tv.core.player.ModExitRelease.whenCalm { if (done.isActive) done.resumeWith(Result.success(Unit)) }
                    }
                }
                afterPlayer = false
            } else afterPlayer = false
        }
        val kept = onTop || (!onPlayer && !afterPlayer) // Nuvio Mod: kept under every page but the player
        if (!kept && ((afterPlayer && !onPlayer) || fade.value <= 0f)) return // opening the player: Home fades out as before
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxSize().zIndex(-1f)
                .graphicsLayer { alpha = if (onTop) 1f else if (underPage) (if (ModHeroFlight.glideRunning) 1f else 0f) else if (nav.previousBackStackEntry === reg.entry) fade.value else 0f }
                .then(if (onTop) androidx.compose.ui.Modifier else androidx.compose.ui.Modifier.focusProperties { canFocus = false; enter = { androidx.compose.ui.focus.FocusRequester.Cancel } }.focusGroup())
                .padding(start = inset)
        ) {
            reg.entry.LocalOwnersProvider(holder) { reg.content.value() }
        }
    }
}

/**
 * Nuvio Mod: Arc's "can this Keep watching card play?" check, asked with the availability as it is at the press.
 * Arc's click handlers kept the value from when Home was built (before the addons were loaded) while Home stayed on
 * screen, so every card said "playback unavailable" until a page was opened and closed. Logged when it says no.
 */
@androidx.compose.runtime.Composable
internal fun rememberModCanPlay(): (ContinueWatchingItem) -> Boolean {
    val now = androidx.compose.runtime.rememberUpdatedState(com.nuvio.tv.ui.components.LocalPlaybackAvailability.current)
    return androidx.compose.runtime.remember {
        { item ->
            val a = now.value
            a.canStream(item).also { ok ->
                if (!ok) android.util.Log.w("ModPlayback", "no source loaded=${a.isLoaded} addons=${a.addons.size} item=${
                    when (item) {
                        is ContinueWatchingItem.InProgress -> "${item.progress.contentType}/${item.progress.videoId}"
                        is ContinueWatchingItem.NextUp -> "${item.info.contentType}/${item.info.videoId}"
                    }}")
            }
        }
    }
}
