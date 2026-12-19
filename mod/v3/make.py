#!/usr/bin/env python3
"""Nuvio Mod: makes the folder the app is built in.   make.py <git clone of Arc> <work folder> [Arc tag]

PG Prime = Arc's engine (player, sound, picture, sources: always Arc's latest) + our interface.
Arc's code is taken from its release in git (the tag; default: arc-base), never from a folder someone could have edited,
and nothing is ever written back to it. The work folder is thrown-away material: never edit it.
  files/           our own whole files, at their place in Arc's tree: our new files, and every Arc screen PG Prime changes
                   (the screens are ours: Arc's changes to them wait in caught-up until taken, caught.py)
  edits/*.edit     small changes to Arc's engine files (ViewModels, data, player…), same paths (edits.py: ours always wins);
                   they never touch imports: imports.py adds the ones they need (an edit that needs a name Arc's file
                   already uses another way, like a Flow's map, says so on a first line: # import kotlinx.coroutines.flow.map)
  look.py          our buttons are the default: in every file the TV library's Button/Card/Surface/IconButton mean ours
                   (ui/v3/Controls.kt); only calls that draw a look of their own stay the library's
  app.gradle.kts   added at the end of Arc's app/build.gradle.kts
  gradle.properties  added at the end of Arc's gradle.properties (Arc's build switches, e.g. Usenet off)
  arc-base         the Arc version our files and edits are made on
  caught-up        Arc's changes that wait for a look (screens kept whole, lines where ours won): caught.py
The report (what was merged, where ours won over Arc's change to the same lines, Arc's changes waiting) is printed
and kept in <work>/mod-report.txt; which files use our buttons, and the calls left to the library, in <work>/mod-buttons.txt."""
import functools, io, os, re, subprocess, sys, tarfile
M = os.path.dirname(os.path.abspath(__file__)) + '/'
sys.path.insert(0, M); import edits as E, look as L, imports as I
arc, work = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2]) + '/'
base = open(M + 'arc-base').read().strip(); tag = sys.argv[3] if len(sys.argv) > 3 else base
J = 'app/src/main/java/com/nuvio/tv/'

@functools.lru_cache(None)
def tree(ref):
    raw = subprocess.run(['git', '-C', arc, 'archive', '--format=tar', ref], capture_output=True, check=True).stdout
    with tarfile.open(fileobj=io.BytesIO(raw)) as t:
        return {m.name: (t.extractfile(m).read(), m.mode) for m in t if m.isfile()}

under = lambda d: sorted(os.path.relpath(os.path.join(r, f), M + d) for r, _, fs in os.walk(M + d) for f in fs)
now = tree(tag); old = now if base == tag else tree(base)
txt = lambda t, f: t[f][0].decode('utf8').lstrip('﻿') if f in t else None
out = dict(now); report = []

import caught as C
caught = C.read()
opened = set(open(M + '.opened').read().split()) if os.path.exists(M + '.opened') else set()  # pack.py open
for f in under('files'):
    if f in caught:  # Arc's own changes to a screen we keep whole do not reach the app: shown until looked at (caught.py)
        try: was = tree(caught[f]).get(f)
        except subprocess.CalledProcessError: was = None; report.append(f'Arc {caught[f]} not downloaded: cannot compare {f}')
        if f not in now: report.append(f'Arc removed one of our screens (ours stays): {f}')
        elif was is not None and now[f] != was:
            report.append(f'Arc changed one of our screens since {caught[f]} (caught.py: take what we like): {f}')
    elif f in now and f not in opened: report.append(f'new in Arc, ours used (add it to caught-up): {f}')  # opened = edits again at save
    out[f] = (open(M + 'files/' + f, 'rb').read(), 0o644)
kt = lambda t: {f: v[0].decode('utf8', 'replace') for f, v in t.items() if f.endswith('.kt')}
idx = I.index(kt(now), {f: open(M + 'files/' + f, encoding='utf8').read() for f in under('files') if f.endswith('.kt')})
def imports(f, t, arc_text, extra=()):  # the imports our lines need, on the package line (line numbers stay Arc's)
    have = set(re.findall(r'^import ([\w.]+)[ \t]*$', t, re.M))
    add = sorted(set(I.need(t, arc_text, idx)) | {q for q in extra if q not in have})
    return re.sub(r'^(package [\w.]+)', lambda m: m.group(1) + ''.join('; import ' + q for q in add), t, count=1, flags=re.M) if add else t
# an Arc file opened whole to edit it (pack.py open): the same imports as when it is a list of edits
for f in opened:
    if f in out and f.endswith('.kt') and f in now:
        head = open(M + 'heads/' + f, encoding='utf8').read() if os.path.exists(M + 'heads/' + f) else ''
        out[f] = (imports(f, out[f][0].decode('utf8'), txt(now, f), I.asked(head)).encode('utf8'), 0o644)
for e in under('edits'):
    f = e[:-5]
    et = open(M + 'edits/' + e, encoding='utf8').read(); t, how = E.place(txt(now, f), txt(old, f), et)
    if f.endswith('.kt'): t = imports(f, t, txt(now, f), I.asked(et))  # the imports our edits need
    out[f] = (t.encode('utf8'), 0o644)
    since = caught.get(f, base)
    if how == 'ours': report.append(f"ours: {f} (Arc changed the same lines since {since}: ours used there, Arc's other changes in; caught.py)")
    elif how == 'kept': report.append(f"kept: {f} (Arc removed it: Arc {base}'s file with ours; caught.py)")
    elif how == 'merged': report.append(f'merged: {f}')
    elif f in caught and tag != caught[f]: report.append(f'Arc changes since {caught[f]} wait for a look (caught.py): {f}')
g = 'app/build.gradle.kts'; out[g] = (now[g][0].rstrip(b'\n') + b'\n\n' + open(M + 'app.gradle.kts', 'rb').read(), 0o644)
if os.path.exists(M + 'gradle.properties'):
    g = 'gradle.properties'; out[g] = (now.get(g, (b'', 0o644))[0].rstrip(b'\n') + b'\n\n' + open(M + 'gradle.properties', 'rb').read(), 0o644)

swapped = []
for f in list(out):
    p = f[len(J):]
    if f.startswith(J) and f.endswith('.kt'):  # every file: look.py only touches those using the TV library's buttons
        s = out[f][0].decode('utf8'); t = L.swap(p, s, swapped)
        if t != s: out[f] = (t.encode('utf8'), out[f][1])

def put(files, made):  # only what differs is written, so Gradle rebuilds only that; what is no longer made is removed
    os.makedirs(work, exist_ok=True); m = work + made
    for f in set(open(m).read().split('\n')) - set(files) if os.path.exists(m) else ():
        if f and os.path.exists(work + f): os.remove(work + f)
    n = 0
    for f, (b, mode) in files.items():
        p = work + f
        if os.path.exists(p) and open(p, 'rb').read() == b: continue
        os.makedirs(os.path.dirname(p), exist_ok=True); open(p, 'wb').write(b); os.chmod(p, mode); n += 1
    open(m, 'w').write('\n'.join(sorted(files))); return n

n = put(out, '.mod-made')
open(work + 'mod-buttons.txt', 'w').write('\n'.join(sorted(swapped)) + '\n')
text = (f'Arc {tag} (ours made on {base}): {len(under("files"))} files of ours, {len(under("edits"))} files edited, '
        f'our buttons in {len(swapped)} files; {n} files written\n' + '\n'.join(sorted(report)) + '\n')
open(work + 'mod-report.txt', 'w').write(text); print(text.rstrip())
