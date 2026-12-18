package com.nuvio.tv.core.metadata

import android.content.Context
import com.nuvio.tv.domain.model.TmdbSettings
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Nuvio Mod: language codes as TMDB writes them ("fr"), from any of ISO 639-1/639-2 ("fra", "fre") or "fr-FR". */
object ModLanguages {
    private val iso3to2: Map<String, String> by lazy {
        buildMap {
            for (l in Locale.getISOLanguages()) {
                runCatching { Locale(l).isO3Language }.getOrNull()?.let { put(it.lowercase(), l) }
            }
            put("fre", "fr"); put("ger", "de"); put("dut", "nl"); put("chi", "zh"); put("cze", "cs") // ISO 639-2/B
        }
    }

    fun iso2(code: String?): String? {
        val c = code?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')?.takeIf { it.isNotEmpty() } ?: return null
        return when (c.length) {
            2 -> c
            3 -> iso3to2[c]
            else -> null
        }
    }
}

/**
 * Nuvio Mod: each title's original language, remembered on the box (learned from TMDB's answers), and the addon a title
 * takes its words from because of it ([ModSourceSettings.languageAddons]). Kept in memory (read with no disk access);
 * on disk a journal that only ever gets one line appended per newly learned title ("id<TAB>language"), loaded off the
 * main thread at start. A title not known yet is simply not routed until its language is learned.
 */
object ModMetaRouting {
    private const val FILE = "mod_title_languages.tsv"
    private val memory = ConcurrentHashMap<String, String>()
    @Volatile private var journal: File? = null
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "mod-title-languages") }

    fun init(context: Context) {
        val f = File(context.applicationContext.filesDir, FILE)
        writer.execute {
            runCatching {
                val read = HashMap<String, String>() // the last line for a title wins
                if (f.isFile) f.forEachLine { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) read[line.substring(0, tab)] = line.substring(tab + 1)
                }
                read.forEach { (k, v) -> memory.putIfAbsent(k, v) } // one learned meanwhile is newer
            }
            journal = f
        }
    }

    /** Remembers [language] (any common code) for a title known by [ids]. */
    fun remember(language: String?, vararg ids: String?) {
        val l = ModLanguages.iso2(language) ?: return
        val lines = StringBuilder()
        for (id in ids) {
            if (id.isNullOrBlank() || id.contains('\t') || id.contains('\n') || memory[id] == l) continue
            memory[id] = l
            lines.append(id).append('\t').append(l).append('\n')
        }
        if (lines.isEmpty()) return
        writer.execute { runCatching { journal?.appendText(lines.toString()) } } // queued after the start-up load
    }

    fun languageOf(vararg ids: String?): String? = ids.firstNotNullOfOrNull { id -> id?.let { memory[it] } }

    /** The addon (base URL) a title known by [ids] takes its words from, or null to use the usual one. */
    fun addonFor(tmdb: TmdbSettings, vararg ids: String?): String? =
        tmdb.modSources.languageAddons.takeIf { it.isNotEmpty() }?.let { tmdb.modSources.addonForLanguage(languageOf(*ids)) }

    /** Some language has its own addon: a title whose language isn't known yet must learn it before asking an addon. */
    fun routingOn(tmdb: TmdbSettings): Boolean = tmdb.modSources.languageAddons.isNotEmpty()
}
