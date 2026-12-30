"""Nuvio Mod: swap(path, text, log) -> text.  Nothing to swap since 2026-12-30.

Until then, every file's import of Arc's Button, Card, Surface and IconButton (com.nuvio.tv.ui.light) was pointed at
same-named controls of ours, which missed calls written in full. Now PG Prime's focused look is applied by Arc's one
control body itself (edit of ui/light/LightControl.kt -> ui/v3/LightControls.kt modControlLook, ModLook.kt
modDrawControlHighlight): every control, however it is written. PAIRS is kept empty so a library could be taken the old
way again, should Arc go back to one whose code we cannot edit."""
import re
LOOKS = re.compile(r'modFocusHighlight|modPillHighlight|nuvioV2Focus|modFocusLift|settingsItemFocus|pluginFocus\(|'
                   r'nuvioGlass\([^)]*focused|glassFocusEdge|NuvioFocusSurface|nuvioControlSurface|own focus look|'
                   r'arcControl(?:Surface|Drawn|OrOwn)\(|themeEditorControl|settingsPickerRow\(|settingsRowFocus|audioControl\(')
KINDS = ('Button', 'Card', 'Surface', 'IconButton')
PAIRS = ()  # 2026-12-30: Arc's control body applies our look (see above)
SKIP = ('ui/v3/LightControls.kt', 'ui/light/')

def blank(s):  # strings and comments blanked, same length
    return re.sub(r'"""(?:.|\n)*?"""|//[^\n]*|/\*(?:.|\n)*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])\'', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), s)

def close(s, i):  # index after the bracket that closes the one at i
    o, c, d = s[i], {'(': ')', '{': '}'}[s[i]], 0
    while i < len(s):
        d += (s[i] == o) - (s[i] == c); i += 1
        if d == 0: return i
    return len(s)

def names(b, LIB):
    """local name -> kind, for the names that mean LIB's control in this file"""
    out = {}; L = re.escape(LIB)
    for m in re.finditer(r'^import ' + L + r'(' + '|'.join(KINDS) + r')(?:[ \t]+as[ \t]+(\w+))?[ \t]*$', b, re.M):
        out[m.group(2) or m.group(1)] = m.group(1)
    if re.search(r'^import ' + L + r'\*', b, re.M):
        for k in KINDS:  # by the star import, unless another import of that name wins
            if k not in out and not re.search(r'^import [\w.]+\.' + k + r'[ \t]*$', b, re.M) and \
                    not re.search(r'\bfun\s+' + k + r'\s*\(', b):
                out[k] = k
    return out

def swap(f, s, log):
    """[f] the path under com/nuvio/tv; [log] gets 'file: n ours, kept: line kind…'"""
    if any(f == k or (k.endswith('/') and f.startswith(k)) for k in SKIP): return s
    for LIB, OURS in PAIRS: s = swap1(f, s, log, LIB, OURS)
    return s

def swap1(f, s, log, LIB, OURS):
    if LIB.rstrip('.') not in s: return s
    b = blank(s); local = names(b, LIB); L = re.escape(LIB)
    edits = []; kept = []; ours = 0
    pat = re.compile(r'(?<![\w.])(?:(' + L + r')(' + '|'.join(KINDS) + r')|(' + ('|'.join(map(re.escape, local)) or '(?!)') + r'))(?=\s*\()')
    for m in pat.finditer(b):
        if re.search(r'\bfun\s+$', b[max(0, m.start() - 20):m.start()]): continue
        kind = m.group(2) or local[m.group(3)]
        a = b.index('(', m.end()); e = close(b, a)
        t = re.match(r'\s*\{', b[e:]); end = close(b, e + t.end() - 1) if t else e
        line = b.count('\n', 0, m.start()) + 1
        if m.group(1): kept.append(f'{line} {kind} (written in full)')  # androidx.tv.material3.X(: a choice, kept
        elif LOOKS.search(s[m.start():end]):  # draws a look of its own: back to the library's, written in full
            kept.append(f'{line} {kind}'); edits.append((m.start(), m.end(), LIB + kind))
        else: ours += 1
    for i, j, t in reversed(edits): s = s[:i] + t + s[j:]
    used = set(local.values())
    def imp(m):  # the import itself: same line
        k, alias = m.group(1), m.group(2)
        return f'import {OURS}{k}' + (f' as {alias}' if alias else '')
    s = re.sub(r'^import ' + L + r'(' + '|'.join(KINDS) + r')(?:[ \t]+as[ \t]+(\w+))?(?=[ \t]*$)', imp, s, flags=re.M)
    star = [k for k, v in local.items() if k == v and re.search(r'(?<![\w.])' + k + r'\s*\(', b) and
            not re.search(r'^import ' + L + k + r'[ \t]*$', b, re.M)]  # used here, by the star import
    if star:
        s = re.sub(r'^(import ' + L + r'\*)', lambda m: m.group(1) + ''.join(f'; import {OURS}{k}' for k in sorted(star)), s, count=1, flags=re.M)
    if used or edits: log.append(f'{f}: {ours} ours' + (f'; library (own look): ' + ', '.join(kept) if kept else ''))
    return s
