@file:OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)

package com.nuvio.tv.ui.v2.components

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

enum class GlassRole { NAVIGATION, CONTROL, PANEL, MODAL, HUD, CARD_FOCUS, TOOLTIP }

val LocalGlassBackdrop = staticCompositionLocalOf<HazeState?> { null }

/** 0..1 while moving video replaces the glass source behind a surface; null everywhere else. */
val LocalGlassVideoSmoke = compositionLocalOf<State<Float>?> { null }

/** Attach to background layers; compatible trailer textures join only at Maximum quality. */
@Composable
fun Modifier.v2GlassSource(): Modifier {
    val state = LocalGlassBackdrop.current
    return if (state != null && LocalGlassTokens.current.liveBlur &&
        LocalV2Appearance.current?.visualStyle?.blursPage == true) hazeSource(state) else this
}

/** One bounded blur policy shared by surfaces. Playback continues to use static tokens. */
fun Modifier.v2GlassBlur(role: GlassRole, tokens: GlassQualityTokens, state: HazeState?, refreshVideo: Boolean = false): Modifier {
    val allowed = role != GlassRole.CARD_FOCUS
    if (!allowed || !tokens.liveBlur || state == null) return this
    return hazeEffect(state = state) {
        backgroundColor = Color(0xFF080A0C)
        tints = listOf(HazeTint(Color.Transparent))
        blurRadius = tokens.blurRadiusDp.dp
        inputScale = HazeInputScale.Fixed(tokens.inputScale)
        noiseFactor = tokens.noise
        // TextureView can update without a Compose state change. Refresh attached
        // Maximum effects on their window's draw, including cross-window dialogs.
        forceInvalidateOnPreDraw = tokens.edgeLayers >= 3 && refreshVideo
    }
}

/** Smoked glass remains useful without blur; screens choose a role, never blur parameters. */
@Composable
fun NuvioGlassSurface(
    role: GlassRole,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp),
    hazeState: HazeState? = null,
    playerPanel: Boolean = false,
    stoneCard: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.nuvioGlass(role, focused, shape, hazeState, playerPanel = playerPanel, stoneCard = stoneCard), content = content)
}

@Composable
fun Modifier.nuvioGlass(
    role: GlassRole,
    focused: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp),
    hazeState: HazeState? = null,
    trailingEdgeOnly: Boolean = false,
    neutralBackdrop: Boolean = false,
    clipContent: Boolean = true,
    /** A player side panel: smoked stone in Obsidian while a film plays. */
    playerPanel: Boolean = false,
    /** A settings card, side panel or drop-down: Obsidian's stone and cut edge, with nothing moving (no focus light, no glint). */
    stoneCard: Boolean = false,
    bodyScale: Float = 1f // Nuvio Mod: how much of the glass body shows (player buttons: 0 until selected)
): Modifier {
    return nuvioGlassMod(role, focused, shape, hazeState, neutralBackdrop, bodyScale) // Nuvio Mod: the app's one glass, player included
}

/**
 * Nuvio Mod: the app's one glass (values in ModLook): the blurred page under a flat dark layer, no rims,
 * and no highlight of its own ([focused] is ignored: the highlight has one owner, nuvioV2Focus / modFocusHighlight /
 * modPillHighlight, so it is never drawn twice),
 * reflections or tint. Blur follows Arc's quality switch (off in the player, where the glass is see-through);
 * a playing trailer behind a surface (not in the glass source) turns it plain, as in Arc.
 */
@Composable
private fun Modifier.nuvioGlassMod(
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
    val playback = com.nuvio.tv.ui.v2.appearance.LocalResolvedAppearance.current?.playbackActive == true
    val smoke = LocalGlassVideoSmoke.current.takeIf { !playback && role != GlassRole.MODAL && !ModTrailerGlass.live }
    val smoked = if (smoke != null) remember(smoke) { derivedStateOf { smoke.value >= 1f } }.value else false
    val source = (hazeState ?: backdrop).takeIf {
        bodyScale > 0f && // Nuvio Mod: no glass body shown (unselected player button): no blur layer either
        !smoked && !neutralBackdrop && tokens.liveBlur && role != GlassRole.CARD_FOCUS &&
            (it === popupBackdrop?.state || it?.areas?.isNotEmpty() == true)
    }
    val blur = if (source != null) Modifier.hazeEffect(state = source) {
        backgroundColor = Color(0xFF080A0C)
        modGlassBlur()
    } else Modifier
    val bodyAlpha = when {
        source != null -> ModLook.GLASS_FROSTED
        playback -> ModLook.playerGlass(role) // over the video (never blurred): see-through
        else -> ModLook.GLASS_PLAIN
    } * bodyScale
    return clip(shape)
        .then(blur)
        .background(ModLook.GlassTint.copy(alpha = bodyAlpha), shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                val smokeAmount = smoke?.value ?: 0f
                if (smokeAmount > 0f && bodyAlpha < ModLook.GLASS_PLAIN) {
                    drawOutline(outline, ModLook.GlassTint, alpha = 0.8f * smokeAmount)
                }
                drawContent()
            }
        }
}

/**
 * The body with the tint and the reflection composited over it once into a small bitmap, stretched over the card
 * as one texture fill. Null where that cannot match the separate fills.
 */
internal fun glassOneFill(
    body: Brush,
    tintStops: List<Color>?,
    tintAlpha: Float,
    reflection: Brush?,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection
): Brush? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return null
    if (body !is ShaderBrush || size.width <= 0f || size.height <= 0f) return null
    val tint = if (tintStops != null) glassTintStops(tintStops, tintAlpha) ?: return null else null
    val layers = buildList {
        add(body)
        if (tint != null) add(Brush.linearGradient(tint))
        if (reflection != null) add(reflection as? ShaderBrush ?: return null)
    }
    if (layers.size < 2) return null
    val columns = glassFillGrid(size.width)
    val rows = glassFillGrid(size.height)
    val key = glassFillKey(columns, rows, size, body, tint, reflection)
    val bitmap = synchronized(glassFillCache) { glassFillCache.get(key) }
        ?: bakeGlassFill(layers, columns, rows, size, density, layoutDirection).also { baked ->
            synchronized(glassFillCache) { glassFillCache.put(key, baked) }
        }
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader =
            BitmapShader(bitmap, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    filterMode = BitmapShader.FILTER_MODE_LINEAR
                }
                setLocalMatrix(android.graphics.Matrix().apply {
                    setTranslate(-.5f, -.5f)
                    postScale(size.width / (columns - 1), size.height / (rows - 1))
                })
            }
    }
}

/**
 * What decides a baked fill's texels. Size-relative gradients depend on the grid and, for diagonal ones, on the
 * card's aspect, so the size is kept to the nearest pixel. Brushes compare by value (gradient colours, stops and
 * geometry); the tint enters as its stops with the alpha already baked in.
 */
internal data class GlassFillKey(
    val columns: Int,
    val rows: Int,
    val width: Int,
    val height: Int,
    val body: Brush,
    val tint: List<Color>?,
    val reflection: Brush?
)

internal fun glassFillKey(columns: Int, rows: Int, size: Size, body: Brush, tint: List<Color>?, reflection: Brush?) =
    GlassFillKey(columns, rows, kotlin.math.round(size.width).toInt(), kotlin.math.round(size.height).toInt(),
        body, tint, reflection)

/** Small, access-ordered and process-wide, so recompositions and equal cards reuse one uploaded texture. */
internal class GlassFillCache<V : Any>(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<GlassFillKey, V>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<GlassFillKey, V>?) = size > maxEntries
    }
    fun get(key: GlassFillKey): V? = map[key]
    fun put(key: GlassFillKey, value: V) { map[key] = value }
    val size: Int get() = map.size
}

private val glassFillCache = GlassFillCache<android.graphics.Bitmap>(48)

private fun bakeGlassFill(
    layers: List<Brush>,
    columns: Int,
    rows: Int,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection
): android.graphics.Bitmap {
    val texelWidth = size.width / (columns - 1)
    val texelHeight = size.height / (rows - 1)
    val image = ImageBitmap(columns, rows)
    // Texel centres land on the card's edges and evenly between, so stretching reproduces each linear span exactly.
    val canvas = Canvas(image).apply {
        translate(.5f, .5f)
        scale(1f / texelWidth, 1f / texelHeight)
    }
    CanvasDrawScope().draw(density, layoutDirection, canvas, size) {
        val cover = Size(size.width + texelWidth * 2, size.height + texelHeight * 2)
        // Shaders sized to the card, not to the slightly larger rect that covers the edge texels.
        layers.forEach { drawRect(ShaderBrush((it as ShaderBrush).createShader(size)), Offset(-texelWidth, -texelHeight), cover) }
    }
    return android.graphics.Bitmap.createBitmap(image.asAndroidBitmap(), 0, 0, columns, rows)
}

/** Texels along one side of the baked fill: one per pixel on small cards, at most 64. */
internal fun glassFillGrid(px: Float): Int = kotlin.math.ceil(px).toInt().coerceIn(2, 64)

/** The accent tint, plus the focus tint drawn over it with the same brush, as one alpha. */
internal fun glassAccentTintAlpha(focused: Boolean): Float = if (focused) 1f - (1f - .20f) * (1f - .16f) else .09f

/** Tint stops with the fill alpha baked in; null unless every stop is opaque, where one fill matches the two exactly. */
internal fun glassTintStops(tintStops: List<Color>, tintAlpha: Float): List<Color>? {
    val first = tintStops.firstOrNull() ?: return null
    if (tintStops.any { it.alpha != 1f }) return null
    return (if (tintStops.size == 1) listOf(first, first) else tintStops).map { it.copy(alpha = it.alpha * tintAlpha) }
}
