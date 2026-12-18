package com.nuvio.tv.modstart

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.util.Log

/**
 * Nuvio Mod: what the mod needs ready at app start, without a line in Arc's NuvioApplication. Android creates
 * providers before the app's own start; named in app/src/mod/AndroidManifest.xml.
 */
class ModStartProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val context = context ?: return false
        step { com.nuvio.tv.core.metadata.ModMetaRouting.init(context) } // titles' languages (loaded off the main thread)
        step { com.nuvio.tv.core.metadata.ModTitleWords.init(context) } // titles' words (one owner, kept on the box)
        step { com.nuvio.tv.ui.screens.search.ModSearchOnConfirm.on = true } // Search runs on OK, not at every letter
        step { com.nuvio.tv.ui.screens.search.ModSearchOnConfirm.noPlaceholders = true } // no grey rows; a sweep on the field while lines load
        step { com.nuvio.tv.ui.theme.ModSymbolFont.warm() } // the symbol font (★) loaded off the screen thread
        // Settings to the log when asked (adb): needs the app's own start finished, so after this pass of the main thread.
        android.os.Handler(android.os.Looper.getMainLooper()).post { step { com.nuvio.tv.core.diagnostics.ModSettingsReport.start(context) } }
        return true
    }

    /** One failing step must not stop the app from opening, nor the next steps. */
    private inline fun step(run: () -> Unit) { runCatching(run).onFailure { Log.e("ModStart", "start step failed", it) } }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
