#!/usr/bin/env python3
"""Turns assets/privacy_{en,it}.txt (shown inside the app) into docs/privacy.html, the public page Google Play links to."""
import html, os, re
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
def body(lang):
    out, first = [], True
    for l in open(os.path.join(R, 'assets', 'privacy_%s.txt' % lang), encoding='utf-8').read().splitlines():
        if not l.strip(): continue
        if l.startswith('# '):
            out.append('<h%d>%s</h%d>' % (1 if first else 2, html.escape(l[2:]), 1 if first else 2)); first = False
        else:
            out.append('<p>%s</p>' % re.sub(r'(https://\S+)', r'<a href="\1">\1</a>', html.escape(l, quote=False)))
    return '\n'.join(out)
page = '''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Basil privacy policy</title>
<style>body{font:17px/1.55 system-ui,sans-serif;max-width:42rem;margin:0 auto;padding:1.5rem;color:#1c1f1a;background:#f6f6f0}h1{font-size:1.7rem}h2{font-size:1.15rem;margin-top:1.8rem}a{color:#2f6b3a}
@media(prefers-color-scheme:dark){body{color:#e6e8e1;background:#12140f}a{color:#8fb996}}</style></head><body>
<p><a href="#it">Italiano</a></p>
<section lang="en">
%s
</section><hr>
<section lang="it" id="it">
%s
</section></body></html>
''' % (body('en'), body('it'))
os.makedirs(os.path.join(R, 'docs'), exist_ok=True)
open(os.path.join(R, 'docs', 'privacy.html'), 'w', encoding='utf-8').write(page)
print('docs/privacy.html')
