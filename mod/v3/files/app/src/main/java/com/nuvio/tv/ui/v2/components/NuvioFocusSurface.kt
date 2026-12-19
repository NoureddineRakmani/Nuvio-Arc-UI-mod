package com.nuvio.tv.ui.v2.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.quality.LocalGlassTokens
import androidx.compose.ui.draw.drawWithContent

/** Decorates an existing focus target without adding another focus node or measuring again. */
@Composable
/**
 * [hardwareShadow] false for see-through glass: a hardware shadow shows through it as a polygon.
 * [over] draws on top of the focus edge, inside the focus layer, unclipped.
 */
fun Modifier.nuvioV2Focus(focused: Boolean, shape: Shape, accentOverride: Color? = null, hardwareShadow: Boolean = true, stationary: Boolean = false,
    landing: (() -> Int)? = null,
    over: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
    wash: Boolean = true): Modifier { // Nuvio Mod: wash
    if (stationary && !focused) return this
    val appearance = LocalV2Appearance.current ?: return this
    // Nuvio Mod: same idea as the top menu bar. The focused item gets a neutral white highlight;
    // no coloured ring, no glow, no moving glints, no lift. Items that move still grow slightly.
    val transform = FocusTransform.forStyle(appearance.focusStyle)
    val shadowDp = LocalGlassTokens.current.shadowDp
    val density = LocalDensity.current
    val progress = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (stationary) androidx.compose.animation.core.snap() // Nuvio Mod: the one grow timing (ModLook)
            else tween(if (focused) ModLook.GROW_IN_MS else ModLook.GROW_OUT_MS, easing = ModLook.GrowEasing),
        label = "modV2Focus"
    )
    // Nuvio Mod: the highlight leaves at once (it faded out over 160 ms: the old item lingered, "slow and heavy"); it still
    // comes in over FocusResponseMs. The grow/shrink keeps [progress].
    val modGlow = animateFloatAsState(if (focused) 1f else 0f,
        if (focused && !stationary) tween(V2Motion.FocusResponseMs) else androidx.compose.animation.core.snap(), label = "modV2FocusGlow")
    val transformLayer = if (stationary) Modifier else Modifier.graphicsLayer {
        val p = progress.value
        scaleX = 1f + (ModLook.growFor(size.width, this.density, transform.scale) - 1f) * p // Nuvio Mod: wide items grow less (ModLook)
        scaleY = scaleX
        shadowElevation = if (hardwareShadow) shadowDp * density.density * p else 0f
        this.shape = shape
        clip = false
        ambientShadowColor = Color.Black
        spotShadowColor = Color.Black
    }
    // Nuvio Mod: no highlight wash; Arc's decoration (if any) still drawn on top.
    if (!wash) return if (over == null) then(transformLayer) else then(transformLayer).drawWithContent { drawContent(); over(this) }
    return then(transformLayer).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawWithContent {
            drawContent()
            drawModSoftHighlight(outline, modGlow.value) // Nuvio Mod: was progress.value
            over?.invoke(this)
        }
    }
}

/** True when the V2 focus is the clear glass edge, which each card draws on itself. */
@Composable
fun v2FocusDrawsOwnEdge(): Boolean {
    val appearance = LocalV2Appearance.current ?: return true
    return usesClearGlassTheme() && appearance.focusStyle != com.nuvio.tv.domain.model.FocusStyle.OUTLINE
}
