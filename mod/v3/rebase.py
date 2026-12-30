#!/usr/bin/env python3
"""Nuvio Mod: moves our edits onto another Arc release.   rebase.py <git clone of Arc> <Arc tag>

Each edits/*.edit is put on Arc <tag>'s file the way every build does it (edits.place: ours always wins) and written
again against that file, so its anchors are <tag>'s own lines; then arc-base says <tag>. Nothing of ours is ever dropped
and nothing stops the move:
  - Arc changed the same lines as ours: ours is used there, Arc's other changes come in; the file is added to caught-up
    (caught.py shows Arc's change to bring over by hand).
  - Arc removed a file we edit: our version of it (Arc's old file + our edits) becomes one of our whole files (files/),
    also listed in caught-up.
Our whole files (files/) are never changed here: caught.py shows what Arc changed in them.
Exit 0 always when written; the lists say what waits for a look."""
import os, subprocess, sys
M = os.path.dirname(os.path.abspath(__file__)) + '/'
sys.path.insert(0, M); import edits as E, caught as C
arc, tag = sys.argv[1], sys.argv[2]
base = open(M + 'arc-base').read().strip()
for ref in (tag, base):  # a tag missing from the clone would read as "Arc removed every file"
    if subprocess.run(['git', '-C', arc, 'rev-parse', '--verify', '-q', ref + '^{commit}'], capture_output=True).returncode:
        sys.exit(f'Arc {ref} is not in the clone {arc}: fetch it first. Nothing written.')

def show(ref, f):
    r = subprocess.run(['git', '-C', arc, 'show', f'{ref}:{f}'], capture_output=True)
    return r.stdout.decode('utf8').lstrip('﻿') if r.returncode == 0 else None

under = lambda d: sorted(os.path.relpath(os.path.join(r, f), M + d) for r, _, fs in os.walk(M + d) for f in fs)
edits, wholes, how_of = {}, {}, {}
for e in under('edits'):
    f = e[:-5]; text = open(M + 'edits/' + e, encoding='utf8').read()
    now, old = show(tag, f), show(base, f)
    if old is None: sys.exit(f'Arc {base} (arc-base) is not in the clone, or has no {f}: cannot move the edits.')
    t, how = E.place(now, old, text)
    head = ''.join(l for l in text.splitlines(True) if l.startswith('#'))
    if now is None: wholes[f] = t; how_of[f] = 'removed'; continue
    new = E.make(now, t)
    back, miss = E.apply(now, new)
    if miss or back != t: sys.exit(f'{f}: could not be written again against Arc {tag} (tool problem: tell Claude). Nothing written.')
    edits[e] = head + E.dump(new) if new else None; how_of[f] = how

for e, t in edits.items():
    if t is None: os.remove(M + 'edits/' + e)  # Arc now has our change itself
    else: open(M + 'edits/' + e, 'w', encoding='utf8').write(t)
for f, t in wholes.items():
    os.makedirs(os.path.dirname(M + 'files/' + f), exist_ok=True); open(M + 'files/' + f, 'w', encoding='utf8').write(t)
    os.remove(M + 'edits/' + f + '.edit')
waiting = sorted(f for f, h in how_of.items() if h in ('ours', 'removed'))
if waiting:
    d = C.read()
    for f in waiting: d.setdefault(f, base)
    C.write(d)
open(M + 'arc-base', 'w').write(tag + '\n')
merged = sorted(f for f, h in how_of.items() if h == 'merged')
print(f'{len(how_of)} edits now on Arc {tag}: {len(merged)} joined with Arc\'s changes, {len(waiting)} where ours won over Arc\'s change.')
for f in merged: print('  merged: ' + f)
for f in waiting: print(('  ours (Arc removed the file; kept as ours): ' if how_of[f] == 'removed' else '  ours won on the same lines: ') + f)
