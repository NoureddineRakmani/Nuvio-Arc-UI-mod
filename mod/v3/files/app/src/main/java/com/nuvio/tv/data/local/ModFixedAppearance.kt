package com.nuvio.tv.data.local

import com.nuvio.tv.domain.model.AccentMode
import com.nuvio.tv.domain.model.DeviceUiPreferences
import com.nuvio.tv.domain.model.FocusStyle
import com.nuvio.tv.domain.model.GlassPreset
import com.nuvio.tv.domain.model.GlassTintMode
import com.nuvio.tv.domain.model.InterfaceExperience
import com.nuvio.tv.domain.model.NavigationStyle
import com.nuvio.tv.domain.model.PlayerChromeStyle
import com.nuvio.tv.domain.model.SettingsBackground
import com.nuvio.tv.domain.model.V2AppearancePreferences
import com.nuvio.tv.domain.model.VisualQualityMode
import com.nuvio.tv.domain.model.VisualStyle

/**
 * Nuvio Mod: Appearance choices fixed to the mod's look; their rows are hidden in V2PreferenceControls.
 * Kept in settings: Interface scale; the Colour theme (Theme settings) sets the accent.
 * The glass itself (darkness, blur) is defined in ModLook and ignores Arc's glass preset; FROSTED only keeps
 * Arc's blur switch at full strength.
 */
internal fun V2AppearancePreferences.modFixed(): V2AppearancePreferences = copy(
    visualStyle = VisualStyle.CINEMATIC_GLASS,
    navigationStyle = NavigationStyle.TOP_NAVIGATION,
    focusStyle = FocusStyle.OUTLINE,
    accentMode = AccentMode.FIXED_THEME, // the accent is the Colour theme's colour (it also colours the highlight)
    glassTintMode = GlassTintMode.NEUTRAL,
    matchAccentToGlass = false,
    settingsBackground = SettingsBackground.HERO,
    playerChromeStyle = PlayerChromeStyle.INVISIBLE,
    introAnimationEnabled = false,
    introSoundEnabled = false,
    profilePickerPosters = true, // her ask 2026-12-30: posters always on Who's watching (row hidden)
    glassPreset = GlassPreset.FROSTED
)

/** Nuvio Mod: PG Prime's interface only (Arc's Original Nuvio look is not offered: her choice, 2026-12-18; the stored
 *  value is left alone). Blur always on, no Maximum extras (Home trailer re-blur), no automatic level changes. */
internal fun DeviceUiPreferences.modFixed(): DeviceUiPreferences =
    copy(interfaceExperience = InterfaceExperience.NUVIO_V2, visualQualityMode = VisualQualityMode.ENHANCED)
