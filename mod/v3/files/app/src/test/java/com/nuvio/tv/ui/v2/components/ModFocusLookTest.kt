package com.nuvio.tv.ui.v2.components

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Nuvio Mod: PG Prime's focused look reaches every Arc control through Arc's one control body (since 2026-12-30), not
 * button by button: the body passes Arc's colours through our rule (ui/v3/LightControls.kt modControlLook) and paints
 * our highlight in place of its focused fill (ModLook.kt modPaintControlFill). If an Arc update moved or renamed
 * that body, these fail instead of PG Prime silently losing its look.
 */
class ModFocusLookTest {
    private val root = listOf(File("src/main/java/com/nuvio/tv"), File("app/src/main/java/com/nuvio/tv")).first { it.isDirectory }

    @Test
    fun arcsControlBodyAppliesOurFocusedLook() {
        val body = File(root, "ui/light/LightControl.kt").readText()
        assertTrue("Arc's control body no longer takes our focused colours (edit of ui/light/LightControl.kt)",
            "com.nuvio.tv.ui.v3.light.modControlLook(look)" in body)
        assertTrue("Arc's control body no longer paints our focused fill in place of its own, before its content",
            "modPaintControlFill(" in body && body.indexOf("modPaintControlFill(") < body.indexOf("drawContent()", body.indexOf("modPaintControlFill(")))
    }

    @Test
    fun noScreenUsesTheOldSameNamedControls() {
        val old = Regex("^import com\\.nuvio\\.tv\\.ui\\.v3\\.light\\.(Button|Card|Surface|IconButton)\\b", RegexOption.MULTILINE)
        val left = root.walkTopDown().filter { it.extension == "kt" && old.containsMatchIn(it.readText()) }.map { it.relativeTo(root).path }.toList()
        assertTrue("Files still importing the removed ui.v3.light controls (use com.nuvio.tv.ui.light):\n" + left.joinToString("\n"), left.isEmpty())
    }
}
