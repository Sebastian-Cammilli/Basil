#!/usr/bin/env python3
"""Build-time check of UI strings: every tr()/trf() literal in the Java source exists in
res/values/strings.xml, values-it has exactly the same names, and format placeholders match."""
import os, re, sys, glob
import xml.etree.ElementTree as ET
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
def load(p):
    t = ET.parse(p).getroot(); s, pl = {}, {}
    for el in t:
        if el.tag == 'string': s[el.get('name')] = un(el.text or '')
        elif el.tag == 'plurals': pl[el.get('name')] = [un(i.text or '') for i in el]
    return s, pl
def un(x):
    x = x.replace("\\'", "'").replace('\\"', '"').replace('\\n', '\n').replace('\\@', '@').replace('\\?', '?')
    return x.replace('\\\\', '\\')
en, enp = load(os.path.join(R, 'res/values/strings.xml'))
it, itp = load(os.path.join(R, 'res/values-it/strings.xml'))
err = []
for n in sorted(set(en) ^ set(it)): err.append('string %s only in %s' % (n, 'values' if n in en else 'values-it'))
for n in sorted(set(enp) ^ set(itp)): err.append('plurals %s only in one language' % n)
FMT = re.compile(r'%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[sdfx%]')
for n in en:
    if n in it and sorted(FMT.findall(en[n])) != sorted(FMT.findall(it[n])): err.append('placeholders differ in %s: %r vs %r' % (n, en[n], it[n]))
texts = set(en.values())
# homographs: the same English text under several names with different Italian (e.g. "Light" theme vs "Light" meal)
seen, dupes = {}, set()
for n, v in en.items():
    if v in seen and it.get(seen[v]) != it.get(n): dupes.add(v)
    seen.setdefault(v, n)
lit = re.compile(r'\b(?:tr|trf|Tr\.t)\(\s*"((?:[^"\\]|\\.)*)"')
# keys chosen by a ternary: tr(x ? "a" : "b")
tern = re.compile(r'\b(?:tr|trf|Tr\.t)\(\s*[^;"()]*\?\s*"((?:[^"\\]|\\.)*)"\s*:\s*"((?:[^"\\]|\\.)*)"')
missing = set()
for f in glob.glob(os.path.join(R, 'src/it/banta/basil/*.java')):
    src = open(f, encoding='utf-8').read()
    keys = [m.group(1) for m in lit.finditer(src)] + [g for m in tern.finditer(src) for g in m.groups()]
    for k in keys:
        k = k.replace('\\"', '"').replace('\\n', '\n').replace('\\\\', '\\')
        if k.startswith('@') and k[1:] in en: continue
        if k not in texts: missing.add('%s: "%s"' % (os.path.basename(f), k))
        elif k in dupes: err.append('%s: "%s" has several translations; use tr("@resource_name")' % (os.path.basename(f), k))
err += ['no string resource for ' + x for x in sorted(missing)]
if err:
    print('String check FAILED (%d):' % len(err)); [print('  ' + x) for x in err[:60]]; sys.exit(1)
print('Strings OK: %d strings, %d plurals, EN/IT match' % (len(en), len(enp)))
