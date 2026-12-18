#!/usr/bin/env python3
"""Nuvio Mod: after an Arc update.   check.py <git clone of Arc> <work folder> <Arc tag>
Makes the work folder on that Arc and compiles it. A small edit that does not compile there gives way to Arc's own file
(that change is off until redone) and it compiles again, so one Arc change never blocks the rest. Big edits (screens of
ours) and our whole files are never switched off: they are listed to fix by hand.
Exit 0: everything of ours is in. 2: it builds, with small changes switched off (listed). 1: something needs a hand."""
import os, re, subprocess, sys
M = os.path.dirname(os.path.abspath(__file__)) + '/'; arc, work, tag = sys.argv[1], os.path.abspath(sys.argv[2]) + '/', sys.argv[3]
offp = work + 'mod-off.txt'; off = set()
edit = lambda f: M + 'edits/' + f + '.edit'
SMALL = 100  # lines of an .edit file: above this it is a screen of ours, never switched off
NEVER = {'app/src/main/java/com/nuvio/tv/MainActivity.kt'}
def small(f): return os.path.exists(edit(f)) and f not in NEVER and open(edit(f)).read().count('\n') <= SMALL
if os.path.exists(offp): os.remove(offp)
for turn in range(1, 8):
    if off: open(offp, 'w').write('\n'.join(sorted(off)))
    subprocess.run([sys.executable, M + 'make.py', arc, work, tag], check=True, stdout=subprocess.DEVNULL)
    rc = subprocess.run([M + 'compile.sh', work], stdout=subprocess.DEVNULL).returncode
    bad = {}
    for l in open(work + 'out.txt'):
        m = re.match(r'e: (?:file://)?(\S+?\.kt):', l)
        if m: bad.setdefault(os.path.relpath(m.group(1), work), []).append(l.split('.kt:', 1)[1].strip()[:150])
    new = {f for f in bad if small(f)} - off
    if rc and not new:  # the error shows in a caller: an older file we kept declares the function it names
        msgs = ' '.join(sum(bad.values(), []))
        names = set(re.findall(r"'(?:fun )?(\w+)", msgs)) | set(re.findall(r'fun (\w+)\(', msgs))
        for f, es in bad.items():  # a new argument the older file's function does not have: the call around the error line
            src = open(work + f).read().split('\n')
            for e in es:
                if not re.search('No parameter with name|type mismatch|No value passed', e): continue
                d = 0; text = '\n'.join(src[:int(e.split(':')[0])])[:-1]
                for i in range(len(text) - 1, -1, -1):
                    d += (text[i] in ')}') - (text[i] in '({')
                    if d < 0:
                        c = re.search(r'(\w+)$', text[:i])
                        if text[i] == '(' and c: names.add(c.group(1))
                        break
        for l in open(work + 'mod-report.txt'):
            if not l.startswith('kept: '): continue
            f = l[6:].strip()
            if not small(f): continue
            t = open(work + f).read()
            if any(re.search(r'^(?:internal |public |@\w+ )*fun (?:[\w.]+\.)?' + n + r'\(', t, re.M) for n in names): new.add(f)
        new -= off
    print(f'try {turn}: {"compiles" if rc == 0 else str(sum(map(len, bad.values()))) + " errors in " + str(len(bad)) + " files"}; edits off: {len(off)}', flush=True)
    if rc == 0:
        print('\n'.join('  to redo: ' + f for f in sorted(off))); sys.exit(2 if off else 0)
    if not new:
        print('needs a hand:'); [print('  ' + f, *e[:4], sep='\n     ') for f, e in sorted(bad.items())]; sys.exit(1)
    off |= new
sys.exit(1)
