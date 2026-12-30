package com.nuvio.tv.ui.screens.home

import java.util.Collections
import java.util.LinkedHashMap

// Nuvio Mod: what Home remembers of the hero on screen (picture owner, logo), and the picture it hands to the page or streams screen it opens. Kept out of Arc's HeroArtwork.kt.

/**
 * Nuvio Mod: the logo of the hero last on screen (or "no logo"), for its title and logo address.
 * Coming back to Home the hero scene starts empty and is prepared again ~0.1 s after Home's first
 * frame; the picture is redrawn at once from [shownHeroImage], and this lets the logo be too.
 */
private class ModShownHeroLogo(val owner: String, val url: String?, val logo: coil3.Image?)
@Volatile private var modShownHeroLogo: ModShownHeroLogo? = null

internal fun modRememberShownHeroLogo(scene: ModernHeroSceneState) {
    val owner = scene.artwork.ownerKey ?: return
    if (scene.logoPending || scene.preparedImage == null) return
    modShownHeroLogo = ModShownHeroLogo(owner, scene.preview?.logo, scene.preparedLogo)
}

/**
 * Nuvio Mod: the logo kept from the screen for [owner] and [url] (same title, same picture), or null. Home re-prepares
 * the title on its return and its logo may still be loading then: the title went blank for ~0.17 s (log).
 */
internal fun modKeptHeroLogo(owner: String?, url: String?): coil3.Image? {
    val kept = modShownHeroLogo ?: return null
    return kept.logo?.takeIf { owner != null && kept.owner == owner && url != null && kept.url == url }
}

/** Nuvio Mod: the empty first scene, with the kept logo when it is this title's and the same logo. */
internal fun ModernHeroSceneState.modReturnSeed(base: ModernHeroSceneState = neutralHero()): ModernHeroSceneState { // base: Arc 10's returningHero (its last picture)
    val neutral = base
    val kept = modShownHeroLogo ?: return neutral
    if (kept.owner != artwork.ownerKey || kept.url != preview?.logo) return neutral
    return neutral.copy(preparedLogo = kept.logo, logoPending = false)
}

/** Nuvio Mod: the title the kept hero image belongs to, so it is never shown for another title. */
@Volatile internal var modShownHeroOwner: String? = null

/**
 * Nuvio Mod: Home's hero picture (address + decoded picture) if it is showing [itemId] right now.
 * The title on the hero card is known from [modRecordHeroCard] (recorded the frame the card settles, long before
 * its picture is decoded).
 */
internal fun modShownHeroFor(itemId: String): Pair<String, coil3.Image>? {
    val owner = modShownHeroOwner ?: return null
    val ids = modHeroOwnerIds[owner]
    if (ids == null || itemId !in ids) return null // the card's ids, recorded when it settled (never parsed out of its key)
    return shownHeroImage.lastWithUrl()
}

/**
 * Nuvio Mod: hero owner (Arc's heroOwnerKey) -> the IDs of the title on that card, recorded when Home picks its hero
 * card. Small and bounded: only the last few cards are kept.
 */
private val modHeroOwnerIds = java.util.Collections.synchronizedMap(
    object : LinkedHashMap<String, Set<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Set<String>>?) = size > 12
    }
)

internal fun modRecordHeroCard(item: ModernCarouselItem?) {
    if (item == null) return
    val ids = buildSet {
        item.metaPreview?.id?.let { add(it) }
        when (val p = item.payload) {
            is ModernPayload.Catalog -> add(p.itemId)
            is ModernPayload.ContinueWatching -> when (val cw = p.item) {
                is ContinueWatchingItem.InProgress -> add(cw.progress.contentId)
                is ContinueWatchingItem.NextUp -> add(cw.info.contentId)
            }
            else -> Unit
        }
    }.filter(String::isNotBlank).toSet()
    // Under Arc's own name for the hero's owner (heroOwnerKey: an episode card adds its season and episode), the name
    // [modShownHeroOwner] is set from: the card's key alone never matched a Keep watching card.
    val owner = item.heroOwnerKey()
    if (ids.isNotEmpty()) modHeroOwnerIds[owner] = ids
}

/**
 * Nuvio Mod: Home's hero picture handed to the streams screen opened from a Home card of that title, so its loading
 * screen starts on the picture instead of black while it loads the picture again. Taken once, only by that title.
 */
internal object ModStreamSeed {
    private class Seed(val id: String, val image: coil3.Image)
    @Volatile private var seed: Seed? = null

    fun offerFromHome(contentId: String) {
        seed = modShownHeroFor(contentId)?.let { Seed(contentId, it.second) }
    }

    fun offerFromHome(item: ContinueWatchingItem) = offerFromHome(
        when (item) {
            is ContinueWatchingItem.InProgress -> item.progress.contentId
            is ContinueWatchingItem.NextUp -> item.info.contentId
        }
    )

    fun take(contentId: String?): coil3.Image? {
        val current = seed
        seed = null
        return current?.takeIf { contentId != null && it.id == contentId }?.image
    }
}

/**
 * Nuvio Mod: the exact picture Home was showing for the title being opened. The details page draws
 * it from its first frame until its own backdrop has loaded, so it never opens on a dark screen.
 * Taken once, and only by the page of that same title.
 */
internal object ModDetailSeed {
    private class Seed(val id: String, val type: String, val image: coil3.Image)
    @Volatile private var seed: Seed? = null

    fun offer(id: String, type: String, image: coil3.Image?) {
        seed = image?.let { Seed(id, type, it) }
    }

    fun take(id: String?, type: String?): coil3.Image? {
        val current = seed
        seed = null
        return current?.takeIf { it.id == id && it.type == type }?.image
    }
}
