package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.R

/**
 * Nuvio Mod: the settings the mod removes, in one list: their pages don't draw them ([shown]) and Settings search doesn't
 * offer them ([searchable]). Hidden sections (Tracking) are left out of the settings menu, which search already follows.
 * Rows are named by their title.
 */
internal object ModHiddenSettings {
    private val rows: Set<Int> = setOf(
        // About: sections not needed
        R.string.about_privacy_policy, R.string.about_licenses_attributions,
        // Not used: media servers, Watch Party, Discover
        R.string.settings_media_servers, R.string.party_title,
        R.string.layout_show_discover, R.string.layout_discover_location_action,
        // Tracking: only Nuvio's own; other services hidden
        R.string.tracking_accounts_title,
        // Appearance: fixed to the mod's look (ModFixedAppearance), quality fixed on Enhanced
        R.string.v2_experience_title, // PG Prime's interface only (ModFixedAppearance)
        R.string.v2_look_title, R.string.v2_frost_title, R.string.v2_glass_colour_title, R.string.v2_glass_match_accent_title,
        R.string.v2_glint_ring_title,
        R.string.v2_quality_title, R.string.v2_intro_animation_title, R.string.v2_intro_sound_title,
        R.string.v2_visual_style_title, R.string.v2_style_obsidian, R.string.v2_obsidian_texture_title,
        R.string.v2_cut_edges_title, R.string.v2_navigation_title, R.string.v2_accent_title, R.string.v2_glass_tint,
        R.string.v2_glass_preset, R.string.v2_glass_transparency, R.string.v2_glass_blur_strength,
        R.string.v2_focus_style_title, R.string.v2_player_chrome, R.string.v2_settings_background,
        R.string.v2_settings_presentation,
        // Her ask 2026-12-30: Who's watching posters always on (ModFixedAppearance); no Plugins (sources from AIOStreams);
        // no Anime-Skip
        R.string.profile_picker_posters_title, R.string.plugin_title,
        R.string.animeskip_enable_title, R.string.animeskip_client_id_title, R.string.animeskip_title
    )

    /** Rows named by their subtitle (Arc gives them a literal title, not a string): Anime-Skip's link. */
    private val bySubtitle: Set<Int> = setOf(R.string.settings_animeskip_subtitle, R.string.animeskip_enable_subtitle)

    /** False for a link row the mod removes, named by its subtitle's string. */
    fun shownBySubtitle(subtitle: Int): Boolean = subtitle !in bySubtitle

    /** Appearance's "Experience" card: shown only while one of its rows is. */
    fun experienceCard(): Boolean = shown(R.string.v2_experience_title) || shown(R.string.v2_intro_animation_title) ||
        shown(R.string.profile_picker_posters_title)

    /** False for a row the mod removes ([title]: its title's string). */
    fun shown(title: Int): Boolean = title !in rows

    fun searchable(entry: SettingsSearchEntry): Boolean = entry.title !in rows && entry.explanation !in bySubtitle
}
