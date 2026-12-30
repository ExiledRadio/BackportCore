"""codecheck.py: checks the rules of docs/CODE_STYLE.md that a script can see. Exit 1 when a file breaks a rule more often than known.tsv allows.

  codecheck.py            what is new, with file, line and how to fix it
  codecheck.py --all      every case, the known ones too
  codecheck.py --tighten  writes known.tsv anew, where counts may only go down; --accept lets them go up (say why in the commit)
"""
import collections, os, re, subprocess, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

ROOT = subprocess.run(['git', 'rev-parse', '--show-toplevel'], capture_output=True, text=True).stdout.strip()
KNOWN = os.path.join(ROOT, 'tools', 'codecheck', 'known.tsv')
MAIN = 'src/main/java/'
# Microsoft's Brigadier, bundled as it is: its style is its own.
NOT_OURS = 'src/main/java/com/exiledradio/backportcore/brigadier/'
MAX_FILE, MAX_METHOD, MAX_LINE = 1000, 100, 160

HOW = {
    'full-name': 'import the class (tools/codecheck/imports.py does it)',
    'no-class-doc': 'say in a sentence what the class is for',
    'long-file': 'over %d lines: split it by job' % MAX_FILE,
    'long-method': 'over %d lines: name its steps and make them methods' % MAX_METHOD,
    'long-line': 'over %d characters' % MAX_LINE,
    'open-field': 'a public field anyone can change: use a method',
    'quiet-catch': 'an error dropped in silence: log it, or say why it can be ignored',
    'stacked-doc': 'two docs in a row: the first describes nothing',
    'patch-row': 'this patch number has no row in docs/PATCHES.md',
    'no-package-info': 'add package-info.java: what belongs in this package',
    'private-path': "a path from someone's own computer",
    'dead-link': 'points to a file that is not in this repository',
}
TOKENS = re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', re.S)
FULL_NAME = re.compile(r'(?<![\w.$"])(?:com|net|org|java|javax|io|it)\.(?:[a-z_]\w*\.)+([A-Z]\w*)')
TYPE = r'(?:class|interface|enum|@interface)\s+\w+'


def blank(text):
    """The code with comments and strings blanked out, so that line numbers and columns stay."""
    return TOKENS.sub(lambda m: re.sub(r'[^\n]', ' ', m.group()), text)


def tracked():
    out = subprocess.run(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'], capture_output=True, cwd=ROOT).stdout.decode('utf8')
    return sorted(f for f in out.split('\0') if f and os.path.isfile(os.path.join(ROOT, f)))


def methods(code):
    """Name, first line and length of each method of a class or of one nested in it."""
    lines, start, depth, name = code.split('\n'), None, 0, ''
    for i, line in enumerate(lines):
        if start is None and re.match(r'^(?: {4}| {8})(?! )(?!if|for|while|switch|try|do|else|return|new|synchronized \()[^=;]*\w+\([^;]*\{\s*$', line):
            start, depth, name = i, 0, re.search(r'(\w+)\(', line).group(1)
        if start is not None:
            depth += line.count('{') - line.count('}')
            if depth <= 0:
                yield name, start + 1, i - start + 1
                start = None


def java(path, text, rows):
    if path.startswith(NOT_OURS):
        return
    code = blank(text)
    line = lambda at: text.count('\n', 0, at) + 1
    if text.count('\n') > MAX_FILE:
        yield 'long-file', 1, str(text.count('\n')) + ' lines'
    for name, at, length in methods(code):
        if length > MAX_METHOD:
            yield 'long-method', at, '%s, %d lines' % (name, length)
    for i, l in enumerate(text.split('\n')):
        if len(l) > MAX_LINE:
            yield 'long-line', i + 1, '%d characters' % len(l)
    first = re.search(r'^(?:@.*\n)*(?:public |final |abstract |strictfp )*' + TYPE, code, re.M)
    if first and not re.search(r'\*/\s*(?:import [^\n]*\s*)*$', text[:first.start()]):
        yield 'no-class-doc', line(first.start()), os.path.basename(path)
    imported = dict((n, p) for p, n in re.findall(r'^import ([\w.]+)\.(\w+);', code, re.M))
    body = max([0] + [m.end() for m in re.finditer(r'^(?:import|package) [^\n]*\n', code, re.M)])
    plain = set(re.findall(r'(?<![\w.$])([A-Z]\w*)', FULL_NAME.sub(' ', code[body:])))
    seen = {}
    for m in FULL_NAME.finditer(code, body):
        package, name = m.group()[:-len(m.group(1)) - 1], m.group(1)
        taken = imported.get(name, package) != package or (name in plain and name not in imported) or seen.setdefault(name, package) != package
        if not taken:
            yield 'full-name', line(m.start()), m.group()
    for m in re.finditer(r'^\s+public static (?!final\b|class|interface|enum|abstract|synchronized|<)(?:volatile )?[\w<>\[\], .?]+? (\w+)(?: =|;)', code, re.M):
        yield 'open-field', line(m.start(1)), m.group(1)
    for m in re.finditer(r'\*/[ \t]*\n\s*/\*\*', text):
        yield 'stacked-doc', line(m.end()), ''
    for m in re.finditer(r'\bcatch \(([^)]*?)(\w+)\) \{', code):
        depth, end = 1, m.end()
        while depth and end < len(code):
            depth += {'{': 1, '}': -1}.get(code[end], 0)
            end += 1
        inside, broad = code[m.end():end - 1], 'Throwable' in m.group(1) or re.search(r'\bException\b', m.group(1))
        commented = '//' in text[m.end():end] or '/*' in text[m.end():end] or '//' in text[end:].split('\n', 1)[0]
        if not commented and (not inside.strip() or (broad and not re.search(r'\b%s\b' % m.group(2), inside) and 'throw' not in inside)):
            yield 'quiet-catch', line(m.start()), m.group(1).strip()
    if rows is not None and '/asm/' in path:
        for m in re.finditer(r'\bP(\d{1,3})\b', text):
            if int(m.group(1)) not in rows:
                yield 'patch-row', line(m.start()), m.group()


def words(path, text, files, folders):
    """Rules for every text file."""
    if not path.startswith('tools/codecheck/'):
        for m in re.finditer(r'(?<![\w/])[A-Z]:[/\\](?:Users|[A-Z]\w+)[/\\][^\s"\'`)]*', text):
            yield 'private-path', text.count('\n', 0, m.start()) + 1, m.group()
    here = os.path.dirname(path)
    if path.endswith('.md'):
        for m in re.finditer(r'\]\((?!https?:|#|mailto:)([^)\s#]+)[^)]*\)', text):
            to = os.path.normpath(os.path.join(here, m.group(1))).replace('\\', '/')
            if to not in files and to not in folders:
                yield 'dead-link', text.count('\n', 0, m.start()) + 1, m.group(1)
    if path.endswith(('.md', '.java', '.gradle')):
        for m in re.finditer(r'(?<![\w/.])(?:docs/)?([A-Z][A-Z_]{3,}\.md)\b', text):
            if not any(f.endswith('/' + m.group(1)) or f == m.group(1) for f in files):
                yield 'dead-link', text.count('\n', 0, m.start()) + 1, m.group(1)


def main():
    files = tracked()
    names = set(files)
    folders = set(d for f in files for d in [f.rsplit('/', n)[0] for n in range(1, f.count('/') + 1)])
    rows = None
    if 'docs/PATCHES.md' in names:
        rows = set(int(n) for n in re.findall(r'\bP(\d{1,3})\b', open(os.path.join(ROOT, 'docs/PATCHES.md'), encoding='utf8').read()))
    found = collections.defaultdict(list)
    for f in files:
        if not f.endswith(('.java', '.md', '.gradle', '.py', '.sh', '.properties', '.yml')):
            continue
        text = open(os.path.join(ROOT, f), encoding='utf8', errors='replace').read().replace('\r\n', '\n')
        cases = list(words(f, text, names, folders))
        if f.startswith(MAIN) and not f.endswith('package-info.java'):
            cases += java(f, text, rows)
        for rule, line, what in cases:
            found[rule, f].append((line, what))
    for d in sorted(set(os.path.dirname(f) for f in files if f.startswith(MAIN) and f.endswith('.java'))):
        if d + '/package-info.java' not in names:
            found['no-package-info', d].append((1, ''))
    known = {}
    if os.path.isfile(KNOWN):
        for l in open(KNOWN, encoding='utf8'):
            if l.strip() and not l.startswith('#'):
                rule, f, n = l.rstrip('\n').split('\t')
                known[rule, f] = int(n)
    if '--tighten' in sys.argv or '--accept' in sys.argv:
        keep = {k: len(v) if '--accept' in sys.argv else min(len(v), known.get(k, 0)) for k, v in found.items()}
        with open(KNOWN, 'w', encoding='utf8', newline='\n') as out:
            out.write('# What broke docs/CODE_STYLE.md before the rules were checked. Counts only go down: codecheck.py --tighten\n')
            for (rule, f), n in sorted(keep.items()):
                if n:
                    out.write('%s\t%s\t%d\n' % (rule, f, n))
        known = keep
    new = 0
    for (rule, f), cases in sorted(found.items()):
        more = len(cases) - known.get((rule, f), 0)
        if more > 0 or '--all' in sys.argv:
            new += max(more, 0)
            print('%s  %s%s' % (rule, f, '' if known.get((rule, f)) is None else '  (%d known, now %d)' % (known[rule, f], len(cases))))
            for line, what in cases[:6]:
                print('    line %d  %s' % (line, what))
            if len(cases) > 6:
                print('    and %d more' % (len(cases) - 6))
            print('    -> ' + HOW[rule])
    total = collections.Counter()
    for (rule, _), cases in found.items():
        total[rule] += len(cases)
    print('\nAll cases, old ones too: ' + ', '.join('%s %d' % x for x in total.most_common()))
    print('FAIL: %d new' % new if new else 'PASS: nothing new')
    return 1 if new else 0


if __name__ == '__main__':
    sys.exit(main())
