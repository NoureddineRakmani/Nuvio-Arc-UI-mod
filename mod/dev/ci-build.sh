#!/usr/bin/env bash
# ci-build.sh <arc tag>: PG Prime on that Arc release, in ./arc (CI only; run from the workspace root, after the
# signing step wrote $RUNNER_TEMP/local.properties). Make (mod/v3) -> PG Prime name/version -> my tests -> build ->
# package check. Exits non-zero if any of it fails; the workflow then tries the next Arc release (older, known good).
# On success it writes $RUNNER_TEMP/attempt.env (MOD_VERSION, MOD_CODE, BUILT_TAG, TESTED_KEY) for the next steps.
set -euo pipefail
tag=$1
attempt="$RUNNER_TEMP/attempt.env"; : > "$attempt"
echo "::group::PG Prime on Arc $tag"
trap 'echo "::endgroup::"' EXIT

# Arc's version code for this release (its release notes, as the app's updater reads it); 0 = from the build file.
code=$(gh api "repos/${UPSTREAM_REPO}/releases/tags/${tag}" --jq '.body // ""' 2>/dev/null \
  | grep -oP 'nuvio-fork-version-code: \K[0-9]+' | head -1 || true)

git -C arc.git rev-parse -q --verify "refs/tags/$tag" >/dev/null \
  || git -C arc.git fetch -q --depth 1 origin "refs/tags/$tag:refs/tags/$tag"
rm -rf arc
# Arc's code + my own files + my small edits to Arc's files (mod/v3/make.py). Arc's changes mine overrode are listed
# for the "waiting for a look" notice.
python3 mine/mod/v3/make.py arc.git arc "$tag"
grep -E "^(ours|kept): |^Arc changed a file we replace|wait for a look|^new in Arc" arc/mod-report.txt > "$RUNNER_TEMP/waiting.txt" || true

cd arc
python3 ../mine/mod/dev/ci-name.py "$GITHUB_REPOSITORY" "$GITHUB_RUN_NUMBER" "$APP_LABEL" "$tag" "${code:-0}" "$attempt"
# Name and icons, in every language: an extra resource folder on top of Arc's (see mod/brand).
python3 ../mine/mod/dev/brand.py . ../mine/mod --name "$APP_LABEL"
cp "$RUNNER_TEMP/local.properties" local.properties
touch local.dev.properties

# My tests: my own and Arc's tests of the files I edit (as "save" does on the PC). The same code on the same Arc
# release that already passed in a test run (artifact tested-<key>, 30 days) is not tested again (~9 min).
key=$( { echo "$tag"; for d in mod/v3 mod/dev mod/brand; do git -C ../mine rev-parse "HEAD:$d"; done; } | sha256sum | cut -c1-40)
n=$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=tested-$key" --jq '[.artifacts[]|select(.expired|not)]|length' 2>/dev/null || echo 0)
tested=""
if [ "${n:-0}" -gt 0 ]; then
  echo "Already passed the tests in a test run: skipped."
else
  args=()
  for t in $(cd ../mine/mod/v3 && find files/app/src/test files/app/src/testFull edits/app/src/test edits/app/src/testFull -type f 2>/dev/null \
             | sed -E 's#^(files|edits)/##; s#\.edit$##; s#^app/src/test(Full)?/(java|kotlin)/##; s#\.(kt|java)$##; s#/#.#g' | sort -u); do
    args+=(--tests "$t")
  done
  echo "${#args[@]} test options"
  results=app/build/test-results/testFullDebugUnitTest
  if ! ./gradlew :app:testFullDebugUnitTest "-PnuvioAppIdSuffix=${APP_ID_SUFFIX}" --continue "${args[@]}"; then
    failed=$(grep -l '<failure' "$results"/*.xml 2>/dev/null | sed 's#.*/TEST-##; s#\.xml$##' || true)
    [ -n "$failed" ] || { echo "::warning::Arc $tag: the tests did not build"; exit 1; }
    # Some of Arc's own tests fail only next to others (2026-12-19): a failing test runs again on its own.
    still=""
    for t in $failed; do
      echo "Running $t again on its own"
      ./gradlew :app:testFullDebugUnitTest "-PnuvioAppIdSuffix=${APP_ID_SUFFIX}" --rerun --tests "$t" || still="$still $t"
    done
    [ -z "$still" ] || { echo "::warning::Arc $tag: tests failed:$still"; exit 1; }
  fi
  tested=$key
fi

# Test runs skip R8 (the slow optimizer, ~10 min): the PC's "keep fast" runs it before anything is published.
if [ "$TEST_ONLY" = "true" ]; then quick=(-PmodQuick=true); else quick=(); fi
./gradlew :app:assembleFullRelease "-PnuvioAppIdSuffix=${APP_ID_SUFFIX}" "${quick[@]}" --stacktrace

# Safety: must not replace Nuvio or Nuvio Arc.
aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
shopt -s nullglob
apks=(app/build/outputs/apk/full/release/*.apk)
[ ${#apks[@]} -gt 0 ] || { echo "::warning::Arc $tag: no APK was built."; exit 1; }
for apk in "${apks[@]}"; do
  pkg=$("$aapt2" dump packagename "$apk")
  echo "$(basename "$apk"): $pkg"
  if [ "$pkg" != "$EXPECTED_PACKAGE" ]; then
    echo "::error::$(basename "$apk") has package $pkg instead of $EXPECTED_PACKAGE. Not publishing."
    exit 2  # never try another Arc release over this
  fi
done

printf 'BUILT_TAG=%s\nTESTED_KEY=%s\n' "$tag" "$tested" >> "$attempt"
