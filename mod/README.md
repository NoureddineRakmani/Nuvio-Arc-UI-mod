# Nuvio Mod

My own version of Nuvio Arc, installed next to Nuvio and Nuvio Arc (it never replaces them).

- App name on the TV: **PG Prime** (was "Nuvio Mod"; package `com.nuvio.tv.test.mod`)
- Built automatically by `.github/workflows/build-my-nuvio.yml`: every 6 hours it checks for a new Nuvio Arc release, applies my changes and publishes a new release here. The app's built-in updater picks it up.
- My changes live in `mod/v3/`: my own files (`files/`) and small changes to Arc's files (`edits/`), put on Arc's
  newest release at every build by `mod/v3/make.py`. Arc's own code is never copied or edited. The app's name and my
  icons are separate: `mod/brand/` (see its README). `mod/v3/arc-base` says which Arc version the edits are written on.
- To build right now: Actions tab → "Build my Nuvio" → Run workflow.

Secrets needed (Settings → Secrets and variables → Actions):
`MOD_KEYSTORE_BASE64`, `MOD_KEYSTORE_PASSWORD`, `MOD_LOCAL_PROPERTIES`.

Keep a copy of the signing key file (`nuvio-mod.p12`) and its password somewhere safe:
if it's lost, Nuvio Mod has to be uninstalled and reinstalled once with a new key.

## Working with Claude Code on the PC
`mod/CLAUDE.md` holds the project context and rules for Claude Code; `mod/notes/` holds the change notes
(`addendum.md` is the newest). `~/nuvio-try` creates `~/nuvio-mod-dev/CLAUDE.md`, which points to it, so start
Claude Code in `~/nuvio-mod-dev`. Keep the notes up to date when something changes.

## Editing it yourself (on the PC)

All commands work in the normal terminal (fish is fine).

| Command | What it does |
|---|---|
| `bash ~/nuvio-try edit` | Fresh copy of my changes in `~/nuvio-mod-dev/v3/mod`, no build. |
| *(edit files in `~/nuvio-mod-dev/v3/mod`)* | `files/` = my own files, `edits/` = small changes to Arc's files. |
| `bash ~/nuvio-try open <path>` | One of Arc's files (changed already or not), whole, in `v3/mod/files/` to edit it comfortably (e.g. `app/src/main/java/com/nuvio/tv/ui/screens/search/SearchScreen.kt`). `save` turns it back into small edits. |
| `bash ~/nuvio-try check` | Puts my changes on Arc and compiles, without making the app (~1 min). |
| `bash ~/nuvio-try keep` | Build and install with my edits as they are now (`keep smooth`, `keep fast` also work). `keep quick` (~2 min): like `fast` without R8 and without pre-compiling on the box, to check looks and behaviour — not to judge speed. |
| `bash ~/nuvio-try save "what I changed"` | Compiles, runs the mod's tests and the tests of the files you changed (a failing test stops the save), sends my changes to GitHub (`dev`). |
| `bash ~/nuvio-try discard` | Throws your unsaved edits away and gives a fresh copy. |
| `bash ~/nuvio-try update` | Arc released a new version: moves my changes onto it and compiles. If one of my edits clashes with Arc's change, nothing changes and it lists the files: tell Claude. It also says when Arc changed one of the screens I redesigned whole (Home hero, glass, top menu): tell Claude, the app works meanwhile. Then `keep fast` to try and `save` to keep. |
| `bash ~/nuvio-try` / `smooth` / `fast` | Fresh copy from GitHub, build, install. **Refuses to run if you have unsaved edits**, so nothing is lost by accident. |

Good to know
- Only `~/nuvio-mod-dev/v3/mod` is saved. `~/nuvio-mod-dev/v3/work` is made again at every build: edits there are lost.
- Arc's texts still say "Nuvio Arc": that is normal. The name "PG Prime" and my icons are
  put on top when the app is built (`mod/brand/`), so they never clash with Arc's updates.
- If my changes on GitHub changed while you were editing (saved from elsewhere), `save` stops and keeps your edits in `~/nuvio-mod-dev/v3/mod`: tell Claude.
- `save` sends to `dev`, never to `main`: the published Nuvio Mod only changes when `main` is updated.
- One-time setup for `save`: your name and email for commits (`git config --global user.name "…"` and `git config --global user.email "…"`), and signing in to GitHub (`sudo pacman -S --needed github-cli && gh auth login && gh auth setup-git`). `save` tells you when one is missing.
- The release build does the same as `update` by itself; when one of my edits doesn't fit a new Arc it does not release (it opens an issue here) rather than publish PG Prime with a change missing.
