#!/usr/bin/env python3
"""Line icons for Android from the ones the iPhone version draws (ICONS in web/src/app.js), so both look the same.
Writes res/drawable/ic_<name>.xml. Run after changing an icon."""
import os, re
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
src = open(os.path.join(R, 'web/src/app.js'), encoding='utf-8').read()
block = src[src.index('var ICONS = {'):]
block = block[:block.index('};')]
NUM = re.compile(r'-?(?:\d+\.\d+|\.\d+|\d+)')
def clean(d):
    """One command per letter, every number spelled out: nothing left for a stricter parser to misread."""
    out = []
    for c, args in re.findall(r'([MmLlHhVvCcSsAaZz])([^MmLlHhVvCcSsAaZz]*)', d):
        n = [('%g' % float(x)) for x in NUM.findall(args)]
        size = {'M': 2, 'L': 2, 'H': 1, 'V': 1, 'C': 6, 'S': 4, 'A': 7, 'Z': 0}[c.upper()]
        assert (size == 0 and not n) or (n and len(n) % size == 0), (c, args)
        out.append(c + ' '.join(n))
    return ''.join(out)
names = re.findall(r"(\w+): '([^']+)'", block)
for k, d in names:
    open(os.path.join(R, 'res/drawable/ic_%s.xml' % k), 'w').write('''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:pathData="%s" android:strokeColor="#FF000000" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
''' % clean(d))
print(len(names), 'icons')
