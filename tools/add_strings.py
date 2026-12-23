#!/usr/bin/env python3
"""Add UI strings to res/values/strings.xml and res/values-it/strings.xml.
Input file: one "English|Italian" pair per line. Existing English texts are skipped.
Usage: python3 tools/add_strings.py pairs.txt"""
import os, re, sys
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'res')
EN, IT = os.path.join(R, 'values', 'strings.xml'), os.path.join(R, 'values-it', 'strings.xml')
KW = set('abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null'.split())
def esc(x):
    x = x.replace('\\', '\\\\').replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace("'", "\\'").replace('"', '\\"').replace('\n', '\\n')
    return '\\' + x if x[:1] in '@?' else x
def un(x): return x.replace("\\'", "'").replace('\\"', '"').replace('&lt;', '<').replace('&gt;', '>').replace('&amp;', '&').replace('\\n', '\n').replace('\\\\', '\\')
en = open(EN, encoding='utf-8').read(); it = open(IT, encoding='utf-8').read()
names = set(re.findall(r'<(?:string|plurals) name="([^"]+)"', en))
texts = set(un(t) for t in re.findall(r'<string name="[^"]+"[^>]*>(.*?)</string>', en, re.S))
add_en, add_it = [], []
for line in open(sys.argv[1], encoding='utf-8'):
    line = line.rstrip('\n')
    if not line.strip() or '|' not in line: continue
    e, i = line.split('|', 1)
    if e in texts: continue
    base = re.sub(r'[^a-z0-9]+', '_', e.lower()).strip('_')[:40].strip('_') or 'str'
    if base[0].isdigit() or base in KW: base = 's_' + base
    n, k = base, 2
    while n in names: n = '%s_%d' % (base, k); k += 1
    names.add(n); texts.add(e)
    fmt = ' formatted="false"' if '%' in e or '%' in i else ''
    add_en.append('    <string name="%s"%s>%s</string>' % (n, fmt, esc(e)))
    add_it.append('    <string name="%s"%s>%s</string>' % (n, fmt, esc(i)))
if add_en:
    open(EN, 'w', encoding='utf-8').write(en.replace('</resources>', '\n'.join(add_en) + '\n</resources>'))
    open(IT, 'w', encoding='utf-8').write(it.replace('</resources>', '\n'.join(add_it) + '\n</resources>'))
print('added', len(add_en))
