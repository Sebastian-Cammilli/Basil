#!/usr/bin/env python3
"""Build-time check of assets/: EN/IT parity for recipes and ingredients, known ingredient ids,
valid meal codes and numbers, and matching {N ml} placeholders between languages. Exit 1 on any error."""
import os, re, sys
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets')
err = []
def e(m): err.append(m)

ings = {}
for n, line in enumerate(open(os.path.join(A, 'ingredients.txt'), encoding='utf-8'), 1):
    line = line.rstrip('\n')
    if not line.strip() or line.startswith('#'): continue
    f = line.split('|')
    if len(f) != 16: e('ingredients.txt:%d: %d fields (want 16)' % (n, len(f))); continue
    if f[0] in ings: e('ingredients.txt:%d: duplicate id %s' % (n, f[0]))
    if f[3] not in ('g', 'ml', 'pc'): e('ingredients.txt:%d: bad unit %s' % (n, f[3]))
    if not f[9].strip(): e('ingredients.txt:%d: %s has no Italian name' % (n, f[0]))
    try:
        nums = [float(x) for x in f[4:8] + f[10:16]]
        if any(x < 0 for x in nums): e('ingredients.txt:%d: negative number' % n)
        if float(f[4]) <= 0: e('ingredients.txt:%d: pack size must be > 0' % n)
    except ValueError: e('ingredients.txt:%d: non-numeric value' % n)
    ings[f[0]] = f

def parse(path, it):
    recs, cur, order = {}, None, []
    for n, line in enumerate(open(path, encoding='utf-8'), 1):
        line = line.rstrip('\n')
        if not line.strip() or line.startswith('#'): continue
        tag = line[:2]
        if tag == 'R|':
            f = line.split('|')
            rid = f[1]
            if rid in recs: e('%s:%d: duplicate recipe %s' % (os.path.basename(path), n, rid))
            cur = {'line': n, 'f': f, 'steps': [], 'items': None}
            recs[rid] = cur; order.append(rid)
        elif cur is None: e('%s:%d: line before first R|' % (os.path.basename(path), n))
        elif tag == 'S|': cur['steps'].append(line[2:])
        elif tag == 'I|' and not it: cur['items'] = line[2:]
        elif tag == 'C|' and not it: cur['src'] = line[2:]
        else: e('%s:%d: unexpected line %r' % (os.path.basename(path), n, line[:30]))
    return recs, order

en, order = parse(os.path.join(A, 'recipes.txt'), False)
it, _ = parse(os.path.join(A, 'recipes_it.txt'), True)
PH = re.compile(r'\{[\d.]+ ?(?:ml|g|l)\}')
for rid in order:
    r = en[rid]; f = r['f']
    if len(f) != 7: e('recipes.txt:%d: %s has %d fields (want 7)' % (r['line'], rid, len(f))); continue
    if not f[3] or set(f[3]) - set('BALED'): e('recipes.txt:%d: %s bad meals %r' % (r['line'], rid, f[3]))
    if not f[4].isdigit() or int(f[4]) <= 0: e('recipes.txt:%d: %s bad time' % (r['line'], rid))
    if set(f[6]) - set('CW'): e('recipes.txt:%d: %s bad pack tag %r' % (r['line'], rid, f[6]))
    if not r['items']: e('recipes.txt: %s has no ingredients' % rid)
    else:
        for x in r['items'].split('|'):
            p = x.split()
            if len(p) != 2 or p[0] not in ings: e('recipes.txt: %s unknown ingredient %r' % (rid, x)); continue
            try:
                if float(p[1]) <= 0: e('recipes.txt: %s non-positive amount %r' % (rid, x))
            except ValueError: e('recipes.txt: %s bad amount %r' % (rid, x))
    if not r['steps']: e('recipes.txt: %s has no steps' % rid)
    for k, st in enumerate(r['steps'], 1):
        for ph in re.findall(r'\{[^}]*\}', st):
            if not re.fullmatch(r'\{\d+ (?:ml|g)\}', ph): e('recipes.txt: %s step %d placeholder %s will not scale (use {N ml} or {N g})' % (rid, k, ph))
    if rid not in it: e('recipes_it.txt: missing %s' % rid); continue
    i = it[rid]
    if len(i['f']) < 3 or not i['f'][2].strip(): e('recipes_it.txt:%d: %s has no Italian name' % (i['line'], rid))
    if len(i['steps']) != len(r['steps']): e('recipes_it.txt: %s has %d steps, English has %d' % (rid, len(i['steps']), len(r['steps'])))
    else:
        for k, (a, b) in enumerate(zip(r['steps'], i['steps']), 1):
            if sorted(PH.findall(a)) != sorted(PH.findall(b)): e('recipes: %s step %d scaled amounts differ: %s vs %s' % (rid, k, PH.findall(a), PH.findall(b)))
for rid in it:
    if rid not in en: e('recipes_it.txt: %s has no English recipe' % rid)
subs = 0
for n, line in enumerate(open(os.path.join(A, 'substitutions.txt'), encoding='utf-8'), 1):
    line = line.rstrip('\n')
    if not line.strip() or line.startswith('#'): continue
    f = line.split('|')
    if len(f) != 5: e('substitutions.txt:%d: %d fields (want 5)' % (n, len(f))); continue
    for x in f[:2]:
        if x not in ings: e('substitutions.txt:%d: unknown ingredient %s' % (n, x))
    if f[0] == f[1]: e('substitutions.txt:%d: swap to itself' % n)
    try:
        if not 0 < float(f[2]) <= 5: e('substitutions.txt:%d: ratio out of range' % n)
    except ValueError: e('substitutions.txt:%d: bad ratio' % n)
    if not f[3].strip() or not f[4].strip(): e('substitutions.txt:%d: needs English and Italian notes' % n)
    subs += 1
if err:
    print('Asset validation FAILED (%d):' % len(err)); [print('  ' + x) for x in err[:60]]; sys.exit(1)
print('Assets OK: %d ingredients, %d recipes, %d swaps, EN/IT in step' % (len(ings), len(en), subs))
