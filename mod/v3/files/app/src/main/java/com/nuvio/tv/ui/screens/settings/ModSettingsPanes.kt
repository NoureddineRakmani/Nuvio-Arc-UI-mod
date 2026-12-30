package com.nuvio.tv.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.nuvio.tv.ui.screens.addon.AddonManagerScreen
import com.nuvio.tv.ui.screens.addon.CatalogOrderScreen
import com.nuvio.tv.ui.screens.collection.CollectionManagementScreen
import com.nuvio.tv.ui.v2.components.ModLook

/** Nuvio Mod: Arc's pages that left Settings for a screen of their own; here they open in the settings pane. */
internal enum class ModSettingsPane { ADDONS, CATALOG_ORDER, COLLECTIONS }

/**
 * Nuvio Mod (her request): Addons, the Home catalogue order and Collections open on the right, with the settings menu
 * still showing, like every other settings page. Each row's click calls [open]; the settings pane draws the page while
 * it is open on that menu entry ([shown]); Back closes it and the entry's page comes back.
 */
internal object ModSettingsPanes {
    private val LocalInPane = staticCompositionLocalOf { false }

    /** True inside one of these pages drawn in the pane: Arc's full-screen backdrop, frame and fill stay off there. */
    @Composable
    @ReadOnlyComposable
    fun inPane(): Boolean = LocalInPane.current

    private var open by mutableStateOf<Pair<SettingsCategory, ModSettingsPane>?>(null)
    /** A collection opens its editor as its own screen; set by the navigation host. */
    var openCollectionEditor: ((String?) -> Unit)? = null
    private var leavingForEditor = false

    /** The page this one was opened over (Addons' own Catalogue order / Collections buttons): Back returns to it. */
    private var under: Pair<SettingsCategory, ModSettingsPane>? = null
    /** Set while one page hands over to another, so the page leaving doesn't close the pane. */
    private var handing = false

    fun open(entry: SettingsCategory, pane: ModSettingsPane) {
        val now = open
        if (now != null && now.first == entry && now.second != pane) { under = now; handing = true }
        open = entry to pane
    }

    /** Opens [pane] over the page open now, on the same menu entry (Back comes back to it). */
    fun openOver(pane: ModSettingsPane) { open?.let { open(it.first, pane) } }

    fun shown(entry: SettingsCategory): ModSettingsPane? = open?.takeIf { it.first == entry }?.second

    /** Back: to the page it was opened over, or the menu entry's own page. */
    private fun close() {
        val back = under
        under = null
        if (back != null) handing = true
        open = back
    }

    @Composable
    fun Draw(pane: ModSettingsPane) {
        DisposableEffect(pane) {
            onDispose {
                when {
                    handing -> handing = false
                    !leavingForEditor -> { under = null; open = null } // another menu entry or leaving Settings closes it
                }
            }
        }
        leavingForEditor = false
        BackHandler { close() }
        Box(Modifier.fillMaxSize().clip(ModLook.Corner)) {
          CompositionLocalProvider(LocalInPane provides true) {
            when (pane) {
                ModSettingsPane.ADDONS -> AddonManagerScreen(onBackPress = ::close)
                ModSettingsPane.CATALOG_ORDER -> CatalogOrderScreen(onBackPress = ::close)
                ModSettingsPane.COLLECTIONS -> CollectionManagementScreen(
                    onNavigateToEditor = { id -> leavingForEditor = true; openCollectionEditor?.invoke(id) },
                    onBack = ::close
                )
            }
          }
        }
    }
}
