"""make(old, new) -> list of (find, put) whose find text is unique in old;  apply(text, list) -> (text, failures)"""
import difflib
def make(old, new):
    a, b = old.split('\n'), new.split('\n'); out = []
    ops = [o for o in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes() if o[0] != 'equal']
    # each change with the fewest whole lines around it that make it unique
    blocks = []
    for _, i1, i2, j1, j2 in ops:
        up = dn = 0
        def txt(u, d): return '\n' + '\n'.join(a[i1 - u:i2 + d]) + '\n'
        hay = '\n' + old + '\n'
        if i1 == i2 and i1 > 0: up = 1
        while hay.count(txt(up, dn)) != 1 or not txt(up, dn).strip():
            if up <= dn and i1 - up > 0: up += 1
            elif i2 + dn < len(a): dn += 1
            elif i1 - up > 0: up += 1
            else: break
        blocks.append([i1 - up, i2 + dn, j1 - up, j2 + dn])
    m = []
    for x in blocks:  # overlapping ones joined
        if m and x[0] <= m[-1][1]: m[-1][1] = max(m[-1][1], x[1]); m[-1][3] = max(m[-1][3], x[3])
        else: m.append(x)
    return [(''.join(x + '\n' for x in a[i:k]), ''.join(x + '\n' for x in b[j:l])) for i, k, j, l in m]
def apply(text, edits):
    """every find text is looked up in [text] itself (not in what earlier edits made of it)"""
    t = '\n' + text + '\n'; bad = []; at = []
    for f, p in edits:
        if t.count('\n' + f) == 1: i = t.index('\n' + f) + 1; at.append((i, i + len(f), p))
        else: bad.append(f)
    for i, k, p in sorted(at, reverse=True): t = t[:i] + p + t[k:]
    return t[1:-1], bad

# one .edit file per Arc file: blocks of   <<<< Arc / the lines to find / ==== ours / the lines to put instead / >>>>
def dump(edits): return ''.join('<<<< Arc\n' + f + '==== ours\n' + p + '>>>>\n' for f, p in edits)
def load(text):
    import re
    out = [(m.group(1), m.group(2)) for m in re.finditer(r'^<<<< Arc\n((?:.*\n)*?)==== ours\n((?:.*\n)*?)>>>>\n', text, re.M)]
    if dump(out) != re.sub(r'(?m)^#.*\n', '', text) and dump(out) != text: raise SystemExit('unreadable .edit file')
    return out

def place(now, old, text):
    """The edits of one .edit file put on Arc's current file. Ours always wins: never Arc's file instead of ours, never a stop.
    [now] Arc's file today, [old] the Arc file the edits were made on (both None if absent). -> (text, how)
      ok      every edit fits Arc's current file
      merged  Arc changed lines near ours: joined by a 3-way merge, nothing of either side lost
      ours    Arc changed the same lines as ours: merged, and where both changed the same lines ours is used; Arc's other
              changes to the file are in. Arc's change to those lines waits for a look (caught-up / caught.py)
      kept    Arc removed the file: the file as on the Arc version our edits were made on, with our edits
    A merge that does not compile (Arc renamed or removed code ours uses) is the one case left for a hand: no build tool
    can rewrite our code for Arc's new names. Taking the old file whole was measured worse (2026-12-19: 283 compile errors
    vs 159 on Arc 6.0), so there is no such fallback."""
    import os, subprocess, tempfile
    ed = load(text)
    if now is not None:
        t, bad = apply(now, ed)
        if not bad: return t, 'ok'
    if old is None: raise SystemExit('an edit fits neither this Arc nor the one it was made on')
    ours, bad = apply(old, ed)
    if bad: raise SystemExit('edits do not fit the Arc version they were made on (arc-base wrong?):\n' + bad[0])
    if now is None: return ours, 'kept'
    with tempfile.TemporaryDirectory() as d:
        for n, s in (('ours', ours), ('old', old), ('now', now)): open(os.path.join(d, n), 'w', encoding='utf8').write(s)
        r = subprocess.run(['git', 'merge-file', '-p', 'ours', 'old', 'now'], cwd=d, capture_output=True, text=True)
        if r.returncode == 0: return r.stdout, 'merged'
        r = subprocess.run(['git', 'merge-file', '-p', '--ours', 'ours', 'old', 'now'], cwd=d, capture_output=True, text=True)
        if r.returncode < 0 or r.returncode >= 128: raise SystemExit('git merge-file failed: ' + r.stderr)
        return r.stdout, 'ours'
