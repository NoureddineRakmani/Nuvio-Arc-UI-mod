// Nuvio Mod: reading the TV library's own colours and shape (internal there) keeps callers unchanged; if an update of the
// library or of Kotlin closes this door, the compile fails here, in this one file.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.v3

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ButtonBorder
import androidx.tv.material3.ButtonColors
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ButtonGlow
import androidx.tv.material3.ButtonScale
import androidx.tv.material3.ButtonShape
import androidx.tv.material3.CardBorder
import androidx.tv.material3.CardColors
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CardGlow
import androidx.tv.material3.CardScale
import androidx.tv.material3.CardShape
import androidx.tv.material3.ClickableSurfaceBorder
import androidx.tv.material3.ClickableSurfaceColors
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ClickableSurfaceGlow
import androidx.tv.material3.ClickableSurfaceScale
import androidx.tv.material3.ClickableSurfaceShape
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.SelectableSurfaceBorder
import androidx.tv.material3.SelectableSurfaceColors
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.SelectableSurfaceGlow
import androidx.tv.material3.SelectableSurfaceScale
import androidx.tv.material3.SelectableSurfaceShape
import androidx.tv.material3.SurfaceColors
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.IconButtonDefaults
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.modFocusHighlight

/*
 * Nuvio Mod, interface "v3": the one place that decides how a button looks. Same names, arguments and overloads as the
 * TV library's, so at build time mod/look.py points every file's import of the library's Button, Card, Surface and
 * IconButton here: they are the default everywhere, Arc's future buttons included, and no screen is edited for its
 * buttons. Only calls that draw a look of their own stay the library's. Outside Nuvio v2 they are the library's own.
 */

/** A focused button's two colours: the highlight's own, except a main/chosen button, which keeps its accent. */
private class Look(val container: Color, val content: Color, val fill: Boolean)

@Composable
private fun look(rest: Color, focused: Color, focusedContent: Color): Look {
    val c = NuvioTheme.colors
    val accent = rest == c.Secondary || rest == c.Primary
    return when {
        accent -> Look(if (focused == c.Secondary || focused == c.SecondaryVariant || focused == c.Primary) focused else rest, focusedContent, false)
        // Same colour focused or not (a colour swatch, a comment card): it keeps it, the highlight alone shows focus.
        focused == Color.Transparent || focused == rest -> Look(focused, focusedContent, true)
        // Arc's fill is already under the highlight (fill = false), or it would count twice.
        else -> Look(c.FocusBackground, if (focusedContent == c.Error) focusedContent else c.TextPrimary, false)
    }
}

@Composable
private fun buttonLook(c: ButtonColors): Pair<ButtonColors, Boolean> {
    val l = look(c.containerColor, c.focusedContainerColor, c.focusedContentColor)
    return ButtonDefaults.colors(
        containerColor = c.containerColor, contentColor = c.contentColor,
        focusedContainerColor = l.container, focusedContentColor = l.content,
        pressedContainerColor = l.container, pressedContentColor = l.content,
        disabledContainerColor = c.disabledContainerColor, disabledContentColor = c.disabledContentColor
    ) to l.fill
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    scale: ButtonScale = ButtonDefaults.scale(),
    glow: ButtonGlow = ButtonDefaults.glow(),
    shape: ButtonShape = ButtonDefaults.shape(),
    colors: ButtonColors = ButtonDefaults.colors(),
    tonalElevation: Dp = 0.dp,
    border: ButtonBorder = ButtonDefaults.border(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    if (LocalV2Appearance.current == null) {
        androidx.tv.material3.Button(onClick, modifier, onLongClick, enabled, scale, glow, shape, colors, tonalElevation, border, contentPadding, interactionSource, content)
        return
    }
    val (own, fill) = buttonLook(colors)
    androidx.tv.material3.Button(onClick, modifier.modFocusHighlight(shape.focusedShape, fill, enabled), onLongClick, enabled,
        ButtonDefaults.scale(focusedScale = 1f), glow, shape, own, tonalElevation, border, contentPadding, interactionSource, content)
}

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    scale: ButtonScale = IconButtonDefaults.scale(),
    glow: ButtonGlow = IconButtonDefaults.glow(),
    shape: ButtonShape = IconButtonDefaults.shape(),
    colors: ButtonColors = IconButtonDefaults.colors(),
    border: ButtonBorder = IconButtonDefaults.border(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit
) {
    if (LocalV2Appearance.current == null) {
        androidx.tv.material3.IconButton(onClick, modifier, onLongClick, enabled, scale, glow, shape, colors, border, interactionSource, content)
        return
    }
    val (own, fill) = buttonLook(colors)
    androidx.tv.material3.IconButton(onClick, modifier.modFocusHighlight(shape.focusedShape, fill, enabled), onLongClick, enabled,
        IconButtonDefaults.scale(focusedScale = 1f), glow, shape, own, border, interactionSource, content)
}

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: CardShape = CardDefaults.shape(),
    colors: CardColors = CardDefaults.colors(),
    scale: CardScale = CardDefaults.scale(),
    border: CardBorder = CardDefaults.border(),
    glow: CardGlow = CardDefaults.glow(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalV2Appearance.current == null) {
        androidx.tv.material3.Card(onClick, modifier, onLongClick, shape, colors, scale, border, glow, interactionSource, content)
        return
    }
    val l = look(colors.containerColor, colors.focusedContainerColor, colors.focusedContentColor)
    val own = CardDefaults.colors(
        containerColor = colors.containerColor, contentColor = colors.contentColor,
        focusedContainerColor = l.container, focusedContentColor = l.content,
        pressedContainerColor = l.container, pressedContentColor = l.content
    )
    androidx.tv.material3.Card(onClick, modifier.modFocusHighlight(shape.focusedShape, l.fill), onLongClick, shape, own,
        CardDefaults.scale(focusedScale = 1f), border, glow, interactionSource, content)
}

@Composable
fun Surface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    tonalElevation: Dp = 0.dp,
    shape: ClickableSurfaceShape = ClickableSurfaceDefaults.shape(),
    colors: ClickableSurfaceColors = ClickableSurfaceDefaults.colors(),
    scale: ClickableSurfaceScale = ClickableSurfaceDefaults.scale(),
    border: ClickableSurfaceBorder = ClickableSurfaceDefaults.border(),
    glow: ClickableSurfaceGlow = ClickableSurfaceDefaults.glow(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit
) {
    if (LocalV2Appearance.current == null) {
        androidx.tv.material3.Surface(onClick, modifier, onLongClick, enabled, tonalElevation, shape, colors, scale, border, glow, interactionSource, content)
        return
    }
    val l = look(colors.containerColor, colors.focusedContainerColor, colors.focusedContentColor)
    val own = ClickableSurfaceDefaults.colors(
        containerColor = colors.containerColor, contentColor = colors.contentColor,
        focusedContainerColor = l.container, focusedContentColor = l.content,
        pressedContainerColor = l.container, pressedContentColor = l.content,
        disabledContainerColor = colors.disabledContainerColor, disabledContentColor = colors.disabledContentColor
    )
    androidx.tv.material3.Surface(onClick, modifier.modFocusHighlight(shape.focusedShape, l.fill, enabled), onLongClick, enabled, tonalElevation, shape, own,
        ClickableSurfaceDefaults.scale(focusedScale = 1f), border, glow, interactionSource, content)
}

/** A plain surface (nothing to press): the library's, unchanged. Here so one import serves every Surface of a file. */
@Composable
fun Surface(
    modifier: Modifier = Modifier,
    tonalElevation: Dp = 0.dp,
    shape: Shape = SurfaceDefaults.shape,
    colors: SurfaceColors = SurfaceDefaults.colors(),
    border: Border = Border.None, // = SurfaceDefaults.border (internal there)
    glow: Glow = Glow.None, // = SurfaceDefaults.glow (internal there)
    content: @Composable BoxScope.() -> Unit
) = androidx.tv.material3.Surface(modifier, tonalElevation, shape, colors, border, glow, content)

/** An on/off surface (selected): the library's, unchanged; the screens give these their look themselves. */
@Composable
fun Surface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    tonalElevation: Dp = 0.dp,
    shape: SelectableSurfaceShape = SelectableSurfaceDefaults.shape(),
    colors: SelectableSurfaceColors = SelectableSurfaceDefaults.colors(),
    scale: SelectableSurfaceScale = SelectableSurfaceDefaults.scale(),
    border: SelectableSurfaceBorder = SelectableSurfaceDefaults.border(),
    glow: SelectableSurfaceGlow = SelectableSurfaceDefaults.glow(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit
) = androidx.tv.material3.Surface(selected, onClick, modifier, enabled, onLongClick, tonalElevation, shape, colors, scale, border, glow,
    interactionSource, content)
