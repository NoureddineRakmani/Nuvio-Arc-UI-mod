@file:OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)

package com.nuvio.tv.ui.v2.components

import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import android.graphics.BitmapShader
import androidx.compose.ui.unit.dp
import com.nuvio.tv.domain.model.GlassTintMode
import com.nuvio.tv.domain.model.VisualStyle
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.quality.GlassQualityTokens
import com.nuvio.tv.ui.v2.quality.LocalGlassTokens
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeTint
import androidx.compose.foundation.background

/*
 * Nuvio Mod: PG Prime's one glass (her design: Arc's code, our values). Arc's own glass file (NuvioGlassSurface.kt) stays
 * Arc's; one line at the start of its nuvioGlass sends every glass here, so Arc's other looks never run, and options
 * Arc adds to its glass exist without us (ignored here). Values of the look: ModLook.kt.
 */

/**
 * Nuvio Mod: the app's one glass (values in ModLook): the blurred page under a flat dark layer, no rims,
 * and no highlight of its own ([focused] is ignored: the highlight has one owner, nuvioV2Focus / modFocusHighlight /
 * modPillHighlight, so it is never drawn twice),
 * reflections or tint. Blur follows Arc's quality switch (off in the player, where the glass is see-through);
 * a playing trailer behind a surface (not in the glass source) turns it plain, as in Arc.
 */
@Composable
internal fun Modifier.modGlass(
    role: GlassRole,
    focused: Boolean,
    shape: Shape,
    hazeState: HazeState?,
    neutralBackdrop: Boolean,
    bodyScale: Float = 1f
): Modifier {
    val tokens = LocalGlassTokens.current
    val popupBackdrop = LocalPopupGlassBackdrop.current
    val capturePopup = role == GlassRole.MODAL && tokens.liveBlur
    DisposableEffect(popupBackdrop, capturePopup) {
        if (capturePopup) popupBackdrop?.attach()
        onDispose { if (capturePopup) popupBackdrop?.detach() }
    }
    val backdrop = if (role == GlassRole.MODAL) popupBackdrop?.state else LocalGlassBackdrop.current
    // Arc 10.2: a pop-up takes the player's see-through body only while the player is open.
    val playback = playerGlass(role, com.nuvio.tv.ui.v2.appearance.LocalResolvedAppearance.current?.playbackActive == true, ObsidianGlass.inPlayer())
    val smoke = LocalGlassVideoSmoke.current.takeIf { !playback && role != GlassRole.MODAL && !ModTrailerGlass.live }
    val smoked = if (smoke != null) remember(smoke) { derivedStateOf { smoke.value >= 1f } }.value else false
    val source = (hazeState ?: backdrop).takeIf {
        bodyScale > 0f && // Nuvio Mod: no glass body shown (unselected player button): no blur layer either
        !smoked && !neutralBackdrop && tokens.liveBlur && role != GlassRole.CARD_FOCUS &&
            (it === popupBackdrop?.state || it?.areas?.isNotEmpty() == true)
    }
    // A control inside another glass (source rows, switches and buttons on a settings card) draws no glass of its own:
    // under it is already glass, so a second body is invisible except for its edges, and every one ran its own blur.
    // Only its focus highlight shows (drawn by its highlight owner). Found from the layout tree when it attaches.
    val nested = remember { androidx.compose.runtime.mutableStateOf(false) }
    val inGlass = role == GlassRole.CONTROL && nested.value
    // Nuvio Mod: a pop-up's glass shows the page as Android's dialog dim leaves it around the pop-up (the blur reads the
    // page before the dim): without it the pop-up was lighter and more see-through than the page around it (her report).
    val dialogDim = if (role == GlassRole.MODAL && !playback) modDialogDim() else 0f
    val bodyAlpha = when {
        inGlass -> 0f
        source != null -> ModLook.dimmed(ModLook.GLASS_FROSTED, dialogDim)
        playback -> ModLook.playerGlass(role) // over the video (never blurred): see-through
        else -> ModLook.dimmed(ModLook.GLASS_PLAIN, dialogDim)
    } * bodyScale
    // The dark layer is drawn inside the blur, so both are cut by the same edge. Drawn over it as a separate fill, its
    // soft-edged rounding let the hard-edged blur show at the curves as thin light arcs (her screenshots: switches, lock
    // buttons, source rows).
    val blur = if (source != null && !inGlass) Modifier.hazeEffect(state = source) {
        backgroundColor = Color(0xFF080A0C)
        modGlassBlur()
        tints = listOf(dev.chrisbanes.haze.HazeTint(ModLook.GlassTint.copy(alpha = bodyAlpha)))
    } else Modifier
    // Nuvio Mod: a control's visible glass body would cover the highlight its owner draws under the content
    // (ModHighlightSlot): the glass draws it on its body instead, under the text, and the owner leaves it.
    // A state, so the glass redraws when its owner changes or leaves (a held array kept the last highlight drawn: her
    // video 2026-12-30, tabs stayed lit after focus left). Arc's own `focused` here is not used: Arc also passes
    // "selected" through it (filter pills), so only a real owner's highlight is drawn.
    val owner = remember { androidx.compose.runtime.mutableStateOf<ModHighlightSlot?>(null) }
    val claims = role == GlassRole.CONTROL && bodyAlpha > 0f && !inGlass
    androidx.compose.runtime.SideEffect { owner.value?.byGlass = claims }
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    val ownerReader = Modifier.modifierLocalConsumer {
        val slot = ModHighlightLocal.current
        if (owner.value !== slot) { owner.value?.byGlass = false; owner.value = slot }
        slot?.byGlass = claims
    }
    return then(ownerReader).then(ModGlassProbe(nested, role == GlassRole.CONTROL)).then(ModGlassMark)
        .clip(shape)
        .then(blur)
        // Not cut to the shape again: the clip above already rounds it. Cut twice, the corners' edge pixels got half the
        // dark layer over the blurred picture and showed as thin light arcs (her screenshot, toggles and lock buttons).
        .then(if ((source != null && !inGlass) || bodyAlpha <= 0f) Modifier else Modifier.background(ModLook.GlassTint.copy(alpha = bodyAlpha)))
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                val smokeAmount = smoke?.value ?: 0f
                if (smokeAmount > 0f && bodyAlpha < ModLook.GLASS_PLAIN) {
                    drawOutline(outline, ModLook.GlassTint, alpha = 0.8f * smokeAmount)
                }
                val slot = owner.value
                if (slot != null && slot !== ModInsideControl && claims && !slot.byBody) { // an Arc control's body under this glass draws it nearer the content
                    slot.byGlass = true
                    drawModSoftHighlight(outline, slot.amount(), slot.fill) // Nuvio Mod: on the glass, under the content
                }
                drawContent()
            }
        }
}

/** Nuvio Mod: marks a glass surface in the layout tree, so a control inside it knows (see [ModGlassProbe]). */
private object ModGlassKey

private class ModGlassMarkNode : Modifier.Node(), androidx.compose.ui.node.TraversableNode {
    override val traverseKey: Any get() = ModGlassKey
}

private object ModGlassMark : androidx.compose.ui.node.ModifierNodeElement<ModGlassMarkNode>() {
    override fun create() = ModGlassMarkNode()
    override fun update(node: ModGlassMarkNode) = Unit
    override fun hashCode() = 0x6d676c73
    override fun equals(other: Any?) = other === this
}

/** Nuvio Mod: a control's glass asks, when it attaches, whether a glass surface encloses it ([nested]). */
private class ModGlassProbeNode(var nested: androidx.compose.runtime.MutableState<Boolean>, var active: Boolean) : Modifier.Node() {
    override fun onAttach() { check() }
    fun check() {
        val inside = active && findNearestAncestor(ModGlassKey) != null
        if (nested.value != inside) nested.value = inside
    }
}

private data class ModGlassProbe(val nested: androidx.compose.runtime.MutableState<Boolean>, val active: Boolean) :
    androidx.compose.ui.node.ModifierNodeElement<ModGlassProbeNode>() {
    override fun create() = ModGlassProbeNode(nested, active)
    override fun update(node: ModGlassProbeNode) { node.nested = nested; node.active = active; if (node.isAttached) node.check() }
}

/** Nuvio Mod: how much Android dims the page behind the dialog window this is drawn in (0 outside a dialog). */
@Composable
internal fun modDialogDim(): Float {
    val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return 0f
    val attributes = window.attributes
    return if (attributes.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) attributes.dimAmount.coerceIn(0f, 1f) else 0f
}
