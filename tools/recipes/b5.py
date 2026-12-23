# Basil 1.9 batch — (id, en, it, meals, minutes, cuisine, pack, ingredients, steps[(en,it)]) — quantities for 2. Steps in our own words.
R = []
def r(*a): R.append(a)

# ---------------- breakfasts ----------------
r('bircher_muesli','Bircher muesli with apple & yogurt','Bircher muesli con mela e yogurt','B',10,'Breakfast','C','oats 80|yogurt 200|milk 120|apple 1|almonds 20|honey 10|cinnamon 1',[
("The night before, mix the oats with the milk, half the yogurt and the cinnamon in a bowl or two jars. Cover and chill.","La sera prima mescola i fiocchi d'avena con il latte, metà dello yogurt e la cannella in una ciotola o in due barattoli. Copri e metti in frigo."),
("In the morning, grate the apple (skin on) straight into the oats and stir — it keeps the muesli fresh and sweet.","Al mattino grattugia la mela (con la buccia) direttamente nell'avena e mescola: rende il muesli fresco e dolce."),
("Roughly chop the almonds. Top each bowl with the rest of the yogurt, the almonds and a drizzle of honey.","Trita grossolanamente le mandorle. Completa ogni porzione con il resto dello yogurt, le mandorle e un filo di miele."),
])
r('savoury_oats','Savoury oats with spinach & a soft egg','Avena salata con spinaci e uovo morbido','B',15,'Breakfast','','oats 80|spinach 120|egg 2|parmesan 20|olive_oil 5|chilli_flakes 0.5',[
("Bring a small pan of water to the boil and cook the eggs for 6½ minutes, then cool them in cold water and peel.","Porta a bollore un pentolino d'acqua e cuoci le uova per 6 minuti e mezzo, poi raffreddale in acqua fredda e sgusciale."),
("Meanwhile simmer the oats in {400 ml} water with a pinch of salt for 4–5 minutes, stirring, until creamy.","Intanto cuoci l'avena in {400 ml} d'acqua con un pizzico di sale per 4–5 minuti, mescolando, finché è cremosa."),
("Stir in the spinach until wilted, then the grated parmesan.","Unisci gli spinaci e mescola finché appassiscono, poi il parmigiano grattugiato."),
("Spoon into bowls, halve the eggs on top and finish with olive oil and chilli flakes.","Dividi nelle ciotole, aggiungi le uova tagliate a metà e completa con olio e peperoncino."),
])
r('yogurt_pancakes','Greek yogurt oat pancakes with berries','Pancake di avena e yogurt greco con frutti di bosco','B',20,'Breakfast','','oats 100|yogurt 150|egg 2|banana 1|berries 120|honey 10|olive_oil 5',[
("Blend the oats to a coarse flour. Add the eggs, half the yogurt, the banana and a pinch of salt and blend to a thick batter; rest 5 minutes.","Frulla l'avena fino a ottenere una farina grossolana. Aggiungi uova, metà dello yogurt, la banana e un pizzico di sale e frulla fino a una pastella densa; lascia riposare 5 minuti."),
("Heat a non-stick pan over medium heat with a few drops of oil. Spoon in small rounds and cook 2 minutes until bubbles appear, then flip and cook 1–2 minutes more.","Scalda una padella antiaderente a fuoco medio con poche gocce d'olio. Versa piccoli dischi di pastella e cuoci 2 minuti finché compaiono le bolle, poi gira e cuoci ancora 1–2 minuti."),
("Keep the pancakes warm while you cook the rest.","Tieni in caldo i pancake mentre cuoci gli altri."),
("Serve with the rest of the yogurt, the berries and the honey.","Servi con il resto dello yogurt, i frutti di bosco e il miele."),
])
r('egg_muffins','Spinach, tomato & feta egg muffins','Muffin di uova con spinaci, pomodorini e feta','BA',30,'Breakfast','C','egg 6|spinach 100|feta 60|cherry_tomato 120|olive_oil 5|oregano 1',[
("Heat the oven to 190 °C and oil 6 holes of a muffin tin (or use paper cases).","Scalda il forno a 190 °C e ungi 6 stampini da muffin (o usa pirottini di carta)."),
("Chop the spinach finely, quarter the tomatoes and crumble the feta; divide between the holes.","Trita finemente gli spinaci, taglia in quattro i pomodorini e sbriciola la feta; dividi tutto negli stampini."),
("Beat the eggs with the oregano, a little salt and pepper and pour over the filling.","Sbatti le uova con origano, poco sale e pepe e versale sul ripieno."),
("Bake 18–20 minutes until puffed and just set. They keep 3 days in the fridge — good cold or warmed.","Cuoci 18–20 minuti finché sono gonfi e appena rassodati. Si conservano 3 giorni in frigo: buoni freddi o tiepidi."),
])
r('pear_porridge','Porridge with pear, walnuts & cinnamon','Porridge con pera, noci e cannella','B',12,'Breakfast','','oats 90|milk 400|pear 1|walnuts 20|cinnamon 1|honey 10',[
("Put the oats, milk, cinnamon and a pinch of salt in a pan over medium heat.","Metti in un pentolino avena, latte, cannella e un pizzico di sale a fuoco medio."),
("Simmer 5 minutes, stirring often, until thick and creamy; add a splash of water if it gets too stiff.","Cuoci 5 minuti, mescolando spesso, finché è denso e cremoso; aggiungi un goccio d'acqua se si addensa troppo."),
("Meanwhile core and dice the pear and roughly chop the walnuts.","Intanto elimina il torsolo della pera, tagliala a dadini e trita grossolanamente le noci."),
("Spoon into bowls and top with pear, walnuts and honey.","Versa nelle ciotole e completa con pera, noci e miele."),
])

# ---------------- snacks ----------------
r('snack_yogurt_cocoa','Greek yogurt with cocoa & banana','Yogurt greco con cacao e banana','AE',3,'Snack','C','yogurt 250|cocoa 6|banana 1|honey 5',[
("Stir the cocoa and honey into the yogurt until smooth.","Mescola cacao e miele nello yogurt finché è liscio."),
("Slice the banana on top and eat straight away, or pack the banana whole and slice it at work.","Affetta la banana sopra e mangia subito, oppure porta la banana intera e tagliala al lavoro."),
])
r('snack_tuna_cakes','Rice cakes with tuna, lemon & cucumber','Gallette di riso con tonno, limone e cetriolo','AE',5,'Snack','','rice_cakes 4|tuna_tin 80|cucumber 0.5|lemon 0.25|pepper 0.2',[
("Drain the tuna and mash it with a squeeze of lemon and plenty of black pepper.","Scola il tonno e schiaccialo con una spruzzata di limone e abbondante pepe nero."),
("Slice the cucumber thinly. Spread the tuna on the rice cakes and top with cucumber just before eating so they stay crisp.","Affetta sottilmente il cetriolo. Spalma il tonno sulle gallette e aggiungi il cetriolo appena prima di mangiarle, così restano croccanti."),
])
r('snack_energy_bites','Oat, peanut butter & chocolate bites','Palline di avena, burro di arachidi e cioccolato','AE',15,'Snack','C','oats 60|peanut_butter 50|honey 20|dark_chocolate 15',[
("Finely chop the chocolate. Mix it in a bowl with the oats, peanut butter, honey and a tiny pinch of salt until it holds together.","Trita finemente il cioccolato. Mescolalo in una ciotola con avena, burro di arachidi, miele e un pizzico di sale finché l'impasto sta insieme."),
("If it's crumbly add a teaspoon of water; if sticky, a few more oats.","Se si sbriciola aggiungi un cucchiaino d'acqua; se è appiccicoso, ancora un po' d'avena."),
("Roll into 8 balls with damp hands and chill 10 minutes. They keep a week in the fridge.","Forma 8 palline con le mani umide e metti in frigo 10 minuti. Si conservano una settimana in frigo."),
])
r('snack_ricotta_berries','Ricotta with berries & almonds','Ricotta con frutti di bosco e mandorle','AE',4,'Snack','C','ricotta 150|berries 120|almonds 15|honey 5',[
("Spoon the ricotta into two small bowls or tubs.","Dividi la ricotta in due ciotoline o contenitori."),
("Top with the berries, chopped almonds and a little honey.","Completa con i frutti di bosco, le mandorle tritate e un po' di miele."),
])
r('snack_baked_apple','Baked apple with cinnamon, walnuts & yogurt','Mela al forno con cannella, noci e yogurt','AE',30,'Snack','','apple 2|cinnamon 1|walnuts 15|honey 10|yogurt 100',[
("Heat the oven to 190 °C. Core the apples and score the skin around the middle so they don't burst.","Scalda il forno a 190 °C. Togli il torsolo alle mele e incidi la buccia tutt'intorno a metà altezza, così non si spaccano."),
("Mix the chopped walnuts, cinnamon and honey and press into the holes.","Mescola noci tritate, cannella e miele e riempi i buchi."),
("Bake in a small dish with 3 tablespoons of water for 25 minutes until soft.","Cuoci in una pirofila piccola con 3 cucchiai d'acqua per 25 minuti finché sono morbide."),
("Serve warm with a spoonful of yogurt.","Servi tiepide con un cucchiaio di yogurt."),
])

# ---------------- lunches & dinners ----------------
r('risotto_asparagi','Asparagus & lemon risotto','Risotto agli asparagi e limone','LD',35,'Italian','','rice 160|asparagus 250|onion 60|parmesan 30|butter 15|lemon 0.5|veg_stock 1|olive_oil 10',[
("Snap the woody ends off the asparagus. Simmer the ends in {900 ml} water with the stock cube for 10 minutes to make a quick broth; keep it hot. Cut the spears into 2 cm pieces, keeping the tips apart.","Elimina la parte legnosa degli asparagi. Fai sobbollire le estremità in {900 ml} d'acqua con il dado per 10 minuti per un brodo veloce; tienilo caldo. Taglia i gambi a pezzi di 2 cm, tenendo da parte le punte."),
("Soften the chopped onion in the oil for 5 minutes, add the rice and toast 2 minutes until it turns translucent at the edges.","Fai appassire la cipolla tritata nell'olio per 5 minuti, aggiungi il riso e tostalo 2 minuti finché i bordi diventano traslucidi."),
("Add the broth a ladle at a time, stirring, letting each one be absorbed. After 10 minutes add the asparagus stems; after 15, the tips.","Aggiungi il brodo un mestolo alla volta, mescolando, lasciando assorbire ogni volta. Dopo 10 minuti unisci i gambi degli asparagi; dopo 15, le punte."),
("After about 18 minutes, when the rice is tender with a slight bite, take it off the heat. Beat in the butter, parmesan and grated lemon zest; rest 1 minute and serve.","Dopo circa 18 minuti, quando il riso è tenero ma al dente, togli dal fuoco. Manteca con burro, parmigiano e scorza di limone grattugiata; lascia riposare 1 minuto e servi."),
])
r('pasta_tonno_limone','Lemon tuna pasta with rocket & capers','Pasta al tonno e limone con rucola e capperi','LD',20,'Italian','C','spaghetti 180|tuna_tin 160|lemon 1|rocket 60|capers 15|garlic 1|olive_oil 15|chilli_flakes 0.5',[
("Cook the pasta in plenty of boiling salted water.","Cuoci la pasta in abbondante acqua bollente salata."),
("Meanwhile warm the oil with the sliced garlic and chilli over low heat for 2 minutes. Add the drained tuna, the rinsed capers and the grated zest of the lemon.","Intanto scalda l'olio con l'aglio affettato e il peperoncino a fuoco basso per 2 minuti. Aggiungi il tonno scolato, i capperi sciacquati e la scorza grattugiata del limone."),
("Drain the pasta, keeping a mug of cooking water. Toss it in the pan with the lemon juice and a splash of water until glossy.","Scola la pasta tenendo da parte una tazza di acqua di cottura. Saltala in padella con il succo di limone e un goccio d'acqua finché è lucida."),
("Stir through the rocket off the heat so it just wilts. Good cold the next day too.","Unisci la rucola fuori dal fuoco, così appassisce appena. Buona anche fredda il giorno dopo."),
])
r('polpette_lenticchie','Lentil meatballs in tomato sauce','Polpette di lenticchie al sugo','LD',40,'Italian','W','lentils_tin 400|breadcrumbs 50|egg 1|parmesan 30|passata 400|garlic 1|basil 0.5|olive_oil 15|bread 80',[
("Drain the lentils well and mash them roughly with a fork. Mix with the egg, breadcrumbs, parmesan, salt and pepper; if the mix is wet add more breadcrumbs.","Scola bene le lenticchie e schiacciale grossolanamente con una forchetta. Mescola con uovo, pangrattato, parmigiano, sale e pepe; se l'impasto è umido aggiungi altro pangrattato."),
("Roll into 12 balls and chill 10 minutes so they hold their shape.","Forma 12 polpette e mettile in frigo 10 minuti così tengono la forma."),
("Warm the oil with the crushed garlic, add the passata, salt and a few basil leaves and simmer 10 minutes.","Scalda l'olio con l'aglio schiacciato, aggiungi la passata, sale e qualche foglia di basilico e cuoci 10 minuti."),
("Lower the meatballs into the sauce, cover and simmer gently 12 minutes, turning once carefully. Serve with bread for the sauce.","Adagia le polpette nel sugo, copri e cuoci dolcemente 12 minuti, girandole una volta con delicatezza. Servi con il pane per la scarpetta."),
])
r('salmon_fennel','Roast salmon with fennel, orange & couscous','Salmone al forno con finocchi, arancia e cous cous','D',35,'Mediterranean','','salmon 300|fennel 300|orange 1|couscous 120|olives 30|olive_oil 20|parsley 0.5',[
("Heat the oven to 200 °C. Slice the fennel thinly, toss with half the oil and salt on a tray and roast 15 minutes.","Scalda il forno a 200 °C. Affetta sottilmente i finocchi, condiscili con metà dell'olio e sale su una teglia e cuoci 15 minuti."),
("Push the fennel aside, add the salmon, season, scatter over the olives and orange zest and roast 10–12 minutes until the fish flakes.","Sposta i finocchi, aggiungi il salmone, condisci, spargi olive e scorza d'arancia e cuoci 10–12 minuti finché il pesce si sfalda."),
("Meanwhile pour {180 ml} boiling water over the couscous with a pinch of salt, cover 5 minutes, then fluff with a fork and the rest of the oil.","Intanto versa {180 ml} d'acqua bollente sul cous cous con un pizzico di sale, copri per 5 minuti, poi sgrana con una forchetta e il resto dell'olio."),
("Squeeze the orange juice over the tray, scatter with parsley and serve on the couscous.","Spremi il succo d'arancia sulla teglia, cospargi di prezzemolo e servi sul cous cous."),
])
r('cod_crumb','Herb-crumbed cod with peas & potatoes','Merluzzo gratinato alle erbe con piselli e patate','D',35,'Italian','','cod 300|breadcrumbs 30|parsley 0.5|lemon 0.5|potato 400|peas_frozen 200|olive_oil 20|garlic 1',[
("Heat the oven to 200 °C. Cut the potatoes into small cubes, toss with half the oil and salt and roast 25 minutes, turning once.","Scalda il forno a 200 °C. Taglia le patate a cubetti, condiscile con metà dell'olio e sale e cuoci 25 minuti, girandole una volta."),
("Mix the breadcrumbs with chopped parsley, grated garlic, lemon zest and the rest of the oil.","Mescola il pangrattato con prezzemolo tritato, aglio grattugiato, scorza di limone e il resto dell'olio."),
("After the potatoes have had 12 minutes, put the cod on the tray, press the crumbs on top and bake 12–13 minutes until golden and flaky.","Dopo 12 minuti di cottura delle patate, metti il merluzzo sulla teglia, premi sopra la panatura e cuoci 12–13 minuti finché è dorato e si sfalda."),
("Boil the peas 3 minutes, drain and season with a little oil. Serve with lemon wedges.","Lessa i piselli 3 minuti, scolali e condiscili con un filo d'olio. Servi con spicchi di limone."),
])
r('shawarma_bowl','Chicken shawarma bowl with couscous & yogurt','Bowl di pollo shawarma con cous cous e yogurt','LD',35,'Middle Eastern','C','chicken_thigh 350|cumin 2|paprika 2|cinnamon 0.5|garlic 2|lemon 1|yogurt 120|couscous 120|cucumber 0.5|cherry_tomato 150|red_onion 50|olive_oil 15',[
("Mix the cumin, paprika, cinnamon, 1 grated garlic clove, half the lemon juice, the oil and salt. Coat the chicken and leave 10 minutes (or overnight).","Mescola cumino, paprika, cannella, 1 spicchio d'aglio grattugiato, metà del succo di limone, l'olio e sale. Condisci il pollo e lascia riposare 10 minuti (o tutta la notte)."),
("Cook the chicken in a hot pan or under the grill for 5–6 minutes a side until charred and cooked through; rest 5 minutes and slice.","Cuoci il pollo in padella ben calda o al grill per 5–6 minuti per lato finché è abbrustolito e cotto; lascia riposare 5 minuti e affettalo."),
("Pour {180 ml} boiling water over the couscous, cover 5 minutes, then fluff. Dice the cucumber and tomatoes; slice the onion thinly.","Versa {180 ml} d'acqua bollente sul cous cous, copri 5 minuti, poi sgrana. Taglia a dadini cetriolo e pomodorini; affetta sottilmente la cipolla."),
("Stir the other garlic clove and a pinch of salt into the yogurt. Build bowls of couscous, salad and chicken with the sauce on top (pack the sauce separately).","Unisci l'altro spicchio d'aglio e un pizzico di sale allo yogurt. Componi le bowl con cous cous, insalata e pollo e la salsa sopra (se la porti al lavoro, tienila a parte)."),
])
r('pesto_traybake','Chicken, pesto & vegetable traybake','Teglia di pollo, pesto e verdure','D',40,'Italian','W','chicken_breast 300|zucchini 200|cherry_tomato 200|pepper_red 150|potato 300|pesto 40|olive_oil 10',[
("Heat the oven to 210 °C. Cut the potatoes into small chunks, toss with the oil and salt and roast 15 minutes.","Scalda il forno a 210 °C. Taglia le patate a pezzetti, condiscile con l'olio e sale e cuoci 15 minuti."),
("Cut the courgettes and pepper into chunks and the chicken into large bite-size pieces; toss with half the pesto.","Taglia zucchine e peperone a pezzi e il pollo a bocconi grandi; condisci con metà del pesto."),
("Add everything to the tray with the tomatoes and roast 18–20 minutes until the chicken is cooked and the veg are tinged brown.","Aggiungi tutto alla teglia con i pomodorini e cuoci 18–20 minuti finché il pollo è cotto e le verdure dorate."),
("Dot with the rest of the pesto and serve.","Completa con il resto del pesto e servi."),
])
r('teriyaki_tofu','Teriyaki-style tofu with rice & broccoli','Tofu in stile teriyaki con riso e broccoli','LD',30,'Japanese','W','tofu 300|soy_sauce 40|honey 20|ginger 10|garlic 1|basmati 150|broccoli 250|sesame_seeds 5|sesame_oil 5|flour 10',[
("Start the rice. Press the tofu between kitchen paper for 10 minutes, cut into cubes and toss in the flour with a pinch of salt.","Metti a cuocere il riso. Pressa il tofu tra fogli di carta da cucina per 10 minuti, taglialo a cubetti e passalo nella farina con un pizzico di sale."),
("Mix the soy sauce, honey, grated ginger and garlic with 3 tablespoons of water.","Mescola salsa di soia, miele, zenzero e aglio grattugiati con 3 cucchiai d'acqua."),
("Fry the tofu in the sesame oil (plus a little olive oil if needed) over medium-high heat, turning, for 8 minutes until crisp. Steam the broccoli for 4 minutes.","Rosola il tofu nell'olio di sesamo (più un po' d'olio d'oliva se serve) a fuoco medio-alto, girandolo, per 8 minuti finché è croccante. Cuoci i broccoli al vapore per 4 minuti."),
("Pour in the sauce and let it bubble 1–2 minutes until sticky. Serve over rice with the broccoli and sesame seeds.","Versa la salsa e lascia sobbollire 1–2 minuti finché è densa. Servi sul riso con i broccoli e i semi di sesamo."),
])
r('bibimbap','Bibimbap-style rice bowl with beef & vegetables','Bowl di riso stile bibimbap con manzo e verdure','LD',35,'Korean','','rice 150|beef_mince 200|spinach 150|carrot 100|mushroom 120|egg 2|soy_sauce 30|sesame_oil 10|garlic 1|chilli_flakes 1|honey 5',[
("Cook the rice. Cut the carrot into matchsticks and slice the mushrooms.","Cuoci il riso. Taglia la carota a fiammiferi e affetta i funghi."),
("In a hot pan with a little sesame oil cook the carrot 2 minutes, then the mushrooms 3 minutes, then wilt the spinach 1 minute — season each lightly and set aside.","In una padella calda con un po' d'olio di sesamo cuoci la carota 2 minuti, poi i funghi 3 minuti, poi fai appassire gli spinaci 1 minuto: sala leggermente ogni verdura e mettila da parte."),
("Brown the mince over high heat for 5 minutes, add the grated garlic, soy sauce and honey and cook 1 minute more. Fry the eggs.","Rosola il macinato a fuoco alto per 5 minuti, aggiungi aglio grattugiato, salsa di soia e miele e cuoci ancora 1 minuto. Friggi le uova."),
("Arrange rice, vegetables and beef in bowls, top with the egg, chilli flakes and the rest of the sesame oil; mix at the table.","Disponi riso, verdure e manzo nelle ciotole, completa con l'uovo, il peperoncino e il resto dell'olio di sesamo; mescola a tavola."),
])
r('yakisoba','Yakisoba-style noodles with pork & cabbage','Noodles stile yakisoba con maiale e cavolo','LD',25,'Japanese','','noodles 160|pork_loin 200|cabbage 0.25|carrot 80|onion 60|soy_sauce 30|honey 10|vinegar 5|olive_oil 10',[
("Cook the noodles as the packet says, drain and rinse briefly. Slice the pork into thin strips, shred the cabbage, cut the carrot into sticks and slice the onion.","Cuoci i noodles come da confezione, scolali e sciacquali brevemente. Taglia il maiale a strisce sottili, il cavolo a listarelle, la carota a bastoncini e affetta la cipolla."),
("Mix the soy sauce, honey, vinegar and 2 tablespoons of water.","Mescola salsa di soia, miele, aceto e 2 cucchiai d'acqua."),
("Stir-fry the pork in the oil over high heat for 3 minutes, then add the onion, carrot and cabbage and cook 4 minutes until just soft.","Salta il maiale nell'olio a fuoco alto per 3 minuti, poi aggiungi cipolla, carota e cavolo e cuoci 4 minuti finché sono appena morbidi."),
("Add the noodles and sauce and toss for 2 minutes until coated and hot.","Aggiungi noodles e salsa e salta per 2 minuti finché tutto è condito e caldo."),
])
r('keema_peas','Keema matar (spiced mince & peas) with rice','Keema matar (macinato speziato con piselli) e riso','LD',35,'Indian','W','beef_mince 300|peas_frozen 200|onion 100|chopped_tom 200|garlic 2|ginger 10|curry_powder 8|basmati 150|yogurt 60|olive_oil 10|coriander 0.5',[
("Start the rice. Cook the chopped onion in the oil for 7 minutes until golden.","Metti a cuocere il riso. Cuoci la cipolla tritata nell'olio per 7 minuti finché è dorata."),
("Add the grated garlic and ginger and the curry powder for 1 minute, then the mince; break it up and brown for 5 minutes.","Aggiungi aglio e zenzero grattugiati e il curry per 1 minuto, poi il macinato; sgranalo e rosolalo 5 minuti."),
("Add the tomatoes, salt and {100 ml} water and simmer 10 minutes. Stir in the peas and cook 4 minutes more.","Aggiungi il pomodoro, il sale e {100 ml} d'acqua e cuoci 10 minuti. Unisci i piselli e cuoci altri 4 minuti."),
("Serve over rice with a spoonful of yogurt and coriander.","Servi sul riso con un cucchiaio di yogurt e il coriandolo."),
])
r('harira','Harira (Moroccan lentil & chickpea soup)','Harira (zuppa marocchina di lenticchie e ceci)','LD',45,'Moroccan','W','red_lentils 100|chickpeas 240|chopped_tom 400|onion 100|celery 60|ginger 5|cinnamon 1|turmeric 1|coriander 0.5|parsley 0.5|lemon 0.5|olive_oil 10|bread 80',[
("Chop the onion and celery and soften them in the oil for 6 minutes.","Trita cipolla e sedano e falli appassire nell'olio per 6 minuti."),
("Add the grated ginger, cinnamon and turmeric for 1 minute, then the tomatoes, rinsed lentils, drained chickpeas and {1000 ml} water.","Aggiungi zenzero grattugiato, cannella e curcuma per 1 minuto, poi il pomodoro, le lenticchie sciacquate, i ceci scolati e {1000 ml} d'acqua."),
("Simmer 25–30 minutes, stirring now and then, until the lentils have broken down and the soup is thick. Season with salt and pepper.","Cuoci 25–30 minuti, mescolando ogni tanto, finché le lenticchie si sono disfatte e la zuppa è densa. Regola di sale e pepe."),
("Stir in the chopped herbs and lemon juice and serve with bread.","Unisci le erbe tritate e il succo di limone e servi con il pane."),
])
r('fasolakia','Fasolakia (Greek green beans in tomato) with feta','Fasolakia (fagiolini greci al pomodoro) con feta','LD',50,'Greek','W','green_beans 400|potato 250|chopped_tom 400|onion 100|garlic 2|olive_oil 30|feta 80|bread 80|mint 0.5',[
("Trim the beans; cut the potatoes into chunks; slice the onion and garlic.","Spunta i fagiolini; taglia le patate a pezzi; affetta cipolla e aglio."),
("Soften the onion in the oil in a wide pan for 6 minutes, add the garlic for 1 minute.","Fai appassire la cipolla nell'olio in una pentola larga per 6 minuti, aggiungi l'aglio per 1 minuto."),
("Add the beans, potatoes, tomatoes, salt and {200 ml} water. Cover and simmer gently 35 minutes, until the beans are very soft and the sauce is thick.","Aggiungi fagiolini, patate, pomodoro, sale e {200 ml} d'acqua. Copri e cuoci a fuoco dolce 35 minuti, finché i fagiolini sono molto teneri e il sugo è denso."),
("Serve warm with crumbled feta, torn mint and bread. Even better the next day.","Servi tiepido con la feta sbriciolata, la menta spezzettata e il pane. Ancora più buono il giorno dopo."),
])
r('spanakorizo','Spanakorizo (Greek spinach rice) with feta','Spanakorizo (riso greco agli spinaci) con feta','LD',35,'Greek','W','rice 150|spinach 400|onion 100|lemon 1|feta 80|olive_oil 20|mint 0.5|egg 2',[
("Soften the chopped onion in the oil for 5 minutes. Add the rice and stir 1 minute.","Fai appassire la cipolla tritata nell'olio per 5 minuti. Aggiungi il riso e mescola 1 minuto."),
("Add the spinach in handfuls, letting it wilt, then {400 ml} hot water and salt. Cover and cook on low for 15–18 minutes until the rice is tender.","Aggiungi gli spinaci a manciate lasciandoli appassire, poi {400 ml} d'acqua calda e sale. Copri e cuoci a fuoco basso per 15–18 minuti finché il riso è tenero."),
("Meanwhile boil the eggs for 8 minutes, then cool and halve them.","Intanto cuoci le uova per 8 minuti, poi raffreddale e tagliale a metà."),
("Stir in the lemon juice and chopped mint; serve with the feta and eggs.","Unisci il succo di limone e la menta tritata; servi con la feta e le uova."),
])
r('quesadillas','Black bean & cheese quesadillas with salad','Quesadillas di fagioli neri e formaggio con insalata','LD',25,'Mexican','','wraps 4|black_beans 240|mozzarella 125|corn 100|pepper_red 100|cumin 1|lettuce 0.5|avocado 1|lime 1',[
("Drain the beans and mash half of them with the cumin and a pinch of salt; mix in the whole beans, corn and finely diced pepper.","Scola i fagioli e schiacciane metà con il cumino e un pizzico di sale; unisci i fagioli interi, il mais e il peperone a dadini."),
("Spread over half of each wrap, scatter with grated or torn mozzarella and fold over.","Stendi il ripieno su metà di ogni piadina, aggiungi la mozzarella sfilacciata e chiudi a metà."),
("Cook in a dry pan over medium heat for 3 minutes a side, pressing down, until crisp and the cheese melts.","Cuoci in una padella asciutta a fuoco medio per 3 minuti per lato, premendo, finché sono croccanti e il formaggio è fuso."),
("Serve in wedges with the lettuce, sliced avocado and lime.","Servi a spicchi con la lattuga, l'avocado a fette e il lime."),
])
r('tortilla_soup','Chicken tortilla soup','Zuppa messicana di pollo e tortillas','LD',40,'Mexican','W','chicken_breast 250|black_beans 240|chopped_tom 400|corn 150|onion 100|garlic 2|cumin 2|paprika 2|lime 1|wraps 2|avocado 1|olive_oil 10',[
("Soften the chopped onion in the oil for 5 minutes, add the garlic, cumin and paprika for 1 minute.","Fai appassire la cipolla tritata nell'olio per 5 minuti, aggiungi aglio, cumino e paprika per 1 minuto."),
("Add the tomatoes, {700 ml} water, salt and the whole chicken breast. Simmer 15 minutes, then lift out the chicken and shred it with two forks.","Aggiungi il pomodoro, {700 ml} d'acqua, sale e il petto di pollo intero. Cuoci 15 minuti, poi togli il pollo e sfilaccialo con due forchette."),
("Return the chicken with the drained beans and corn and simmer 5 minutes. Meanwhile cut the wraps into strips and toast them in a dry pan or the oven until crisp.","Rimetti il pollo con i fagioli scolati e il mais e cuoci 5 minuti. Intanto taglia le piadine a strisce e tostale in padella asciutta o in forno finché sono croccanti."),
("Add lime juice to taste and serve topped with the crisp strips and diced avocado.","Aggiungi succo di lime a piacere e servi con le strisce croccanti e l'avocado a dadini."),
])
r('sheet_gnocchi','Sheet-pan gnocchi with sausage, peppers & broccoli','Gnocchi in teglia con salsiccia, peperoni e broccoli','D',35,'Italian','','gnocchi 500|sausage 200|pepper_red 200|red_onion 100|broccoli 200|olive_oil 15|oregano 1',[
("Heat the oven to 220 °C. Cut the pepper and onion into chunks and the broccoli into small florets.","Scalda il forno a 220 °C. Taglia peperone e cipolla a pezzi e i broccoli a cimette piccole."),
("Toss the uncooked gnocchi and vegetables with the oil, oregano, salt and pepper on a large tray in one layer.","Condisci gli gnocchi crudi e le verdure con olio, origano, sale e pepe su una teglia grande in un solo strato."),
("Squeeze the sausage out of its skin in small pieces over the top.","Distribuisci sopra la salsiccia, sbriciolata a pezzetti senza budello."),
("Roast 20–25 minutes, stirring halfway, until the gnocchi are golden and crisp at the edges.","Cuoci 20–25 minuti, mescolando a metà, finché gli gnocchi sono dorati e croccanti ai bordi."),
])
r('stuffed_sweet_potato','Stuffed sweet potatoes with black beans & yogurt','Patate dolci ripiene con fagioli neri e yogurt','LD',50,'Mexican','','sweet_potato 600|black_beans 240|corn 100|yogurt 100|lime 1|cumin 1|paprika 1|coriander 0.5|rocket 50|olive_oil 10',[
("Heat the oven to 200 °C. Prick the sweet potatoes and bake 40–45 minutes until soft (or microwave 8–10 minutes, turning once).","Scalda il forno a 200 °C. Buca le patate dolci e cuocile 40–45 minuti finché sono morbide (o al microonde 8–10 minuti, girandole una volta)."),
("Warm the drained beans and corn in the oil with the cumin, paprika and a pinch of salt for 4 minutes.","Scalda fagioli scolati e mais nell'olio con cumino, paprika e un pizzico di sale per 4 minuti."),
("Mix the yogurt with half the lime juice and a pinch of salt.","Mescola lo yogurt con metà del succo di lime e un pizzico di sale."),
("Split the potatoes, fill with the beans, top with yogurt and coriander and serve with rocket and lime.","Apri le patate, riempile con i fagioli, completa con yogurt e coriandolo e servi con rucola e lime."),
])
r('tahini_bowl','Tahini quinoa bowl with roast sweet potato & chickpeas','Bowl di quinoa con patata dolce, ceci e tahina','LD',40,'Mediterranean','C','quinoa 120|chickpeas 240|sweet_potato 300|kale 100|tahini 30|lemon 1|garlic 1|olive_oil 15|paprika 1',[
("Heat the oven to 210 °C. Cube the sweet potato, toss with the drained chickpeas, paprika, most of the oil and salt and roast 25 minutes.","Scalda il forno a 210 °C. Taglia a cubetti la patata dolce, condiscila con i ceci scolati, la paprika, quasi tutto l'olio e sale e cuoci 25 minuti."),
("Rinse the quinoa and simmer in {300 ml} salted water for 15 minutes; cover and rest 5 minutes.","Sciacqua la quinoa e cuocila in {300 ml} d'acqua salata per 15 minuti; copri e lascia riposare 5 minuti."),
("Strip the kale from its stalks, chop it and massage with the last of the oil and a pinch of salt until it softens.","Togli le coste al cavolo nero, tritalo e massaggialo con l'olio rimasto e un pizzico di sale finché si ammorbidisce."),
("Whisk the tahini with the lemon juice, grated garlic and enough water to make a pourable sauce. Build bowls and drizzle over.","Sbatti la tahina con il succo di limone, l'aglio grattugiato e acqua quanto basta per una salsa fluida. Componi le bowl e condisci."),
])
r('nicoise','Salade niçoise','Insalata nizzarda','L',30,'French','C','potato 300|green_beans 200|egg 2|tuna_tin 160|cherry_tomato 150|olives 40|lettuce 0.5|anchovies 10|olive_oil 20|vinegar 10',[
("Boil the potatoes in salted water for 15 minutes; add the beans for the last 4 minutes. Drain and cool.","Lessa le patate in acqua salata per 15 minuti; aggiungi i fagiolini negli ultimi 4. Scola e lascia raffreddare."),
("Boil the eggs for 8 minutes, cool and quarter.","Cuoci le uova per 8 minuti, raffreddale e tagliale in quattro."),
("Whisk the oil and vinegar with salt and pepper.","Sbatti olio e aceto con sale e pepe."),
("Arrange lettuce, sliced potatoes, beans, halved tomatoes, tuna, eggs, olives and anchovies; dress just before eating (pack the dressing separately).","Disponi lattuga, patate a fette, fagiolini, pomodorini a metà, tonno, uova, olive e acciughe; condisci appena prima di mangiare (porta il condimento a parte)."),
])
r('lasagne_verdure','Vegetable lasagne with ricotta','Lasagne alle verdure con ricotta','D',70,'Italian','W','lasagne_sheets 200|zucchini 300|spinach 200|ricotta 250|mozzarella 125|passata 400|parmesan 40|onion 60|olive_oil 15|basil 0.5',[
("Soften the chopped onion in half the oil, add the passata, basil and salt and simmer 10 minutes.","Fai appassire la cipolla tritata in metà dell'olio, aggiungi la passata, il basilico e il sale e cuoci 10 minuti."),
("Dice the courgettes and cook in the rest of the oil for 6 minutes; add the spinach until wilted. Mix the ricotta with half the parmesan, salt, pepper and 3 tablespoons of water.","Taglia le zucchine a dadini e cuocile nel resto dell'olio per 6 minuti; aggiungi gli spinaci finché appassiscono. Mescola la ricotta con metà del parmigiano, sale, pepe e 3 cucchiai d'acqua."),
("Heat the oven to 190 °C. In a small dish layer sauce, sheets, ricotta, vegetables and torn mozzarella; repeat, finishing with sauce and the rest of the parmesan.","Scalda il forno a 190 °C. In una pirofila piccola alterna sugo, sfoglia, ricotta, verdure e mozzarella; ripeti, finendo con sugo e il resto del parmigiano."),
("Cover with foil and bake 25 minutes, then uncover and bake 10 more until bubbling. Rest 10 minutes before cutting.","Copri con alluminio e cuoci 25 minuti, poi scopri e cuoci altri 10 minuti finché bolle. Lascia riposare 10 minuti prima di tagliare."),
])
r('peperonata_uova','Peperonata with eggs & bread','Peperonata con uova e pane','LD',45,'Italian','','pepper_red 500|onion 150|chopped_tom 200|egg 4|bread 100|olive_oil 25|basil 0.5|vinegar 5',[
("Slice the peppers and onion into strips.","Taglia peperoni e cipolla a listarelle."),
("Cook them in the oil in a wide covered pan over medium-low heat for 20 minutes, stirring now and then, until soft and sweet.","Cuocili nell'olio in una padella larga coperta a fuoco medio-basso per 20 minuti, mescolando ogni tanto, finché sono morbidi e dolci."),
("Add the tomatoes, vinegar and salt and cook uncovered 10 minutes until thick.","Aggiungi il pomodoro, l'aceto e il sale e cuoci scoperto 10 minuti finché si addensa."),
("Make 4 hollows, crack in the eggs, cover and cook 5–6 minutes until the whites set. Finish with basil and serve with bread.","Fai 4 incavi, rompici dentro le uova, copri e cuoci 5–6 minuti finché gli albumi sono rappresi. Completa con il basilico e servi con il pane."),
])
r('pasta_piselli','Pasta e piselli','Pasta e piselli','LD',30,'Italian','W','penne 160|peas_frozen 300|onion 80|pancetta 60|parmesan 30|veg_stock 1|olive_oil 10',[
("Dissolve the stock cube in {700 ml} hot water. Cook the chopped onion and diced pancetta in the oil for 5 minutes.","Sciogli il dado in {700 ml} d'acqua calda. Cuoci la cipolla tritata e la pancetta a dadini nell'olio per 5 minuti."),
("Add the peas and a ladle of stock and cook 5 minutes.","Aggiungi i piselli e un mestolo di brodo e cuoci 5 minuti."),
("Add the pasta and the rest of the stock and cook, stirring often, until the pasta is al dente and the liquid creamy — add hot water if it dries out.","Aggiungi la pasta e il resto del brodo e cuoci, mescolando spesso, finché la pasta è al dente e il liquido cremoso: aggiungi acqua calda se si asciuga troppo."),
("Off the heat stir in the parmesan and plenty of black pepper; rest 2 minutes.","Fuori dal fuoco unisci il parmigiano e abbondante pepe nero; lascia riposare 2 minuti."),
])
r('acqua_pazza','Sea bream in “acqua pazza”','Orata all\'acqua pazza','D',30,'Italian','','sea_bream 400|cherry_tomato 250|garlic 2|parsley 0.5|olives 30|capers 10|olive_oil 20|bread 100|chilli_flakes 0.5',[
("Season the fish inside and out with salt. Halve the tomatoes; slice the garlic.","Sala il pesce dentro e fuori. Taglia a metà i pomodorini; affetta l'aglio."),
("Warm the oil in a wide pan with a lid, add the garlic, chilli and tomatoes and cook 3 minutes until they start to burst.","Scalda l'olio in una padella larga con coperchio, aggiungi aglio, peperoncino e pomodorini e cuoci 3 minuti finché iniziano ad aprirsi."),
("Add the fish, olives, capers, parsley stalks and {150 ml} water. Cover and simmer gently 12–15 minutes until the flesh comes away from the bone.","Aggiungi il pesce, le olive, i capperi, i gambi di prezzemolo e {150 ml} d'acqua. Copri e cuoci dolcemente 12–15 minuti finché la polpa si stacca dalla lisca."),
("Scatter with chopped parsley and serve with bread to soak up the broth.","Cospargi di prezzemolo tritato e servi con il pane per il brodetto."),
])
r('cod_chickpeas','Spanish-style cod & chickpea stew','Spezzatino di merluzzo e ceci alla spagnola','D',30,'Spanish','','cod 300|chickpeas 240|spinach 150|chopped_tom 300|paprika 2|garlic 2|onion 80|olive_oil 20|bread 80',[
("Soften the chopped onion in the oil for 5 minutes, add the sliced garlic and paprika for 1 minute.","Fai appassire la cipolla tritata nell'olio per 5 minuti, aggiungi l'aglio affettato e la paprika per 1 minuto."),
("Add the tomatoes, drained chickpeas, {150 ml} water and salt and simmer 10 minutes.","Aggiungi il pomodoro, i ceci scolati, {150 ml} d'acqua e sale e cuoci 10 minuti."),
("Stir in the spinach, then nestle in the cod in chunks. Cover and cook 6–8 minutes until the fish is just opaque.","Unisci gli spinaci, poi adagia il merluzzo a pezzi. Copri e cuoci 6–8 minuti finché il pesce è appena opaco."),
("Serve in bowls with bread.","Servi nelle fondine con il pane."),
])
r('prawn_tacos','Prawn tacos with lime slaw','Tacos di gamberi con insalata di cavolo al lime','LD',25,'Mexican','','prawns 250|wraps 4|cabbage 0.2|lime 1|yogurt 80|paprika 1|cumin 1|avocado 1|olive_oil 10',[
("Thaw and dry the prawns; toss with the paprika, cumin and a pinch of salt.","Scongela e asciuga i gamberi; condiscili con paprika, cumino e un pizzico di sale."),
("Shred the cabbage finely and mix with half the lime juice and a pinch of salt. Stir the rest of the lime juice into the yogurt.","Taglia finemente il cavolo e mescolalo con metà del succo di lime e un pizzico di sale. Unisci il resto del succo di lime allo yogurt."),
("Fry the prawns in the oil over high heat for 2–3 minutes until pink. Warm the wraps in a dry pan.","Salta i gamberi nell'olio a fuoco alto per 2–3 minuti finché diventano rosa. Scalda le piadine in una padella asciutta."),
("Fill the wraps with slaw, prawns, sliced avocado and the lime yogurt.","Farcisci le piadine con il cavolo, i gamberi, l'avocado a fette e lo yogurt al lime."),
])
r('lentil_bolognese','Lentil bolognese','Bolognese di lenticchie','LD',45,'Italian','W','spaghetti 180|red_lentils 100|carrot 80|celery 60|onion 80|passata 500|garlic 1|olive_oil 15|parmesan 20|oregano 1',[
("Finely chop the onion, carrot and celery and soften in the oil for 8 minutes; add the garlic for 1 minute.","Trita finemente cipolla, carota e sedano e falli appassire nell'olio per 8 minuti; aggiungi l'aglio per 1 minuto."),
("Add the rinsed lentils, passata, oregano, {300 ml} water and salt.","Aggiungi le lenticchie sciacquate, la passata, l'origano, {300 ml} d'acqua e sale."),
("Simmer 25 minutes, stirring now and then and adding a splash of water if needed, until the lentils are soft and the sauce thick.","Cuoci 25 minuti, mescolando ogni tanto e aggiungendo un goccio d'acqua se serve, finché le lenticchie sono morbide e il sugo denso."),
("Cook the pasta, toss with the sauce and serve with parmesan.","Cuoci la pasta, condiscila con il sugo e servi con il parmigiano."),
])
r('miso_noodle_soup','Miso noodle soup with tofu & greens','Zuppa di noodles al miso con tofu e verdure','LD',20,'Japanese','','noodles 120|miso 40|tofu 200|spinach 100|mushroom 100|soy_sauce 10|ginger 5|sesame_oil 5|egg 2',[
("Bring {900 ml} water to a simmer with the sliced ginger and mushrooms and cook 5 minutes. Soft-boil the eggs for 6½ minutes in another pan.","Porta {900 ml} d'acqua a sobbollire con lo zenzero e i funghi affettati e cuoci 5 minuti. In un altro pentolino cuoci le uova per 6 minuti e mezzo."),
("Cook the noodles as the packet says and divide between bowls.","Cuoci i noodles come da confezione e dividili nelle ciotole."),
("Add the cubed tofu and spinach to the broth for 2 minutes, then turn off the heat. Whisk the miso with a ladle of broth and stir it back in (don't boil it again).","Aggiungi il tofu a cubetti e gli spinaci al brodo per 2 minuti, poi spegni il fuoco. Stempera il miso in un mestolo di brodo e rimettilo nella pentola (senza farlo più bollire)."),
("Season with soy sauce, pour over the noodles, add the halved eggs and a few drops of sesame oil.","Insaporisci con la salsa di soia, versa sui noodles, aggiungi le uova a metà e qualche goccia d'olio di sesamo."),
])
