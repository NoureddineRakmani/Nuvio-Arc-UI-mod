package com.nuvio.tv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp

@Immutable
class NuvioFocusRingStyle internal constructor(
    val solidColor: Color,
    private val gradientColors: List<Color>,
    // Nuvio Mod: the v2 interface shows focus with the highlight (ModLook): Arc's rings are invisible there. Where Arc
    // used this style to mark a selection, the mod's modSelectionRing (ModLook) draws it instead.
    private val modFocusRingsOff: Boolean = false
) {
    private val fullBrush = createThemeBrush(gradientColors)

    fun brush(alpha: Float = 1f): Brush {
        val normalizedAlpha = alpha.coerceIn(0f, 1f)
        if (normalizedAlpha == 1f) return fullBrush
        return createThemeBrush(gradientColors.map { color ->
            color.copy(alpha = color.alpha * normalizedAlpha)
        })
    }

    /** Nuvio Mod: the ring colour for rings Arc draws from a colour (invisible in v2, like [border]). */
    val modRingColor: Color get() = if (modFocusRingsOff) Color.Transparent else solidColor

    fun border(width: Dp, alpha: Float = 1f): BorderStroke {
        if (modFocusRingsOff) return BorderStroke(width, Color.Transparent) // Nuvio Mod: same width, nothing moves
        return BorderStroke(width, brush(alpha))
    }
}

fun ThemeColorPalette.accentBrush(): Brush = createThemeBrush(accentGradient)

internal fun createThemeBrush(colors: List<Color>): Brush {
    return if (colors.size == 1) {
        SolidColor(colors.first())
    } else {
        Brush.linearGradient(colors)
    }
}

internal fun createFocusRingStyle(palette: ThemeColorPalette, modFocusRingsOff: Boolean = false): NuvioFocusRingStyle { // Nuvio Mod: modFocusRingsOff
    return NuvioFocusRingStyle(
        solidColor = palette.focusRing,
        gradientColors = palette.focusRingGradient,
        modFocusRingsOff = modFocusRingsOff
    )
}
