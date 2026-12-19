#!/usr/bin/env python3
"""Nuvio Mod: Arc's changes that wait for a look. Ours always wins, so some of Arc's changes do not reach the app by
themselves: in the 3 Arc screens we keep whole (files/: ModernHomeHero, NuvioGlassSurface, V2TopNavigation), and in an
edited Arc file where Arc changed the same lines as ours (edits.place 'ours'/'kept'). Each such file has a line in
caught-up, "<Arc tag> <path>": the Arc version whose changes to it have been looked at. Everything Arc changed since is
shown until someone has brought over what applies to PG Prime (or decided it does not).
  caught.py <git clone of Arc> [tag]     Arc's changes since each file's version, up to <tag> (default arc-base), written
                                         to <tag>-caught.diff next to this folder; exit 1 if there are any
  caught.py add <tag> <path> ...         start tracking (rebase.py, when ours won over Arc's lines); kept if already there
  caught.py done <tag> [path ...]        looked at up to Arc <tag> (default: all): a whole screen moves to <tag>; an edited
                                         file leaves the list (its edit now sits on Arc <tag>'s lines)
Read by make.py (report), rebase.py, try.sh and CI."""
import os, subprocess, sys
M = os.path.dirname(os.path.abspath(__file__)) + '/'
W = M + 'caught-up'

def read():
    return {p: t for t, p in (l.split() for l in open(W) if l.strip())} if os.path.exists(W) else {}

def write(d):
    open(W, 'w').write(''.join(f'{d[p]} {p}\n' for p in sorted(d)))

def whole(p): return os.path.exists(M + 'files/' + p)

if __name__ == '__main__':
    a = sys.argv[1:]
    if a[:1] == ['add'] and len(a) > 2:
        d = read()
        for p in a[2:]: d.setdefault(p, a[1])
        write(d); sys.exit(0)
    if a[:1] == ['done'] and len(a) > 1:
        d = read(); paths = a[2:] or list(d)
        for p in paths:
            if p not in d: sys.exit(f'Not waiting for a look: {p}')
            if whole(p): d[p] = a[1]
            else: del d[p]
        write(d); print(f'{len(paths)} file(s) caught up with Arc {a[1]}.'); sys.exit(0)
    arc = a[0]; tag = a[1] if len(a) > 1 else open(M + 'arc-base').read().strip()
    out, n = [], 0
    for p, t in sorted(read().items()):
        if t == tag: continue
        r = subprocess.run(['git', '-C', arc, 'diff', '--stat=200', '-p', t, tag, '--', p], capture_output=True, text=True)
        if r.returncode: sys.exit(f'Could not compare {p} between Arc {t} and {tag}: {r.stderr.strip()}')
        if r.stdout.strip():
            n += 1; out.append(r.stdout)
            print(f'  Arc changed {os.path.basename(p)} since {t} ({"kept whole" if whole(p) else "ours won on the same lines"}: not in the app until brought over)')
    f = os.path.normpath(M + f'../{tag}-caught.diff')
    if n:
        open(f, 'w').write(''.join(out))
        print(f'{n} file(s) to look at: {f}\n  then: python3 {M}caught.py done {tag}')
    sys.exit(1 if n else 0)
