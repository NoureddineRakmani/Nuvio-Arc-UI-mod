# Nuvio Mod — instructions for Claude Code on Flora's PC

Flora builds **Nuvio Mod**, her own version of the Android TV app Nuvio Arc. Until 2026-11-14 the work was done
by Claude in a cloud session; this file hands it over to you, running on her PC (CachyOS, folder `~/nuvio-mod-dev`).
**Answer in English** (she sometimes writes in French). Her shell is fish; your Bash tool is bash, which is fine,
but commands you give *her* to type must work in fish (no `VAR=$(...)`; use `set VAR (...)` or `bash -c '...'`).

Read before changing anything: `mine/mod/README.md`, then the notes in `mine/mod/notes/`:
`addendum.md` (newest state — wins over the others), `ui-changes.md` (the look and the rules), `handoff.md`
(repo, signing, CI).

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

## How the mod is kept: `mod/v3` (since 2026-12-18; her design: Arc never edited, no clash on updates)
Arc's code is never edited or copied into the repo. `mod/v3/make.py <arc.git> <work> [tag]` takes Arc from its
release tag and writes the app's code to a thrown-away folder, from:
- `files/` — our own whole files at their place in Arc's tree (`Mod*.kt`, `ModLook.kt`, `ui/v3/Controls.kt`…), and the
  3 Arc screens we redesigned whole (`ModernHomeHero.kt`, `NuvioGlassSurface.kt`, `V2TopNavigation.kt`: Arc's changes to
  those do not reach us). `whole-base` says which Arc version each has caught up with; `make.py` reports, and
  `whole.py <arc.git>` writes as one diff, every Arc change since, until `whole.py done <tag>` records it was looked at.
- `edits/<same path>.edit` — small changes to Arc's files (`<<<< Arc` lines / `==== ours` lines / `>>>>`), put on Arc's
  current file at each build (`edits.py`). They never touch Arc's import lines: `imports.py` adds what our lines need on
  the package line (an edit naming a Flow's `map` etc. says `# import kotlinx.coroutines.flow.map` on a first line).
  `# optional` first line = if Arc changes those lines, Arc's own wins (CI refuses to release then).
- `look.py` — every TV-library `Button/Card/Surface/IconButton` in every file means ours (`ui/v3/Controls.kt`): no
  per-button look edits. Calls that draw their own look stay the library's.
- `app.gradle.kts` (appended to Arc's), `arc-base` (Arc version the edits are written against; `update` changes it).
- `rebase.py` moves every edit onto another Arc tag (nothing written if one clashes); `pack.py open|close` opens an
  edited Arc file whole in `files/` and turns it back into edits; `check.py` (Claude's tool after an Arc update:
  switches off small edits that no longer compile, lists them "to redo").
PG Prime has one look only: Arc's "Original Nuvio" interface is forced off (`ModFixedAppearance`), the v2 look is fixed.

## The loop (commands in `mod/README.md`, "Editing it yourself")
1. `bash ~/nuvio-try edit` — fresh copy of `mod/v3` from GitHub `dev` into `v3/mod` (refuses if there are unsaved edits).
2. Edit `v3/mod/files/...` or `v3/mod/edits/...`. To change an Arc file we edit: `bash ~/nuvio-try open <path>`
   (whole file in `files/`; `save` packs it back). A new Arc file to change: copy it from Arc into `files/`, edit,
   then `python3 v3/mod/pack.py ~/nuvio-mod-dev/arc.git` turns it into edits (files changing ≤150 lines).
3. `bash ~/nuvio-try check` — make + compile, no app (~1 min).
4. `bash ~/nuvio-try keep fast` — build (optimized, like real Arc) and install "PG Prime Test".
   `keep quick` = no R8, for looks only; `keep` alone = debug build: laggy, never compare its speed with Arc.
5. She tries it on the TV.
6. `bash ~/nuvio-try save "note"` — packs opened files, makes + compiles, runs the mod's tests + tests naming a changed
   file (after an Arc update: every test; a test failing only next to others is rerun alone), copies `v3/mod` to
   `mine/mod/v3`, commits and pushes to `dev`. Needs `gh` signed in (done) and git name/email (set).
`bash ~/nuvio-try discard` throws unsaved edits away. Tools (`mod/dev`, workflow) are edited in `mine/` and committed
there (`git -C ~/nuvio-mod-dev/mine commit` + `push origin HEAD:dev`), not through `save`.

**New Arc release** (every 1-2 days): `bash ~/nuvio-try update` → `rebase.py` puts every edit on the new Arc (3-way
merge where Arc touched nearby lines) and rewrites it against it, then make + compile. When an edit clashes nothing
changes and the files are listed: merge those by hand (`pack.py open`, fix, close), then `keep fast`, `save`. CI does
the same merge at each build and **refuses to release** when an edit doesn't fit (opens the failure issue).
`update` then shows Arc's changes to the 3 whole screens (`v3/<tag>-whole.diff`): bring over what shows in PG Prime's
look (`ModFixedAppearance` fixes Cinematic Glass + top menu: Liquid Glass/Obsidian/Pure Black/side menu never show), then
`python3 v3/mod/whole.py done <tag>` and `save`.
**CI test run** (no release, failure issue untouched): `gh workflow run build-my-nuvio.yml --ref dev` (any branch but
`main` is a test; on `main` tick "Test only"). Use it after changing the workflow, before publishing to `main`.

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

## Where things stand (2026-12-18)
`mod/v3` saved to `dev` (replaces `mod/patches`); built and on her TV, measured against the previous build (no
regression: cold start, Home scroll, details glide, player controls — `v3/apks/bench.sh`). `main` not published yet:
the release build switches to v3 when `dev` goes to `main` (her OK). Newest notes: `notes/addendum.md`.

## Older notes (2026-11-15; may be outdated: they speak of the patch system, replaced by mod/v3)
Future-proofing pass done (see the top of `notes/addendum.md`): name and icons out of the patches, real merges on
Arc updates, patches moved onto Arc 1.2.0-arc.1, code cleanup. **She has not tried that build yet**: things to
look at on the TV are the app name/icons/banner, Home → details (no black), Coming up cards, Search (voice
button + field focus), top menu on Home and on the details page. `main` not published.

**Open bug — Home "Coming up" (Calendar) row:** a card showing S11 E62 (La Villa des cœurs brisés, airs daily)
opens the show page on **S1 E1**; she says "it does flash something briefly and then S1E1". Official NuvioTV has no
such row. Fixes so far (see addendum): 8a9e0df (aired card → look up episode id → streams), 1f2619d (every card →
`onContinueWatchingClick` → NavHost intercept → streams if out, else details with `returnFocusSeason/Episode`
through `ui/navigation/ModHomeNavigation.kt`; trace marks `mod_comingup_*`). Still S1 E1 on her build. Two candidate paths, neither
confirmed: (a) streams screen opens then something returns to details; (b) details opens on S11 then Arc's
next-to-watch/return-focus logic (`MetaDetailsViewModel.updateNextToWatch`, `resolveReturnFocusStep` in
`MetaDetailsScreen.kt`) moves back to S1 because she has no watch history for the show.
**Next step:** confirm her installed build contains 1f2619d, capture the log above while she presses the card,
and find the path from `mod_comingup_*` marks + the ViewModel logs before changing code.

Other open items: startup speed vs Arc (5b566f1 — blur only while the top bar shows, folder covers 10 s after
start; not measured; if still slower, measure `adb shell am start -W -S` on both apps). La Villa episode pictures
(app-side season-poster option offered; she hasn't chosen the fit). Unverified by her: see addendum's last line.
