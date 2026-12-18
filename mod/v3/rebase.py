#!/usr/bin/env python3
"""Nuvio Mod: moves our edits onto another Arc release.   rebase.py <git clone of Arc> <Arc tag>

Each edits/*.edit is put on Arc <tag>'s file (edits.place: as is, or joined with Arc's changes by a 3-way merge) and
written again against that file, so its anchors are <tag>'s own lines; then arc-base says <tag>. Nothing is written when
one edit cannot be placed cleanly (Arc changed the same lines, or removed the file): those are listed, to merge by hand.
Our whole files (files/) are never changed here: the ones Arc changed are listed, since Arc's changes don't reach them.
Exit 0: done. 1: nothing written, something needs a hand."""
import os, subprocess, sys
M = os.path.dirname(os.path.abspath(__file__)) + '/'
sys.path.insert(0, M); import edits as E
arc, tag = sys.argv[1], sys.argv[2]
base = open(M + 'arc-base').read().strip()

def show(ref, f):
    r = subprocess.run(['git', '-C', arc, 'show', f'{ref}:{f}'], capture_output=True)
    return r.stdout.decode('utf8').lstrip('﻿') if r.returncode == 0 else None

under = lambda d: sorted(os.path.relpath(os.path.join(r, f), M + d) for r, _, fs in os.walk(M + d) for f in fs)
out, bad = {}, []
for e in under('edits'):
    f = e[:-5]; text = open(M + 'edits/' + e, encoding='utf8').read()
    now, old = show(tag, f), show(base, f)
    if now is None: bad.append(f'Arc {tag} has no {f}'); continue
    ed = E.load(text)
    t, missing = E.apply(now, ed)
    how = 'ok'
    if missing:
        if old is None: bad.append(f'{f}: does not fit, and Arc {base} is not in the clone'); continue
        ours, miss = E.apply(old, ed)
        if miss: bad.append(f'{f}: does not fit Arc {base} either (arc-base wrong?)'); continue
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            for n, s in (('ours', ours), ('old', old), ('now', now)): open(os.path.join(d, n), 'w', encoding='utf8').write(s)
            r = subprocess.run(['git', 'merge-file', '-p', 'ours', 'old', 'now'], cwd=d, capture_output=True, text=True)
        if r.returncode != 0: bad.append(f'{f}: Arc {tag} changed the same lines as ours'); continue
        t, how = r.stdout, 'merged'
    new = E.make(now, t)
    back, miss = E.apply(now, new)
    if miss or back != t: bad.append(f'{f}: could not be written again against Arc {tag}'); continue
    head = ''.join(l for l in text.splitlines(True) if l.startswith('#'))
    out[e] = (head + E.dump(new), how)

changed = [f for f in under('files') if show(base, f) is not None and show(base, f) != show(tag, f)]
if bad:
    print(f'Nothing written: {len(bad)} edits need a hand on Arc {tag}:'); print('\n'.join('  ' + b for b in bad)); sys.exit(1)
for e, (t, _) in out.items(): open(M + 'edits/' + e, 'w', encoding='utf8').write(t)
open(M + 'arc-base', 'w').write(tag + '\n')
merged = sorted(e[:-5] for e, (_, h) in out.items() if h == 'merged')
print(f'{len(out)} edits now on Arc {tag} ({len(merged)} joined with Arc\'s changes by a merge).')
for f in merged: print('  merged: ' + f)
for f in changed: print(f'  Arc changed a file we replace whole (its changes do not reach us; git diff {base} {tag} -- {f}): {f}')
