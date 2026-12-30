# Nuvio Mod — current state (newest truth; wins over ui-changes.md)

Only what is true now. Superseded notes moved to `history.md` (never instructions). Values of the look (fills, glass,
grow) are not copied here: they live only in `ui/v2/components/ModLook.kt` — read them there.

## Settled facts (short)
- "Coming up" card opening S1 E1: her report from 2026-12-09 was **dropped by her** (2026-12-11). Our opener
  (`ModComingUp.kt`, `modOpenComingUpCard` in `ModHomeNavigation.kt`) is still in the app. Details: `history.md`.
- La Villa episode pictures: sorted by a setting (TMDB → Episodes off).
- Start slower than Arc (2026-11): two causes fixed (5b566f1), see `history.md`; cold start measured equal on v3
  (2026-12-18, `v3/apks/bench.sh`).

## 2026-12-19 — tried and dropped: our screens as frozen whole files
The 102 Arc screens we edit were turned into whole files of ours (Arc's changes to them waiting for a look), then
reverted the same day after measuring Arc's last update (6.0 → 6.1) replayed both ways: merged edits (kept) = 36 compile
errors in 3 files; frozen screens = 259 errors in 32 files (Arc changes its engine and screens together; freezing shared
pieces such as settings controls/theme also broke Arc screens we never touched). Every Arc release would have stopped
CI's automatic release. Open idea (untested, her call): our screens under our own names next to Arc's untouched ones,
reading Arc's data through one small translator per screen — try on the details page and measure before anything else.

## 2026-12-19 — ours always wins (her rule: "no conflict, no effect of ours sacrificed")
- `edits.place` ladder at every build and `update`: fits → 3-way merge → where Arc changed the same lines, **ours is used
  there** and Arc's other changes to the file still come in (`git merge-file --ours`). Never Arc's file instead of ours,
  never a stop. Removed: `# optional` marks (Arc's own won), `check.py` (switched our edits off), CI's refusal.
- Arc's changes that ours overrode wait in `caught-up` (with the 3 screens kept whole); `caught.py` shows them as one diff;
  CI keeps one notice "Arc changes waiting for a look (PG Prime has all of mine)".
- Measured (dry run, 6.1 edits onto Arc 6.0 = the 6.0↔6.1 difference): 128 fit, 24 clashed; with the ladder all 24 placed,
  every line of ours present. Round trip 6.1→6.0→6.1 gives identical code except 2 files with code duplicated by the
  double trip (a compile error, not silent).
- The one stop left, for any method: Arc renames/removes code ours uses → compile error (on 6.0: 159 errors, also in our
  own whole files). Then no release; PG Prime stays on its last good version; the failure notice says "adapt PG Prime".
  Taking the old Arc file whole instead was measured worse (283 errors), so there is no such fallback.
- CI runs my tests (own + Arc's tests of files I edit) before every release; test runs skip R8.
- try.sh: two builds only, quick (default, no R8) and `fast`; the debug build is gone (`smooth` = `fast`).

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
  `mod/v3` (since 2026-12-19 mine always win: see the next section).
- Audit after (her ask "can you do better"): brand.py's "picture no longer in Arc" note was false (Arc's wordmark became
  .webp; Android matches by name: her picture is in the APK, pixels checked) — brand.py now compares like Android.
  The 3 whole screens: all caught up with Arc 6.1 (checked line by line), now tracked by `caught-up`/`caught.py`.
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

## Not written down before (found in the audit)
- Streams screen opened from a Home card starts on Home's hero picture: `ModStreamSeed` (HeroArtwork.kt) → `StreamScreen(modPicture)` → `LoadingOverlay(modPicture)`.
- Top menu on the details page: Up from the top buttons enters it (`LocalModTopMenuAbove`; the buttons' `up` is `FocusRequester.Default` there), Back in the menu returns to the page; the menu can't take focus by itself (page opening, back from the player).
- Home trailers with black bars baked in are slid up, not zoomed (`TrailerPlayer(liftLetterbox)`).

## Top menu: Left at the far left (16f24ec)
Left at the far left of any row brings the menu bar in, like the side menu. Same logic as Arc's side-menu scaffolds (`MainActivity.kt` content-root `.onKeyEvent`: try `moveFocus(Left)`, else open the menu), added to `V2TopNavigation`'s content box on root routes → `entryFocus.requestFocus()`. Arc's `blockLeftOnFirstExpandedItem` still consumes Left first; text fields consume Left while the cursor can move.

## Search page
- d0e270e: no "Lancer une recherche" placeholder.
- 1583eb5: collections from the first frame + folder covers preloaded (timing changed in 5b566f1). `ui/screens/search/ModSearchCollections.kt`: Home's `observeCollectionsPipeline` calls `keep(saved, appContext)`; `SearchViewModel.modCollections` starts from `last`.
- b44fd25: recent searches from the first frame: `HomeViewModel` gets `modSearchHistoryDataStore` injected and `observeCollectionsPipeline` collects it into `ModSearchCollections.recentSearches`; `SearchViewModel`'s initial `SearchUiState` uses it.

## Ratings (f4778fd)
- Details page: ratings requested at page open (`loadMDBListRatingsEarly` → `MDBListRepository.getRatingsForItem`), not after TMDB enrichment; Arc's later call kept, no longer erases.
- Home prefetch unchanged (focused + next row, 250 ms debounce). Offered, not done: all rows at start, shorter debounce.

## Black screen around the details page — FIXED both ways (her: "great the fix worked", on 3410bec)
Her requirement: **no black at all, opening or leaving**.
- Opening: Home records hero card → title IDs (`modRecordHeroCard`); NavHost hands the decoded hero picture (`ModDetailSeed`) + URL; details draws it until its own backdrop loads; no skeleton page in v2.
- Leaving: `ModernHomeHero.kt` draws the kept picture until the hero is prepared again. **Do not remove** (wrongly removed once in 46c7082).
- Not covered: opening from Search / Library / rows inside details.

## Shades over the picture (Home + details, v2) — decided: NO SHADE
Both alternatives rejected — do not propose again: bottom-left oval; full-height left shade to the end of the description block.

## Poster sources
Home/Search: Top Posters through PG Dex. Details rows: Arc's plain TMDB posters (Arc setting Paramètres → Disposition → Source d'affiches personnalisée, per screen, could change that — offered).

## 2026-12-30 — Arc 10.2, focus look on Arc's control body, glass on Arc's file
- Focus look: one hook in Arc's `LightControl` body (fill painted from ModLook) instead of per-site wrappers; per-site look calls 77 → 13; edits 650 → 442 hunks. `modFocusFill`/`modFocusContent` gone; `ArcSurface.kt` edit maps Arc's focus helpers to our theme colour.
- Highlight drawn once (slot handshake); stuck highlights fixed (glass no longer self-draws on Arc's `focused` = selected).
- Glass: Arc's `NuvioGlassSurface.kt` back + one line → `ModGlass.kt`. Player buttons call `modGlass(..., bodyScale=)`.
- Settings: catalogue order + collections pages show their list on the first frame (`ModCatalogOrderMemory`, `ModSearchCollections.last`); first catalogue-order opening per app start still ~0.3 s.
- Measured on TV, not fixed: 1.0 s black profile → Home; 0.55 s black between idle-slideshow pictures.
- She rejected: pinning Arc; "set aside tweaks that don't fit a new Arc" (her rule: ours never gives way).
