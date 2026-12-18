package com.nuvio.tv.updater

import android.content.Context
import android.os.Build
import android.os.SystemClock

/**
 * Nuvio Mod: one update install at a time. On 2026-12-18 an Install press with no visible answer was pressed again;
 * the box then received two install sessions of the same release (one broke on the shared update.dm file), compiled
 * the app twice (2 min each) and the second install closed the app she had just reopened.
 * Every route (her press, the install after a download, the idle background job, Arc's retry) goes through
 * [ApkInstaller.install], which asks [begin] first: a second install is skipped while one is being written in this
 * process or Android is still installing one of ours.
 */
object ModUpdateInstallGuard {
    /** A press still showing "Installing…" this long after the hand-off: Android did not install it. */
    const val GIVE_UP_MS = 3 * 60_000L

    // An install being written in this process (before Android has it); expires in case a path misses end().
    private const val WRITING_EXPIRES_MS = 2 * 60_000L
    private var writingSince = 0L

    /**
     * False when an install is already under way: the caller skips its own. [afterFailure]: Arc's retry of a session
     * that just failed, which Android may still list for a moment; only an install being written here stops it.
     */
    @Synchronized
    fun begin(context: Context, afterFailure: Boolean = false): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (blocks(writingSince, now, !afterFailure && androidInstalling(context))) return false
        writingSince = now
        return true
    }

    @Synchronized
    fun end() {
        writingSince = 0L
    }

    internal fun blocks(writingSince: Long, now: Long, androidInstalling: Boolean): Boolean =
        androidInstalling || (writingSince != 0L && now - writingSince in 0 until WRITING_EXPIRES_MS)

    // A committed session of ours stays listed until Android has finished installing it (compile included).
    private fun androidInstalling(context: Context): Boolean =
        runCatching {
            context.packageManager.packageInstaller.mySessions.any {
                it.isActive || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.isCommitted)
            }
        }.getOrDefault(false)
}
