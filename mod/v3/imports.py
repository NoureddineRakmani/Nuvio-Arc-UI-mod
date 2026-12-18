"""Nuvio Mod: the imports our edits need, worked out at build time (edits never touch Arc's import lines, where Arc
changes most often).   need(text, arc_text, index) -> list of 'a.b.Name'

For a file we edited: every name our edits brought in (absent from Arc's own text) that the file neither imports nor
declares gets an import, if it has exactly one home: declared in one of our files, or imported one single way across
Arc's whole code (or one way in 9 of 10 of them). Kotlin's own names (Pair…) are never imported. A name Arc's file
already uses another way is named by the .edit file itself (asked). Anything else is left alone (the compile says so)."""
import collections, re
# Kotlin gives every file these (kotlin.*, kotlin.collections.*…): never imported, whatever Arc imports elsewhere
DEFAULT = {'Pair', 'Triple', 'Result', 'Lazy', 'Unit', 'Any', 'Nothing', 'Regex', 'Comparator', 'Array', 'List', 'Map',
           'Set', 'MutableList', 'MutableMap', 'MutableSet', 'Collection', 'Iterable', 'Sequence', 'Exception',
           'Throwable', 'Error', 'IllegalStateException', 'IllegalArgumentException', 'RuntimeException', 'Volatile',
           'Synchronized', 'JvmStatic', 'JvmField', 'JvmOverloads', 'Deprecated', 'Suppress', 'Metadata',
           # Kotlin's own functions on lists, maps and values: a Flow's (or JSON's) of the same name is never guessed;
           # an edit that needs one names it (# import kotlinx.coroutines.flow.map)
           'map', 'filter', 'first', 'last', 'firstOrNull', 'lastOrNull', 'get', 'add', 'remove', 'put', 'set', 'plus',
           'minus', 'forEach', 'any', 'all', 'none', 'count', 'sum', 'take', 'drop', 'contains', 'distinct',
           'mapNotNull', 'filterNot', 'filterIsInstance', 'flatMap', 'onEach', 'toList', 'toSet', 'toMap', 'let',
           'also', 'apply', 'run', 'with', 'takeIf', 'takeUnless', 'orEmpty', 'isEmpty', 'isNotEmpty', 'joinToString',
           'sorted', 'sortedBy', 'groupBy', 'associate', 'zip', 'reduce', 'fold', 'combine', 'collect', 'emit',
           'single', 'getOrNull', 'getOrElse', 'repeat', 'require', 'check', 'error', 'lazy', 'listOf', 'mapOf',
           'setOf', 'emptyList', 'emptyMap', 'emptySet', 'buildList', 'buildSet', 'buildMap', 'maxOf', 'minOf',
           'coerceIn', 'coerceAtLeast', 'coerceAtMost'}
KEYWORDS = {'if', 'else', 'when', 'for', 'while', 'do', 'try', 'catch', 'finally', 'return', 'throw', 'break', 'continue',
            'is', 'in', 'as', 'object', 'fun', 'val', 'var', 'this', 'super', 'null', 'true', 'false', 'it'}
WORD = re.compile(r'\b[A-Za-z_]\w*\b')

def blank(s):
    return re.sub(r'"""(?:.|\n)*?"""|//[^\n]*|/\*(?:.|\n)*?\*/|"(?:\\.|[^"\\\n])*"', ' ', s)

def index(arc_files, our_files):
    """name -> full name, only where it is unique. arc_files / our_files: {path: text}"""
    seen = collections.defaultdict(set); uses = collections.Counter()
    for t in arc_files.values():
        for m in re.finditer(r'^import ([\w.]+)\.(\w+)[ \t]*$', t, re.M):
            q = m.group(1) + '.' + m.group(2); seen[m.group(2)].add(q); uses[q] += 1
    for t in our_files.values():  # top-level declarations of our own files win: one home by definition
        p = re.search(r'^package ([\w.]+)', t, re.M)
        if not p: continue
        for m in re.finditer(r'^(?:@[\w.]+(?:\([^\n]*?\))?\s+)*(?:(?:internal|public|inline|private)\s+)*(?:fun|val|var|object|class|enum class|data class|interface)\s+(?:<[^>]*>\s*)?(?:[\w.<>?, ]+\.)?(\w+)', t, re.M):
            if 'private' not in m.group(0): seen[m.group(1)] = {p.group(1) + '.' + m.group(1)}
    def home(s):  # one way, or one way used in at least 9 of 10 imports of that name (Color: Compose's, not Android's)
        best = max(s, key=lambda q: uses[q]); total = sum(uses[q] for q in s) or 1
        return best if len(s) == 1 or uses[best] >= 0.9 * total else None
    out = {n: home(s) for n, s in seen.items() if n not in DEFAULT}
    return {n: q for n, q in out.items() if q}

def asked(edit_text):
    """imports an .edit file names itself (# import a.b.Name): for a name Arc's file already uses another way
    (Arc's list .map vs our Flow .map), which no rule can tell apart"""
    return re.findall(r'^# import ([\w.]+)[ \t]*$', edit_text, re.M)

def used(code):
    """names in a place where an import can be what they mean: not x.name read like a property (that is the object's own
    member: size, type, isActive); 10.dp and x.name(…) / x.name { … } count"""
    out = set()
    for m in WORD.finditer(code):
        n, i, j = m.group(0), m.start(), m.end()
        if n in KEYWORDS or (re.match(r'\s*=(?!=)', code[j:]) and re.search(r'[(,]\s*$', code[max(0, i - 200):i])): continue  # named argument
        # called, a receiver (viewModelScope.launch) or a number's unit (10.dp): a top-level name to import
        called = re.match(r'\s*[({<]|\s*\.(?!\.)', code[j:]) or (i > 1 and code[i - 1] == '.' and code[i - 2].isdigit())
        if i > 0 and code[i - 1] == '.' and not (i > 1 and code[i - 2].isdigit()) and not called:
            continue
        out.add((n, bool(called)))
    return out

# read as a value with no receiver, these are top-level properties to import (a lowercase name otherwise is a local
# or the object's own: size, type)
VALUES = {'isActive', 'coroutineContext'}

def need(text, arc, idx):
    code = blank(text); arcw = set(WORD.findall(blank(arc or '')))
    pkg = (re.search(r'^package ([\w.]+)', text, re.M) or [None, ''])[1]
    have = {m.group(2) or m.group(1).rsplit('.', 1)[-1] for m in re.finditer(r'^import ([\w.]+)(?:\s+as\s+(\w+))?', code, re.M)}
    have |= set(re.findall(r'^\s*(?:[\w@]+\s+)*(?:fun|val|var|class|object|interface)\s+(?:[\w.<>?, ]+\.)?(\w+)', code, re.M))
    have |= set(re.findall(r'[(,]\s*(?:(?:private|internal|override)\s+)?(?:val\s+|var\s+)?(\w+)\s*:', code))  # parameters
    out = []
    for n, called in sorted(used(code)):
        if n in arcw or n in have: continue
        q = idx.get(n)
        if q and n[:1].islower() and not called and n not in VALUES and not q.startswith('com.nuvio.tv.'): continue
        if q and q.rsplit('.', 1)[0] != pkg: out.append(q)
    return out
