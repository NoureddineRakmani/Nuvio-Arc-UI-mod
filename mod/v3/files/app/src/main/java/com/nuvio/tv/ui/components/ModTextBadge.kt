package com.nuvio.tv.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.LocalTextStyle
import com.nuvio.tv.ui.v2.components.ModLook
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.Text
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding

// Nuvio Mod: kept out of Arc's SourceBadgeRow.kt.

@Composable
internal fun ModTextBadge(name: String, color: Color) {
    val shape = RoundedCornerShape(com.nuvio.tv.ui.v2.components.ModLook.DETAIL_BADGE_RADIUS)
    Box(
        modifier = Modifier
            .height(com.nuvio.tv.ui.v2.components.ModLook.DETAIL_BADGE_HEIGHT)
            .border(com.nuvio.tv.ui.v2.components.ModLook.DETAIL_BADGE_OUTLINE, color, shape)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name,
            fontSize = com.nuvio.tv.ui.v2.components.ModLook.DETAIL_BADGE_TEXT_SIZE,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            style = androidx.tv.material3.LocalTextStyle.current,
            color = color,
            maxLines = 1
        )
    }
}
