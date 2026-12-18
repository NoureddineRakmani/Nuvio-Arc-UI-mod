#!/usr/bin/env bash
# Builds Arc + my changes (mod/v3) on this PC as a separate test app and installs it on the TV box.
#   App name: "PG Prime Test"   package: com.nuvio.tv.test.dev
# It never touches Nuvio, Nuvio Arc or Nuvio Mod.
set -euo pipefail
ROOT="${NUVIO_ROOT:-$HOME/nuvio-mod-dev}"   # NUVIO_ROOT: only for testing try.sh in a sandbox
MINE="$ROOT/mine"
SAVED="$MINE/mod/v3"           # my changes as on GitHub (dev)
ED="$ROOT/v3/mod"              # my changes being edited: edit here
WORK="$ROOT/v3/work"           # Arc + my changes, made by make.py at each build: never edit, never saved
ARCGIT="$ROOT/arc.git"         # Arc's releases (git, read only): make.py takes Arc's code from here
UPSTREAM_REPO="ysosrs123/NuvioTV-Fork"
UPSTREAM_URL="https://github.com/$UPSTREAM_REPO.git"
BOX="${NUVIO_BOX:-192.168.1.10:5555}"
SUFFIX=".dev"
EXPECTED="com.nuvio.tv.test.dev"
NAME="PG Prime"          # the app's name inside its texts
LABEL="PG Prime Test"    # the name under the test app's icon
START=$(date +%s)
# Commands (see mod/README.md, "Editing it yourself"):
#   bash ~/nuvio-try [smooth|fast|quick] fresh copy of my changes from GitHub, build, install
#   bash ~/nuvio-try edit              fresh copy, no build: then edit in ~/nuvio-mod-dev/v3/mod
#   bash ~/nuvio-try open <path>       one of Arc's files I changed, whole in v3/mod/files, to edit it there
#   bash ~/nuvio-try check             make the app's code and compile it (no app, no install): ~1 min
#   bash ~/nuvio-try keep [smooth|fast|quick] build and install with my edits as they are now
#        quick = like fast but without R8 and without pre-compiling on the box (~2 min): to check looks and
#                behaviour; it can be a little less smooth, so never use it to judge speed
#   bash ~/nuvio-try save "note"       test my edits and send them to GitHub (dev)
#   bash ~/nuvio-try discard           throw my unsaved edits away and start from a fresh copy
#   bash ~/nuvio-try update [tag]      move my changes onto the newest Arc release (or the one named)
#   bash ~/nuvio-try trace             record what happens when opening details pages (no build)
CMD="${1:-}"
case "$CMD" in
  trace) exec bash "$(dirname "$0")/trace.sh" ;;
  edit|open|check|keep|save|discard|update) shift ;;
  ""|smooth|fast|quick) CMD="build" ;;
  *) printf 'Unknown command "%s". Use: smooth, fast, quick, edit, open, check, keep, save, discard, update, trace\n' "$CMD"; exit 1 ;;
esac
shopt -s nullglob
MARK="$ROOT/v3/base"         # line 1: GitHub commit the edit copy came from; line 2: fingerprint of that copy
UNPUSHED="$ROOT/unpushed"    # exists when "save" made a commit that is not on GitHub yet
step() { printf '\n\033[1m== %s\033[0m\n' "$*"; }
fail() { printf '\n\033[1;31mSTOPPED: %s\033[0m\n' "$*"; exit 1; }
# Fingerprint of a copy of my changes (every file's path and content).
fingerprint() { (cd "$1" && find . -type f ! -path '*/__pycache__/*' -print0 | sort -z | xargs -0 sha1sum | sha1sum | cut -c1-40); }
has_unsaved_edits() { [ -f "$MARK" ] && [ -d "$ED" ] && [ "$(fingerprint "$ED")" != "$(sed -n 2p "$MARK")" ]; }
guard_edits() {
  if has_unsaved_edits; then
    fail "You have edits in ~/nuvio-mod-dev/v3/mod that are not saved.
  Keep them and build:   bash ~/nuvio-try keep
  Save them to GitHub:   bash ~/nuvio-try save \"what I changed\"
  Throw them away:       bash ~/nuvio-try discard"
  fi
}
mark() { printf '%s\n%s\n' "$(git -C "$MINE" rev-parse HEAD)" "$(fingerprint "$ED")" > "$MARK"; }

# Arc's release <tag> in arc.git (downloaded once).
arc_tag() {
  [ -d "$ARCGIT" ] || { git init -q --bare "$ARCGIT"; git -C "$ARCGIT" remote add origin "$UPSTREAM_URL"; }
  git -C "$ARCGIT" rev-parse -q --verify "refs/tags/$1" >/dev/null && return 0
  step "Downloading Arc $1"
  git -C "$ARCGIT" fetch -q --depth 1 origin "refs/tags/$1:refs/tags/$1" || fail "Could not download Arc $1 (no internet, or no such release)."
}

# A fresh copy of my changes, as on GitHub, to edit.
prepare() {
  [ -d "$SAVED" ] || fail "mod/v3 is missing from my changes. Tell Claude."
  step "Copying my changes (Arc $(tr -d '[:space:]' < "$SAVED/arc-base"))"
  mkdir -p "$ED"
  rsync -a --delete --exclude __pycache__ "$SAVED/" "$ED/"
  mark
}

# The app's code: Arc's release (arc-base) + my changes, written to v3/work. Prints what had to be merged.
make_work() {
  local tag; tag=$(tr -d '[:space:]' < "$ED/arc-base")
  arc_tag "$tag"
  local t; for t in $(awk '{print $1}' "$ED/whole-base" 2>/dev/null | sort -u); do arc_tag "$t"; done  # to compare the screens kept whole
  step "Making the app's code: Arc $tag + my changes"
  python3 "$ED/make.py" "$ARCGIT" "$WORK" || fail "My changes could not be put on Arc $tag (above). Tell Claude."
  if grep -qE '^(kept|arc|off): ' "$WORK/mod-report.txt"; then
    printf '\033[1;33mSome of my changes did not fit Arc as they are (lines above starting kept/arc/off). Tell Claude.\033[0m\n'
  fi
}

# App settings, Android SDK and Java 17: what Gradle needs (builds, and the tests run by save).
GRADLE_MEM=(-Dorg.gradle.jvmargs="-Xmx6g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" -Pkotlin.daemon.jvmargs=-Xmx8g)
build_env() {
# App settings (the same lines as the MOD_LOCAL_PROPERTIES secret).
SETTINGS="$ROOT/app-settings.txt"
if [ ! -f "$SETTINGS" ]; then
  found=$(find "$HOME/Downloads" "$HOME/Téléchargements" "$HOME" -maxdepth 1 -name 'MOD_LOCAL_PROPERTIES*.txt' 2>/dev/null | head -1 || true)
  if [ -n "$found" ]; then cp "$found" "$SETTINGS"; echo "Using app settings from $found"; fi
fi
# The SDK Android Studio installed in the home folder first: another one named in the environment (/opt/android-sdk)
# has no accepted licences and stopped builds.
if [ -d "$HOME/Android/Sdk/platforms" ]; then SDK="$HOME/Android/Sdk"; else SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"; fi
export ANDROID_SDK_ROOT="$SDK"
[ -d "$SDK/platforms" ] || fail "Android SDK not found at $SDK."
{ echo "sdk.dir=$SDK"; [ -f "$SETTINGS" ] && cat "$SETTINGS"
  # Scout (Arc's assistant, "Ask") is on unless the settings file says otherwise.
  [ -f "$SETTINGS" ] && grep -q '^SCOUT_ENABLED=' "$SETTINGS" || echo "SCOUT_ENABLED=true"; } > "$ROOT/local.properties.new"
cmp -s "$ROOT/local.properties.new" "$WORK/local.properties" || cp "$ROOT/local.properties.new" "$WORK/local.properties"
[ -f "$WORK/local.dev.properties" ] || : > "$WORK/local.dev.properties"
[ -f "$SETTINGS" ] || echo "NOTE: $SETTINGS not found - login, Trakt and ratings will be off in the test app."

# Java 17.
JAVA_HOME=""
for d in /usr/lib/jvm/java-17-openjdk /usr/lib/jvm/*17*; do [ -x "$d/bin/javac" ] && JAVA_HOME="$d" && break; done
if [ -z "$JAVA_HOME" ]; then
  step "Installing Java 17 (asks for your password, one time)"
  sudo pacman -S --needed --noconfirm jdk17-openjdk
  JAVA_HOME=/usr/lib/jvm/java-17-openjdk
fi
export JAVA_HOME ANDROID_HOME="$SDK"
}

compile_check() {
  build_env
  step "Compiling (no app is made)"
  ( cd "$WORK" && ./gradlew :app:compileFullDebugKotlin "-PnuvioAppIdSuffix=$SUFFIX" "${GRADLE_MEM[@]}" --console=plain -q ) \
    || fail "It does not compile (red lines above). Tell Claude."
  echo "Compiles."
}

build_install() {
local MODE="${1:-}"

# Make it the separate test app: its own name and icons, updater off (mod/dev/brand.py writes an extra resource
# folder, v3/work/mod-brand, that the build puts on top of Arc's).
python3 "$MINE/mod/dev/brand.py" "$WORK" "$MINE/mod" --name "$NAME" --app-name "$LABEL" --no-updates \
  || fail "Could not prepare the test app's name and icons. Tell Claude."
build_env

#   bash ~/nuvio-try          quick build (fast to make, the app is a bit laggy)
#   bash ~/nuvio-try smooth   quick build + pre-compiled on the TV
#   bash ~/nuvio-try fast     fully optimized build, like the real releases (takes longer to make)
#   bash ~/nuvio-try quick    like fast without R8 and box pre-compile (~2 min): looks/behaviour only, not speed
# Test builds only (CI never sets these): no lint scan (it never changes the app), and only the box's ABI.
DEV_PROPS=(-PmodDevBuild=true)
adb connect "$BOX" >/dev/null 2>&1 || true
box_abi=$(adb -s "$BOX" shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r' || true)
[ -n "$box_abi" ] && DEV_PROPS+=("-PmodAbi=$box_abi")
if [ "$MODE" = "fast" ] || [ "$MODE" = "quick" ]; then
  if [ "$MODE" = "quick" ]; then
    step "Building the quick check version (no R8: for looks and behaviour, not for speed)"
    DEV_PROPS+=(-PmodQuick=true)
  else
    step "Building the fully optimized version (several minutes)"
  fi
  ( cd "$WORK" && CI_USE_DEBUG_SIGNING=true ./gradlew :app:assembleFullRelease "-PnuvioAppIdSuffix=$SUFFIX" "${DEV_PROPS[@]}" "${GRADLE_MEM[@]}" --console=plain -q ) || fail "The build failed. Copy the red lines above to Claude."
  APK_DIR="$WORK/app/build/outputs/apk/full/release"; APK_KIND="release"
else
  step "Building (first time: 15-30 min, after that much faster)"
  ( cd "$WORK" && ./gradlew :app:assembleFullDebug "-PnuvioAppIdSuffix=$SUFFIX" "${GRADLE_MEM[@]}" --console=plain -q ) || fail "The build failed. Copy the red lines above to Claude."
  APK_DIR="$WORK/app/build/outputs/apk/full/debug"; APK_KIND="debug"
fi

step "Installing on the TV box"
adb connect "$BOX" >/dev/null || true
abi=$(adb -s "$BOX" shell getprop ro.product.cpu.abi | tr -d '\r')
apk="$APK_DIR/app-full-$abi-$APK_KIND.apk"
[ -f "$apk" ] || fail "No APK for $abi at $apk."
aapt2=$(ls "$SDK"/build-tools/*/aapt2 | sort -V | tail -1)
pkg=$("$aapt2" dump packagename "$apk")
[ "$pkg" = "$EXPECTED" ] || fail "Built package is $pkg, expected $EXPECTED. Not installing."
adb -s "$BOX" install -r "$apk"

# Quick builds skip the slow "optimize" step of real releases, so let the TV box pre-compile the app instead.
if [ "$MODE" = "smooth" ] || [ "$MODE" = "fast" ]; then
  step "Optimizing the app on the TV box (1-3 min)"
  adb -s "$BOX" shell cmd package compile -m speed -f "$EXPECTED" || echo "Optimizing failed - the app still works, just slower."
  adb -s "$BOX" shell am force-stop "$EXPECTED" || true
else
  echo "(Quick build: the app may feel laggy. Smoother: bash ~/nuvio-try smooth  -  fully optimized: bash ~/nuvio-try fast)"
fi
adb -s "$BOX" shell monkey -p "$EXPECTED" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1 || true
END=$(date +%s)
printf '\n\033[1;32mDone in %dm %02ds. "%s" is open on the TV.\033[0m\n' $(( (END-START)/60 )) $(( (END-START)%60 )) "$LABEL"
}

# Before saving: the mod's own tests and the tests naming a file I changed since the last save. After an Arc update
# (arc-base changed): every test, since Arc's code changed under all of my changes. A failing test stops the save.
run_tests() {
  local tests="" f n base_now base_saved
  base_now=$(tr -d '[:space:]' < "$ED/arc-base"); base_saved=$(tr -d '[:space:]' < "$SAVED/arc-base")
  build_env
  local args=()
  if [ "$base_now" != "$base_saved" ]; then
    step "Running every test (Arc $base_saved -> $base_now; about 10 min)"
  else
    tests=$( {
      (cd "$ED" && find files/app/src/test files/app/src/testFull edits/app/src/test edits/app/src/testFull -type f 2>/dev/null | sed -E 's#^(files|edits)/##; s#\.edit$##')
      diff -rq -x __pycache__ "$ED" "$SAVED" 2>/dev/null | sed -nE 's#^Files [^ ]*/v3/mod/((files|edits)/[^ ]+) and .*#\1#p; s#^Only in [^ ]*/v3/mod/((files|edits)[^:]*): (.*)#\1/\3#p' \
        | sed -E 's#^(files|edits)/##; s#\.edit$##' | while IFS= read -r f; do
          case "$f" in
            app/src/test/*|app/src/testFull/*) echo "$f" ;;  # testFull: tests of the full app (updater...)
            *.kt|*.java) n=$(basename "${f%.*}")
              (cd "$WORK" && command grep -rlw --include='*.kt' --include='*.java' -e "$n" app/src/test app/src/testFull || true) ;;
          esac
        done
    } | command grep -E '\.(kt|java)$' | sed -E 's#^app/src/test(Full)?/(java|kotlin)/##; s#\.(kt|java)$##; s#/#.#g' | sort -u || true )
    if [ -z "$tests" ]; then echo "No tests concern these edits."; return 0; fi
    step "Running the tests of the mod and of the changed files ($(wc -l <<< "$tests") test files)"
    while IFS= read -r n; do args+=(--tests "$n"); done <<< "$tests"
  fi
  local results="$WORK/app/build/test-results/testFullDebugUnitTest"
  rm -rf "$results"
  if ! ( cd "$WORK" && ./gradlew :app:testFullDebugUnitTest "-PnuvioAppIdSuffix=$SUFFIX" "${GRADLE_MEM[@]}" --console=plain -q --continue "${args[@]}" ); then
    local failed t still=""
    failed=$(command grep -l '<failure' "$results"/*.xml 2>/dev/null | sed 's#.*/TEST-##; s#\.xml$##' || true)
    [ -n "$failed" ] || fail "The tests did not build (red lines above), so nothing was saved. Tell Claude."
    # Some of Arc's own tests leave work running that breaks whichever test comes next, or fail under load
    # (seen on Arc without the mod). A test that fails only next to others is run again on its own.
    for t in $failed; do
      echo "Running $t again on its own (it can fail only because of the test before it)."
      ( cd "$WORK" && ./gradlew :app:testFullDebugUnitTest "-PnuvioAppIdSuffix=$SUFFIX" "${GRADLE_MEM[@]}" --console=plain -q --rerun --tests "$t" ) \
        && echo "  passed on its own." || still="$still
  $t"
    done
    [ -z "$still" ] || fail "Tests failed, so nothing was saved:$still
Tell Claude."
  fi
  echo "All passed."
}

# Tests my edits and sends them to GitHub (dev).
save_edits() {
  local msg="${1:-My edits}"
  [ -f "$MARK" ] || fail "Nothing to save yet. Start with: bash ~/nuvio-try edit"
  # Files opened whole go back to small edits first.
  if [ -f "$ED/.opened" ]; then
    arc_tag "$(tr -d '[:space:]' < "$ED/arc-base")"
    step "Turning the files I opened back into small edits"
    python3 "$ED/pack.py" "$ARCGIT" close || fail "An opened file could not be turned back into edits (above). Tell Claude."
  fi
  if ! has_unsaved_edits && [ ! -f "$UNPUSHED" ]; then echo "No edits to save."; return 0; fi
  [ -n "$(git -C "$MINE" config user.name || true)" ] && [ -n "$(git -C "$MINE" config user.email || true)" ] \
    || fail "Git needs your name and email once (they appear on your GitHub commits). Run:
  git config --global user.name \"Your name\"
  git config --global user.email \"the email of your GitHub account\"
then: bash ~/nuvio-try save \"$msg\""

  if has_unsaved_edits; then
    step "Checking GitHub for newer changes"
    git -C "$MINE" fetch -q --depth 1 origin dev
    local fresh from; fresh=$(git -C "$MINE" rev-parse FETCH_HEAD); from=$(sed -n 1p "$MARK")
    # Only a change to my changes (mod/v3) since this copy was made matters; commits of tools or notes (mod/dev,
    # the workflow) don't, as long as this PC's copy of the fork is up to date (the starter does that).
    if [ "$fresh" != "$from" ] && { [ "$(git -C "$MINE" rev-parse HEAD)" != "$fresh" ] \
         || [ "$(git -C "$MINE" rev-parse -q --verify "$fresh:mod/v3")" != "$(git -C "$MINE" rev-parse -q --verify "$from:mod/v3" 2>/dev/null || true)" ]; }; then
      fail "My changes on GitHub changed since this copy was made (saved from somewhere else). Nothing was saved;
your edits are still in ~/nuvio-mod-dev/v3/mod. Tell Claude."
    fi
    make_work
    compile_check
    run_tests

    step "Saving"
    rsync -a --delete --exclude __pycache__ --exclude heads --exclude .opened "$ED/" "$SAVED/"
    git -C "$MINE" add -A mod/v3
    # Every file of my changes must reach GitHub: a .gitignore rule once hid one (a folder of Arc's named "build").
    local lost; lost=$(git -C "$MINE" ls-files -o -i --exclude-standard -- mod/v3 | grep -v __pycache__ || true)
    [ -z "$lost" ] || fail "Git would leave out these files of my changes (a .gitignore rule): $lost
Nothing was sent. Tell Claude."
    if git -C "$MINE" diff --cached --quiet; then echo "No change to save."; else
      git -C "$MINE" diff --cached --stat | tail -1
      git -C "$MINE" commit -q -m "$msg"
    fi
  fi

  step "Sending to GitHub"
  if git -C "$MINE" push -q origin HEAD:dev; then
    rm -f "$UNPUSHED"; mark
    printf '\n\033[1;32mSaved to GitHub (dev).\033[0m Your next "bash ~/nuvio-try" builds include your edits.\n'
  else
    : > "$UNPUSHED"
    fail "Saved on this PC, but GitHub refused it (not signed in). One time:
  sudo pacman -S --needed github-cli && gh auth login && gh auth setup-git
then: bash ~/nuvio-try save"
  fi
}

# Moves my changes onto another Arc release (the newest by default): every small edit is put on Arc's new file
# (merged with Arc's changes where they touch nearby lines) and written again against it. Nothing changes when one
# of them clashes with Arc's own change: the list is for Claude.
update_arc() {
  local want="${1:-}" base
  base=$(tr -d '[:space:]' < "$ED/arc-base")
  if [ -z "$want" ]; then
    # Same rule as the app's updater and the release build: drafts ignored, highest version code wins.
    want=$(\
      curl -fsSL "https://api.github.com/repos/$UPSTREAM_REPO/releases?per_page=30" 2>/dev/null \
      | python3 -c 'import json,sys,re
best=max((r for r in json.load(sys.stdin) if not r.get("draft")), key=lambda r: int((re.findall(r"nuvio-fork-version-code: (\d+)", r.get("body") or "") or ["0"])[0]), default=None)
print(best["tag_name"] if best else "")' 2>/dev/null || true)
    [ -n "$want" ] || fail "Could not find the newest Arc release (no internet?)."
  fi
  if [ "$want" = "$base" ]; then echo "My changes are already on Arc $base."; return 0; fi
  arc_tag "$base"; arc_tag "$want"
  step "Moving my changes from Arc $base to Arc $want"
  if ! python3 "$ED/rebase.py" "$ARCGIT" "$want"; then
    printf '\n\033[1;31mArc %s changed the same lines as my changes (list above).\033[0m Nothing was changed.\n' "$want"
    echo "Tell Claude: \"finish the update to Arc $want\"."
    exit 1
  fi
  make_work
  compile_check
  step "Arc's changes to the screens I keep whole (Home hero, glass, top menu)"
  python3 "$ED/whole.py" "$ARCGIT" "$want" && echo "None: nothing to bring over." \
    || printf '\033[1;33mTell Claude: "look at Arc %s'"'"'s changes to the whole screens"\033[0m (the app works without them).\n' "$want"
  printf '\n\033[1;32mMy changes are on Arc %s.\033[0m Try it: bash ~/nuvio-try keep fast   then: bash ~/nuvio-try save "Arc %s"\n' "$want" "$want"
}

case "$CMD" in
  build)   guard_edits; prepare; make_work; build_install "${1:-}" ;;
  edit)    guard_edits; prepare
           printf '\n\033[1;32mReady to edit:\033[0m ~/nuvio-mod-dev/v3/mod  (files/ = my own files, edits/ = small changes to Arc'"'"'s files)\n'
           echo "To change one of Arc's files I already changed: bash ~/nuvio-try open app/src/main/java/com/nuvio/tv/<path>"
           echo "Then: bash ~/nuvio-try keep   (build your edits)   ->   bash ~/nuvio-try save \"note\"   (send to GitHub)" ;;
  open)    [ -f "$MARK" ] || fail "Start with: bash ~/nuvio-try edit"
           [ -n "${1:-}" ] || fail "Which file? bash ~/nuvio-try open app/src/main/java/com/nuvio/tv/<path>"
           arc_tag "$(tr -d '[:space:]' < "$ED/arc-base")"
           python3 "$ED/pack.py" "$ARCGIT" open "$1" || fail "Could not open $1 (above)."
           printf '\033[1;32mOpened:\033[0m ~/nuvio-mod-dev/v3/mod/files/%s  (save turns it back into small edits)\n' "$1" ;;
  check)   [ -f "$MARK" ] || fail "Start with: bash ~/nuvio-try edit"; make_work; compile_check ;;
  keep)    [ -f "$MARK" ] || fail "Start with: bash ~/nuvio-try edit"; make_work; build_install "${1:-}" ;;
  save)    save_edits "${1:-}" ;;
  discard) prepare; rm -f "$ED/.opened"; echo "Your unsaved edits are gone; the folder is a fresh copy." ;;
  update)  [ -f "$MARK" ] || prepare; guard_edits; update_arc "${1:-}" ;;
esac
