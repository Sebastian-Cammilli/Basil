# carb, fat, fibre, sugar, salt, fruit&veg grams  (per 100 g/ml, or per piece for unit pc) — same basis as kcal/protein
N = {
'onion':(9.3,0.1,1.7,4.2,0,100),'red_onion':(9.3,0.1,1.7,4.2,0,100),'garlic':(1.0,0,0.06,0,0,0),
'carrot':(9.6,0.2,2.8,4.7,0.2,100),'celery':(3,0.2,1.6,1.3,0.2,100),'potato':(17,0.1,2.2,0.8,0,0),
'sweet_potato':(20,0.1,3,4.2,0.1,100),'tomato':(3.9,0.2,1.2,2.6,0,100),'cherry_tomato':(3.9,0.2,1.2,2.6,0,100),
'zucchini':(3.1,0.3,1,2.5,0,100),'aubergine':(6,0.2,3,3.5,0,100),'pepper_red':(6,0.3,2.1,4.2,0,100),
'spinach':(3.6,0.4,2.2,0.4,0.2,100),'rocket':(3.7,0.7,1.6,2,0.07,100),'lettuce':(9,0.6,4,3,0.1,300),
'broccoli':(7,0.4,2.6,1.7,0.08,100),'cauliflower':(30,1.8,12,11,0.2,600),'mushroom':(3.3,0.3,1,2,0,100),
'leek':(14,0.3,1.8,3.9,0.05,100),'kale':(9,0.9,3.6,2.3,0.1,100),'green_beans':(7,0.2,3.4,3.3,0,100),
'pumpkin':(6.5,0.1,0.5,2.8,0,100),'cucumber':(11,0.3,1.5,5,0,300),'avocado':(13,22,10,1,0,150),
'lemon':(5.4,0.2,1.6,1.5,0,0),'banana':(27,0.4,3.1,14,0,120),'apple':(25,0.3,4.4,19,0,150),
'berries':(12,0.3,5,7,0,100),'basil':(0.5,0.1,0.3,0,0,0),'parsley':(0.5,0.1,0.3,0,0,0),'rosemary':(0.3,0.1,0.2,0,0,0),
'ginger':(18,0.8,2,1.7,0,0),'chicken_breast':(0,1.2,0,0,0.15,0),'chicken_thigh':(0,11,0,0,0.2,0),
'beef_mince':(0,20,0,0,0.2,0),'beef_stew':(0,7,0,0,0.15,0),'pork_loin':(0,6.5,0,0,0.15,0),
'pancetta':(0,30,0,0,3.5,0),'guanciale':(0,69,0,0,3,0),'sausage':(1,26,0,0,2,0),'ham':(1,4,0,1,2,0),
'turkey':(0,1.5,0,0,0.2,0),'salmon':(0,13,0,0,0.15,0),'cod':(0,0.7,0,0,0.2,0),'egg':(0.4,4.8,0,0.2,0.18,0),
'milk':(4.8,1.6,0,4.8,0.1,0),'butter':(0.6,81,0,0.6,0.03,0),'parmesan':(0,28,0,0,1.6,0),'pecorino':(0,27,0,0,4.5,0),
'mozzarella':(1,19.5,0,1,0.5,0),'ricotta':(3.5,10.5,0,3.5,0.2,0),'feta':(4,21,0,4,2.8,0),'yogurt':(4,5,0,4,0.1,0),
'cream':(3.5,21,0,3.5,0.1,0),'plant_milk':(6.8,1.5,0.8,4,0.1,0),'soy_drink':(2.5,1.8,0.5,2.5,0.1,0),'tofu':(2,7,1,0.5,0,0),
'rice_cakes':(7.3,0.3,0.3,0.1,0.02,0),'bread':(50,2.5,3,2.5,1.2,0),'wraps':(30,4,1.5,1.5,0.8,0),
'spaghetti':(72,1.5,3,3,0,0),'penne':(72,1.5,3,3,0,0),'lasagne_sheets':(68,3,2.5,2,0.05,0),'gnocchi':(33,0.3,1.5,0.5,0.8,0),
'noodles':(80,0.6,1.6,0,0,0),'rice':(79,0.6,1,0.2,0,0),'basmati':(78,0.9,1,0.2,0,0),'couscous':(72,1.9,5,0.5,0,0),
'farro':(67,2.5,7,1,0,0),'polenta':(78,1.5,2,0.5,0,0),'oats':(60,7,10,1,0,0),'quinoa':(64,6,7,0.5,0,0),
'flour':(76,1,2.7,0.3,0,0),'breadcrumbs':(72,5,4.5,6,1.3,0),'red_lentils':(50,1.5,11,2,0,0),
'chickpeas':(18,2.6,6,0.5,0.3,100),'cannellini':(13,0.5,6,0.5,0.3,100),'black_beans':(17,0.5,7,0.3,0.3,100),
'lentils_tin':(15,0.5,5,0.5,0.3,100),'corn':(16,1.2,2.5,4,0.3,100),'tuna_tin':(0,10,0,0,0.9,0),
'passata':(4,0.2,1,3.5,0.05,100),'chopped_tom':(4,0.2,1,3.5,0.05,100),'olives':(3,15,3,0,2.5,0),'capers':(5,0.9,3,0.4,7,0),
'pesto':(6,50,2,3,2.5,0),'coconut_milk':(3,20,0,2,0.05,0),'veg_stock':(0.8,0.6,0,0.3,2.5,0),'peanut_butter':(15,50,7,6,0.6,0),
'jam':(60,0.1,1,58,0,0),'honey':(82,0,0,82,0,0),'soy_sauce':(5,0,0,1,14,0),'olive_oil':(0,91,0,0,0,0),
'vinegar':(17,0,0,15,0.05,0),'salt':(0,0,0,0,100,0),'pepper':(0,0,0,0,0,0),'chilli_flakes':(0,0,0,0,0,0),'oregano':(0,0,0,0,0,0),
'curry_powder':(0,0,0,0,0,0),'cumin':(0,0,0,0,0,0),'paprika':(0,0,0,0,0,0),'cinnamon':(0,0,0,0,0,0),
'walnuts':(14,65,6.7,2.6,0,0),'peas_frozen':(14,0.4,5,5,0,100),'spinach_frozen':(3.6,0.4,2.2,0.4,0.2,100),
'prawns':(0,1,0,0,0.6,0),'anchovies':(0,10,0,0,9,0),'sea_bream':(0,3.5,0,0,0.2,0),'mussels':(2,1,0,0,0.3,0),
'bresaola':(0.5,2.6,0,0.5,4,0),'prosciutto':(0,16,0,0,5,0),'speck':(0,18,0,0,5,0),'beef_steak':(0,7,0,0,0.15,0),
'drumsticks':(0,10,0,0,0.2,0),'gorgonzola':(0,28,0,0,1.5,0),'scamorza':(1,25,0,1,1.5,0),'puff_pastry':(90,85,4,3,2.3,0),
'pizza_dough':(48,3,2,1.5,1.2,0),'asparagus':(3.9,0.1,2.1,1.9,0,100),'radicchio':(4.5,0.3,0.9,0.6,0,100),
'fennel':(7.3,0.2,3.1,3.9,0.1,100),'orange':(15,0.2,3,12,0,150),'pear':(27,0.2,5.5,17,0,160),'chard':(3.7,0.2,1.6,1.1,0.5,100),
'orzo':(73,1.2,9,0.8,0,0),'tagliatelle':(67,4,2.5,2,0.05,0),'orecchiette':(72,1.5,3,3,0,0),'fette':(7,0.6,0.3,0.6,0.1,0),
'borlotti':(15,0.5,6,0.5,0.3,100),'pine_nuts':(13,68,3.7,3.6,0,0),'almonds':(9,52,12,4,0,0),'cocoa':(25,14,30,1,0.05,0),
'tahini':(12,54,9,0.5,0.1,0),'miso':(26,6,5,6,10,0),'halloumi':(2,25,0,2,2.7,0),'lime':(7,0.1,1.9,1,0,0),
'mint':(0.5,0.1,0.3,0,0,0),'coriander':(0.5,0.1,0.3,0,0,0),'sesame_oil':(0,100,0,0,0,0),'sesame_seeds':(12,50,12,0.3,0,0),
'turmeric':(0,0,0,0,0,0),'harissa':(12,8,4,6,3,0),'cabbage':(46,0.8,20,25,0.1,800),'dark_chocolate':(34,42,11,24,0,0),
'sugar':(100,0,0,100,0,0),'rm_pizza':(100,28,5,8,3.5,0),'rm_tortellini':(45,8,2.5,3,1.2,0),'rm_lasagne':(15,8,1.5,3,0.8,0),
'rm_chicken':(0,80,0,0,5,0),'rm_soup':(6,1.3,2,2,0.6,80),'rm_sushi':(75,8,2,10,2.5,0),'rm_salad':(30,18,5,5,2,150),
'rm_burgers':(15,10,4,2,1,0),'rm_fishfingers':(20,9,1,1.5,0.8,0),
}
import os; p=os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets', 'ingredients.txt')
out=[]; miss=[]; bad=[]
for line in open(p,encoding='utf-8'):
    line=line.rstrip('\n')
    if line.startswith('#'):
        if 'id|name' in line and 'carb' not in line: line+='|carb|fat|fibre|sugars|salt|fruitVegGrams'
        out.append(line); continue
    if not line.strip(): continue
    f=line.split('|')
    f=f[:10]
    if f[0] not in N: miss.append(f[0]); continue
    c,fa,fi,su,sa,fv=N[f[0]]
    kcal=float(f[6]); pr=float(f[7])
    est=4*c+4*pr+9*fa-2*fi
    if kcal>60 and abs(est-kcal)/kcal>0.25: bad.append((f[0],kcal,round(est)))
    f+= [str(x) for x in (c,fa,fi,su,sa,fv)]
    out.append('|'.join(f))
open(p,'w',encoding='utf-8').write('\n'.join(out)+'\n')
print('missing',miss); print('energy check off >25%:',bad)
