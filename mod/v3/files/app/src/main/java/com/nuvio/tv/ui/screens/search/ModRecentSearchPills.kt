package com.nuvio.tv.ui.screens.search

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.v2.appearance.LocalV2Appearance
import com.nuvio.tv.ui.v2.components.modButtonScale
import com.nuvio.tv.ui.v2.components.modPillHighlight

/** Nuvio Mod: recent searches as a single line of pills under the search field. */
@Composable
internal fun ModRecentSearchPills(
    recentSearches: List<String>,
    onSearchSelected: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSectionFocusChanged: (Boolean) -> Unit,
    clearHistoryFocusRequester: FocusRequester,
    firstPillFocusRequester: FocusRequester,
    upFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)
    val pillColors = ButtonDefaults.colors(
        containerColor = Color.White.copy(alpha = 0.08f),
        contentColor = NuvioTheme.colors.TextSecondary,
        focusedContainerColor = if (LocalV2Appearance.current != null) Color.White.copy(alpha = 0.08f) else NuvioTheme.colors.FocusBackground, // Nuvio Mod: v2 = the highlight; classic = Arc's focus fill + ring
        focusedContentColor = NuvioTheme.colors.TextPrimary
    )
    val pillBorder = ButtonDefaults.border(focusedBorder = androidx.tv.material3.Border(NuvioTheme.focusRing.border(2.dp), shape = pillShape)) // Nuvio Mod: Arc's ring (invisible in v2)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusGroup()
            .onFocusChanged { state -> onSectionFocusChanged(state.hasFocus || state.isFocused) },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        recentSearches.take(6).forEachIndexed { index, recentQuery ->
            key(recentQuery) {
                var pillFocused by remember { mutableStateOf(false) }
                Button(
                    onClick = { onSearchSelected(recentQuery) },
                    modifier = (if (index == 0) Modifier.focusRequester(firstPillFocusRequester) else Modifier)
                        .focusProperties { up = upFocusRequester } // Nuvio Mod: Up from any pill goes to the mic (field when there is none)
                        .onFocusChanged { pillFocused = it.isFocused }
                        .modPillHighlight(pillFocused, pillShape),
                    shape = ButtonDefaults.shape(pillShape),
                    colors = pillColors,
                    border = pillBorder,
                    scale = ButtonDefaults.scale(focusedScale = modButtonScale(1.1f)), // Nuvio Mod: buttons don't grow
                ) {
                    Text(text = recentQuery, maxLines = 1)
                }
            }
        }
        var clearFocused by remember { mutableStateOf(false) }
        Button(
            onClick = onClearHistory,
            modifier = Modifier.focusRequester(clearHistoryFocusRequester)
                .focusProperties { up = upFocusRequester } // Nuvio Mod: Up goes to the mic
                .onFocusChanged { clearFocused = it.isFocused }
                .modPillHighlight(clearFocused, pillShape),
            shape = ButtonDefaults.shape(pillShape),
            colors = pillColors,
            border = pillBorder,
            scale = ButtonDefaults.scale(focusedScale = modButtonScale(1.1f)), // Nuvio Mod: buttons don't grow
        ) {
            Text(text = stringResource(R.string.search_recent_clear), maxLines = 1)
        }
    }
}
