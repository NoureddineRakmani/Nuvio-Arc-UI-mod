# Nuvio Mod — instructions for Claude Code on Flora's PC

Flora builds **Nuvio Mod**, her own version of the Android TV app Nuvio Arc. Until 2026-11-14 the work was done
by Claude in a cloud session; this file hands it over to you, running on her PC (CachyOS, folder `~/nuvio-mod-dev`).
**Answer in English** (she sometimes writes in French). Her shell is fish; your Bash tool is bash, which is fine,
but commands you give *her* to type must work in fish (no `VAR=$(...)`; use `set VAR (...)` or `bash -c '...'`).

Read before changing anything: `mine/mod/README.md`, then the notes in `mine/mod/notes/`:
`addendum.md` (current state — wins over the others), `ui-changes.md` (the look and the rules), `handoff.md`
(repo, signing, CI). `history.md` = superseded notes, never instructions. The code wins over every note: values of the
look live only in `ModLook.kt`.

## Her working rules (all still in force)
- **Check Arc's own settings before coding.** Only patch what settings can't do.
- **No guesses.** Verify in source (or a trace/log) before stating a cause or proposing a fix; say plainly what you
  read vs what you ran. Her words: "stop making guesses… search instead, be thorough".
- Do exactly what she asked — but when she names a scope ("the details page", "everywhere"), apply it to the
  whole scope without making her list every button.
- "Check" = audit and report only; change nothing until she says.
- Ambiguous request → ask one short question.
- Keep answers simple and consistent. Design direction: "closer to an Apple TV UI, not identical". No shades over
  pictures (two attempts rejected — don't propose again). No black screens anywhere (see addendum).

## Safety (her requests — never break these)
- Never replace or touch the apps `com.nuvio.tv` (official Nuvio) or `com.nuvio.tv.test` (Nuvio Arc).
  Her real mod is `com.nuvio.tv.test.mod`; test builds are `com.nuvio.tv.test.dev` ("PG Prime Test"; the app is named PG Prime since 2026-11-15).
- Never print, quote or copy API keys/tokens: `arc/local.properties`, her settings file, her addon configs.
  Mask them if you must read a file containing them.
- Don't send signed playback reports from a modified build (those keys stay empty).
- Her name, email and accounts: ask her, never fill them in (e.g. git name/email for commits).
- Branch `dev` = work in progress. **Don't publish to `main`** (CI builds and releases `main`) until she has
  tried the build and says so.
- Commit messages end with a `Co-Authored-By:` line for the Claude model you are.

## Layout on this PC
| Path | What it is |
|---|---|
| `~/nuvio-try` | starter: updates `mine`, then runs `mine/mod/dev/try.sh` |
| `~/nuvio-mod-dev/mine` | sparse, depth-1 clone of the fork, `mod/` only. **Reset to GitHub `dev` on every `nuvio-try` run** (unless `unpushed` exists) — never keep work here |
| `~/nuvio-mod-dev/v3/mod` | copy of `mod/v3` being edited. **Edit here** (`files/`, `edits/`) |
| `~/nuvio-mod-dev/v3/work` | Arc + my changes, made by `make.py` at each build/check (and `mod-brand/` by `brand.py`); never edit, never saved |
| `~/nuvio-mod-dev/arc.git` | Arc's releases (bare git, tags fetched as needed); `make.py` reads Arc's code from here |
| `~/nuvio-mod-dev/v3/base`, `unpushed` | state markers used by `try.sh` |
| `~/nuvio-mod-dev/CLAUDE.md` | one line importing this file; keep it that way |
| `~/nuvio-mod-dev/pg-voice` | **PG Voice** (`com.pgprime.voice`), her own mic-button assistant app (separate from PG Prime). Sources saved in the fork as `mod/voice/`; read `mod/voice/README.md` |

Repos: fork `NoureddineRakmani/Nuvio-Arc-UI-mod` (branch `dev`); upstream Arc `ysosrs123/NuvioTV-Fork`.
TV box adb: `192.168.1.10:5555`. The old patch-system folders were deleted 2026-12-18 (their changes: `v3/backups/*.diff.gz`).

## How the mod is kept: `mod/v3` (since 2026-12-18; her design: Arc never edited, ours always wins, no clash stops anything)
Arc's code is never edited or copied into the repo. `mod/v3/make.py <arc.git> <work> [tag]` takes Arc from its
release tag and writes the app's code to a thrown-away folder, from:
- `files/` — our own whole files at their place in Arc's tree (`Mod*.kt`, `ModLook.kt`, `ModGlass.kt`…), and the
  2 Arc screens we redesigned whole (`ModernHomeHero.kt`, `V2TopNavigation.kt`: Arc's changes to those do not reach us
  by themselves). The glass is Arc's own file again since 2026-12-30: one edit line at the start of `nuvioGlass` sends
  every glass to our `ModGlass.kt`, so options Arc adds never break the build. `caught-up` lists every file where Arc's
  changes wait for a look (those 2 screens, and edited files where ours won over Arc's change to the same lines) with
  the Arc version looked at; `make.py` reports, `caught.py <arc.git>` writes every Arc change since as one diff,
  `caught.py done <tag>` records it.
- `edits/<same path>.edit` — small changes to Arc's files (`<<<< Arc` lines / `==== ours` lines / `>>>>`), put on Arc's
  current file at each build (`edits.py`). They never touch Arc's import lines: `imports.py` adds what our lines need on
  the package line (an edit naming a Flow's `map` etc. says `# import kotlinx.coroutines.flow.map` on a first line).
  **Ours always wins** (`edits.place`): fits → 3-way merge → where Arc changed the same lines, ours is used there and
  Arc's other changes to the file come in; Arc's change waits in `caught-up`. Never Arc's file instead, never a stop.
- Focus look (her rule: Arc's classes, our values): one hook in Arc's control body (`ui/light/LightControl.kt` edit →
  `modControlLook` in `ui/v3/LightControls.kt`, `modPaintControlFill` in `ModLook.kt`) gives every Arc Button/Card/
  Surface/IconButton PG Prime's focused look; `look.py` swaps nothing any more (`PAIRS = ()`, since 2026-12-30).
- `app.gradle.kts` (appended to Arc's), `arc-base` (Arc version the edits are written against; `update` changes it).
- `rebase.py` moves every edit onto another Arc tag with the same ladder (never refuses; where ours won, the file goes in
  `caught-up`; a file Arc removed becomes one of our whole files); `pack.py open|close` opens an Arc file whole in
  `files/` and turns it back into edits.
PG Prime has one look only: Arc's "Original Nuvio" interface is forced off (`ModFixedAppearance`), the v2 look is fixed.

## The loop (commands in `mod/README.md`, "Editing it yourself")
1. `bash ~/nuvio-try edit` — fresh copy of `mod/v3` from GitHub `dev` into `v3/mod` (refuses if there are unsaved edits).
2. Edit `v3/mod/files/...` or `v3/mod/edits/...`. To change any Arc file (already edited or not):
   `bash ~/nuvio-try open <path>` (whole file in `files/`; `save` packs it back into small edits).
3. `bash ~/nuvio-try check` — make + compile, no app (~1 min).
4. `bash ~/nuvio-try keep` — quick build (no R8: looks and behaviour) and install "PG Prime Test".
   `keep fast` = optimized like the real releases: speed, animations, and before publishing. (No debug build any more.)
5. She tries it on the TV.
6. `bash ~/nuvio-try save "note"` — packs opened files, makes + compiles, runs the mod's tests + tests naming a changed
   file (after an Arc update: every test; a test failing only next to others is rerun alone), copies `v3/mod` to
   `mine/mod/v3`, commits and pushes to `dev`. Needs `gh` signed in (done) and git name/email (set).
`bash ~/nuvio-try discard` throws unsaved edits away. Tools (`mod/dev`, workflow) are edited in `mine/` and committed
there (`git -C ~/nuvio-mod-dev/mine commit` + `push origin HEAD:dev`), not through `save`.

**New Arc release** (about weekly in Dec 2026: 29 Nov, 5, 8, 14 Dec): CI builds it by itself with the same ladder,
runs my tests and releases (all of ours in). On the PC, `bash ~/nuvio-try update` moves the edits onto it (`rebase.py`)
so they sit on Arc's new lines, then make + compile, then shows Arc's waiting changes (`v3/<tag>-caught.diff`): bring over
what applies to PG Prime's look (`ModFixedAppearance` fixes Cinematic Glass + top menu: Liquid Glass/Obsidian/Pure
Black/side menu never show) by editing ours (`open`), then `python3 v3/mod/caught.py done <tag>`, `keep fast`, `save`.
The one thing that still stops a release: Arc renamed/removed code ours uses (compile error) or a test of mine fails —
PG Prime stays on its last release and the failure notice opens: adapt ours.
**CI test run** (no release, failure issue untouched): `gh workflow run build-my-nuvio.yml --ref dev` (any branch but
`main` is a test; on `main` tick "Test only"). Use it after changing the workflow, before publishing to `main`.
A publish whose exact code (mod/v3, mod/dev, mod/brand) on the same Arc release already passed a test run skips the
tests (~9 min; marker artifact `tested-<key>`, 30 days); a new Arc release is always tested.

**Name and icons are not in mod/v3.** `mod/dev/brand.py` (run by `try.sh` at every build and by CI) writes
`<work>/mod-brand/res`: every text that names the app, renamed, + the pictures from `mod/brand/res`; the build puts
that folder on top of Arc's resources. Arc's `res` keeps its own texts ("Nuvio Arc"): expected. Which texts keep the
name Nuvio (credits, licence, Nuvio account/team): the two lists at the top of `brand.py`.

Mark every change with a `// Nuvio Mod:` comment, keep edits to Arc's files small (they survive Arc updates).
Logic longer than a few lines goes in a mod-owned file in `files/` with a one-line call from Arc's file: Arc's big
files (`NuvioNavHost.kt`, `SearchScreen.kt`, `MetaDetailsScreen.kt`, `HeroSection.kt`) change in almost every release.
Colours/strengths of the look live only in `ModLook.kt`.
Arc code switched off with `if (false && …)` / `if (true) return` is deliberate: deleting Arc's lines instead
would make the edit clash with Arc's next edit of them.

## Kotlin/Compose lessons from this project
- An extension function/property must be **imported**; it can't be called by its fully qualified name
  (two past build errors). Non-extensions (e.g. `androidx.compose.runtime.remember`) can be.
- `if (a) x else { y } ?: z` binds the elvis to the else branch only — parenthesise.
- androidx.tv `Button`/`Card` content has a 58×40dp minimum; their `modifier` sits outside the focus scale.
- Modern Home card key = `<rowStableKey>_<apiType>:<id>`: never parse IDs out of keys.

## Debugging on the TV
- `bash ~/nuvio-try trace` records Arc's details-page timings (log tag `NuvioDetails`) to `~/nuvio-details-trace.txt`.
- Custom capture: `adb shell setprop log.tag.NuvioDetails VERBOSE; adb logcat -c`, reproduce, then
  `adb logcat -d -v time -s NuvioDetails:V MetaDetailsViewModel:V StreamScreenViewModel:V`.
- Prefer a log over reasoning about what *might* happen.

## Where things stand (2026-12-30)
`main` = PG Prime on Arc 1.2.0-arc.10.2 (published 2026-12-30 on her word), with the focus-look rework (one hook in
Arc's control body), the glass back on Arc's file, round 1/2 UI fixes (add-ons page, stream list, long-press menu,
hidden settings) and Settings catalogue/collection pages shown on their first frame. Newest notes: `notes/addendum.md`.
Before: main sat on Arc 6.1 from 18 to 30 Dec (Arc 8 to 10.2 did not build: issue #3).
Known, not done: 1.0 s black between profile screen and Home; 0.55 s black between idle-slideshow pictures.
CI: releases (main) and test runs (any other branch, every push to dev) queue apart; notes/READMEs/voice pushes build nothing.

## Settled — do not propose again (checked 2026-12-18)
- "Coming up" card opening S1 E1: **dropped by her** (2026-12-11).
- Automatic updates: done (`UpdatePreferences` default on, in `mod/v3/edits`).
- La Villa episode pictures: sorted by a setting (TMDB Episodes off).
- Unused features running at startup: switched off 2026-11-28 (party, media-server sync, server state); profile skip at start done 2026-11-22.
- Glide/scroll: traced 2026-12-10; ideas tried failed. Only open lead: repeated picture decodes (131/388 in 2 min, cause unknown).
Before proposing anything, check the newest notes (`notes/addendum.md`) and Claude's memory, not only this file.
