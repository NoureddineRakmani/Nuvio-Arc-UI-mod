package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.domain.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Nuvio Mod: the fixed look (ModFixedAppearance) wins over any saved choice, and leaves the choices the mod keeps
 * (theme toggles, interface scale) as saved. Arc's stores keep their own codec; the app reads through [modFixed].
 */
class ModFixedAppearanceTest {
    @Test fun `any saved appearance reads as the mod's look`() {
        val saved = mutablePreferencesOf(
            stringPreferencesKey("visual_style") to "OBSIDIAN",
            stringPreferencesKey("navigation_style") to "FLOATING_SIDEBAR",
            stringPreferencesKey("glass_tint_mode") to "ARTWORK",
            stringPreferencesKey("settings_background") to "POSTERS",
            stringPreferencesKey("glass_preset") to "BALANCED"
        )
        val fixed = V2AppearancePreferenceStore.decode(saved).modFixed()
        assertEquals(VisualStyle.CINEMATIC_GLASS, fixed.visualStyle)
        assertEquals(NavigationStyle.TOP_NAVIGATION, fixed.navigationStyle)
        assertEquals(FocusStyle.OUTLINE, fixed.focusStyle)
        assertEquals(AccentMode.FIXED_THEME, fixed.accentMode)
        assertEquals(GlassTintMode.NEUTRAL, fixed.glassTintMode)
        assertEquals(SettingsBackground.HERO, fixed.settingsBackground)
        assertEquals(PlayerChromeStyle.INVISIBLE, fixed.playerChromeStyle)
        assertEquals(GlassPreset.FROSTED, fixed.glassPreset)
        assertFalse(fixed.introAnimationEnabled)
        assertFalse(fixed.introSoundEnabled)
        assertTrue(fixed.profilePickerPosters) // her ask 2026-12-30: Who's watching posters always on
    }

    @Test fun `choices the mod keeps stay as saved`() {
        val chosen = V2AppearancePreferences(profilePickerPosters = false, originalObsidian = true)
        val fixed = chosen.modFixed()
        assertTrue(fixed.profilePickerPosters) // fixed on since 2026-12-30 (row hidden)
        assertTrue(fixed.originalObsidian)
    }

    @Test fun `quality is always Enhanced and the interface scale is kept`() {
        val saved = DeviceUiPreferences(visualQualityMode = VisualQualityMode.MAXIMUM, uiScaleMode = UiScaleMode.MANUAL, manualUiScalePercent = 90)
        val fixed = saved.modFixed()
        assertEquals(VisualQualityMode.ENHANCED, fixed.visualQualityMode)
        assertEquals(UiScaleMode.MANUAL, fixed.uiScaleMode)
        assertEquals(90, fixed.manualUiScalePercent)
    }
}
