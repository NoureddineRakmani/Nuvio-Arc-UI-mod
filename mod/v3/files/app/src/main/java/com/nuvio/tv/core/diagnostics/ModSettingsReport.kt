package com.nuvio.tv.core.diagnostics

import android.content.Context
import android.util.Log
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Nuvio Mod: the active profile's settings and the add-ons' order written to the log, for checking a setup without
 * going through the screens. Off unless asked from the computer before the app starts:
 *   adb shell setprop log.tag.ModSettings DEBUG
 * then read with `adb logcat -d -s ModSettings`. Never writes a secret: values under names that hold keys, tokens or
 * accounts are hidden, add-on addresses (which carry their private configuration) are written as the add-on's name.
 */
object ModSettingsReport {
    private const val TAG = "ModSettings"

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun profileManager(): ProfileManager
        fun profileDataStoreFactory(): ProfileDataStoreFactory
        fun addonRepository(): AddonRepository
    }

    /** The settings pages a profile keeps (those synced with the account, plus the add-on and library choices). */
    private val FEATURES = listOf(
        "tmdb_settings", "mdblist_settings", "layout_settings", "theme_settings", "experience_settings", "player_settings",
        "trailer_settings", "stream_badge_settings", "plugin_settings", "trakt_settings", "debrid_settings",
        "track_preference", "calendar_settings", "ambient_mode_settings", "atmosphere", "addon_preferences", "library_preferences"
    )

    private val SECRET_NAME = Regex("(?i)(key|token|secret|pass|pin|auth|cookie|credential|session|email|user|account|jwt|bearer|code)")
    private val URL = Regex("https?://[^\\s,;\"]+")

    fun start(context: Context) {
        if (!Log.isLoggable(TAG, Log.DEBUG)) return
        val deps = EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            delay(5_000) // after start-up: the profile and add-ons are loaded by then
            runCatching { write(deps) }.onFailure { Log.w(TAG, "report failed: ${it.javaClass.simpleName}") }
        }
    }

    private suspend fun write(deps: Deps) {
        val profile = deps.profileManager().activeProfileId.value
        val addons = deps.addonRepository().getInstalledAddons().first()
        fun named(text: String): String = URL.replace(text) { m ->
            addons.firstOrNull { m.value.trimEnd('/').startsWith(it.baseUrl.trimEnd('/')) }?.let { "<addon ${it.displayName}>" } ?: "<address>"
        }
        Log.i(TAG, "profile=$profile")
        addons.forEachIndexed { i, a ->
            Log.i(TAG, "addon #${i + 1} ${a.displayName} enabled=${a.enabled} resources=${a.resources.joinToString("/") { it.name }}")
        }
        for (feature in FEATURES) {
            val prefs = runCatching { deps.profileDataStoreFactory().get(profile, feature).data.first() }.getOrNull() ?: continue
            for ((key, raw) in prefs.asMap().entries.sortedBy { it.key.name }) {
                val value = when {
                    raw is String && SECRET_NAME.containsMatchIn(key.name) -> "<hidden>"
                    raw is String -> named(raw).let { if (it.length > 48 && ' ' !in it && '<' !in it) "<hidden>" else it }
                    raw is Set<*> -> if (SECRET_NAME.containsMatchIn(key.name)) "<hidden ${raw.size}>" else raw.joinToString(",", "[", "]") { named(it.toString()) }
                    else -> raw.toString()
                }
                Log.i(TAG, "$feature.${key.name} = $value")
            }
        }
        Log.i(TAG, "end")
    }
}
