package com.nuvio.tv.ui.screens.addon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.light.ClickableSurfaceDefaults
import com.nuvio.tv.ui.screens.settings.ModSettingsPane
import com.nuvio.tv.ui.screens.settings.ModSettingsPanes
import com.nuvio.tv.ui.screens.settings.settingsItemColor
import com.nuvio.tv.ui.screens.settings.settingsItemShape
import com.nuvio.tv.ui.screens.settings.settingsSubmenuCardColor
import com.nuvio.tv.ui.screens.settings.settingsSubmenuFocusColor
import com.nuvio.tv.ui.screens.settings.settingsSubmenuSurface
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.light.Surface

/**
 * Nuvio Mod (her ask 2026-12-30): the Addons page's secondary actions on one line, under the address bar: manage from the
 * phone, the Home catalogue order, Collections, refresh. Short labels, no explanations; the two Home actions stay on the
 * Content Discovery page too. Catalogue order and Collections open in the settings pane, over this page (Back returns
 * here, [ModSettingsPanes]); outside the pane they are not offered (no way there from a full-screen page).
 */
@Composable
internal fun ModAddonActionsRow(
    onManageFromPhone: () -> Unit,
    manageFromPhoneFocus: FocusRequester,
    onManageFromPhoneFocus: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    refreshed: Boolean,
    refreshModifier: Modifier
) {
    val inPane = ModSettingsPanes.inPane()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
        ModAddonAction(Icons.Default.QrCode2, stringResource(R.string.mod_addon_from_phone), onManageFromPhone,
            Modifier.focusRequester(manageFromPhoneFocus).onFocusChanged { onManageFromPhoneFocus(it.isFocused) })
        if (inPane) {
            ModAddonAction(Icons.Default.Reorder, stringResource(R.string.mod_addon_catalogs),
                { ModSettingsPanes.openOver(ModSettingsPane.CATALOG_ORDER) })
            ModAddonAction(Icons.Default.FolderOpen, stringResource(R.string.collections_card_title),
                { ModSettingsPanes.openOver(ModSettingsPane.COLLECTIONS) })
        }
        ModAddonAction(if (refreshed) Icons.Default.Check else Icons.Default.Refresh,
            stringResource(if (refreshed) R.string.mod_addon_refreshed else R.string.mod_addon_refresh), onRefresh, refreshModifier)
    }
}

/** One compact action: icon and short label on the settings' own standalone surface. */
@Composable
private fun RowScope.ModAddonAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = settingsItemShape()
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f).settingsSubmenuSurface().then(modifier),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = settingsSubmenuCardColor(settingsItemColor(NuvioTheme.colors.BackgroundCard)),
            focusedContainerColor = settingsSubmenuFocusColor(NuvioTheme.colors.FocusBackground)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.md, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = NuvioTheme.colors.TextSecondary)
            Spacer(Modifier.width(NuvioTheme.spacing.sm))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = NuvioTheme.colors.TextPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
