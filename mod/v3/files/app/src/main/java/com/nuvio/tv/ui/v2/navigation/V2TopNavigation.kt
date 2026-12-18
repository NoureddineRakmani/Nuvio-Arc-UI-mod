package com.nuvio.tv.ui.v2.navigation

import com.nuvio.tv.ui.v2.components.ModLook
import com.nuvio.tv.ui.v2.components.nuvioGlass
import com.nuvio.tv.ui.v2.components.modPillHighlight
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.nuvio.tv.ui.v2.components.nuvioV2Focus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.nuvio.tv.ui.components.BrandWordmark
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.nuvio.tv.DrawerItem
import com.nuvio.tv.LocalContentFocusRequester
import com.nuvio.tv.LocalSidebarExpanded
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.components.AvatarModel
import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.NuvioActionPill
import com.nuvio.tv.ui.v2.components.NuvioAvatar
import com.nuvio.tv.ui.v2.components.NuvioGlassSurface

// Nuvio Mod: compositionLocalOf (was staticCompositionLocalOf): both change on every root <-> page switch, and a
// static local recomposes everything under the bar (Home, the details page) without skipping; now only readers update.
val LocalV2TopChrome = androidx.compose.runtime.compositionLocalOf { false }
/** Nuvio Mod: true where a non-root page has the top menu above it: its top buttons then let Up leave the page. */
val LocalModTopMenuAbove = androidx.compose.runtime.compositionLocalOf { false }

// Nuvio Mod: every item has this exact height. Android TV buttons are otherwise at least 40dp tall,
// which made the bar thick and left the small avatar floating in a tall pill.
private val MOD_NAV_ITEM_HEIGHT = 32.dp
// Nuvio Mod: avatar size in the profile pill; the pill has the same side padding as the other items.
private val MOD_NAV_AVATAR_SIZE = 20.dp
// Nuvio Mod: how long after an Up press focus arriving in the menu counts as "entered with Up".
private const val MOD_MENU_UP_WINDOW_MS = 500L
/** Nuvio Mod: after coming back from a page, how long focus landing on the bar by itself is sent back to Home's poster. */
private const val MOD_BACK_FROM_PAGE_WINDOW_MS = 1500L


/** Alternative chrome around the same navigation controller and destination graph. */
@Composable
@OptIn(ExperimentalTvMaterial3Api::class)
fun V2TopNavigation(
    navigationContent: @Composable (Boolean) -> Unit,
    currentRoute: String?,
    rootRoutes: Set<String>,
    items: List<DrawerItem>,
    selectedRoute: String?,
    profile: AvatarModel?,
    onNavigate: (String) -> Unit,
    onSwitchProfile: () -> Unit,
    onExit: () -> Unit
) {
    val visible = currentRoute in rootRoutes
    // Nuvio Mod: on the details page too, Up at the top of the page brings the menu in (Back and Left keep
    // their page behaviour there).
    val modOnDetail = currentRoute?.startsWith("detail/") == true
    val barShown = visible || modOnDetail
    // Nuvio Mod: on the details page the menu shows only when entered with Up; focus that lands in it by itself
    // (when the page opens) is sent back to the page.
    var modBarEnterable by remember { mutableStateOf(false) }
    var modLastUpMs by remember { mutableStateOf(0L) }
    // Nuvio Mod: on the details page the menu can't take focus by itself (page opening, coming back from the
    // player); only Up from the top of the page enters it. "Entered with Up" = Up was pressed just before.
    val modUpJustPressed = { android.os.SystemClock.uptimeMillis() - modLastUpMs < MOD_MENU_UP_WINDOW_MS }
    // Where the menu is not shown (player, streams…) none of its buttons can take focus, so a lost focus goes to the page.
    val modMenuCanFocus = { barShown && (!modOnDetail || modBarEnterable || modUpJustPressed()) }
    val contentFocus = remember { FocusRequester() }
    // Nuvio Mod: just back from a page (Back while it was still opening): the focused button left with the page and
    // focus fell on the first thing there, the bar (traced). Focus landing here by itself then goes back to Home's
    // poster (the content restores its last focus), retried while Home is still settling.
    // Nuvio Mod: plain holders, not snapshot state: they are written here while composing and only read later by
    // focus callbacks; as state, the write made the bar (and the whole page inside it) compose again next frame.
    val modBackFromPage = remember { longArrayOf(0L) }
    val modBarBuilt = remember { booleanArrayOf(false) } // Nuvio Mod: the bar was shown once (kept built from then on)
    val modPrevRoute = remember { arrayOf(currentRoute) }
    if (currentRoute != modPrevRoute[0]) {
        if (modPrevRoute[0]?.startsWith("detail/") == true && currentRoute in rootRoutes) modBackFromPage[0] = android.os.SystemClock.uptimeMillis()
        modPrevRoute[0] = currentRoute
    }
    var modBackToBar by remember { mutableStateOf(false) } // Back on Home sends focus to the bar on purpose
    var modRedirect by remember { mutableStateOf(0) }
    var modRedirecting by remember { mutableStateOf(false) } // the bar stays hidden meanwhile (no flash)
    val modJustBack = { android.os.SystemClock.uptimeMillis() - modBackFromPage[0] < MOD_BACK_FROM_PAGE_WINDOW_MS }
    // Nuvio Mod: the bar uses the original Nuvio frosted glass (blurred page behind a dark tint).
    val navHazeState = remember { HazeState() }
    val routes = items.map { it.route }
    val routeFocus = remember(routes) { routes.associateWith { FocusRequester() } }
    var lastRoute by remember { mutableStateOf(selectedRoute) }
    var navFocused by remember { mutableStateOf(false) }
    var returnToContent by remember { mutableStateOf(false) }
    // Nuvio Mod: the bar only shows while the remote is in it (press Up to bring it in).
    val navBarAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (navFocused && !modRedirecting && (!modOnDetail || modBarEnterable)) 1f else 0f, // Nuvio Mod: not while focus is handed back
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 140),
        label = "modTopBarAlpha"
    )
    val entryFocus = routeFocus[lastRoute] ?: routeFocus[selectedRoute] ?: routeFocus.values.first()
    // Nuvio Mod: the page is only captured and blurred while the bar shows (like Arc's side menu, which
    // blurs only while open), not on every frame of every page.
    val modBlurOn by remember { derivedStateOf { navFocused || navBarAlpha.value > 0f } }
    val modGlassLive = modBlurOn && com.nuvio.tv.ui.v2.quality.LocalGlassTokens.current.liveBlur // Nuvio Mod: follows the quality level like all glass
    val focusManager = LocalFocusManager.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Destination BackHandlers are composed later and retain priority for sheets/settings.
    BackHandler(enabled = visible) {
        if (!navFocused) modBackToBar = true // Nuvio Mod: on purpose
        if (navFocused) onExit() else entryFocus.requestFocus()
    }
    LaunchedEffect(modRedirect) { // Nuvio Mod: give focus back to the poster until it takes it (at most ~0.5 s)
        if (modRedirect == 0) return@LaunchedEffect
        try {
            repeat(30) {
                if (!navFocused) return@LaunchedEffect
                // Nuvio Mod: Home's card through its own row; contentFocus is also attached to Home's rows and
                // asking it moved focus a second time, to the row's first card (traced).
                val homeCard = com.nuvio.tv.ui.navigation.ModHomePresence.focusCurrentCard
                    ?.takeIf { currentRoute == com.nuvio.tv.ui.navigation.Screen.Home.route && com.nuvio.tv.ui.navigation.ModHomePresence.composed }
                if (homeCard != null) homeCard() else contentFocus.requestFocus()
                withFrameNanos { }
            }
        } finally {
            modRedirecting = false
        }
    }
    LaunchedEffect(returnToContent, currentRoute) {
        if (returnToContent) {
            repeat(2) { withFrameNanos { } }
            contentFocus.requestFocus()
            returnToContent = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        // Nuvio Mod: pages fill the whole screen and the bar floats over them (no band at the top).
        Box(Modifier.fillMaxSize()
            .then(if (barShown && modGlassLive) Modifier.hazeSource(state = navHazeState) else Modifier) // Nuvio Mod: no page recording without blur
            .focusRequester(contentFocus).focusRestorer()
            .focusProperties {
                this.onExit = {
                    if (barShown && requestedFocusDirection == FocusDirection.Up) {
                        modBarEnterable = true
                        entryFocus.requestFocus()
                    }
                }
            }.focusGroup()
            // Nuvio Mod: Left with nothing further left (start of a row, left column...) brings the
            // menu in, like the side menu does. Same check as Arc's side menu: try to move first.
            // Nuvio Mod: remembers when Up was pressed in the page, so the menu knows it was entered with Up.
            .onPreviewKeyEvent { event ->
                if (event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown) modLastUpMs = android.os.SystemClock.uptimeMillis()
                false
            }
            .onKeyEvent { event ->
                val openKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                if (visible && event.type == KeyEventType.KeyDown && event.key == openKey) {
                    if (!focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)) {
                        entryFocus.requestFocus()
                    }
                    true
                } else false
            }) {
            CompositionLocalProvider(LocalContentFocusRequester provides contentFocus,
                LocalSidebarExpanded provides navFocused,
                LocalV2TopChrome provides visible,
                LocalModTopMenuAbove provides modOnDetail) {
                navigationContent(true)
            }
        }
        // Nuvio Mod: once built, the bar stays built on pages without it (player, streams…), hidden and closed to focus:
        // coming back only shows it again (rebuilding it cost 80-130 ms in the first frame after Back, traced 2026-12-10).
        // A plain holder, not state: written while composing (see modBackFromPage).
        if (barShown) modBarBuilt[0] = true
        if (barShown || modBarBuilt[0]) {
            // Nuvio Mod: a centered pill that is only as wide as its content.
            Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 36.dp, vertical = 12.dp)
                .graphicsLayer { alpha = if (barShown) navBarAlpha.value else 0f }
                .nuvioGlass(GlassRole.NAVIGATION, shape = ModLook.Pill, hazeState = navHazeState)) { // Nuvio Mod: the app's one glass
                // Nuvio Mod: same 3dp gap on every side, so the item pills sit evenly inside the bar.
                Row(Modifier.padding(3.dp)
                    .onFocusChanged {
                        val gained = it.hasFocus && !navFocused
                        navFocused = it.hasFocus
                        if (!it.hasFocus) { modBarEnterable = false; modBackToBar = false }
                        else if (gained && !modOnDetail && modJustBack() && !modUpJustPressed() && !modBackToBar) { modRedirecting = true; modRedirect++ } // Nuvio Mod: landed here by itself
                        else if (modOnDetail && !modBarEnterable) {
                            // Nuvio Mod: on the details page, focus that arrives right after Up enters the menu;
                            // focus that lands here by itself (page opening) goes back to the page.
                            if (modUpJustPressed()) modBarEnterable = true
                            else contentFocus.requestFocus()
                        }
                    }
                    // Nuvio Mod: on the details page, Back in the menu returns to the page (it does not leave it).
                    .onPreviewKeyEvent { event ->
                        if (modOnDetail && (event.key == Key.Back || event.key == Key.Escape)) {
                            if (event.type == KeyEventType.KeyUp) contentFocus.requestFocus()
                            true
                        } else false
                    }
                    // Nuvio Mod: never refuse focus here (onEnter + cancel): focus lost in the player is offered to the first
                    // thing on screen, this bar; its refusal ended the search and left the player without any focus.
                    .focusGroup(),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        items.forEach { item ->
                            val isSelected = item.route == selectedRoute
                            var itemFocused by remember { mutableStateOf(false) }
                            Button(onClick = {
                                onNavigate(item.route)
                                returnToContent = true
                            }, modifier = Modifier.focusRequester(routeFocus.getValue(item.route))
                                .focusProperties { down = contentFocus; canFocus = modMenuCanFocus() }
                                .onFocusChanged { itemFocused = it.isFocused; if (it.isFocused) lastRoute = item.route }
                                .semantics { selected = isSelected }
                                .height(MOD_NAV_ITEM_HEIGHT)
                                .modPillHighlight(itemFocused, ModLook.Pill),
                                shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                                scale = ButtonDefaults.scale(focusedScale = 1f),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                // Nuvio Mod: where the remote is = clear glass with a soft sheen (ModLook);
                                // the current page = a faint flat pane; the rest = no pill. Text stays white.
                                colors = ButtonDefaults.colors(
                                    containerColor = if (isSelected) ModLook.Selected else Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    contentColor = if (isSelected) Color.White else NuvioTheme.colors.TextSecondary,
                                    focusedContentColor = Color.White)) {
                                when {
                                    item.icon != null -> androidx.tv.material3.Icon(item.icon, null, Modifier.size(14.dp))
                                    item.iconRes != null -> androidx.tv.material3.Icon(com.nuvio.tv.ui.util.rememberRawSvgPainter(item.iconRes, 14.dp), null, Modifier.size(14.dp))
                                }
                                Spacer(Modifier.width(7.dp))
                                Text(item.label, style = androidx.tv.material3.MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (profile != null) {
                        Spacer(Modifier.width(4.dp))
                        var profileFocused by remember { mutableStateOf(false) }
                        Button(onSwitchProfile, Modifier.focusProperties { down = contentFocus; canFocus = modMenuCanFocus() }
                            .onFocusChanged { profileFocused = it.isFocused }
                                .height(MOD_NAV_ITEM_HEIGHT)
                                .modPillHighlight(profileFocused, ModLook.Pill),
                            shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                            contentPadding = PaddingValues(horizontal = 14.dp), // Nuvio Mod: same left/right padding as the other items
                            scale = ButtonDefaults.scale(focusedScale = 1f),
                            colors = ButtonDefaults.colors(containerColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                contentColor = NuvioTheme.colors.TextSecondary, focusedContentColor = Color.White)) {
                            NuvioAvatar(profile, MOD_NAV_AVATAR_SIZE, description = null)
                            Spacer(Modifier.width(7.dp))
                            // Nuvio Mod: the pill is as wide as the name (was a fixed width with empty space).
                            Text(profile.name, style = androidx.tv.material3.MaterialTheme.typography.labelMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 96.dp))
                        }
                    }
                }
            }
        }
    }
}
