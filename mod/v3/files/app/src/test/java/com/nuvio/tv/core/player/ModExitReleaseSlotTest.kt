package com.nuvio.tv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nuvio Mod: the held release after Back runs when the screen is calm (ModExitRelease), not on Arc's timers. */
class ModExitReleaseSlotTest {

    private val posted = ArrayList<Runnable>()
    private val calm = ArrayList<Runnable>()
    private val slot = PlayerExitSlot(
        schedule = { _, work -> posted += work },
        now = { 0L },
        log = {},
        whenCalm = { calm += it }
    )

    @Test
    fun `nothing runs on a timer or when the player screen goes, only when calm`() {
        val order = ArrayList<String>()
        slot.hold("film", 1_500L, early = { order += "session" }) { by, _ -> order += "release by $by" }
        slot.afterRelease { order += "view model cleared" }
        slot.runSoon(PlayerExitSlot.BY_SCREEN)

        assertTrue(posted.isEmpty())
        assertTrue(order.isEmpty())
        assertTrue(slot.isHeld)

        calm.single().run()

        assertEquals(listOf("session", "release by calm", "view model cleared"), order)
        assertFalse(slot.isHeld)
    }

    @Test
    fun `the next player still runs it at once, and the calm call then does nothing`() {
        var runs = 0
        slot.hold("film", 1_500L) { _, _ -> runs++ }

        assertTrue(slot.runNow(PlayerExitSlot.BY_NEXT_PLAYER))
        calm.single().run()

        assertEquals(1, runs)
    }

    @Test
    fun `after Back the picture is stopped when the player screen is gone, once`() {
        val state = PlayerExitState()
        var stops = 0
        state.begin()
        state.stopWhenOffScreen { stops++ }

        assertEquals(0, stops)
        state.screenGone()
        state.screenGone()

        assertEquals(1, stops)
    }

    @Test
    fun `a release that ran first leaves nothing to stop when the screen goes`() {
        val state = PlayerExitState()
        var stops = 0
        state.begin()
        state.stopWhenOffScreen { stops++ }
        state.finished()
        state.screenGone()

        assertEquals(0, stops)
    }
}
