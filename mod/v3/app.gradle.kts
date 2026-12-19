// Nuvio Mod: added at the end of Arc's app/build.gradle.kts in the work folder (mod/make.py)
// Nuvio Mod: name and icons (mod/dev/brand.py)
listOf("fullDebug", "fullRelease").forEach {
    android.sourceSets.maybeCreate(it).res.srcDir(rootProject.file("mod-brand/res"))
}

// Nuvio Mod: test builds from mod/dev/try.sh only (CI never sets these). modDevBuild: no lint scan (it never
// changes the app). modAbi: only the TV box's ABI. modQuick: no R8 (same looks and behaviour, a bit slower:
// never for speed measurements).
if (providers.gradleProperty("modDevBuild").orNull == "true") android.lint.checkReleaseBuilds = false
providers.gradleProperty("modAbi").orNull?.let { abi -> android.splits.abi { reset(); include(abi) } }
if (providers.gradleProperty("modQuick").orNull == "true") {
    android.buildTypes.getByName("release") { isMinifyEnabled = false; isShrinkResources = false }
}

// Nuvio Mod: PG Prime speaks French (French TV) and English (everything else): Arc's other 39 languages left out
// (about 23 MB of texts). Arc's own language list stays the source: only en and fr are kept from it.
android.androidResources.localeFilters.retainAll(setOf("en", "fr"))

// the mod's start provider and PG Voice's tag (app/src/mod/AndroidManifest.xml)
listOf("fullDebug", "fullRelease").forEach { android.sourceSets.maybeCreate(it).manifest.srcFile("src/mod/AndroidManifest.xml") }

// Nuvio Mod: unit tests. Arc's suite needs more than the default 512 MB (else out-of-memory errors and a hung run).
// Arc's tests now test our interface too: the ones below check what we changed on purpose, so they are set aside,
// each with its reason; any other failure is a real one.
tasks.withType<Test>().configureEach {
    maxHeapSize = "4g"
    filter {
        listOf(
            // media servers and their account sync are switched off (MediaServerSyncService.canSync)
            "com.nuvio.tv.core.sync.MediaServerSyncServiceTest",
            "com.nuvio.tv.data.mediaserver.ServerResumeAfterAccountPullTest.theAccountPullItselfBringsTheNewerServerPositionBack",
            // no donations (AppFeaturePolicy.supportNuvioEnabled = false): no supporter themes, no membership card
            "com.nuvio.tv.ui.support.SupportNuvioUiStateTest.activeMembershipShowsTierAndManageLink",
            "com.nuvio.tv.ui.support.SupportNuvioUiStateTest.signedOutAsksToSignIn",
            "com.nuvio.tv.ui.support.SupportNuvioUiStateTest.noMembershipIsGentleAndNoThanksHidesTheButton",
            "com.nuvio.tv.ui.screens.settings.ThemeSettingsViewModelTest.lockedSupporterThemesShowForNonSupportersUntilSuggestionsAreHidden",
            // settings rows we hide: account, profiles, tracking, P2P, sidebar, Home layout
            "com.nuvio.tv.ui.screens.settings.SettingsCatalogTest.primary profile in advanced debug build sees every category in group order",
            "com.nuvio.tv.ui.screens.settings.SettingsCatalogTest.dividers are placed only where the group changes",
            "com.nuvio.tv.ui.screens.settings.SettingsStructureTest.playback sections follow the documented order",
            "com.nuvio.tv.ui.screens.settings.SettingsStructureTest.layout sections follow the documented order",
            // our look: Glass for every colour theme, white focus (V2Palette, ClearGlassTheme)
            "com.nuvio.tv.ui.v2.appearance.V2PaletteTest.every existing theme remains an accent while style owns neutral surfaces",
            "com.nuvio.tv.ui.v2.appearance.V2SupporterAccentTest.all five supporter colorways reach V2 glass progress and focus in both styles",
            "com.nuvio.tv.ui.v2.components.ClearGlassThemeTest.material is Silver on Frosted Glass at Frost Clear only",
            "com.nuvio.tv.ui.v2.components.ClearGlassThemeTest.Glass backing and focus fill are achromatic without modifying other palettes",
            // Arc's own allow-list of plain surfaces: our chapters panel has fewer than Arc counts
            "com.nuvio.tv.ui.v2.components.ArcSurfaceCoverageTest.the permitted list shrinks as surfaces move onto arcSurface",
            // Arc's own known failure (its test says so): every HTTP error is reported as 400
            "androidx.media3.datasource.LocalhostZeroCopyDataSourceTest.testHttpError404",
        ).forEach { excludeTestsMatching(it) }
    }
}
