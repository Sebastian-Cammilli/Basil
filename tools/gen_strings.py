#!/usr/bin/env python3
"""One-time converter (kept for reference): reads the English->Italian pairs that used to live in
Tr.java and writes res/values/strings.xml and res/values-it/strings.xml. Resource names are
generated from the English text. Run from the repo root."""
import re, sys
SRC = 'src/it/banta/basil/Tr.java'
s = open(SRC, encoding='utf-8').read()
pairs = re.findall(r'm\.put\("((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\);', s)
def unj(x): return x.encode('utf-8').decode('unicode_escape').encode('latin-1').decode('utf-8') if '\\u' in x else x.replace('\\"', '"').replace('\\\\', '\\').replace('\\n', '\n')
def esc(x):
    x = x.replace('\\', '\\\\').replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
    x = x.replace("'", "\\'").replace('"', '\\"').replace('\n', '\\n')
    if x.startswith('@') or x.startswith('?'): x = '\\' + x
    return x
JAVA_KEYWORDS = set('abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null'.split())
names, seen = [], set()
for en, it in pairs:
    base = re.sub(r'[^a-z0-9]+', '_', unj(en).lower()).strip('_')[:40].strip('_') or 'str'
    if base[0].isdigit() or base in JAVA_KEYWORDS: base = 's_' + base
    n, i = base, 2
    while n in seen: n = '%s_%d' % (base, i); i += 1
    seen.add(n); names.append(n)
def write(path, idx):
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<!-- UI strings. Generated from Tr.java by tools/gen_strings.py; edit here from now on. -->', '<resources>']
    for (en, it), n in zip(pairs, names):
        v = unj(en if idx == 0 else it)
        fmt = ' formatted="false"' if '%' in v else ''
        out.append('    <string name="%s"%s>%s</string>' % (n, fmt, esc(v)))
    out.append('</resources>\n')
    import os; os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'w', encoding='utf-8').write('\n'.join(out))
write('res/values/strings.xml', 0)
write('res/values-it/strings.xml', 1)
print(len(pairs), 'strings')
