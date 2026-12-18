package com.nuvio.tv.ui.v2.components

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Nuvio Mod: every clickable TV-library button (Card, Button, Surface, IconButton, FilterChip) shows a focus look in
 * the v2 interface. The TV library offers no app-wide hook for it, so each button carries one of the shared looks
 * below, or a note "own focus look (why)". This test lists any button without either, so none is missed, also after
 * an Arc update adds new buttons.
 */
class ModFocusLookTest {
    private val looks = Regex(
        "modFocusHighlight|modPillHighlight|nuvioV2Focus|modFocusLift|settingsItemFocus|pluginFocus\\(|" +
            "nuvioGlass\\([^)]*focused|glassFocusEdge|NuvioFocusSurface|nuvioControlSurface|own focus look|" +
            // Arc's shared control (since 1.2.0-arc.6.1): in v2 it draws through nuvioV2Focus + nuvioGlass, so it has the mod's look.
            "arcControl(Surface|Drawn|OrOwn)\\(|themeEditorControl|settingsPickerRow\\(|settingsRowFocus|audioControl\\("
    )
    private val call = Regex("(?:(?<=ui\\.v3\\.)|(?<=tv\\.material3\\.)|(?<![\\w.]))(Card|Button|Surface|IconButton|FilterChip)\\s*\\(")

    /** Screens PG Prime never shows (features switched off by the mod), with the switch. */
    private val hidden = mapOf(
        "SupportersContributorsScreen.kt" to "AppFeaturePolicy.supportNuvioEnabled = false: route not built",
        "SupporterMembershipPanel.kt" to "only inside SupportersContributorsScreen",
        "PartyScreen.kt" to "watch party rows hidden, party runtime off",
        "PartyLookUi.kt" to "watch party",
        "PartyFriendsUi.kt" to "watch party",
        "RatingLimitPartyDialog.kt" to "watch party",
        "ServerConnectionDialogs.kt" to "media servers row hidden",
        "TrackingProviderDialogs.kt" to "tracking accounts card hidden",
    )

    /**
     * Arc's branches for its other interface (Nuvio Original): the function leaves before them in v2 (LocalV2Appearance, or
     * arcLook() not STANDARD). Named by file and function; a new button elsewhere is still listed.
     */
    private val classicOnly = setOf(
        "MainActivity.kt:LegacySidebarButton", "RefreshFilterChip.kt:RefreshFilterChip",
        "AuthQrSignInScreen.kt:AuthButton", "AuthQrSignInScreen.kt:AuthEmailLoginForm",
        "AccountSignOutConfirmationDialog.kt:SignOutDialogButton", "AddonManagerScreen.kt:QrCloseButton",
        "CatalogOrderScreen.kt:CatalogOrderCard", "RatingActionButton.kt:RatingActionButton",
        "ProfileSettingsCopyDialogs.kt:SourceProfileButton", "AppIconPicker.kt:ConfirmationButton",
        "CustomThemeEditor.kt:updateColor", "SettingsDesignSystem.kt:SettingsDialogActionButton",
        "SettingsPickerDialogs.kt:PickerButton", "SettingsV2Surfaces.kt:SettingsLookButton",
        "StreamScreen.kt:StreamResultSurface",
    )

    /** A button that can never take focus (a placeholder) needs no focus look. */
    private val neverFocused = Regex("canFocus\\s*=\\s*false")

    /** Messages that come and go by themselves: never focused. */
    private val messages = setOf("AddonManagerScreen.kt:AddonMessageOverlay", "PluginScreen.kt:MessageOverlay")

    private fun skipped(name: String, code: String, at: Int): Boolean {
        val function = Regex("\\bfun (?:[\\w.]+\\.)?(\\w+)\\(").findAll(code.substring(0, at)).lastOrNull()?.groupValues?.get(1)
        return "$name:$function" in classicOnly || "$name:$function" in messages
    }

    /**
     * The mod's own button (ui/v3/Controls.kt, same names and arguments): it carries the look itself. mod/look.py makes it
     * the default of a file by its import; a call written androidx.tv.material3.X( is the library's.
     */
    private fun isV3(raw: String, code: String, kind: String, at: Int): Boolean {
        val before = code.substring(0, at)
        if (before.endsWith("com.nuvio.tv.ui.v3.")) return true
        if (before.endsWith(".")) return false
        return Regex("(^|; )import com\\.nuvio\\.tv\\.ui\\.v3\\.$kind(\\s*$|;)", RegexOption.MULTILINE).containsMatchIn(raw)
    }

    /** A v3 button given another look as well would show two highlights. */
    @Test
    fun v3ButtonsCarryNoSecondLook() {
        val doubled = clickableCalls(withV3 = true).filter { it.v3 && looks.containsMatchIn(it.args.replace("own focus look", "")) }.map { it.where }
        assertTrue("v3 buttons with a second highlight (use the library's import, or drop the other look):\n" + doubled.joinToString("\n"), doubled.isEmpty())
    }

    @Test
    fun everyClickableButtonHasAFocusLook() {
        val root = listOf(File("src/main/java/com/nuvio/tv"), File("app/src/main/java/com/nuvio/tv")).first { it.isDirectory }
        val missing = root.walkTopDown().filter { it.extension == "kt" && it.name !in hidden }.flatMap { file ->
            val raw = file.readText()
            if (file.path.endsWith("ui/v3/Controls.kt") || "androidx.tv.material3" !in raw) return@flatMap emptySequence()
            val code = blankStringsAndComments(raw)
            call.findAll(code).mapNotNull { m ->
                val argsEnd = closing(code, m.range.last + 1, '(', ')')
                var end = argsEnd
                var k = argsEnd
                while (k < code.length && code[k].isWhitespace()) k++
                if (k < code.length && code[k] == '{') end = closing(code, k + 1, '{', '}')
                val text = code.substring(m.range.first, end)
                if ("onClick" !in code.substring(m.range.first, argsEnd) || looks.containsMatchIn(text) || neverFocused.containsMatchIn(text) ||
                    isV3(raw, code, m.groupValues[1], m.range.first) || skipped(file.name, code, m.range.first)) null
                else "${file.relativeTo(root)}:${code.substring(0, m.range.first).count { it == '\n' } + 1} ${m.groupValues[1]}"
            }
        }.toList()
        assertTrue(
            "Buttons without a focus look (add .modFocusHighlight(shape, fill) or a note 'own focus look (why)'):\n" +
                missing.joinToString("\n"),
            missing.isEmpty()
        )
    }

    /** v2 buttons stay still (only the highlight shows focus); picture cards grow through modFocusLift (modPictureScale). */
    private val stillInV2 = Regex(
        "modButtonScale|modPictureScale|focusedScale\\s*=\\s*1(\\.0)?f\\b|\\b1f\\s+else|isV2Settings\\(\\)\\) 1f|" +
            "ArcLook\\.STANDARD\\) 1\\.\\d+f else 1f|focusedScale = zoom" // zoom: CalendarFocusCard, 1f in v2
    )

    @Test
    fun noButtonUsesTheLibraryGrowInV2() {
        val missing = clickableCalls().filter { c ->
            val tvKind = "import androidx.tv.material3.${c.kind}\n" in c.raw || "import androidx.tv.material3.*" in c.raw
            val at = Regex("\\bscale\\s*=\\s*").find(c.args)
            val scale = at?.let { valueAt(c.args, it.range.last + 1) }
            tvKind && "own focus look" !in c.text &&
                (scale == null || (!stillInV2.containsMatchIn(scale) && !Regex("\\w+").matches(scale.trim())))
        }.map { it.where }
        assertTrue(
            "Buttons that grow with the TV library's own grow in v2 (add scale = …scale(focusedScale = modButtonScale(…))):\n" +
                missing.joinToString("\n"),
            missing.isEmpty()
        )
    }

    @Test
    fun disabledMoveButtonsDimTheirHighlight() {
        val missing = clickableCalls().filter { c ->
            "tvReorderDisabledFocusBorder(" in c.args &&
                !Regex("modFocusHighlight\\([^\n]*enabled\\s*=").containsMatchIn(c.args)
        }.map { it.where }
        assertTrue(
            "Buttons with Arc's 'can't act' ring whose highlight is not told (pass enabled = … to modFocusHighlight):\n" +
                missing.joinToString("\n"),
            missing.isEmpty()
        )
    }

    /** One argument's value starting at [from]: up to the next comma or closing bracket at its own depth. */
    private fun valueAt(s: String, from: Int): String {
        var depth = 0
        var i = from
        while (i < s.length) {
            val ch = s[i]
            if (ch == '(' || ch == '{' || ch == '[') depth++
            else if (ch == ')' || ch == '}' || ch == ']') { if (depth == 0) break; depth-- }
            else if (ch == ',' && depth == 0) break
            i++
        }
        return s.substring(from, i)
    }

    private class Call(val where: String, val kind: String, val args: String, val text: String, val raw: String, val v3: Boolean)

    /** Every clickable TV button outside the hidden screens: its arguments and its whole text (comments blanked). */
    private fun clickableCalls(withV3: Boolean = false): List<Call> {
        val root = listOf(File("src/main/java/com/nuvio/tv"), File("app/src/main/java/com/nuvio/tv")).first { it.isDirectory }
        return root.walkTopDown().filter { it.extension == "kt" && it.name !in hidden }.flatMap { file ->
            val raw = file.readText()
            if (file.path.endsWith("ui/v3/Controls.kt") || "androidx.tv.material3" !in raw) return@flatMap emptySequence()
            val code = blankStringsAndComments(raw)
            call.findAll(code).mapNotNull { m ->
                val argsEnd = closing(code, m.range.last + 1, '(', ')')
                var end = argsEnd
                var k = argsEnd
                while (k < code.length && code[k].isWhitespace()) k++
                if (k < code.length && code[k] == '{') end = closing(code, k + 1, '{', '}')
                val args = code.substring(m.range.first, argsEnd)
                val v3 = isV3(raw, code, m.groupValues[1], m.range.first)
                if ("onClick" !in args || (v3 && !withV3) || skipped(file.name, code, m.range.first)) null
                else Call("${file.relativeTo(root)}:${code.substring(0, m.range.first).count { it == '\n' } + 1} ${m.groupValues[1]}",
                    m.groupValues[1], args, code.substring(m.range.first, end), raw, v3)
            }
        }.toList()
    }

    /** Strings and comments become spaces (same length), except comments carrying the "own focus look" note. */
    private fun blankStringsAndComments(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            when {
                s.startsWith("//", i) -> {
                    val j = s.indexOf('\n', i).let { if (it < 0) s.length else it }
                    val seg = s.substring(i, j)
                    out.append(if ("own focus look" in seg) seg else " ".repeat(seg.length)); i = j
                }
                s.startsWith("/*", i) -> {
                    val j = s.indexOf("*/", i).let { if (it < 0) s.length else it + 2 }
                    val seg = s.substring(i, j)
                    out.append(if ("own focus look" in seg) seg else seg.replace(Regex("[^\n]"), " ")); i = j
                }
                s[i] == '"' -> {
                    var j = i + 1
                    while (j < s.length && s[j] != '"') j += if (s[j] == '\\') 2 else 1
                    out.append('"').append(" ".repeat((j - i - 1).coerceAtLeast(0))).append('"'); i = j + 1
                }
                else -> { out.append(s[i]); i++ }
            }
        }
        return out.toString()
    }

    private fun closing(s: String, from: Int, open: Char, close: Char): Int {
        var depth = 1
        var i = from
        while (depth > 0 && i < s.length) {
            if (s[i] == open) depth++ else if (s[i] == close) depth--
            i++
        }
        return i
    }
}
