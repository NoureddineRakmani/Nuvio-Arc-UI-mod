# Nuvio Mod — history (superseded notes, kept for the record)

**Not instructions.** These describe older states: the patch system (`mod/patches`, `~/nuvio-mod-dev/arc`, `prepared`,
deleted 2026-12-18) and values since changed. The current state is `addendum.md` + `CLAUDE.md`; the code wins over both.

## 2026-11-15 — future-proofing pass (after an audit she asked for: "no janky patches, future proof")
Measured before: on Arc 1.2.0-arc.1 patches 05, 07, 08 failed in CI. Causes and what changed:
- **Name + icons were inside patch 08** (20 MB: 451 text files × ~38 languages, 259 images; 76 conflicts on 1.2.0). Now `mod/dev/brand.py` builds a resource overlay (`arc/mod-brand/res`, added to the `fullDebug`/`fullRelease` source sets by a line it appends to `app/build.gradle.kts`) at every build, locally and in CI; icons are plain files in `mod/brand/res`. `arc/app/src/main/res` is Arc's, untouched. Checked on a debug APK with aapt2: label, texts, icons.
- **Rename rules** (top of `brand.py`): "Nuvio Arc"/"Arc"/"Nuvio" → the name, except `KEEP_WHOLE` (fork credit, licence title/body) and `KEEP_NUVIO` (Nuvio account, servers, parties with Nuvio apps, supporting the Nuvio team: only "Arc"/"Nuvio Arc" renamed there). French "d'Arc" → "de PG Prime". Her call if she wants a text moved between lists.
- **`--3way` never merged in CI** (depth-1 clone has no old version). `mod/arc-base` = Arc version of the patches; CI fetches it when Arc is newer; `try.sh prepare` builds on it (no longer on "the Arc of the latest release"); `try.sh update` moves to a newer Arc; `save` rewrites `mod/arc-base`.
- **Code**: Home's navigation additions → `ui/navigation/ModHomeNavigation.kt` (`modOfferHeroToDetail`, `modOpenComingUpCard`); `NuvioNavHost.kt` keeps one-line calls. Trace-only code of the black-screen hunt removed (`ModDetailSeed.caller/lastReason`, `mod_seed_*`, `mod_first_state_*`, `mod_arc_placeholder_*`); **`mod_comingup_*` marks kept** (bug open). Glass tint/alphas only in `ModLook.kt`. Top menu's details-page focus guard written once (`modMenuCanFocus`, `MOD_MENU_UP_WINDOW_MS`). Hero shade values that draw nothing in v2 full-screen back to Arc's.
- Left on purpose: the 500 ms "entered with Up" window in `V2TopNavigation.kt` (works on her TV; a key-state version needs a TV test first); `modShownHeroFor`'s key fallback (only used for a hero card not yet recorded; removing it risks the black-screen fix); `if (false &&`/`if (true) return` switches (smaller patch than deleting Arc's lines); `nuvioGlass`/`nuvioV2Focus` keep a mod copy next to Arc's original (player) — when Arc changes its glass/focus internals, compare by hand.
- Moved onto **Arc 1.2.0-arc.1** with `update`; hand merges: `NuvioNavHost.kt` (`rootComposable` wrapper), `SearchScreen.kt` (voice button `onVoiceFocusChanged`).

## SHE NOW EDITS TOO (88fb8f6) — the patch-system loop, superseded by mod/v3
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

## Highlight (dd01a90) — values since changed (see ModLook.kt)
`ModLook.kt`: `FILL` **0.05**, `SHEEN` **0.06**, `SELECTED` **0.03** (ui-changes.md's 0.07/0.08/0.04 are outdated).

## La Villa des cœurs brisés episode pictures (open)
TVDB S11 has no episode images → her metadata addon (AIOMetadata "PG Dex") uses the show background. It keeps only the highest-scored background per (type, language), then takes the no-language one. Her textless S11 upload only wins if it's on the show page, tagged no language, and top-scored; TVDB scores aren't user-votable or public. App-side option offered (read `app_extras.seasonPosters` from the meta, use the season poster when an episode thumbnail falls back to the show background); fit not chosen (centred + blurred fill, or crop).
