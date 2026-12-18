#!/usr/bin/env python3
"""Nuvio Mod: Arc's screens we keep whole (files/ entries that are Arc files: ModernHomeHero, NuvioGlassSurface,
V2TopNavigation). Arc's changes to them do not reach the app by themselves, so each one's whole-base line says the Arc
version it has caught up with, and every change Arc made since is shown until someone has looked at it.
  whole.py <git clone of Arc> [tag]       Arc's changes since each screen's version, up to <tag> (default arc-base),
                                          written to <tag>-whole.diff next to this folder; exit 1 if there are any
  whole.py done <tag> [path ...]          the screens (default: all) have caught up with Arc <tag>: what applies to
                                          PG Prime's look was brought over, the rest (looks we don't use) left out
whole-base lines: "<Arc tag> <path>". Read by make.py (report) and try.sh update."""
import os, subprocess, sys
M = os.path.dirname(os.path.abspath(__file__)) + '/'
W = M + 'whole-base'

def read():
    return {p: t for t, p in (l.split() for l in open(W) if l.strip())} if os.path.exists(W) else {}

def write(d):
    open(W, 'w').write(''.join(f'{d[p]} {p}\n' for p in sorted(d)))

if __name__ == '__main__':
    if len(sys.argv) > 2 and sys.argv[1] == 'done':
        d = read(); paths = sys.argv[3:] or list(d)
        for p in paths:
            if p not in d: sys.exit(f'Not a screen we keep whole: {p}')
            d[p] = sys.argv[2]
        write(d); print(f'{len(paths)} screen(s) caught up with Arc {sys.argv[2]}.'); sys.exit(0)
    arc = sys.argv[1]; tag = sys.argv[2] if len(sys.argv) > 2 else open(M + 'arc-base').read().strip()
    out, n = [], 0
    for p, t in sorted(read().items()):
        if t == tag: continue
        r = subprocess.run(['git', '-C', arc, 'diff', '--stat=200', '-p', t, tag, '--', p], capture_output=True, text=True)
        if r.returncode: sys.exit(f'Could not compare {p} between Arc {t} and {tag}: {r.stderr.strip()}')
        if r.stdout.strip():
            n += 1; out.append(r.stdout)
            print(f'  Arc changed {os.path.basename(p)} since {t} (kept whole: not in the app until brought over)')
    f = os.path.normpath(M + f'../{tag}-whole.diff')
    if n:
        open(f, 'w').write(''.join(out))
        print(f'{n} screen(s) to look at: {f}\n  then: python3 {M}whole.py done {tag}')
    sys.exit(1 if n else 0)
