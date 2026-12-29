# ci-name.py <owner/repo> <run number> <label> <arc tag> <arc version code> <env file>  (CI, run inside ./arc)
# Turns Arc's build into the separate "PG Prime" app: updater on this repository, PG Prime's version.
import pathlib, re, sys

repo_full, run, label = sys.argv[1], int(sys.argv[2]), sys.argv[3]
arc_tag, arc_code, env_file = sys.argv[4], int(sys.argv[5] or 0), sys.argv[6]
owner, repo = repo_full.split("/", 1)
gradle = pathlib.Path("app/build.gradle.kts")
s = gradle.read_text()


def sub(pattern, repl, what):
    global s
    s, n = re.subn(pattern, repl, s, flags=re.M)
    if n != 1:
        sys.exit(f"Arc's build file changed: could not set {what} (matched {n} times).")


# The in-app updater must follow this repository, never Arc's.
for name, value in (("GITHUB_OWNER", owner), ("GITHUB_REPO", repo), ("GITHUB_REPO_NEW_NAME", repo)):
    sub(rf'^(\s*)buildConfigField\("String",\s*"{name}",.*$',
        lambda m, n=name, v=value: f'{m.group(1)}buildConfigField("String", "{n}", "\\"{v}\\"")', name)

# Version: Arc's release version + a build number, always higher than the previous build.
# Arc's release number comes from its release notes (what its updater reads);
# the number written in the build file is only a fallback.
m = re.search(r'^\s*versionCode = (.+)$', s, re.M)
if not m:
    sys.exit("Arc's build file changed: could not read its version.")
base = arc_code or int(re.findall(r'\d+', m.group(1))[-1])
code = base * 1000 + run % 1000
if code > 2_100_000_000:
    sys.exit(f"Arc's version number ({base}) is too large for this numbering scheme.")
name = arc_tag + (".mod." if "-" in arc_tag else "-mod.") + str(run)
sub(r'^(\s*)versionCode = .+$', lambda x: f'{x.group(1)}versionCode = {code}', "versionCode")
sub(r'^(\s*)versionName = .+$', lambda x: f'{x.group(1)}versionName = "{name}"', "versionName")

if "nuvioAppIdSuffix" not in s:
    sys.exit("Arc's build file changed: the package suffix option is gone, refusing to build.")
gradle.write_text(s)

with open(env_file, "a") as out:
    out.write(f"MOD_VERSION={name}\nMOD_CODE={code}\n")
print(f"{label} {name} (code {code}), updates from {owner}/{repo}")
