"""Every text the web app shows must exist in Italian too (Android's strings.xml or src/strings_web.txt). Run after build_web.py."""
import json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
app = open(os.path.join(ROOT, 'src/app.js'), encoding='utf-8').read()
gen = open(os.path.join(ROOT, 'dist/basil-iphone/gen.js'), encoding='utf-8').read()
S = r"'((?:[^'\\]|\\.)*)'"
used = set()
for pat in (r"\b(?:t|f)\(" + S, r"\['\w+', '\w+', " + S + r", (?:function|\w+Line)", r"(?:toggleRow|numRow|timeRow|group)\(" + S,
            r"toggleRow\('(?:[^'\\]|\\.)*', '\w+', " + S, r"\bt\([^()]*\? '[^']*' : " + S):
    used |= {m.replace("\\'", "'") for m in re.findall(pat, app)}
# lists of [key, label] pairs shown as chips
for block in re.findall(r"(?:DIETS|ALLERGY|DONTEAT|RELIGION|STYLES|SORTS|TABS) = \[\[.*?\]\]", app) + re.findall(r"\[\[(?:'\w*'|\d), '.*?\]\]", app):
    used |= {m.replace("\\'", "'") for m in re.findall(r"\[(?:'\w*'|\d), " + S + r"\]", block)}
missing = sorted(s for s in used if s and json.dumps(s, ensure_ascii=False)[1:-1] not in gen and s not in ('½', '1½', '1', '2', '¼', '⅓', '⅔', '¾', 'kcal'))
print('web texts: %d checked, %d without Italian' % (len(used), len(missing)))
for s in missing: print('  MISSING', s)
sys.exit(1 if missing else 0)
