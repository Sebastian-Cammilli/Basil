# (id, en, it, meals, minutes, cuisine, pack, ingredients, source, steps[(en,it)]) — quantities for 2. Steps written in our own words.
R = []
def r(*a): R.append(a)

r('turkish_eggs','Turkish eggs (çılbır)','Uova alla turca (çılbır)','BL',20,'Middle Eastern','',
  'egg 4|yogurt 250|garlic 1|butter 30|paprika 1|chilli_flakes 0.5|bread 120|salt 2',
  'Nigella Lawson, “At My Table” (2017)',[
("Take the yogurt out of the fridge. Grate the garlic into it with a pinch of salt and stir. Set the bowl over a pan of barely simmering water for a few minutes so it's just warm, not hot.","Togli lo yogurt dal frigo. Grattugiaci l'aglio, aggiungi un pizzico di sale e mescola. Metti la ciotola su un pentolino d'acqua appena sobbollente per qualche minuto, così è tiepido, non caldo."),
("Bring a wide pan of water to a gentle simmer. Crack each egg into a small sieve for a few seconds to drain the watery part of the white — it keeps the poached eggs neat.","Porta a leggero bollore un tegame largo d'acqua. Rompi ogni uovo in un colino per qualche secondo per far scolare la parte acquosa dell'albume: le uova in camicia restano più ordinate."),
("Slip the eggs into the water and poach for 3–4 minutes until the whites are set and the yolks still runny. Lift out with a slotted spoon onto kitchen paper.","Fai scivolare le uova nell'acqua e cuocile 3–4 minuti finché l'albume è rappreso e il tuorlo ancora morbido. Scolale con una schiumarola su carta da cucina."),
("Meanwhile melt the butter in a small pan until foaming and just starting to smell nutty, then stir in the paprika and chilli flakes off the heat.","Intanto sciogli il burro in un pentolino finché schiuma e inizia a profumare di nocciola, poi fuori dal fuoco aggiungi paprika e peperoncino."),
("Spread the warm yogurt on two plates, sit two eggs on each and spoon over the spiced butter. Serve with toasted bread for dipping.","Stendi lo yogurt tiepido su due piatti, adagia due uova su ciascuno e versa sopra il burro speziato. Servi con pane tostato da intingere."),
])
r('gyeran_bap','Gyeran bap (Korean egg rice)','Gyeran bap (riso coreano con uova)','BL',20,'Korean','',
  'rice 150|egg 4|butter 20|soy_sauce 20|sesame_oil 10|sesame_seeds 4',
  'Eric Kim, NYT Cooking (2021)',[
("Rinse the rice until the water runs almost clear, then cook it in {200 ml} water, covered on the lowest heat, for 15 minutes. Rest covered 5 minutes. (Short-grain rice is best; leftover rice warmed up works too.)","Sciacqua il riso finché l'acqua è quasi limpida, poi cuocilo in {200 ml} d'acqua, coperto, a fuoco minimo per 15 minuti. Lascia riposare coperto 5 minuti. (Il riso a chicco tondo è il migliore; va bene anche riso avanzato riscaldato.)"),
("Melt the butter in a non-stick pan over medium-high heat. Crack in the eggs and fry for 2–3 minutes until the edges are crisp and lacy but the yolks are still runny.","Sciogli il burro in una padella antiaderente a fuoco medio-alto. Rompi le uova e cuocile 2–3 minuti finché i bordi sono croccanti ma il tuorlo è ancora morbido."),
("Divide the hot rice between two bowls and slide two eggs on top of each.","Dividi il riso caldo in due ciotole e adagia due uova su ciascuna."),
("Drizzle with soy sauce and sesame oil, scatter the sesame seeds, then break the yolks and mix everything together as you eat.","Condisci con salsa di soia e olio di sesamo, cospargi i semi di sesamo, poi rompi i tuorli e mescola tutto mentre mangi."),
])
r('kuku_sabzi','Kuku sabzi (Persian herb frittata)','Kuku sabzi (frittata persiana alle erbe)','BLD',40,'Middle Eastern','CW',
  'egg 5|parsley 1|coriander 1|chard 200|spinach 150|walnuts 30|olive_oil 30|yogurt 150|salt 3',
  'Samin Nosrat, NYT and “Salt, Fat, Acid, Heat” (2017)',[
("Wash and dry the herbs and greens very well — wet leaves make the kuku soggy. Chop the parsley and coriander (thin stalks included), the chard and the spinach finely. You want a huge mound of green.","Lava e asciuga benissimo erbe e verdure: le foglie bagnate rendono il kuku molle. Trita finemente prezzemolo e coriandolo (con i gambi sottili), bietole e spinaci. Deve venire una montagna di verde."),
("Wilt the chard and spinach in a third of the oil for 4–5 minutes until any liquid evaporates. Let cool a little.","Fai appassire bietole e spinaci con un terzo dell'olio per 4–5 minuti finché il liquido evapora. Lascia intiepidire."),
("Beat the eggs with the salt, then stir in the greens, herbs and roughly chopped walnuts. It should look like a thick green batter with just enough egg to bind it.","Sbatti le uova con il sale, poi unisci verdure, erbe e noci tritate grossolanamente. Deve sembrare una pastella verde densa, con appena l'uovo che basta a legarla."),
("Heat the remaining oil in a 22–24 cm non-stick pan over medium heat, pour in the mixture and smooth it. Cover and cook on low for 12–15 minutes until the edges are set and the base is deep golden.","Scalda l'olio rimasto in una padella antiaderente da 22–24 cm a fuoco medio, versa il composto e livellalo. Copri e cuoci a fuoco basso per 12–15 minuti finché i bordi sono rappresi e il fondo ben dorato."),
("Flip onto a plate and slide it back in for 5 minutes (or finish under the grill). Serve warm or at room temperature with the yogurt.","Capovolgila su un piatto e rimettila in padella per 5 minuti (o finiscila sotto il grill). Servi tiepida o a temperatura ambiente con lo yogurt."),
])
r('green_shakshuka','Green shakshuka','Shakshuka verde','BLD',35,'Middle Eastern','',
  'chard 300|spinach 150|leek 200|garlic 2|cumin 2|egg 4|feta 60|parsley 0.5|olive_oil 25|bread 150|salt 2',
  'Yotam Ottolenghi (green herb shakshuka)',[
("Slice the leek; separate the chard stalks from the leaves and chop both; roughly chop the spinach and parsley; slice the garlic.","Affetta il porro; separa le coste delle bietole dalle foglie e tritale entrambe; trita grossolanamente spinaci e prezzemolo; affetta l'aglio."),
("Warm the oil in a wide pan with a lid over medium heat. Cook the leek and chard stalks with the salt for 8 minutes until soft, then add the garlic and cumin for 1 minute.","Scalda l'olio in una padella larga con coperchio a fuoco medio. Cuoci porro e coste con il sale per 8 minuti finché sono morbidi, poi aggiungi aglio e cumino per 1 minuto."),
("Add the chard leaves, spinach and most of the parsley with 3 tablespoons of water. Cook, stirring, for 8–10 minutes until everything is dark green and soft.","Aggiungi foglie di bietola, spinaci e quasi tutto il prezzemolo con 3 cucchiai d'acqua. Cuoci mescolando per 8–10 minuti finché tutto è verde scuro e morbido."),
("Make four hollows, crack an egg into each, season, cover and cook on low for 6–8 minutes until the whites are set.","Fai quattro incavi, rompi un uovo in ciascuno, sala, copri e cuoci a fuoco basso per 6–8 minuti finché l'albume è rappreso."),
("Crumble over the feta and remaining parsley and serve straight from the pan with bread.","Sbriciola sopra la feta e il prezzemolo rimasto e servi direttamente nella padella con il pane."),
])
r('chickpea_stew','“The Stew”: spiced chickpeas with coconut & turmeric','“The Stew”: ceci speziati con cocco e curcuma','LD',50,'Indian','W',
  'chickpeas 480|coconut_milk 400|onion 100|garlic 3|ginger 15|turmeric 3|chilli_flakes 1|veg_stock 1|kale 150|mint 0.3|yogurt 80|olive_oil 40|salt 3',
  'Alison Roman, NYT Cooking (2018)',[
("Chop the onion, garlic and ginger. Drain the chickpeas and pat them dry. Dissolve the stock cube in {400 ml} hot water. Strip and shred the cavolo nero.","Trita cipolla, aglio e zenzero. Scola i ceci e asciugali. Sciogli il dado in {400 ml} di acqua calda. Stacca le foglie di cavolo nero e tagliale a strisce."),
("Heat the oil in a heavy pot over medium heat. Cook the onion, garlic and ginger with the salt for 5 minutes until translucent, then stir in the turmeric and chilli for 1 minute.","Scalda l'olio in una pentola dal fondo spesso a fuoco medio. Cuoci cipolla, aglio e zenzero con il sale per 5 minuti finché sono trasparenti, poi unisci curcuma e peperoncino per 1 minuto."),
("Add the chickpeas and fry for 8–10 minutes, stirring now and then, until they start to crisp. Crush about a third of them with the back of a spoon — this is what makes the stew thick.","Aggiungi i ceci e rosolali 8–10 minuti, mescolando ogni tanto, finché iniziano a diventare croccanti. Schiacciane circa un terzo con il dorso di un cucchiaio: è questo che rende lo stufato denso."),
("Pour in the coconut milk and stock, bring to a simmer and cook 25–30 minutes, stirring, until thick and creamy. Season to taste.","Versa latte di cocco e brodo, porta a bollore leggero e cuoci 25–30 minuti, mescolando, finché è denso e cremoso. Regola di sale."),
("Stir in the cavolo nero for the last 4 minutes until wilted. Serve topped with yogurt and torn mint leaves.","Unisci il cavolo nero negli ultimi 4 minuti finché appassisce. Servi con yogurt e foglie di menta spezzettate."),
])
r('crispy_gnocchi','Crispy gnocchi with burst tomatoes & mozzarella','Gnocchi croccanti con pomodorini scoppiati e mozzarella','LD',25,'Italian','',
  'gnocchi 500|cherry_tomato 300|mozzarella 125|butter 30|garlic 2|chilli_flakes 0.5|basil 0.3|olive_oil 15|salt 2',
  'Ali Slagle, NYT Cooking',[
("Heat the grill. Break apart any gnocchi stuck together (no need to boil them). Slice the garlic; tear the mozzarella and pat it dry.","Accendi il grill del forno. Separa gli gnocchi attaccati (non serve lessarli). Affetta l'aglio; spezzetta la mozzarella e asciugala."),
("Heat the oil in a large ovenproof frying pan over medium-high heat. Add the gnocchi in one layer, cover and cook 2–3 minutes until golden underneath, then toss and cook uncovered 3–4 minutes more until crisp. Tip onto a plate.","Scalda l'olio in una padella larga adatta al forno a fuoco medio-alto. Aggiungi gli gnocchi in un solo strato, copri e cuoci 2–3 minuti finché sono dorati sotto, poi mescola e cuoci scoperti altri 3–4 minuti finché sono croccanti. Mettili su un piatto."),
("In the same pan, melt the butter until it smells nutty, add garlic and chilli for 30 seconds, then the tomatoes with the salt and 3 tablespoons of water.","Nella stessa padella sciogli il burro finché profuma di nocciola, aggiungi aglio e peperoncino per 30 secondi, poi i pomodorini con il sale e 3 cucchiai d'acqua."),
("Cook 4–6 minutes, shaking the pan and squashing the tomatoes as they burst, until saucy.","Cuoci 4–6 minuti, scuotendo la padella e schiacciando i pomodorini quando scoppiano, finché diventano un sugo."),
("Stir the gnocchi back in with half the basil, dot with mozzarella and grill for 2–4 minutes until the cheese melts and browns in spots. Finish with the remaining basil.","Rimetti gli gnocchi con metà del basilico, distribuisci la mozzarella e passa sotto il grill per 2–4 minuti finché il formaggio fonde e si colora. Completa con il basilico rimasto."),
])
r('yogurt_pea_pasta','Pasta with yogurt, peas & chilli','Pasta con yogurt, piselli e peperoncino','LD',20,'Middle Eastern','CW',
  'orecchiette 200|yogurt 200|peas_frozen 200|garlic 1|pine_nuts 25|chilli_flakes 1|basil 0.3|feta 80|olive_oil 50|salt 10',
  'Yotam Ottolenghi & Sami Tamimi, “Jerusalem” (2012)',[
("Thaw a third of the peas in hot water for a minute and drain. Blend them with the yogurt, the garlic and half the oil into a pale-green sauce; pour into a large bowl. (Shell-shaped pasta like conchiglie is the original — orecchiette work just as well.)","Scongela un terzo dei piselli in acqua calda per un minuto e scolali. Frullali con lo yogurt, l'aglio e metà dell'olio fino a ottenere una salsa verde chiaro; versala in una ciotola capiente. (In origine si usano le conchiglie; le orecchiette vanno benissimo.)"),
("Cook the pasta in salted boiling water, adding the remaining peas for the last 2 minutes.","Cuoci la pasta in acqua bollente salata, aggiungendo i piselli rimasti negli ultimi 2 minuti."),
("Meanwhile warm the rest of the oil in a small pan and fry the pine nuts with the chilli flakes for 3–4 minutes until golden. Watch them — they burn fast.","Intanto scalda l'olio rimasto in un padellino e tosta i pinoli con il peperoncino per 3–4 minuti finché sono dorati. Tienili d'occhio: bruciano in fretta."),
("Drain the pasta and peas well and add them to the yogurt a little at a time, stirring, so the warm pasta doesn't split the sauce.","Scola bene pasta e piselli e aggiungili allo yogurt poco alla volta, mescolando, perché la pasta calda non faccia separare la salsa."),
("Fold in torn basil and crumbled feta, then spoon the chilli pine nuts and their oil over the top. Also good cold as a pasta salad.","Unisci basilico spezzettato e feta sbriciolata, poi versa sopra i pinoli al peperoncino con il loro olio. Buona anche fredda come insalata di pasta."),
])
r('baked_feta_pasta','Baked feta pasta','Pasta con feta al forno','LD',40,'Mediterranean','CW',
  'penne 200|cherry_tomato 500|feta 200|garlic 2|olive_oil 40|basil 0.3|chilli_flakes 0.5|salt 8',
  'Food Network Kitchen (Amanda Neal), after the 2021 viral recipe by Tiiu Piret',[
("Heat the oven to 200°C. Put the tomatoes and lightly crushed garlic in a baking dish, toss with most of the oil, the chilli and a pinch of salt.","Scalda il forno a 200°C. Metti pomodorini e aglio leggermente schiacciato in una pirofila e condisci con quasi tutto l'olio, il peperoncino e un pizzico di sale."),
("Nestle the block of feta in the middle, drizzle it with the remaining oil and bake 30–35 minutes until the tomatoes have burst and the feta is soft and golden at the edges.","Adagia il panetto di feta al centro, irroralo con l'olio rimasto e inforna 30–35 minuti finché i pomodorini sono scoppiati e la feta è morbida e dorata ai bordi."),
("Meanwhile cook the pasta in salted water until al dente; keep a mug of pasta water.","Intanto cuoci la pasta in acqua salata al dente; tieni una tazza d'acqua di cottura."),
("Mash the feta and tomatoes together in the dish into a creamy sauce, loosening with a splash of pasta water.","Schiaccia feta e pomodorini nella pirofila fino a ottenere una salsa cremosa, allungando con un po' d'acqua di cottura."),
("Stir in the pasta and torn basil until coated. Leftovers are good cold for lunch.","Unisci la pasta e il basilico spezzettato e mescola finché è ben condita. Gli avanzi sono buoni freddi a pranzo."),
])
r('tomato_egg','Chinese tomato & egg stir-fry with rice','Uova e pomodori saltati alla cinese con riso','LD',20,'Chinese','',
  'tomato 400|egg 4|sesame_oil 5|soy_sauce 10|honey 5|onion 40|basmati 150|olive_oil 20|salt 2',
  'The Woks of Life (Sarah Leung)',[
("Cook the rice in boiling salted water for 10–12 minutes and drain.","Cuoci il riso in acqua bollente salata per 10–12 minuti e scolalo."),
("Cut the tomatoes into small wedges and finely chop the onion. Beat the eggs with half the salt and the sesame oil.","Taglia i pomodori a spicchi piccoli e trita finemente la cipolla. Sbatti le uova con metà del sale e l'olio di sesamo."),
("Heat half the oil in a wok over medium-high heat. Pour in the eggs and scramble gently for about 1 minute until just set but still soft; tip them out.","Scalda metà dell'olio in un wok a fuoco medio-alto. Versa le uova e strapazzale delicatamente per circa 1 minuto finché sono appena rapprese ma ancora morbide; toglile."),
("Add the rest of the oil, the onion and the tomatoes with the honey, soy and remaining salt. Cover and cook 1–2 minutes until the tomatoes soften, then stir-fry until saucy.","Aggiungi l'olio rimasto, la cipolla e i pomodori con miele, soia e il sale rimasto. Copri e cuoci 1–2 minuti finché i pomodori si ammorbidiscono, poi salta finché fanno sugo."),
("Fold the eggs back in, heat for 30 seconds and serve over the rice.","Rimetti le uova, scalda 30 secondi e servi sul riso."),
])
r('smashed_cucumber_bowl','Smashed cucumber bowl with crispy tofu','Bowl di cetrioli schiacciati e tofu croccante','L',30,'Chinese','C',
  'cucumber 2|tofu 300|soy_sauce 25|vinegar 10|garlic 1|sesame_oil 10|sesame_seeds 4|chilli_flakes 0.5|basmati 150|honey 5|olive_oil 15|salt 2',
  'Smashed cucumbers (pai huang gua) after America’s Test Kitchen',[
("Cook the rice in boiling salted water for 10–12 minutes, drain and let it cool a little.","Cuoci il riso in acqua bollente salata per 10–12 minuti, scolalo e lascialo intiepidire."),
("Lay the cucumbers on a board and press them with the flat of a large knife or hit them with a rolling pin until they crack. Tear into bite-size chunks, toss with the salt and leave 15 minutes to draw out water. Drain.","Appoggia i cetrioli su un tagliere e schiacciali con il lato piatto di un coltello grande o battili con un mattarello finché si spaccano. Spezzali a bocconi, mescolali con il sale e lasciali 15 minuti perché perdano acqua. Scolali."),
("Meanwhile press the tofu dry, cut into cubes and fry in the oil over medium-high heat for 8 minutes until crisp on several sides.","Intanto asciuga il tofu pressandolo, taglialo a cubetti e rosolalo nell'olio a fuoco medio-alto per 8 minuti finché è croccante su più lati."),
("Mix the soy sauce, vinegar (balsamic stands in for Chinese black vinegar), grated garlic, sesame oil, honey and chilli. Toss half with the cucumbers and the rest with the tofu.","Mescola soia, aceto (il balsamico sostituisce l'aceto nero cinese), aglio grattugiato, olio di sesamo, miele e peperoncino. Condisci i cetrioli con metà e il tofu con il resto."),
("Pack rice, cucumbers and tofu into bowls and scatter with sesame seeds.","Componi le bowl con riso, cetrioli e tofu e cospargi di semi di sesamo."),
])
r('nasu_dengaku','Miso-glazed aubergine with rice','Melanzane glassate al miso con riso','D',35,'Japanese','',
  'aubergine 500|miso 50|honey 15|sesame_seeds 4|olive_oil 25|basmati 150|sesame_oil 5',
  'Just One Cookbook (Namiko Chen), nasu dengaku',[
("Cook the rice in boiling salted water for 10–12 minutes and drain.","Cuoci il riso in acqua bollente salata per 10–12 minuti e scolalo."),
("Halve the aubergines lengthways and score the flesh in a deep criss-cross pattern without cutting the skin.","Taglia le melanzane a metà per il lungo e incidi la polpa a rombi in profondità senza tagliare la buccia."),
("Brush the cut sides with the oil and cook cut-side down in a covered pan over medium heat for 8 minutes, then turn and cook 6–8 minutes more until completely soft.","Spennella la polpa con l'olio e cuoci con il lato tagliato verso il basso in una padella coperta a fuoco medio per 8 minuti, poi gira e cuoci altri 6–8 minuti finché sono completamente morbide."),
("Mix the miso, honey, sesame oil and 1 tablespoon of water into a smooth glaze. (The original uses mirin and sake; honey and water are a simple swap.)","Mescola miso, miele, olio di sesamo e 1 cucchiaio d'acqua fino a ottenere una glassa liscia. (L'originale usa mirin e sake; miele e acqua sono una sostituzione semplice.)"),
("Spread the glaze over the cut sides and grill for 2–3 minutes until bubbling and caramelised — watch closely, it burns quickly. Sprinkle with sesame seeds and serve with the rice.","Spalma la glassa sulla polpa e passa sotto il grill per 2–3 minuti finché bolle e caramella: controlla, brucia in fretta. Cospargi di semi di sesamo e servi con il riso."),
])
r('okonomiyaki','Okonomiyaki (Japanese cabbage pancakes)','Okonomiyaki (frittelle giapponesi di cavolo)','LD',35,'Japanese','',
  'cabbage 0.5|flour 100|egg 3|veg_stock 0.5|pancetta 60|olive_oil 15|passata 30|soy_sauce 15|honey 10|yogurt 40',
  'Just One Cookbook (Namiko Chen)',[
("Dissolve the half stock cube in {120 ml} warm water (a stand-in for dashi). Shred the cabbage very finely and chop it into short pieces.","Sciogli il mezzo dado in {120 ml} di acqua tiepida (sostituisce il dashi). Taglia il cavolo a striscioline sottilissime e poi a pezzetti corti."),
("Whisk the flour with the stock into a smooth batter, then beat in the eggs. Fold in the cabbage so every shred is coated.","Sbatti la farina con il brodo fino a ottenere una pastella liscia, poi incorpora le uova. Unisci il cavolo perché ogni filo sia ben ricoperto."),
("Heat the oil in a non-stick pan over medium heat. Spoon in half the mixture as a thick round pancake and lay half the pancetta on top. Cover and cook 5 minutes until golden underneath.","Scalda l'olio in una padella antiaderente a fuoco medio. Versa metà del composto formando una frittella spessa e rotonda e adagia sopra metà della pancetta. Copri e cuoci 5 minuti finché è dorata sotto."),
("Flip with a wide spatula and cook 4–5 minutes more, pressing gently once, until cooked through. Repeat with the rest.","Gira con una spatola larga e cuoci altri 4–5 minuti, premendo leggermente una volta, finché è cotta all'interno. Ripeti con il resto."),
("Make a quick sauce by mixing the passata, soy and honey. Brush it over the pancakes and drizzle with yogurt (in place of Japanese mayo).","Prepara una salsa veloce mescolando passata, soia e miele. Spennellala sulle frittelle e completa con un filo di yogurt (al posto della maionese giapponese)."),
])
r('three_cup_chicken','Three-cup chicken (san bei ji)','Pollo tre tazze (san bei ji)','D',35,'Chinese','W',
  'chicken_thigh 450|sesame_oil 25|soy_sauce 40|garlic 6|ginger 20|chilli_flakes 0.5|honey 10|basil 0.3|basmati 150',
  'The Woks of Life (Sarah Leung)',[
("Start the rice in boiling salted water (10–12 minutes). Cut the chicken into large bite-size pieces. Peel the garlic cloves and leave them whole; slice the ginger into thin coins.","Metti a cuocere il riso in acqua bollente salata (10–12 minuti). Taglia il pollo a bocconi grandi. Sbuccia gli spicchi d'aglio lasciandoli interi; affetta lo zenzero a rondelle sottili."),
("Warm the sesame oil in a wok over medium heat with the garlic, ginger and chilli for 2–3 minutes until fragrant and the garlic is lightly golden.","Scalda l'olio di sesamo nel wok a fuoco medio con aglio, zenzero e peperoncino per 2–3 minuti finché profumano e l'aglio è appena dorato."),
("Turn up the heat, add the chicken in one layer and sear until golden on both sides, about 5 minutes.","Alza la fiamma, aggiungi il pollo in un solo strato e rosolalo su entrambi i lati, circa 5 minuti."),
("Add the soy sauce, honey and {60 ml} water (the original also uses Shaoxing rice wine — add a splash if you have it). Simmer, stirring, for 10–12 minutes until the sauce reduces to a sticky glaze.","Aggiungi salsa di soia, miele e {60 ml} d'acqua (l'originale usa anche vino di riso Shaoxing: aggiungine un goccio se ce l'hai). Cuoci mescolando per 10–12 minuti finché il sugo si riduce a una glassa."),
("Toss in the basil leaves (Thai basil if you can find it) until just wilted and serve with the rice.","Aggiungi le foglie di basilico (thai se lo trovi) finché appassiscono e servi con il riso."),
])
r('egg_curry','Egg curry with caramelised onions','Curry di uova con cipolle caramellate','D',40,'Indian','W',
  'egg 4|onion 250|coconut_milk 200|chopped_tom 200|garlic 2|ginger 10|turmeric 1|curry_powder 4|chilli_flakes 0.5|basmati 150|olive_oil 25|salt 3',
  'Meera Sodha, “Made in India” (2014)',[
("Boil the eggs for 8 minutes, cool them in cold water and peel. Thinly slice the onions; grate the garlic and ginger.","Cuoci le uova 8 minuti, raffreddale in acqua fredda e sgusciale. Affetta sottilmente le cipolle; grattugia aglio e zenzero."),
("Heat the oil in a wide pan over medium heat and cook the onions with a pinch of salt for 15–20 minutes, stirring often, until soft, sticky and deep golden. This is where the flavour comes from — don't rush it.","Scalda l'olio in una padella larga a fuoco medio e cuoci le cipolle con un pizzico di sale per 15–20 minuti, mescolando spesso, finché sono morbide, appiccicose e ben dorate. Il sapore viene da qui: non avere fretta."),
("Add the garlic, ginger, turmeric, curry powder and chilli and stir for 1 minute, then the tomatoes. Cook 8 minutes until thick. Start the rice now (10–12 minutes).","Aggiungi aglio, zenzero, curcuma, curry e peperoncino e mescola per 1 minuto, poi il pomodoro. Cuoci 8 minuti finché si addensa. Metti ora a cuocere il riso (10–12 minuti)."),
("Pour in the coconut milk and the remaining salt and simmer 5 minutes.","Versa il latte di cocco e il sale rimasto e cuoci 5 minuti."),
("Halve the eggs, nestle them yolk-side up in the sauce and warm through for 3 minutes. Serve with the rice.","Taglia le uova a metà, adagiale nel sugo con il tuorlo verso l'alto e scalda per 3 minuti. Servi con il riso."),
])
r('sabich','Sabich (aubergine & egg pittas with tahini)','Sabich (pita con melanzane, uova e tahina)','L',35,'Middle Eastern','',
  'aubergine 300|egg 3|tahini 50|lemon 1|garlic 1|wraps 4|tomato 200|cucumber 1|parsley 0.3|olive_oil 40|salt 3',
  'Yotam Ottolenghi, The Guardian',[
("Slice the aubergine into 1 cm rounds, brush both sides with most of the oil, season and roast at 220°C for 20–25 minutes, turning once, until soft and browned (the classic version fries them).","Taglia la melanzana a rondelle di 1 cm, spennellale d'olio su entrambi i lati, sala e cuoci in forno a 220°C per 20–25 minuti, girandole una volta, finché sono morbide e dorate (la versione classica le frigge)."),
("Boil the eggs for 9 minutes, cool in cold water, peel and slice.","Cuoci le uova 9 minuti, raffreddale in acqua fredda, sgusciale e affettale."),
("Whisk the tahini with half the lemon juice, the grated garlic, a pinch of salt and 3–4 tablespoons of cold water until smooth and pourable. It thickens before it loosens — keep whisking.","Sbatti la tahina con metà del succo di limone, l'aglio grattugiato, un pizzico di sale e 3–4 cucchiai d'acqua fredda finché è liscia e fluida. Prima si addensa e poi si scioglie: continua a mescolare."),
("Dice the tomato and cucumber and mix with chopped parsley, the remaining lemon juice and oil into a quick salad.","Taglia a dadini pomodoro e cetriolo e mescolali con prezzemolo tritato, il resto del succo di limone e l'olio per un'insalatina veloce."),
("Warm the pittas or wraps, spread with tahini, then layer aubergine, egg and salad, finishing with more tahini.","Scalda le pite o le piadine, spalma la tahina, poi aggiungi melanzane, uova e insalata, finendo con altra tahina."),
])
r('gigantes','Gigantes plaki (Greek baked beans)','Gigantes plaki (fagioli al forno alla greca)','LD',50,'Greek','CW',
  'cannellini 480|onion 100|garlic 2|chopped_tom 400|honey 10|parsley 0.3|olive_oil 40|feta 80|bread 100|salt 3',
  'Diane Kochilas (baked gigantes)',[
("Heat the oven to 190°C. Drain and rinse the beans (traditional giant beans are hard to find in Italy — large cannellini or butter beans work).","Scalda il forno a 190°C. Scola e sciacqua i fagioli (i fagioli giganti greci sono difficili da trovare in Italia: vanno bene cannellini grossi o fagioli bianchi di Spagna)."),
("Warm half the oil in an ovenproof pan and cook the chopped onion for 6 minutes until soft, then add the garlic for 1 minute.","Scalda metà dell'olio in un tegame adatto al forno e cuoci la cipolla tritata 6 minuti finché è morbida, poi aggiungi l'aglio per 1 minuto."),
("Add the tomatoes, honey, salt and {100 ml} water and simmer 5 minutes. Stir in the beans and most of the chopped parsley (dill is the Greek choice if you have it).","Aggiungi pomodoro, miele, sale e {100 ml} d'acqua e cuoci 5 minuti. Unisci i fagioli e quasi tutto il prezzemolo tritato (in Grecia si usa l'aneto, se ce l'hai)."),
("Drizzle with the rest of the oil and bake uncovered 30 minutes until the sauce is thick and the top is lightly caramelised.","Irrora con l'olio rimasto e inforna scoperto per 30 minuti finché il sugo è denso e la superficie leggermente caramellata."),
("Crumble the feta on top, scatter the remaining parsley and serve with bread. Just as good at room temperature.","Sbriciola sopra la feta, aggiungi il prezzemolo rimasto e servi con pane. Ottimi anche a temperatura ambiente."),
])
r('peanut_stew','West African-style peanut stew with chicken','Stufato di arachidi stile Africa occidentale con pollo','D',50,'West African','W',
  'chicken_thigh 400|peanut_butter 60|chopped_tom 300|onion 100|aubergine 200|garlic 2|ginger 10|chilli_flakes 1|veg_stock 1|basmati 150|olive_oil 15|salt 3',
  'Jessica B. Harris, Saveur (West African-style peanut stew)',[
("Dissolve the stock cube in {400 ml} hot water. Cut the chicken into chunks; dice the aubergine; chop the onion; grate the garlic and ginger.","Sciogli il dado in {400 ml} di acqua calda. Taglia il pollo a pezzi; la melanzana a cubetti; trita la cipolla; grattugia aglio e zenzero."),
("Brown the chicken in the oil in a heavy pot over medium-high heat for 6 minutes; set aside.","Rosola il pollo nell'olio in una pentola dal fondo spesso a fuoco medio-alto per 6 minuti; mettilo da parte."),
("Cook the onion for 5 minutes, add garlic, ginger and chilli for 1 minute, then the aubergine and tomatoes. Cook 5 minutes.","Cuoci la cipolla 5 minuti, aggiungi aglio, zenzero e peperoncino per 1 minuto, poi melanzana e pomodoro. Cuoci 5 minuti."),
("Whisk the peanut butter into the hot stock until smooth, pour it into the pot, return the chicken and simmer partly covered for 25 minutes, stirring now and then so it doesn't catch, until rich and thick.","Sbatti il burro di arachidi nel brodo caldo finché è liscio, versalo in pentola, rimetti il pollo e cuoci semicoperto per 25 minuti, mescolando ogni tanto perché non si attacchi, finché è denso e saporito."),
("Meanwhile cook the rice. Taste the stew for salt and heat and serve over the rice.","Intanto cuoci il riso. Regola lo stufato di sale e piccante e servilo sul riso."),
])
r('cavolo_nero_pasta','Pasta with cavolo nero & olive oil sauce','Pasta con salsa di cavolo nero e olio','LD',25,'Italian','W',
  'penne 200|kale 400|garlic 2|olive_oil 60|parmesan 30|salt 10',
  'Rose Gray & Ruth Rogers, “The River Cafe Cook Book” (1995)',[
("Bring a large pot of salted water to the boil. Strip the cavolo nero leaves from the tough stalks.","Porta a bollore una pentola capiente d'acqua salata. Stacca le foglie di cavolo nero dalle coste dure."),
("Boil the leaves with the peeled garlic cloves for 4–5 minutes until tender and bright. Lift them out with tongs, keeping the water for the pasta.","Lessa le foglie con gli spicchi d'aglio sbucciati per 4–5 minuti finché sono tenere e brillanti. Scolale con una pinza, tenendo l'acqua per la pasta."),
("Blend the cavolo nero and garlic with a splash of the cooking water, then pour in the olive oil while blending to make a thick, glossy dark-green sauce. Season with salt.","Frulla cavolo nero e aglio con un po' d'acqua di cottura, poi versa l'olio a filo continuando a frullare fino a ottenere una salsa verde scuro densa e lucida. Regola di sale."),
("Cook the pasta in the same water until al dente.","Cuoci la pasta nella stessa acqua al dente."),
("Toss the drained pasta with the sauce and serve with grated parmesan and an extra drizzle of your best olive oil (new-season oil is the point of this dish).","Condisci la pasta scolata con la salsa e servi con parmigiano grattugiato e un filo del tuo olio migliore (l'olio nuovo è il senso di questo piatto)."),
])
r('whole_cauliflower','Whole roasted cauliflower with tahini','Cavolfiore intero arrosto con tahina','D',70,'Middle Eastern','',
  'cauliflower 1|butter 20|olive_oil 25|tahini 40|lemon 1|garlic 1|parsley 0.3|couscous 120|salt 4',
  'Yotam Ottolenghi, “Simple” (2018)',[
("Heat the oven to 220°C. Trim the cauliflower base so it stands upright, keeping some of the small leaves.","Scalda il forno a 220°C. Pareggia la base del cavolfiore perché stia dritto, lasciando qualche fogliolina."),
("Lower it into a pot of well-salted boiling water and boil for 6 minutes. Drain upside down in a colander for 10 minutes so it dries.","Immergilo in una pentola d'acqua bollente ben salata e lessalo 6 minuti. Scolalo capovolto in uno scolapasta per 10 minuti perché si asciughi."),
("Melt the butter with the oil, brush it all over the cauliflower, sprinkle with salt and roast in a small tin for 45–50 minutes, basting once or twice, until deep golden and a knife slides in easily.","Sciogli il burro con l'olio, spennella tutto il cavolfiore, salalo e cuoci in una teglia piccola per 45–50 minuti, irrorandolo una o due volte, finché è ben dorato e un coltello entra facilmente."),
("Whisk the tahini with lemon juice, grated garlic, finely chopped parsley, salt and 3–4 tablespoons of water into a smooth green sauce.","Sbatti la tahina con succo di limone, aglio grattugiato, prezzemolo tritato fine, sale e 3–4 cucchiai d'acqua fino a ottenere una salsa verde liscia."),
("Prepare the couscous with {150 ml} boiling salted water, covered for 5 minutes. Cut the cauliflower into wedges and serve on the couscous with the sauce.","Prepara il cous cous con {150 ml} d'acqua bollente salata, coperto per 5 minuti. Taglia il cavolfiore a spicchi e servilo sul cous cous con la salsa."),
])
r('halloumi_traybake','Halloumi & chickpea traybake','Teglia di halloumi e ceci','LD',60,'Mediterranean','CW',
  'halloumi 225|potato 400|pepper_red 200|red_onion 100|chickpeas 240|cherry_tomato 200|olive_oil 25|basil 0.3|oregano 1|salt 2',
  'BBC Good Food (halloumi traybake)',[
("Heat the oven to 200°C. Cut the potatoes into 2 cm chunks, the pepper into strips and the onion into wedges.","Scalda il forno a 200°C. Taglia le patate a pezzi di 2 cm, il peperone a strisce e la cipolla a spicchi."),
("Toss the potatoes, onion and pepper with most of the oil, the oregano and a little salt (the halloumi is salty) and roast 30 minutes.","Condisci patate, cipolla e peperone con quasi tutto l'olio, l'origano e poco sale (l'halloumi è salato) e cuoci 30 minuti."),
("Add the drained chickpeas and cherry tomatoes, stir and roast 15 minutes more.","Aggiungi i ceci scolati e i pomodorini, mescola e cuoci altri 15 minuti."),
("Slice the halloumi, lay it on top, drizzle with the rest of the oil and grill for 5–10 minutes until golden and soft.","Affetta l'halloumi, adagialo sopra, irroralo con l'olio rimasto e passa sotto il grill per 5–10 minuti finché è dorato e morbido."),
("Scatter with basil and serve straight from the tray.","Cospargi di basilico e servi direttamente nella teglia."),
])
r('miso_pumpkin_pasta','Miso-butter pasta with roasted pumpkin','Pasta con burro al miso e zucca arrosto','LD',35,'Japanese','',
  'penne 200|pumpkin 400|miso 30|butter 40|garlic 3|lime 1|parmesan 20|chilli_flakes 0.5|olive_oil 10',
  'NYT Cooking, Miso-Butter Pasta With Butternut Squash',[
("Heat the oven to 220°C. Peel and dice the pumpkin into 2 cm cubes; leave the garlic cloves whole in their skins.","Scalda il forno a 220°C. Sbuccia la zucca e tagliala a cubetti di 2 cm; lascia gli spicchi d'aglio interi con la buccia."),
("On a tray, mash together half the butter and half the miso, then toss with the pumpkin, garlic and oil. Roast 20–25 minutes, stirring once, until caramelised and soft.","Su una teglia schiaccia insieme metà del burro e metà del miso, poi mescola con zucca, aglio e olio. Cuoci 20–25 minuti, mescolando una volta, finché la zucca è caramellata e morbida."),
("Cook the pasta in lightly salted water (miso is salty); keep a mug of pasta water.","Cuoci la pasta in acqua poco salata (il miso è salato); tieni una tazza d'acqua di cottura."),
("Squeeze the roasted garlic out of its skins into a large pan with the remaining butter and miso and a ladle of pasta water. Whisk over low heat into a glossy sauce.","Spremi l'aglio arrosto fuori dalla buccia in una padella larga con il burro e il miso rimasti e un mestolo d'acqua di cottura. Mescola a fuoco basso fino a ottenere una salsa lucida."),
("Toss in the pasta and pumpkin, add lime zest and juice, the parmesan and the chilli, loosening with more pasta water if needed.","Unisci pasta e zucca, aggiungi scorza e succo di lime, parmigiano e peperoncino, allungando con altra acqua di cottura se serve."),
])
r('harissa_chicken','Harissa chicken with beans & orange','Pollo all\'harissa con fagioli e arancia','D',50,'North African','W',
  'chicken_thigh 500|red_onion 200|cannellini 480|harissa 40|orange 1|oregano 1|olive_oil 30|vinegar 10|salt 3',
  'Ottolenghi, orange harissa chicken traybake (ottolenghi.co.uk)',[
("Heat the oven to 200°C. Cut the onions into wedges. Zest and juice the orange.","Scalda il forno a 200°C. Taglia le cipolle a spicchi. Grattugia la scorza e spremi l'arancia."),
("Mix the harissa with the oil, vinegar, half the orange juice, the zest, oregano and salt. Toss the chicken in half of this.","Mescola l'harissa con olio, aceto, metà del succo d'arancia, la scorza, l'origano e il sale. Condisci il pollo con metà di questo."),
("Toss the drained beans and onions with the rest of the harissa mixture and spread them in a roasting tin. Lay the chicken on top.","Mescola i fagioli scolati e le cipolle con il resto del condimento all'harissa e distribuiscili in una teglia. Adagia sopra il pollo."),
("Roast 35–40 minutes until the chicken is browned and cooked through and the beans are crisp at the edges.","Cuoci 35–40 minuti finché il pollo è dorato e cotto e i fagioli croccanti ai bordi."),
("Pour over the remaining orange juice and serve. Harissa heat varies a lot between brands — taste yours first.","Versa sopra il succo d'arancia rimasto e servi. Il piccante dell'harissa cambia molto da marca a marca: assaggia prima la tua."),
])
r('aloo_gobi','Aloo gobi (spiced potato & cauliflower)','Aloo gobi (patate e cavolfiore speziati)','LD',40,'Indian','W',
  'cauliflower 1|potato 400|onion 100|garlic 2|ginger 15|turmeric 2|cumin 3|chopped_tom 200|coriander 0.5|olive_oil 30|basmati 140|salt 4',
  'Felicity Cloake, The Guardian (“How to make aloo gobi”)',[
("Cut the cauliflower into florets and the potatoes into 2 cm cubes. Chop the onion; grate the garlic and ginger together into a paste.","Dividi il cavolfiore in cimette e taglia le patate a cubetti di 2 cm. Trita la cipolla; grattugia insieme aglio e zenzero fino a farne una pasta."),
("Heat the oil in a wide pan with a lid over medium heat. Fry the cumin for 30 seconds, then the onion for 6 minutes until golden.","Scalda l'olio in una padella larga con coperchio a fuoco medio. Tosta il cumino per 30 secondi, poi la cipolla per 6 minuti finché è dorata."),
("Add the garlic-ginger paste and turmeric for 1 minute, then the tomatoes and salt; cook 3 minutes.","Aggiungi la pasta di aglio e zenzero e la curcuma per 1 minuto, poi il pomodoro e il sale; cuoci 3 minuti."),
("Add the potatoes and cauliflower with 4 tablespoons of water, stir to coat, cover and cook on low for 20–25 minutes, stirring gently now and then, until tender but not mushy. Start the rice meanwhile.","Aggiungi patate e cavolfiore con 4 cucchiai d'acqua, mescola per insaporire, copri e cuoci a fuoco basso per 20–25 minuti, mescolando delicatamente ogni tanto, finché sono teneri ma non sfatti. Intanto cuoci il riso."),
("Uncover for the last few minutes to dry it out slightly, then scatter with coriander and serve with the rice.","Scopri negli ultimi minuti per asciugarlo un po', poi cospargi di coriandolo e servi con il riso."),
])
