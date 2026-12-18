# Nuvio Mod — addendum to ui-changes.md (2026-11-14)

Read after `ui-changes.md`. Where the two differ, this file wins.

## 2026-12-18 — v3: Arc never edited (her decision), one look only
Why: patches spread over ~218 Arc files made every Arc update a hand merge (arc.6 → 6.1). Her words: "i don't wanna
leave edits in arc if they are gonna conflict again". Now `mod/v3` (see CLAUDE.md "How the mod is kept"):
- `make.py` builds the app's code from Arc's release tag + `files/` (61 whole files of ours, 3 of them Arc screens
  redesigned whole: ModernHomeHero, NuvioGlassSurface, V2TopNavigation) + `edits/` (151 small `.edit` files) + `look.py`
  (every TV-library button is ours, `ui/v3/Controls.kt`) + `imports.py` (edits never touch Arc's import lines).
- Slimming (her ask: minimal impact, nothing lost): SearchScreen and the details HeroSection back to small edits on
  Arc's latest file (they were frozen whole copies); our parts moved to `ModRecentSearchPills.kt`,
  `ModDetailsHeroLines.kt`; `ModHeroMemory.kt`, `ModLoadingCarry.kt`, `ModComingUp.kt`, `ModTextBadge.kt` moved out of
  Arc's files. Arc's deleted blocks are `if (false)` again.
- **Original Nuvio interface removed** (her choice): `ModFixedAppearance` forces NUVIO_V2, Experience row hidden;
  the "v2 ? ours : Arc's" branches in edits stay (smallest diff; tests and previews draw without the v2 look).
- Checks: compiles; Arc's whole suite (14,707) twice, one different load-dependent Arc test failing each run, both
  pass alone; fast build on her TV ("seems to be working"); measured vs the 6.1 patch build with `v3/apks/bench.sh`:
  cold start median 1374 vs 1400 ms, Home scroll janky 22-24% vs 23-27%, details/player equal or better. The
  slowness she feels on scroll/glide/player is the older glide cost, in both builds.
- `try.sh`: `edit` / `open <path>` / `check` / `keep` / `save` / `discard` / `update` on `v3/mod`; CI builds from
  `mod/v3` and refuses to release when an edit doesn't fit Arc (kept/arc/off in `mod-report.txt`).
- Audit after (her ask "can you do better"): brand.py's "picture no longer in Arc" note was false (Arc's wordmark became
  .webp; Android matches by name: her picture is in the APK, pixels checked) — brand.py now compares like Android.
  The 3 whole screens: all caught up with Arc 6.1 (checked line by line), now tracked by `whole-base`/`whole.py`.
  CI gained test runs (any branch but main). `try.sh save` run end to end in a sandbox (`NUVIO_ROOT`, local fake GitHub).
- Found by the first CI test run (150 edits on GitHub vs 151 here): the repo's `**/build/` ignore rule hid
  `edits/.../core/build/AppFeaturePolicy.kt.edit` (donation features off) from GitHub since 21b9777052; local builds
  had it, CI builds would not. Fixed: `mod/v3/.gitignore` (`!build/`), and `save` stops if git would leave a file out.
- Lighter (her choice, she keeps audio sync): only English + French (`app.gradle.kts` keeps en/fr from Arc's
  localeFilters; resources.arsc 17.2 -> 1.3 MB) and no built-in Usenet (Arc's own switch `arcBuiltInUsenet=false` in
  `mod/v3/gradle.properties`; Arc then hides Usenet and its 11 MB engine). Side effect, Android's default: native
  libraries stay uncompressed in the APK and are used in place -> APK 114 -> 134 MB to download, but space on the box
  ~203 -> ~134 MB (box has 14 GB free). Arc's whole suite: 14,707 tests, 0 failed. Not yet tried on the TV.
- Posters decoded again (the Dec 10 trace's open lead), found with Arc's NuvioArtwork log + a temporary log on her box:
  Arc's `ArtworkMemoryCache.set` halves the posters whenever the app holds >= 700 open files (`OpenFilesGuard`, for TVs
  whose system code breaks above 1,024), and the count is re-read only every 5 s, so every picture stored meanwhile
  halved them again: 41-123 cuts in a row, posters 36 MB -> 0, whole rows decoded again. Open files stayed 500-650 with
  no poster kept. Fix (edit): one step back per reading. Box: repeated decodes 40% -> 13%, cuts 231 -> 3. Open files
  then reach ~790 (Arc's cut still applies): watch a long session on the fast build.
- Watched-titles veil missing in PG Prime Test with the setting on Dim: fixed by switching Show -> Dim (stored value not
  read; Arc's enum unchanged 6.0 -> 6.1; not reproduced). If it happens in the real app: log first.
- Fork cleaned: only `mod/`, the workflow, README (PG Prime's), LICENSE (GPL-3.0). PC: old `arc`, `arc-v3` (14 GB)
  deleted; their changes in `~/nuvio-mod-dev/v3/backups/`.
- Update install measured on her box (mod.103, 2026-12-18 19:44, TV log): no sign the press registered, so she
  pressed again; the APK was checked 4 times, two install sessions ran (one broke on the shared `update.dm`), the box
  compiled the app twice (19:45:17-19:47:17, then 19:47:21-19:49:39) and the second install closed the app she had
  just reopened: ~5 min instead of ~2.5. One compile with our compile-all profile = ~2 min. Press -> app closed: ~40 s.
  Fix (dev): `ModUpdateInstallGuard` (one install at a time, every route: press, after download, idle job; Arc's retry
  after a failure still goes), "Installing…" from the press itself, cleared on every path that doesn't install and
  3 min after the hand-off if Android refused. Check at her first real update after publish.
- CI: releases and test runs queue apart (a waiting run is dropped by a newer one in the same group: a dev push could
  have dropped a waiting release); notes/READMEs/voice pushes build nothing.

## 2026-11-15 — future-proofing pass (after an audit she asked for: "no janky patches, future proof")
Measured before: on Arc 1.2.0-arc.1 patches 05, 07, 08 failed in CI. Causes and what changed:
- **Name + icons were inside patch 08** (20 MB: 451 text files × ~38 languages, 259 images; 76 conflicts on 1.2.0). Now `mod/dev/brand.py` builds a resource overlay (`arc/mod-brand/res`, added to the `fullDebug`/`fullRelease` source sets by a line it appends to `app/build.gradle.kts`) at every build, locally and in CI; icons are plain files in `mod/brand/res`. `arc/app/src/main/res` is Arc's, untouched. Checked on a debug APK with aapt2: label, texts, icons.
- **Rename rules** (top of `brand.py`): "Nuvio Arc"/"Arc"/"Nuvio" → the name, except `KEEP_WHOLE` (fork credit, licence title/body) and `KEEP_NUVIO` (Nuvio account, servers, parties with Nuvio apps, supporting the Nuvio team: only "Arc"/"Nuvio Arc" renamed there). French "d'Arc" → "de PG Prime". Her call if she wants a text moved between lists.
- **`--3way` never merged in CI** (depth-1 clone has no old version). `mod/arc-base` = Arc version of the patches; CI fetches it when Arc is newer; `try.sh prepare` builds on it (no longer on "the Arc of the latest release"); `try.sh update` moves to a newer Arc; `save` rewrites `mod/arc-base`.
- **Code**: Home's navigation additions → `ui/navigation/ModHomeNavigation.kt` (`modOfferHeroToDetail`, `modOpenComingUpCard`); `NuvioNavHost.kt` keeps one-line calls. Trace-only code of the black-screen hunt removed (`ModDetailSeed.caller/lastReason`, `mod_seed_*`, `mod_first_state_*`, `mod_arc_placeholder_*`); **`mod_comingup_*` marks kept** (bug open). Glass tint/alphas only in `ModLook.kt`. Top menu's details-page focus guard written once (`modMenuCanFocus`, `MOD_MENU_UP_WINDOW_MS`). Hero shade values that draw nothing in v2 full-screen back to Arc's.
- Left on purpose: the 500 ms "entered with Up" window in `V2TopNavigation.kt` (works on her TV; a key-state version needs a TV test first); `modShownHeroFor`'s key fallback (only used for a hero card not yet recorded; removing it risks the black-screen fix); `if (false &&`/`if (true) return` switches (smaller patch than deleting Arc's lines); `nuvioGlass`/`nuvioV2Focus` keep a mod copy next to Arc's original (player) — when Arc changes its glass/focus internals, compare by hand.
- Moved onto **Arc 1.2.0-arc.1** with `update`; hand merges: `NuvioNavHost.kt` (`rootComposable` wrapper), `SearchScreen.kt` (voice button `onVoiceFocusChanged`).

## Not written down before (found in the audit)
- Streams screen opened from a Home card starts on Home's hero picture: `ModStreamSeed` (HeroArtwork.kt) → `StreamScreen(modPicture)` → `LoadingOverlay(modPicture)`.
- Top menu on the details page: Up from the top buttons enters it (`LocalModTopMenuAbove`; the buttons' `up` is `FocusRequester.Default` there), Back in the menu returns to the page; the menu can't take focus by itself (page opening, back from the player).
- Home trailers with black bars baked in are slid up, not zoomed (`TrailerPlayer(liftLetterbox)`).

## SHE NOW EDITS TOO (88fb8f6) — read before changing anything
`mod/dev/try.sh` has `edit`, `keep [smooth|fast]`, `save "note"`, `discard` (documented in `mod/README.md`, "Editing it yourself"). Her `save` regenerates the 9 themed patches from `~/nuvio-mod-dev/arc/app/src` (same path → theme rules as the cloud regen script), verifies on a clean worktree, commits and **pushes to `dev`**.
- Before editing, start from the repo's current `dev` patches (`bash ~/nuvio-try edit`). Never regenerate patches from an older tree: it would erase saved edits.
- If `dev` moved while there are unsaved edits, `save` re-applies the edits on top (3-way); clashes stop with `~/nuvio-mod-dev/my-edits.diff`.
- State files: `~/nuvio-mod-dev/prepared`, `~/nuvio-mod-dev/unpushed`.
- Only `app/src` is saved. Push needs `gh auth login && gh auth setup-git` and a git name/email (she provides; never fill in).
- `bash ~/nuvio-try` (no mode) is the quick, unoptimized build: compare speed with Arc only on `bash ~/nuvio-try fast`.

## Start slower than Arc (fast build vs fast build) — 5b566f1
Read in source, **not measured**; the two things the mod added to startup:
- Top bar (`V2TopNavigation`): `hazeSource` on the whole page + `hazeEffect` ran on every frame even with the bar hidden (alpha 0). Arc's side menu blurs only while open (`shouldApplySidebarHaze`). Now both only while `navFocused || navBarAlpha > 0` (`modBlurOn`, derivedStateOf).
- Folder covers (`ModSearchCollections.keep`): all were fetched and **fully decoded** at Home start (Arc loaded them only when a collection row was scrolled to). Now enqueued from 10 s after process start (`Process.getStartElapsedRealtime`), `.size(64, 64)`, memory cache off.
Other startup changes only remove waits (hero 350 ms / logo 250 ms waits, settle delay). If still slower: measure (`adb shell am start -W -S`) on both apps before changing more.

## Home "Coming up" row opens its own episode (8a9e0df, 1f2619d) — STILL BROKEN for her
Her report: the Calendar ("Coming up") card shows e.g. S11E62 but opens the show page on S1 E1; NuvioTV fine. After 1f2619d: "still not working, it does flash something briefly and then s1e1".
Read in source: NuvioTV has no Coming up row (upcoming episodes are Continue Watching cards → `createContinueWatchingRoute` → streams). Arc's `calendarComingUpCard` sets `videoId = ""`; `hasAired` is true only for `CalendarComingUpWhen.NEW` (episode out, within 7 days, unwatched); TODAY/TONIGHT/TOMORROW/WEEKDAY/DATE = not out. Arc's `ModernHomeRows.openComingUp` opened details with only the show id → season from watch history, else first season. Arc's Calendar screen: `CalendarEpisodeResolver` → `openCalendarWatchTarget`.
Now: every Coming up card → `onContinueWatchingClick` → NavHost intercept (`comingUpKey != null && videoId blank`):
- out (`hasAired`) → `HomeViewModel.modOpenComingUp` (HomeComingUp.kt): videoId from matching Upcoming-row card, else `CalendarComingUpSource.modWatchTarget` (Calendar title by key + entry by S/E → Arc's resolver; may fetch meta, ≤ 8 s) → streams (`openCalendarWatchTarget`); if no id → details on that episode.
- not out → details on that episode.
- All of this lives in `ui/navigation/ModHomeNavigation.kt` (`modOpenComingUpCard`); details on an episode = `modOpenDetailOnEpisode` (Home's normal route with hero hand-over, + `returnFocusSeason/Episode`, the mechanism Arc's Calendar uses). In the code every Coming up card tries the streams first, out or not (premium sources can have episodes early).
- Trace: `mod_comingup_S<s>E<e>_out_<bool>`, then `mod_comingup_streams` / `_no_episode_id` / `_not_out`.
Unconfirmed candidates for "flash then S1E1": streams screen opening then returning to details (stream `onBackPress` → details without focus?), or details opening on S11 then `resolveReturnFocusStep` / `updateNextToWatch` moving to nextToWatch = S1 (no watch history). Get a log first.

## Top menu: Left at the far left (16f24ec)
Left at the far left of any row brings the menu bar in, like the side menu. Same logic as Arc's side-menu scaffolds (`MainActivity.kt` content-root `.onKeyEvent`: try `moveFocus(Left)`, else open the menu), added to `V2TopNavigation`'s content box on root routes → `entryFocus.requestFocus()`. Arc's `blockLeftOnFirstExpandedItem` still consumes Left first; text fields consume Left while the cursor can move.

## Search page
- d0e270e: no "Lancer une recherche" placeholder.
- 1583eb5: collections from the first frame + folder covers preloaded (timing changed in 5b566f1). `ui/screens/search/ModSearchCollections.kt`: Home's `observeCollectionsPipeline` calls `keep(saved, appContext)`; `SearchViewModel.modCollections` starts from `last`.
- b44fd25: recent searches from the first frame: `HomeViewModel` gets `modSearchHistoryDataStore` injected and `observeCollectionsPipeline` collects it into `ModSearchCollections.recentSearches`; `SearchViewModel`'s initial `SearchUiState` uses it.

## Ratings (f4778fd)
- Details page: ratings requested at page open (`loadMDBListRatingsEarly` → `MDBListRepository.getRatingsForItem`), not after TMDB enrichment; Arc's later call kept, no longer erases.
- Home prefetch unchanged (focused + next row, 250 ms debounce). Offered, not done: all rows at start, shorter debounce.

## Highlight (dd01a90)
`ModLook.kt`: `FILL` **0.05**, `SHEEN` **0.06**, `SELECTED` **0.03** (ui-changes.md's 0.07/0.08/0.04 are outdated).

## Black screen around the details page — FIXED both ways (her: "great the fix worked", on 3410bec)
Her requirement: **no black at all, opening or leaving**.
- Opening: Home records hero card → title IDs (`modRecordHeroCard`); NavHost hands the decoded hero picture (`ModDetailSeed`) + URL; details draws it until its own backdrop loads; no skeleton page in v2.
- Leaving: `ModernHomeHero.kt` draws the kept picture until the hero is prepared again. **Do not remove** (wrongly removed once in 46c7082).
- Not covered: opening from Search / Library / rows inside details.

## Shades over the picture (Home + details, v2) — decided: NO SHADE
Both alternatives rejected — do not propose again: bottom-left oval; full-height left shade to the end of the description block.

## La Villa des cœurs brisés episode pictures (open)
TVDB S11 has no episode images → her metadata addon (AIOMetadata "PG Dex") uses the show background. It keeps only the highest-scored background per (type, language), then takes the no-language one. Her textless S11 upload only wins if it's on the show page, tagged no language, and top-scored; TVDB scores aren't user-votable or public. App-side option offered (read `app_extras.seasonPosters` from the meta, use the season poster when an episode thumbnail falls back to the show background); fit not chosen (centred + blurred fill, or crop).

## Poster sources
Home/Search: Top Posters through PG Dex. Details rows: Arc's plain TMDB posters (Arc setting Paramètres → Disposition → Source d'affiches personnalisée, per screen, could change that — offered).

`main` not published. Unverified by her: b27dd06 round, f4a05e0, b56b0d6, f4778fd, d0e270e, 1583eb5, 16f24ec, b44fd25, 5b566f1, 1f2619d.
