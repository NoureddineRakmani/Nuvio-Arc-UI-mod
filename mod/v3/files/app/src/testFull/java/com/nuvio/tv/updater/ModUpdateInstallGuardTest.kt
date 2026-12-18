package com.nuvio.tv.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Nuvio Mod: one update install at a time (ModUpdateInstallGuard).
class ModUpdateInstallGuardTest {
    @Test fun nothingUnderWayLetsTheInstallGo() = assertFalse(ModUpdateInstallGuard.blocks(0L, 10_000L, false))
    @Test fun anInstallAndroidIsStillDoingStopsASecond() = assertTrue(ModUpdateInstallGuard.blocks(0L, 10_000L, true))
    @Test fun anInstallBeingWrittenHereStopsASecond() = assertTrue(ModUpdateInstallGuard.blocks(5_000L, 9_000L, false))
    @Test fun aForgottenWriteExpires() = assertFalse(ModUpdateInstallGuard.blocks(5_000L, 5_000L + 2 * 60_000L, false))
}
