package com.nuvio.tv.ui.v3.light

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nuvio.tv.ui.light.ControlLook
import com.nuvio.tv.ui.light.PerState
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.ModLook

/*
 * Nuvio Mod: PG Prime's one "focused control" rule (her design 2026-12-30: like a CSS button:focus rule over Arc's
 * inline styles). Every Arc control (Button, Card, Surface, IconButton of com.nuvio.tv.ui.light, however a screen writes
 * it) is drawn by Arc's one control body, ui/light/LightControl.kt; a one-line edit there passes Arc's colours through
 * [modControlLook] before anything is drawn, and the body paints PG Prime's highlight in place of Arc's focused fill
 * (modPaintControlFill, ModLook.kt). Arc's screens keep choosing their colours call by call; the focused part is
 * decided here. Outside the Nuvio v2 interface (Arc's previews and tests) Arc's own look is kept.
 */

/** A focused control's fill and ink: PG Prime's highlight in place of Arc's fill, except a colour the control keeps (a
 *  main/chosen control's accent, a colour swatch), which Arc paints with the highlight's light on it. */
@Composable
private fun focusedPair(rest: Color, focused: Color, focusedContent: Color): Pair<Color, Color> {
    val c = NuvioTheme.colors
    val accent = rest == c.Secondary || rest == c.Primary
    return when {
        accent -> (if (focused == c.Secondary || focused == c.SecondaryVariant || focused == c.Primary) focused else rest) to focusedContent
        // Same visible colour focused or not (a colour swatch, a comment card): it keeps it.
        focused == rest && focused.alpha > 0f -> focused to focusedContent
        // Text and icons white, never another colour on focus (her rule 2026-12-30).
        else -> ModLook.HighlightFill to c.TextPrimary
    }
}

private val Still = PerState(1f, 1f, 1f, 1f, 1f)

/** Arc's look for a control with PG Prime's focused part: our fill and ink when focused or pressed, and no grow (the
 *  highlight shows focus). Called by Arc's control body for every control. */
@Composable
internal fun modControlLook(look: ControlLook): ControlLook {
    if (LocalV2Appearance.current == null) return look
    val (fill, ink) = focusedPair(look.fill.rest, look.fill.focused, look.ink.focused)
    return look.copy(
        fill = look.fill.copy(focused = fill, pressed = fill),
        ink = look.ink.copy(focused = ink, pressed = ink),
        scale = Still
    )
}
