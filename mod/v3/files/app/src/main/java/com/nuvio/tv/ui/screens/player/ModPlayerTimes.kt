package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.ui.v2.components.ModLook

/**
 * Nuvio Mod: elapsed and remaining time side by side, "1:02:03 / −45:00": the elapsed time bright, the remaining time
 * quieter, a slash between. Digits keep one width (tabular figures) so the line does not shift as the seconds change.
 * Hidden under the seek pictures, like the title (they show their own time).
 */
@Composable
internal fun ModPlayerTimes(elapsed: String, remaining: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Row(modifier.hideUnderSeekThumbnails(), horizontalArrangement = Arrangement.spacedBy(ModLook.PLAYER_TIME_SPACING), verticalAlignment = Alignment.CenterVertically) {
        Text(elapsed, style = style, color = Color.White.copy(alpha = ModLook.PLAYER_TIME_ELAPSED), maxLines = 1)
        Text("/", style = style, color = Color.White.copy(alpha = ModLook.PLAYER_TIME_SEPARATOR), maxLines = 1)
        Text("−$remaining", style = style, color = Color.White.copy(alpha = ModLook.PLAYER_TIME_REMAINING), maxLines = 1)
    }
}

/** Nuvio Mod: lays the times right under the progress bar (at [gap] below its box), taking no room of their own, so the
 *  buttons under the bar do not move (her ask, 2026-12-19). */
internal fun Modifier.modUnderBar(gap: Dp): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(p.width, 0) { p.place(0, gap.roundToPx()) }
}
