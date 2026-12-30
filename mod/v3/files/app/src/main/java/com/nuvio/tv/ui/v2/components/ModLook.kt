package com.nuvio.tv.ui.v2.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.modifier.modifierLocalProvider
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.light.Button
import com.nuvio.tv.ui.light.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance

/**
 * Nuvio Mod: the one place that defines the mod's look. Every screen reads these values, so a
 * change here changes the whole app (the player keeps Arc's own look).
 */
object ModLook {
    /** Focus highlight: flat white fill. */
    const val FILL = 0.12f
    /** Focus highlight: soft sheen from the upper left, on top of the fill. */
    const val SHEEN = 0.45f
    /** Nuvio Mod: a gradient colour theme's highlight: its colours at this strength (normal blending), and a white light. */
    const val GRADIENT_HIGHLIGHT = 0.90f // her ask: the purple was a bit muted at 0.70
    const val GRADIENT_SHEEN = 0.12f
    /** Selected but not focused (current page, chosen tab or option): the search history pill's white pane, one look for
     *  all of them (her ask 2026-12-30; was 0.03, nearly invisible). */
    const val SELECTED = 0.08f
    /** Arc's fill (FocusBackground: Arc's chosen/selected items, and under a focused button's highlight): the theme's
     *  colour, fainter than the highlight's [FILL] (her ask 2026-12-10: "the highlighted colour but more muted"). */
    const val ARC_FILL = 0.06f
    /** How much posters, photos and other picture cards grow on focus. */
    const val GROW = 1.10f // her ask 2026-12-12: selected posters easier to spot (was 1.06)
    /** Most a focused card grows on each side: wide cards (episodes, landscape) grow less than [GROW], so they stay clear
     *  of the next card (her ask 2026-12-12: at 10% the episode cards ran into each other). */
    val GROW_MAX_SIDE = androidx.compose.ui.unit.Dp(10f)
    /** The one grow animation of every moving card (posters, episodes, cast, logos...): in, out, curve. Arc's library grew in
     *  300 ms and shrank in 500 ms (her: "slow… heavy", a tiny bit faster). */
    const val GROW_IN_MS = 240
    const val GROW_OUT_MS = 320
    val GrowEasing = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, 0.2f, 1f) // the library's own curve

    /** How much a card [widthPx] wide grows: at most [cap], and at most [GROW_MAX_SIDE] on each side. */
    fun growFor(widthPx: Float, density: Float, cap: Float = GROW): Float =
        if (widthPx <= 0f || cap <= 1f) cap else minOf(cap, 1f + 2f * GROW_MAX_SIDE.value * density / widthPx)
    /** Apple TV "lift": the shadow under a focused card ([modFocusLift]), how far it falls, how soft and how dark. */
    val LIFT_OFFSET = androidx.compose.ui.unit.Dp(8f)
    val LIFT_BLUR = androidx.compose.ui.unit.Dp(14f)
    const val LIFT_STRENGTH = 0.6f
    /** Search's "lines still loading" sign ([modLoadingSweep]): one pass along the field's bottom edge. */
    const val LOADING_SWEEP_MS = 1400
    const val LOADING_SWEEP_STRENGTH = 0.7f
    val LOADING_SWEEP_HEIGHT = androidx.compose.ui.unit.Dp(2f)
    /** Details page: the genre line and the source (badge) line are drawn this much dimmer than the description, like Apple TV. */
    const val DETAIL_LINES = 0.7f
    /** Details page badges (Apple style): name as text in a thin outline, at the genre line's strength. */
    const val DETAIL_BADGES = 0.7f
    /** Dp.Hairline = exactly one screen pixel, the thinnest outline possible. */
    val DETAIL_BADGE_OUTLINE = androidx.compose.ui.unit.Dp.Hairline
    val DETAIL_BADGE_HEIGHT = androidx.compose.ui.unit.Dp(20f)
    val DETAIL_BADGE_RADIUS = androidx.compose.ui.unit.Dp(4f)
    val DETAIL_BADGE_TEXT_SIZE = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)
    /** Details page: a faint dark glow around each letter (Apple TV style), so text reads on any picture without shading it. */
    val READABLE_SHADOW = androidx.compose.ui.graphics.Shadow(color = Color.Black.copy(alpha = 0.8f), offset = Offset(0f, 1f), blurRadius = 6f) // her ask 2026-12-10: white description hard to read on bright pictures (was 0.55, 8)
    /**
     * Every text style of the Nuvio v2 interface with [READABLE_SHADOW] (her rule 2026-12-10: text on the pictures is
     * readable everywhere). Applied once to the theme's typography, so every page, row, header and the player get it.
     */
    fun readable(t: androidx.tv.material3.Typography): androidx.tv.material3.Typography {
        val s = READABLE_SHADOW
        return t.copy(
            displayLarge = t.displayLarge.copy(shadow = s), displayMedium = t.displayMedium.copy(shadow = s), displaySmall = t.displaySmall.copy(shadow = s),
            headlineLarge = t.headlineLarge.copy(shadow = s), headlineMedium = t.headlineMedium.copy(shadow = s), headlineSmall = t.headlineSmall.copy(shadow = s),
            titleLarge = t.titleLarge.copy(shadow = s), titleMedium = t.titleMedium.copy(shadow = s), titleSmall = t.titleSmall.copy(shadow = s),
            bodyLarge = t.bodyLarge.copy(shadow = s), bodyMedium = t.bodyMedium.copy(shadow = s), bodySmall = t.bodySmall.copy(shadow = s),
            labelLarge = t.labelLarge.copy(shadow = s), labelMedium = t.labelMedium.copy(shadow = s), labelSmall = t.labelSmall.copy(shadow = s)
        )
    }
    /** Details page buttons (Play, icon buttons, Rate): corner radius and top/bottom padding. */
    val DETAIL_BUTTON_RADIUS = androidx.compose.ui.unit.Dp(12f)
    val DETAIL_BUTTON_PAD_V = androidx.compose.ui.unit.Dp(12f)

    /** Glass (official NuvioTV's sidebar recipe): the blurred page under one flat layer of GlassTint,
     *  GLASS_FROSTED opaque; GLASS_PLAIN when there is nothing to blur. */
    val GlassTint = Color(0xFF0A0A0C) // NuvioTV uses 0xFF161618; blacker by her choice 2026-11-27
    const val GLASS_FROSTED = 0.80f // NuvioTV uses 0.65; darker by her choice 2026-11-27
    const val GLASS_PLAIN = 0.94f
    /** A glass layer [alpha] opaque over a page also dimmed by [dim] (a pop-up's dialog dim): one layer, the same darkness. */
    fun dimmed(alpha: Float, dim: Float): Float = 1f - (1f - alpha) * (1f - dim)
    /** The blur under the glass: Maximum's size, worked at Enhanced's low resolution (about 4x cheaper than 0.66;
     *  under GLASS_FROSTED the softer result looks the same). */
    val GLASS_BLUR = androidx.compose.ui.unit.Dp(26f)
    const val GLASS_INPUT_SCALE = 0.33f

    /** An item on a glass panel (a source in the streams list): its own darker layer of [GlassTint], so items stand
     *  apart instead of text floating on one glass (her ask 2026-12-30: "layered glass, items darker than the background"). */
    const val ITEM_LAYER = 0.5f

    /** Nuvio Mod: player buttons: no glass until selected (fades in over this), and their sizes (her ask: 10% bigger). */
    val PLAYER_BUTTON = androidx.compose.ui.unit.Dp(46f) // was 42
    val PLAYER_BUTTON_ICON = androidx.compose.ui.unit.Dp(24f) // was 22
    val PLAYER_SMALL_BUTTON_SLOT = androidx.compose.ui.unit.Dp(46f) // was 42
    val PLAYER_SMALL_BUTTON = androidx.compose.ui.unit.Dp(40f) // was 36
    val PLAYER_SMALL_BUTTON_ICON = androidx.compose.ui.unit.Dp(20f) // was 18
    /** Nuvio Mod: the player's own UI scale (%), against the app's (75% on her box): her ask, 85% in the player. */
    const val PLAYER_UI_SCALE = 85
    /** Nuvio Mod: space between the player's progress bar (with its times) and its buttons, always (her ask: smaller). */
    val PLAYER_BAR_TO_BUTTONS = androidx.compose.ui.unit.Dp(0f) // Arc: 8 dp, more over a letterboxed film's black band; then 4 (her ask: closer)
    /** Nuvio Mod: Arc's spacing inside the bar block, used twice between the bar and the buttons (her ask: a bit closer, 2×8 → 2×6;
     *  then the same room under the bar as over it: measured on her TV 2026-12-19, 28 px over, 38 px under → 2×3). */
    val PLAYER_BAR_BLOCK_SPACING = androidx.compose.ui.unit.Dp(3f) // Arc: 8 dp
    /** Nuvio Mod: space over the player's progress bar block (under the title and badges), without Arc's panel (her ask: less). */
    /** Strength of the highlight on a focused button that is disabled (a move arrow at the end of its list). */
    const val DISABLED_HIGHLIGHT = 0.4f
    /** Player times (elapsed / remaining, right under the bar at its right end): text strengths of each part, and the space around the slash. */
    val PLAYER_TIME_SPACING = androidx.compose.ui.unit.Dp(5f)
    const val PLAYER_TIME_ELAPSED = 0.92f
    const val PLAYER_TIME_SEPARATOR = 0.45f
    const val PLAYER_TIME_REMAINING = 0.62f
    /** Where the times sit under the progress bar's box (they take no room: the buttons do not move). */
    val PLAYER_TIME_UNDER_BAR = androidx.compose.ui.unit.Dp(-5.4f) // on her TV (1.7 px per dp in the player): 12 px under the bar, 2 px over a focused button (her ask: 2 px lower, three times)
    val PLAYER_OVER_BAR = androidx.compose.ui.unit.Dp(0f) // Arc: 8 dp (plus the 8 dp between the two blocks, kept)
    /** Nuvio Mod: the player's progress bar in the app's dark glass (her ask), with light chapter marks. */
    val PlayerTrack: Color = GlassTint.copy(alpha = 0.35f) // the player buttons' glass (playerGlass CONTROL); Arc: white at 18% (24% selected)
    val PlayerChapterNotch: Color = Color.White.copy(alpha = 0.28f) // on the dark part, soft like the glass track (her ask; was 0.6); Arc: black at 55%
    /** The bar's loaded part: the bar's middle accent colour mixed toward a light grey, solid (her ask: a pale, soft version
     *  of the bar's colour, not bright; 2026-12-19: toward white too bright, half see-through grey and dirty). */
    val PlayerBufferedToward: Color = Color(0xFFC8C8C8)
    const val PLAYER_BUFFERED_LIGHT = 0.55f
    val PlayerChapterNotchPlayed: Color = PlayerTrack // in the coloured (played) part: the same glass
    /** Nuvio Mod: subtitle languages listed straight in the menu (their subtitles, no sub-menu); others keep theirs. */
    val SUBTITLE_INLINE_LANGUAGES = setOf("en")

    /** Player glass (over the video, no blur possible): how solid each kind of surface is. */
    fun playerGlass(role: GlassRole): Float = when (role) {
        GlassRole.MODAL -> GLASS_PLAIN
        GlassRole.HUD -> 0.45f
        GlassRole.CONTROL -> 0.35f
        else -> 0.55f
    }

    val Selected: Color = Color.White.copy(alpha = SELECTED)
    /** A pill at rest (search history): the same pane as [Selected]. */
    val PillFill: Color get() = Selected
    /**
     * Arc's fill ([com.nuvio.tv.ui.theme.NuvioColorScheme.FocusBackground]) in the v2 interface: the Colour theme's colour
     * at [ARC_FILL], fainter than the highlight, so a chosen item stays distinct from the focused one. Under a focused
     * button the highlight tops it up to its own strength ([drawModSoftHighlight] fill = false).
     */
    fun focusFillFor(palette: com.nuvio.tv.ui.theme.ThemeColorPalette): Color {
        val stops = palette.accentGradient
        return (if (stops.size > 1) stops.first() else palette.secondary).copy(alpha = ARC_FILL) // a gradient theme: its first colour
    }

    /** A context menu (long press on a poster or a Keep watching card): a secondary pop-up, smaller than Arc's 520 dp
     *  box with 24 dp padding and 16 dp between rows (her ask 2026-12-30: "slightly more compact"). */
    val MENU_WIDTH = androidx.compose.ui.unit.Dp(440f)
    val MENU_PADDING = androidx.compose.ui.unit.Dp(18f)
    val MENU_SPACING = androidx.compose.ui.unit.Dp(8f)

    /** Corner used by buttons, rows, tabs and option cards. */
    val Corner = RoundedCornerShape(12.dp)
    /** A focused control's fill in Arc's control body: "PG Prime's highlight here" ([modPaintControlFill]). Never a
     *  colour Arc chooses (Unspecified). */
    val HighlightFill: Color = Color.Unspecified
    /** Tabs and pills (search history, details tabs, season tabs, source tabs, top menu): fully rounded. */
    val Pill = RoundedCornerShape(50)
}

/**
 * The highlight itself: fill + sheen, no edge line. The sheen is sized from the height, so it looks
 * the same on a wide row as on a small pill. [amount] fades it in and out; [fill] = false is for items whose own
 * background already turns into Arc's fill ([ModLook.focusFillFor], fainter): only the rest of the fill is added, so
 * every focused item shows the same highlight.
 */
/** Nuvio Mod: colour of every focus highlight, kept equal to the Accent setting (theme colour or picture colour). */
internal val modHighlightColor = mutableStateOf(Color.White)
/** Nuvio Mod: all the colour theme's colours (a gradient theme has several): the highlight runs through them (her ask). */
internal val modHighlightColors = mutableStateOf(listOf(Color.White))

/** Nuvio Mod: placed once at the app root; follows the Accent setting into [modHighlightColor]. */
@Composable
fun ModHighlightAccent() {
    val accents = com.nuvio.tv.ui.v2.appearance.v2AccentColors()
    val accent = accents.first()
    androidx.compose.runtime.SideEffect { modHighlightColor.value = accent; modHighlightColors.value = accents; modControlsOurs = true }
}

internal fun DrawScope.drawModSoftHighlight(outline: Outline, amount: Float = 1f, fill: Boolean = true) {
    if (amount <= 0f) return
    val tint = modHighlightColor.value // the Colour theme's colour
    val tints = modHighlightColors.value.ifEmpty { listOf(tint) } // Nuvio Mod: a gradient theme's colours, first to last
    // Screen blending lights what is under it but leaves white unchanged: text stays clean, dark glass lights up.
    val blend = androidx.compose.ui.graphics.BlendMode.Screen
    if (tints.size > 1) {
        // Nuvio Mod: a gradient theme: its colours across the item, as the progress bar draws them, at GRADIENT_HIGHLIGHT strength
        // (at FILL strength the orange looked a washed-out green), with a faint white light top left.
        drawOutline(outline, Brush.horizontalGradient(tints.map { it.copy(alpha = ModLook.GRADIENT_HIGHLIGHT * amount) }), blendMode = blend) // screen: white symbols stay white (normal blending tinted them)
        drawOutline(outline, Brush.linearGradient(0f to Color.White.copy(alpha = ModLook.GRADIENT_SHEEN * amount), 1f to Color.Transparent,
            start = Offset.Zero, end = Offset(size.height * 0.6f, size.height * 1.2f)), blendMode = blend)
        return
    }
    // fill = false: Arc's fill (ARC_FILL) is already under it; add only what brings it to FILL.
    val fillAlpha = if (fill) ModLook.FILL else (ModLook.FILL - ModLook.ARC_FILL) / (1f - ModLook.ARC_FILL)
    drawOutline(outline, tint, alpha = fillAlpha * amount, blendMode = blend)
    // Directional light from the top left: a straight gradient, so it spreads evenly over any width.
    drawOutline(
        outline,
        Brush.linearGradient(
            0f to tint.copy(alpha = ModLook.SHEEN * amount),
            1f to Color.Transparent,
            start = Offset.Zero,
            end = Offset(size.height * 0.6f, size.height * 1.2f)
        ),
        blendMode = blend
    )
}



/** Nuvio Mod: a picture card's library grow: none in v2, where [modFocusLift] grows it (one rule, one timing); Arc's [arc] elsewhere. */
@Composable
fun modPictureScale(arc: Float): Float = if (LocalV2Appearance.current != null) 1f else arc

/** Nuvio Mod: buttons don't grow in v2 (the highlight shows focus); Arc's own [arc] scale elsewhere. */
@Composable
fun modButtonScale(arc: Float): Float = if (LocalV2Appearance.current != null) 1f else arc

/** Highlight behind the content, for items that already know whether they are focused. Nothing outside the v2 interface
 *  (the classic theme keeps Arc's own ring and fill). */
@Composable
fun Modifier.modPillHighlight(focused: Boolean, shape: Shape, fill: Boolean = true): Modifier {
    if (LocalV2Appearance.current == null) return this
    // Nuvio Mod: an owner like the others (ModHighlightSlot): an Arc control body or glass after it draws it once, nearer
    // the content; without one it was drawn twice (her report 2026-12-30: settings rows too light).
    val slot = androidx.compose.runtime.remember { ModHighlightSlot() }
    val on = androidx.compose.runtime.rememberUpdatedState(focused)
    slot.amount = { if (on.value) 1f else 0f }
    slot.fill = fill
    return modHighlightOwner(slot).drawBehind {
        if (on.value && !slot.claimed) drawModSoftHighlight(shape.createOutline(size, layoutDirection, this), fill = fill)
    }
}

/** Nuvio Mod: the highlight of an item that is not focused and keeps nothing (a stationary item's early exit): what
 *  follows it never keeps reading a highlight that went away. */
internal val ModHighlightOff = ModHighlightSlot()

/**
 * Nuvio Mod: the one rule of the highlight (her ask 2026-12-30: "highlight colours affect the background only; text and
 * icons keep their colours"): it is drawn UNDER a focused item's content, never over its text, icons or pictures.
 * A glass body later in the same item's modifiers would cover it, so that glass draws it on its body instead ([ModHighlightSlot]).
 */
internal class ModHighlightSlot {
    /** How much of the highlight shows now (0 = none), read while drawing. */
    var amount: () -> Float = { 0f }
    /** False when the item's own fill is already Arc's (fainter) fill: see [drawModSoftHighlight]. */
    var fill: Boolean = true
    /** A visible glass body after the owner draws it on its body (NuvioGlassSurface.kt). */
    var byGlass: Boolean = false
    /** Arc's control body draws it between its fill and its content (ui/light/LightControl.kt): it comes first. */
    var byBody: Boolean = false
    /** Somebody after the owner draws it: the owner does not. */
    val claimed: Boolean get() = byGlass || byBody
}

/** Nuvio Mod: what a control's body gives what is inside it: not its own highlight (an Arc control inside has its own;
 *  a glass inside does not draw the outer control's). */
internal val ModInsideControl = ModHighlightSlot()

internal fun modHighlightStop(): androidx.compose.ui.modifier.ModifierLocalMap =
    androidx.compose.ui.modifier.modifierLocalMapOf(ModHighlightLocal to ModInsideControl)

/** Nuvio Mod: the highlight of the control [node] belongs to, or null. */
internal fun modHighlightOf(node: androidx.compose.ui.modifier.ModifierLocalModifierNode): ModHighlightSlot? =
    with(node) { ModHighlightLocal.current }.takeUnless { it === ModInsideControl }

/** Nuvio Mod: true once the Nuvio v2 interface is drawn ([ModHighlightAccent]): Arc's controls then take our highlight
 *  (not in Arc's previews and tests, which keep Arc's own look). */
@Volatile internal var modControlsOurs = false

/**
 * Nuvio Mod: Arc's focused fill replaced by PG Prime's (like a CSS variable): [ui.v3.light.modControlLook] sets a focused
 * control's fill to [ModLook.HighlightFill], and Arc's control body (ui/light/LightControl.kt), at the one spot where it
 * paints its fill, calls this: the theme highlight is painted there instead of Arc's colour. A colour a control keeps when
 * focused (an accent button, a colour swatch) is painted as Arc does, with the highlight's light on it. [slot]: a
 * highlight a screen put on the control (its timing, or 0 for "none here"). Returns false outside the Nuvio v2 interface
 * (Arc's previews and tests): Arc paints its own fill.
 */
internal fun modPaintControlFill(scope: DrawScope, outline: Outline, fill: Color, slot: ModHighlightSlot?, on: Boolean, enabled: Boolean): Boolean {
    if (!modControlsOurs) return false
    slot?.byBody = true
    val amount = slot?.amount() ?: if (on) (if (enabled) 1f else ModLook.DISABLED_HIGHLIGHT) else 0f
    if (fill == ModLook.HighlightFill) {
        if (amount > 0f) scope.drawModSoftHighlight(outline, amount)
    } else {
        if (fill.alpha > 0f) scope.drawOutline(outline, fill)
        if (amount > 0f) scope.drawModSoftHighlight(outline, amount, fill = false)
    }
    return true
}

/** Nuvio Mod: the highlight owner of an item, seen by the glass (and other modifiers) that follow it. */
internal val ModHighlightLocal = androidx.compose.ui.modifier.modifierLocalOf<ModHighlightSlot?> { null }

/** Nuvio Mod: makes [slot] the highlight of this item for the modifiers after it ([ModHighlightLocal]). */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun Modifier.modHighlightOwner(slot: ModHighlightSlot): Modifier =
    modifierLocalProvider(ModHighlightLocal) { slot }

/**
 * Highlight for an existing card or button: it tracks focus by itself and draws the highlight under the item's
 * content ([ModHighlightSlot]: Arc's control body or a glass body after it draws it instead, on that body). Does nothing
 * outside the Nuvio v2 interface.
 * [behind] is kept for callers written before the rule: the highlight is always behind now.
 */
@Composable
fun Modifier.modFocusHighlight(shape: Shape = ModLook.Corner, fill: Boolean = true, enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") behind: Boolean = true): Modifier {
    if (LocalV2Appearance.current == null) return this
    var focused by remember { mutableStateOf(false) }
    val amount = if (enabled) 1f else ModLook.DISABLED_HIGHLIGHT // a focused button that can't act now (Arc: a faint ring)
    val slot = remember { ModHighlightSlot() }
    slot.amount = { if (focused) amount else 0f }
    slot.fill = fill
    return onFocusChanged { focused = it.isFocused }.modHighlightOwner(slot).drawWithContent {
        if (focused && !slot.claimed) drawModSoftHighlight(shape.createOutline(size, layoutDirection, this), amount, fill)
        drawContent()
    }
}

/**
 * Nuvio Mod: a selection mark (the chosen theme, layout, icon, avatar…) in the theme's ring colours. Arc draws these with
 * its focus ring style, which is invisible in the Nuvio v2 interface (FocusRingStyle): selection is not focus, it stays.
 */
@Composable
fun modSelectionRing(width: androidx.compose.ui.unit.Dp): BorderStroke =
    BorderStroke(width, com.nuvio.tv.ui.theme.createThemeBrush(com.nuvio.tv.ui.theme.LocalThemePalette.current.focusRingGradient))

/**
 * A plain text button. In Nuvio v2 it is the same glass button as on the details page; otherwise it
 * is Arc's original button, with [colors] if the screen set any.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ModPlainButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: com.nuvio.tv.ui.light.ButtonColors? = null, // Arc 1.2.0-arc.9+: Arc's own button types
    content: @Composable RowScope.() -> Unit
) {
    if (LocalV2Appearance.current != null) {
        NuvioActionPill(onClick = onClick, modifier = modifier, enabled = enabled, stationary = true, content = content)
    } else if (colors != null) {
        com.nuvio.tv.ui.light.Button(onClick = onClick, modifier = modifier /* Nuvio Mod: own focus look (classic branch) */, enabled = enabled, colors = colors, content = content)
    } else {
        com.nuvio.tv.ui.light.Button(onClick = onClick, modifier = modifier /* Nuvio Mod: own focus look (classic branch) */, enabled = enabled, content = content)
    }
}

/** Nuvio Mod: the darker layer of an item on a glass panel ([ModLook.ITEM_LAYER]). Put it before the item's highlight,
 *  so the highlight lies on it. */
fun Modifier.modItemLayer(shape: Shape): Modifier = background(ModLook.GlassTint.copy(alpha = ModLook.ITEM_LAYER), shape)

/** Nuvio Mod: the one blur setting for every glass surface (values in [ModLook]). */
fun dev.chrisbanes.haze.HazeEffectScope.modGlassBlur() {
    blurRadius = ModLook.GLASS_BLUR
    noiseFactor = 0f
    inputScale = dev.chrisbanes.haze.HazeInputScale.Fixed(ModLook.GLASS_INPUT_SCALE)
}

/** Nuvio Mod: the player drawn at [ModLook.PLAYER_UI_SCALE] instead of the app's UI scale (the rest of the app keeps its own). */
@androidx.compose.runtime.Composable
fun ModPlayerScale(content: @androidx.compose.runtime.Composable () -> Unit) {
    val appPercent = com.nuvio.tv.ui.v2.appearance.LocalResolvedAppearance.current?.uiScale?.percent?.takeIf { it > 0 }
    if (appPercent == null || appPercent == ModLook.PLAYER_UI_SCALE) { content(); return }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scaled = androidx.compose.runtime.remember(density, appPercent) {
        androidx.compose.ui.unit.Density(density.density * ModLook.PLAYER_UI_SCALE / appPercent, density.fontScale)
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaled, content = content)
}

/**
 * Nuvio Mod: the one focus shadow of picture cards (Apple TV "lift", [ModLook.LIFT_OFFSET]/[ModLook.LIFT_BLUR]/
 * [ModLook.LIFT_STRENGTH]): a soft dark shadow under the focused card, drawn at the card's grown size ([grow]) and only
 * outside the card (never over the picture). It comes in and leaves with the card's growth. v2 only.
 */
@Composable
fun Modifier.modFocusLift(shape: Shape, grow: Float = ModLook.GROW): Modifier {
    if (LocalV2Appearance.current == null) return this
    var focused by remember { mutableStateOf(false) }
    val lift = androidx.compose.animation.core.animateFloatAsState(
        if (focused) 1f else 0f,
        androidx.compose.animation.core.tween(if (focused) ModLook.GROW_IN_MS else ModLook.GROW_OUT_MS, easing = ModLook.GrowEasing),
        label = "modFocusLift"
    )
    return onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            // The card's grow (the library's own grow is off in v2, see modPictureScale): read while drawing, no recomposition.
            val s = 1f + (ModLook.growFor(size.width, density, grow) - 1f) * lift.value
            scaleX = s; scaleY = s
        }
        .drawWithCache {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
            onDrawBehind {
                val v = lift.value
                if (v <= 0f) return@onDrawBehind
                paint.setShadowLayer(ModLook.LIFT_BLUR.toPx(), 0f, ModLook.LIFT_OFFSET.toPx() * v,
                    Color.Black.copy(alpha = ModLook.LIFT_STRENGTH * v).toArgb())
                clipPath(path, ClipOp.Difference) {
                    drawContext.canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint)
                }
            }
        }
}

/**
 * Nuvio Mod: the one "still loading" sign (her ask 2026-12-12, instead of grey placeholder rows): a soft light that
 * glides along the bottom edge of [shape] while [active], fading in and out. Draws nothing and costs nothing when idle.
 */
@Composable
fun Modifier.modLoadingSweep(active: Boolean, shape: Shape): Modifier {
    val shown = androidx.compose.animation.core.animateFloatAsState(if (active) 1f else 0f,
        androidx.compose.animation.core.tween(if (active) 250 else 400), label = "modLoadingShown")
    if (!active && shown.value == 0f) return this
    val sweep = androidx.compose.animation.core.rememberInfiniteTransition(label = "modLoadingSweep")
    val x = sweep.animateFloat(-0.35f, 1.35f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(ModLook.LOADING_SWEEP_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "modLoadingX")
    return drawWithContent {
        drawContent()
        val a = shown.value * ModLook.LOADING_SWEEP_STRENGTH
        if (a <= 0f) return@drawWithContent
        val outline = shape.createOutline(size, layoutDirection, this)
        val line = ModLook.LOADING_SWEEP_HEIGHT.toPx()
        val band = size.width * 0.3f
        val cx = x.value * size.width
        val path = Path().apply { addOutline(outline) }
        clipPath(path) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = a), Color.Transparent), startX = cx - band / 2, endX = cx + band / 2),
                topLeft = Offset(0f, size.height - line), size = androidx.compose.ui.geometry.Size(size.width, line)
            )
        }
    }
}
