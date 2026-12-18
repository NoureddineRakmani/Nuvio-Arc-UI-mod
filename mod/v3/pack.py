#!/usr/bin/env python3
"""Nuvio Mod: our edits to Arc's files, opened whole to work on them and packed again.
  pack.py <git clone of Arc> open <path>   the edited Arc file, whole, in files/ (its edits applied); edit it there
  pack.py <git clone of Arc> close         every opened file back to a list of edits (edits/<same path>.edit),
                                           whatever its size; a file now equal to Arc's is just removed
  pack.py <git clone of Arc> [lines]       each file of files/ that is one of Arc's and changes at most [lines] (150) lines
                                           of it becomes edits (used once, to turn whole copies into edits)
Paths are from the top of Arc's tree (app/src/main/java/com/nuvio/tv/…). Opened files are listed in .opened."""
import os, subprocess, sys
H = os.path.dirname(os.path.abspath(__file__)) + '/'
sys.path.insert(0, H); import edits as E
BASE = open(H + 'arc-base').read().strip()
def arcs(f):  # Arc's own file, from its release
    r = subprocess.run(['git', '-C', sys.argv[1], 'show', BASE + ':' + f], capture_output=True)
    return r.stdout.decode('utf8') if r.returncode == 0 else None
rd = lambda p: open(p, encoding='utf8').read()
if sys.argv[2:3] == ['open']:
    f = sys.argv[3]; ep = H + 'edits/' + f + '.edit'
    if os.path.exists(H + 'files/' + f): sys.exit(f'already open, or one of our whole files: files/{f}')
    if arcs(f) is None: sys.exit(f'not one of Arc {BASE}\'s files: {f}')
    # an Arc file we do not change yet opens as Arc's own; closing it makes its first edit (or nothing, unchanged)
    t, bad = E.apply(arcs(f), E.load(rd(ep))) if os.path.exists(ep) else (arcs(f), [])
    if bad: sys.exit('no longer fits Arc:\n' + '\n'.join(bad))
    os.makedirs(os.path.dirname(H + 'files/' + f), exist_ok=True); open(H + 'files/' + f, 'w', encoding='utf8').write(t)
    head = ''.join(l for l in rd(ep).splitlines(True) if l.startswith('#')) if os.path.exists(ep) else ''
    if head:  # its # lines (optional, import) wait in heads/ until it is packed again
        os.makedirs(os.path.dirname(H + 'heads/' + f), exist_ok=True); open(H + 'heads/' + f, 'w', encoding='utf8').write(head)
    if os.path.exists(ep): os.remove(ep)
    open(H + '.opened', 'a').write(f + '\n'); sys.exit()
opened = sorted(set(open(H + '.opened').read().split())) if os.path.exists(H + '.opened') else []
if sys.argv[2:3] == ['close'] and not opened: sys.exit()
close = sys.argv[2:3] == ['close']
limit = 10 ** 9 if close else int(sys.argv[2]) if len(sys.argv) > 2 else 150; n = [0, 0, 0]
for d, _, fs in os.walk(H + 'files'):
    for x in fs:
        f = os.path.relpath(os.path.join(d, x), H + 'files')
        if close and f not in opened: continue
        if not f.endswith(('.kt', '.kts', '.xml', '.txt', '.pro')): continue
        o = arcs(f)
        if o is None: continue
        t = rd(H + 'files/' + f)
        ed = E.make(o, t); size = sum(max(a.count('\n'), b.count('\n')) for a, b in ed)
        if size > limit: n[2] += 1; print('stays whole:', f, size); continue
        got, bad = E.apply(o, ed)
        if bad or got != t or E.load(E.dump(ed)) != ed: n[2] += 1; print('stays whole (cannot be packed):', f); continue
        if ed:
            hp = H + 'heads/' + f; head = rd(hp) if os.path.exists(hp) else ''
            os.makedirs(os.path.dirname(H + 'edits/' + f), exist_ok=True); open(H + 'edits/' + f + '.edit', 'w', encoding='utf8').write(head + E.dump(ed)); n[0] += 1
            if head: os.remove(hp)
        else: n[1] += 1
        os.remove(H + 'files/' + f)
if close:
    if n[2]: sys.exit('could not pack every opened file (above); they stay whole in files/')
    os.remove(H + '.opened')
    import shutil
    if os.path.isdir(H + 'heads') and not any(fs for _, _, fs in os.walk(H + 'heads')): shutil.rmtree(H + 'heads')
print('packed', n[0], '| same as Arc', n[1], '| whole', n[2])
