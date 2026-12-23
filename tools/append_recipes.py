import sys, importlib.util
spec=importlib.util.spec_from_file_location('b', sys.argv[1]); b=importlib.util.module_from_spec(spec); spec.loader.exec_module(b)
import os; A=os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets') + '/'
ings={l.split('|')[0] for l in open(A+'ingredients.txt') if not l.startswith('#') and l.strip()}
have={l.split('|')[1] for l in open(A+'recipes.txt') if l.startswith('R|')}
en=[]; it=[]; err=[]
for t in b.R:
    if len(t)==10: rid,ne,ni,meals,mins,cui,pack,items,src,steps=t
    else: rid,ne,ni,meals,mins,cui,pack,items,steps=t; src=None
    if rid in have: err.append('dup '+rid)
    for x in items.split('|'):
        i,q=x.split(); float(q)
        if i not in ings: err.append(rid+': unknown '+i)
    assert set(meals)<=set('BALED'), rid
    en.append('R|%s|%s|%s|%d|%s|%s'%(rid,ne,meals,mins,cui,pack)); en.append('I|'+items)
    if src: en.append('C|'+src)
    for s in steps: en.append('S|'+s[0])
    it.append('R|%s|%s'%(rid,ni))
    for s in steps: it.append('S|'+s[1])
    have.add(rid)
if err: print('\n'.join(err)); sys.exit(1)
def app(f,lines):
    s=open(A+f).read()
    if not s.endswith('\n'): s+='\n'
    open(A+f,'w').write(s+'\n'.join(lines)+'\n')
app('recipes.txt',en); app('recipes_it.txt',it)
print('added',len(b.R))
