"""Nuvio Mod: our buttons are the default.   swap(path, text, log) -> text

In every file where Button, Card, Surface or IconButton mean the TV library's (androidx.tv.material3), the import is
pointed at ours instead (ui/v3/Controls.kt: same names, same arguments, every overload of the library's). So every
button of the file is ours, whatever way it is written, Arc's future ones included; nothing is searched call by call.

The only calls that go back to the library are those that already draw a look of their own (LOOKS below: they would
show two highlights): they are written in full, androidx.tv.material3.X(…). A call already written in full is a
choice and stays the library's (ModFocusLookTest still lists any button left without a look). Imports stay on their line, so line numbers match Arc's (crash reports, errors)."""
import re
LOOKS = re.compile(r'modFocusHighlight|modPillHighlight|nuvioV2Focus|modFocusLift|settingsItemFocus|pluginFocus\(|'
                   r'nuvioGlass\([^)]*focused|glassFocusEdge|NuvioFocusSurface|nuvioControlSurface|own focus look|'
                   r'arcControl(?:Surface|Drawn|OrOwn)\(|themeEditorControl|settingsPickerRow\(|settingsRowFocus|audioControl\(')
KINDS = ('Button', 'Card', 'Surface', 'IconButton')
LIB, OURS = 'androidx.tv.material3.', 'com.nuvio.tv.ui.v3.'
SKIP = ('ui/v3/Controls.kt',)

def blank(s):  # strings and comments blanked, same length
    return re.sub(r'"""(?:.|\n)*?"""|//[^\n]*|/\*(?:.|\n)*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])\'', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), s)

def close(s, i):  # index after the bracket that closes the one at i
    o, c, d = s[i], {'(': ')', '{': '}'}[s[i]], 0
    while i < len(s):
        d += (s[i] == o) - (s[i] == c); i += 1
        if d == 0: return i
    return len(s)

def names(b):
    """local name -> kind, for the names that mean the TV library's control in this file"""
    out = {}
    for m in re.finditer(r'^import androidx\.tv\.material3\.(' + '|'.join(KINDS) + r')(?:[ \t]+as[ \t]+(\w+))?[ \t]*$', b, re.M):
        out[m.group(2) or m.group(1)] = m.group(1)
    if re.search(r'^import androidx\.tv\.material3\.\*', b, re.M):
        for k in KINDS:  # by the star import, unless another import of that name wins
            if k not in out and not re.search(r'^import [\w.]+\.' + k + r'[ \t]*$', b, re.M) and \
                    not re.search(r'\bfun\s+' + k + r'\s*\(', b):
                out[k] = k
    return out

def swap(f, s, log):
    """[f] the path under com/nuvio/tv; [log] gets 'file: n ours, kept: line kind…'"""
    if f in SKIP or 'androidx.tv.material3' not in s: return s
    b = blank(s); local = names(b)
    edits = []; kept = []; ours = 0
    pat = re.compile(r'(?<![\w.])(?:(androidx\.tv\.material3\.)(' + '|'.join(KINDS) + r')|(' + ('|'.join(map(re.escape, local)) or '(?!)') + r'))(?=\s*\()')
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
    s = re.sub(r'^import androidx\.tv\.material3\.(' + '|'.join(KINDS) + r')(?:[ \t]+as[ \t]+(\w+))?(?=[ \t]*$)', imp, s, flags=re.M)
    star = [k for k, v in local.items() if k == v and re.search(r'(?<![\w.])' + k + r'\s*\(', b) and
            not re.search(r'^import androidx\.tv\.material3\.' + k + r'[ \t]*$', b, re.M)]  # used here, by the star import
    if star:
        s = re.sub(r'^(import androidx\.tv\.material3\.\*)', lambda m: m.group(1) + ''.join(f'; import {OURS}{k}' for k in sorted(star)), s, count=1, flags=re.M)
    if used or edits: log.append(f'{f}: {ours} ours' + (f'; library (own look): ' + ', '.join(kept) if kept else ''))
    return s
