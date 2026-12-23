# R(id, name_en, name_it, meals, minutes, cuisine, pack, ingredients, steps[(en, it)])  — quantities for 2
R = []
def r(*a): R.append(a)

r('fette_jam','Rusks with butter & jam','Fette biscottate con burro e marmellata','B',5,'Breakfast','','fette 8|butter 20|jam 40',[
("Take the butter out of the fridge a few minutes early so it spreads without breaking the rusks.","Togli il burro dal frigo qualche minuto prima, così si spalma senza rompere le fette."),
("Spread a thin layer of butter on each rusk, holding it flat on the palm of your hand.","Spalma un velo di burro su ogni fetta, tenendola appoggiata sul palmo della mano."),
("Add a spoonful of jam and serve with coffee, tea or milk.","Aggiungi un cucchiaino di marmellata e servi con caffè, tè o latte."),
])
r('cocoa_porridge','Chocolate oat porridge','Porridge d\'avena al cacao','B',10,'Breakfast','','oats 100|milk 400|cocoa 10|banana 1|honey 10',[
("Whisk the cocoa into the {400 ml} cold milk in a small pan until there are no lumps.","Sbatti il cacao nei {400 ml} di latte freddo in un pentolino finché non ci sono grumi."),
("Add the oats and bring to a gentle simmer over medium heat, stirring.","Aggiungi l'avena e porta a leggero bollore a fuoco medio, mescolando."),
("Cook on low for 5 minutes, stirring often, until thick and creamy.","Cuoci a fuoco basso per 5 minuti, mescolando spesso, finché è denso e cremoso."),
("Sweeten with the honey and serve topped with sliced banana.","Dolcifica con il miele e servi con banana a fette."),
])
r('ricotta_pear','Ricotta with pear, honey & walnuts','Ricotta con pera, miele e noci','B',5,'Breakfast','','ricotta 200|pear 1|honey 15|walnuts 20',[
("Stir the ricotta with a fork until smooth and divide between two bowls.","Lavora la ricotta con una forchetta finché è liscia e dividila in due ciotole."),
("Core the pear and cut it into thin slices or small cubes.","Togli il torsolo alla pera e tagliala a fettine sottili o a cubetti."),
("Top the ricotta with pear and roughly broken walnuts, then drizzle with honey.","Completa la ricotta con la pera e le noci spezzettate, poi aggiungi un filo di miele."),
])
r('baked_eggs','Baked eggs with spinach & parmesan','Uova al forno con spinaci e parmigiano','B',20,'Breakfast','','egg 4|spinach 100|parmesan 20|bread 100|olive_oil 5',[
("Heat the oven to 190°C. Wilt the spinach in a pan with the oil for 1–2 minutes and season with a pinch of salt.","Scalda il forno a 190°C. Fai appassire gli spinaci in padella con l'olio per 1–2 minuti e sala leggermente."),
("Divide the spinach between two small oven dishes and make two hollows in each.","Dividi gli spinaci in due pirofiline e fai due incavi in ciascuna."),
("Crack an egg into each hollow and sprinkle with parmesan and black pepper.","Rompi un uovo in ogni incavo e cospargi con parmigiano e pepe nero."),
("Bake for 10–12 minutes until the whites are set and the yolks still soft. Serve with toasted bread for dipping.","Inforna per 10–12 minuti finché l'albume è rappreso e il tuorlo ancora morbido. Servi con pane tostato da intingere."),
])
r('granola','Homemade granola with yogurt','Granola fatta in casa con yogurt','B',30,'Breakfast','','oats 120|almonds 30|honey 30|olive_oil 15|yogurt 300|berries 100',[
("Heat the oven to 160°C and line a tray with baking paper. Roughly chop the almonds.","Scalda il forno a 160°C e fodera una teglia con carta forno. Trita grossolanamente le mandorle."),
("Warm the honey and oil together for 20 seconds so they're runny, then mix thoroughly with the oats and almonds.","Scalda miele e olio per 20 secondi perché siano fluidi, poi mescolali bene con avena e mandorle."),
("Spread thinly on the tray and bake 20–25 minutes, stirring halfway, until golden. It crisps up as it cools.","Stendi in uno strato sottile e inforna 20–25 minuti, mescolando a metà, finché è dorata. Diventa croccante raffreddandosi."),
("Serve over yogurt with berries. Store leftover granola in a jar for up to 2 weeks.","Servi sullo yogurt con i frutti di bosco. Conserva la granola avanzata in un barattolo fino a 2 settimane."),
])
r('orange_yogurt','Yogurt with orange & almonds','Yogurt con arancia e mandorle','B',5,'Breakfast','','yogurt 300|orange 1|almonds 20|honey 10',[
("Peel the orange with a knife, removing all the white pith, and cut it into segments or slices.","Pela l'arancia al vivo con un coltello, eliminando tutta la parte bianca, e tagliala a spicchi o fette."),
("Toast the almonds in a dry pan for 2–3 minutes, then chop them roughly.","Tosta le mandorle in padella senza olio per 2–3 minuti, poi tritale grossolanamente."),
("Spoon the yogurt into bowls, add the orange and its juice, the almonds and a drizzle of honey.","Versa lo yogurt nelle ciotole, aggiungi l'arancia con il suo succo, le mandorle e un filo di miele."),
])
r('cocoa_smoothie','Chocolate banana smoothie','Frullato di banana e cacao','B',5,'Breakfast','','banana 2|soy_drink 400|cocoa 10|peanut_butter 20',[
("Peel and slice the bananas (frozen slices make it thicker and colder).","Sbuccia e affetta le banane (con fette congelate viene più denso e fresco)."),
("Blend the bananas, soy drink, cocoa and peanut butter for 1 minute until completely smooth.","Frulla banane, bevanda di soia, cacao e burro di arachidi per 1 minuto finché è perfettamente liscio."),
("Taste — add a little more cocoa or a few ice cubes if you like — and pour into glasses.","Assaggia, aggiungi un po' di cacao o qualche cubetto di ghiaccio se ti piace e versa nei bicchieri."),
])
r('french_toast','French toast with berries','French toast con frutti di bosco','B',15,'Breakfast','','bread 150|egg 2|milk 100|cinnamon 1|butter 15|berries 100|honey 15',[
("Whisk the eggs, milk and cinnamon in a shallow dish.","Sbatti uova, latte e cannella in un piatto fondo."),
("Dip the bread slices in the mixture for about 10 seconds per side so they soak but don't fall apart.","Immergi le fette di pane nel composto per circa 10 secondi per lato, perché si inzuppino senza sfaldarsi."),
("Melt half the butter in a non-stick pan over medium heat and cook the slices for 2–3 minutes per side until golden. Add the rest of the butter for the second batch.","Sciogli metà del burro in una padella antiaderente a fuoco medio e cuoci le fette 2–3 minuti per lato finché sono dorate. Aggiungi il resto del burro per la seconda infornata."),
("Serve hot with berries and honey.","Servi calde con frutti di bosco e miele."),
])
r('pasta_norma','Pasta alla Norma','Pasta alla Norma','LD',35,'Italian','W','penne 180|aubergine 300|passata 350|garlic 1|basil 0.3|olive_oil 35|pecorino 20|salt 10',[
("Cut the aubergine into 2 cm cubes. Bring a large pot of water to the boil.","Taglia la melanzana a cubetti di 2 cm. Porta a bollore una pentola capiente d'acqua."),
("Heat two-thirds of the oil in a wide pan over medium-high heat and fry the aubergine for 8–10 minutes, stirring, until golden and soft. Season with salt and set aside on kitchen paper.","Scalda due terzi dell'olio in una padella larga a fuoco medio-alto e friggi la melanzana per 8–10 minuti, mescolando, finché è dorata e morbida. Salala e mettila da parte su carta da cucina."),
("In the same pan, warm the remaining oil with the crushed garlic for 1 minute, add the passata and simmer 10 minutes. Remove the garlic.","Nella stessa padella scalda l'olio rimasto con l'aglio schiacciato per 1 minuto, aggiungi la passata e cuoci 10 minuti. Togli l'aglio."),
("Salt the water and cook the pasta until al dente.","Sala l'acqua e cuoci la pasta al dente."),
("Stir most of the aubergine into the sauce, then toss with the drained pasta and torn basil. Serve topped with the rest of the aubergine and grated pecorino.","Unisci quasi tutta la melanzana al sugo, poi salta con la pasta scolata e il basilico spezzettato. Servi con la melanzana rimasta e pecorino grattugiato sopra."),
])
r('orecchiette_salsiccia','Orecchiette with sausage & broccoli','Orecchiette con salsiccia e broccoli','LD',30,'Italian','W','orecchiette 180|sausage 200|broccoli 300|garlic 1|chilli_flakes 1|olive_oil 15|pecorino 20|salt 10',[
("Bring a large pot of salted water to the boil. Cut the broccoli into small florets. Remove the sausage skin and crumble the meat.","Porta a bollore una pentola capiente d'acqua salata. Dividi i broccoli in cimette piccole. Togli il budello alla salsiccia e sbriciolala."),
("Heat the oil in a wide pan over medium heat and brown the sausage for 6–8 minutes, breaking it up. Add the sliced garlic and chilli for the last minute.","Scalda l'olio in una padella larga a fuoco medio e rosola la salsiccia per 6–8 minuti, sgranandola. Aggiungi l'aglio a fette e il peperoncino nell'ultimo minuto."),
("Cook the orecchiette and broccoli together in the boiling water for the pasta's packet time.","Cuoci orecchiette e broccoli insieme nell'acqua bollente per il tempo indicato sulla pasta."),
("Drain (keep a mug of water) into the sausage pan and toss over medium heat for 2 minutes with a splash of water, until the broccoli breaks down into a sauce.","Scola (tieni una tazza d'acqua) direttamente nella padella con la salsiccia e salta a fuoco medio per 2 minuti con un po' d'acqua, finché i broccoli si sfaldano in una crema."),
("Serve with grated pecorino.","Servi con pecorino grattugiato."),
])
r('puttanesca','Spaghetti alla puttanesca','Spaghetti alla puttanesca','LD',20,'Italian','W','spaghetti 180|chopped_tom 400|olives 50|capers 15|anchovies 15|garlic 2|chilli_flakes 1|parsley 0.3|olive_oil 20|salt 8',[
("Bring a large pot of water to the boil. Slice the garlic, halve the olives, rinse the capers and chop the parsley.","Porta a bollore una pentola capiente d'acqua. Affetta l'aglio, taglia a metà le olive, sciacqua i capperi e trita il prezzemolo."),
("Warm the oil in a wide pan over low heat with the garlic, chilli and anchovies. Stir for 2 minutes until the anchovies melt.","Scalda l'olio in una padella larga a fuoco basso con aglio, peperoncino e acciughe. Mescola per 2 minuti finché le acciughe si sciolgono."),
("Add the tomatoes, olives and capers and simmer for 10 minutes until thick. Taste before salting — it's already savoury.","Aggiungi pomodoro, olive e capperi e cuoci 10 minuti finché si addensa. Assaggia prima di salare: è già saporito."),
("Salt the water lightly and cook the spaghetti until al dente.","Sala poco l'acqua e cuoci gli spaghetti al dente."),
("Toss the pasta in the sauce with a splash of pasta water and the parsley.","Salta la pasta nel sugo con un po' d'acqua di cottura e il prezzemolo."),
])
r('aglio_olio','Spaghetti aglio, olio e peperoncino','Spaghetti aglio, olio e peperoncino','LD',15,'Italian','','spaghetti 180|garlic 3|chilli_flakes 1|parsley 0.3|olive_oil 40|salt 10',[
("Bring a large pot of salted water to the boil and cook the spaghetti.","Porta a bollore una pentola capiente d'acqua salata e cuoci gli spaghetti."),
("Meanwhile slice the garlic thinly and chop the parsley.","Intanto affetta sottilmente l'aglio e trita il prezzemolo."),
("Put the oil, garlic and chilli in a cold wide pan and warm over low heat for 3–4 minutes until the garlic is pale gold. Don't let it brown or it turns bitter.","Metti olio, aglio e peperoncino in una padella larga fredda e scalda a fuoco basso per 3–4 minuti finché l'aglio è appena dorato. Non farlo scurire o diventa amaro."),
("Add a ladle of pasta water to the pan (it will sizzle) and swirl to make an emulsion.","Aggiungi un mestolo d'acqua di cottura nella padella (sfrigolerà) e muovi la padella per creare un'emulsione."),
("Drain the spaghetti 1 minute early, toss in the pan over medium heat for 1 minute until glossy, then add the parsley.","Scola gli spaghetti 1 minuto prima, saltali in padella a fuoco medio per 1 minuto finché sono lucidi, poi aggiungi il prezzemolo."),
])
r('cacio_pepe','Spaghetti cacio e pepe','Spaghetti cacio e pepe','LD',15,'Italian','','spaghetti 180|pecorino 80|pepper 3|salt 5',[
("Finely grate the pecorino. Bring a pot of water to the boil using less water than usual (about 2 litres) so it gets starchier; salt it lightly.","Grattugia finemente il pecorino. Porta a bollore una pentola con meno acqua del solito (circa 2 litri) perché diventi più amidosa; salala poco."),
("Toast the black pepper in a dry wide pan over medium heat for 1 minute, then add a ladle of pasta water.","Tosta il pepe nero in una padella larga senza olio a fuoco medio per 1 minuto, poi aggiungi un mestolo d'acqua di cottura."),
("In a bowl, mix the pecorino with a few tablespoons of warm (not boiling) pasta water into a smooth paste.","In una ciotola mescola il pecorino con qualche cucchiaio d'acqua di cottura tiepida (non bollente) fino a ottenere una crema liscia."),
("Drain the spaghetti 2 minutes early and finish cooking it in the pepper pan, adding pasta water as needed.","Scola gli spaghetti 2 minuti prima e finisci la cottura nella padella con il pepe, aggiungendo acqua di cottura se serve."),
("Turn off the heat, wait 30 seconds, then add the cheese paste and toss quickly until creamy. If it clumps, the pan was too hot — add a little more water and keep tossing.","Spegni il fuoco, aspetta 30 secondi, poi aggiungi la crema di formaggio e mescola velocemente finché è cremosa. Se fa grumi, la padella era troppo calda: aggiungi un po' d'acqua e continua a mescolare."),
])
r('amatriciana','Spaghetti all\'amatriciana','Spaghetti all\'amatriciana','LD',25,'Italian','W','spaghetti 180|guanciale 100|chopped_tom 400|pecorino 30|chilli_flakes 0.5|salt 8',[
("Bring a large pot of water to the boil. Cut the guanciale into strips 1 cm wide.","Porta a bollore una pentola capiente d'acqua. Taglia il guanciale a listarelle di 1 cm."),
("Cook the guanciale in a dry pan over medium-low heat for 8 minutes until the fat melts and it's crisp at the edges. Lift out half the strips and keep them aside to stay crisp.","Cuoci il guanciale in padella senza olio a fuoco medio-basso per 8 minuti finché il grasso si scioglie ed è croccante ai bordi. Togli metà delle listarelle e tienile da parte perché restino croccanti."),
("Add the chilli and tomatoes to the pan and simmer 10 minutes.","Aggiungi peperoncino e pomodoro nella padella e cuoci 10 minuti."),
("Cook the spaghetti in lightly salted water until al dente.","Cuoci gli spaghetti in acqua poco salata al dente."),
("Toss the pasta in the sauce off the heat with most of the pecorino, then top with the reserved guanciale and remaining cheese.","Salta la pasta nel sugo a fuoco spento con quasi tutto il pecorino, poi completa con il guanciale tenuto da parte e il formaggio rimasto."),
])
r('pasta_zucchine','Pasta with courgettes & parmesan','Pasta alle zucchine e parmigiano','LD',20,'Italian','CW','penne 180|zucchini 400|garlic 1|parmesan 30|basil 0.3|olive_oil 25|salt 10',[
("Bring a large pot of salted water to the boil. Slice the courgettes into thin rounds.","Porta a bollore una pentola capiente d'acqua salata. Taglia le zucchine a rondelle sottili."),
("Heat the oil in a wide pan over medium heat with the crushed garlic. Add the courgettes and a pinch of salt and cook 10–12 minutes, stirring now and then, until soft and some are golden. Remove the garlic.","Scalda l'olio in una padella larga a fuoco medio con l'aglio schiacciato. Aggiungi le zucchine e un pizzico di sale e cuoci 10–12 minuti, mescolando ogni tanto, finché sono morbide e alcune dorate. Togli l'aglio."),
("Cook the pasta until al dente; keep a mug of pasta water.","Cuoci la pasta al dente; tieni una tazza d'acqua di cottura."),
("Toss the pasta with the courgettes, a splash of water and the parmesan until creamy. Finish with torn basil.","Salta la pasta con le zucchine, un po' d'acqua e il parmigiano finché è cremosa. Completa con il basilico spezzettato."),
])
r('pasta_salad','Italian pasta salad','Insalata di pasta','L',20,'Italian','C','penne 180|cherry_tomato 250|mozzarella 125|olives 40|basil 0.3|olive_oil 25|salt 10',[
("Cook the pasta in salted water for 1 minute longer than usual (it firms up as it cools).","Cuoci la pasta in acqua salata 1 minuto in più del solito (raffreddandosi si indurisce)."),
("Drain, rinse briefly under cold water, drain well and toss with half the oil so it doesn't stick.","Scola, sciacqua brevemente sotto l'acqua fredda, scola bene e condisci con metà dell'olio perché non si attacchi."),
("Quarter the tomatoes, cube the mozzarella and drain it on kitchen paper, halve the olives.","Taglia in quattro i pomodorini, a cubetti la mozzarella e lasciala scolare su carta da cucina, taglia a metà le olive."),
("Mix everything with the rest of the oil, a pinch of salt and the torn basil. Chill for 30 minutes if you have time.","Mescola tutto con l'olio rimasto, un pizzico di sale e il basilico spezzettato. Se hai tempo, lascia in frigo 30 minuti."),
])
r('tagliatelle_funghi','Tagliatelle with mushrooms','Tagliatelle ai funghi','LD',25,'Italian','','tagliatelle 250|mushroom 300|garlic 1|parsley 0.3|butter 20|parmesan 20|olive_oil 10|salt 10',[
("Bring a large pot of salted water to the boil. Clean and slice the mushrooms; chop the garlic and parsley.","Porta a bollore una pentola capiente d'acqua salata. Pulisci e affetta i funghi; trita aglio e prezzemolo."),
("Heat the oil and half the butter in a wide pan over high heat. Add the mushrooms in one layer and cook 6–8 minutes without stirring too often, until golden.","Scalda l'olio e metà del burro in una padella larga a fuoco alto. Aggiungi i funghi in un solo strato e cuoci 6–8 minuti senza mescolare troppo, finché sono dorati."),
("Add the garlic for 1 minute, then salt, pepper and parsley.","Aggiungi l'aglio per 1 minuto, poi sale, pepe e prezzemolo."),
("Cook the tagliatelle (fresh egg pasta takes only 2–4 minutes). Keep a mug of water.","Cuoci le tagliatelle (la pasta all'uovo fresca richiede solo 2–4 minuti). Tieni una tazza d'acqua."),
("Toss the pasta with the mushrooms, the rest of the butter, the parmesan and a splash of water until glossy.","Salta la pasta con i funghi, il burro rimasto, il parmigiano e un po' d'acqua finché è lucida."),
])
r('tagliatelle_speck','Tagliatelle with asparagus & speck','Tagliatelle con asparagi e speck','LD',25,'Italian','','tagliatelle 250|asparagus 300|speck 70|cream 100|parmesan 20|salt 10',[
("Bring a large pot of salted water to the boil. Snap off the woody ends of the asparagus; cut the stalks into 3 cm pieces, keeping the tips separate. Cut the speck into strips.","Porta a bollore una pentola capiente d'acqua salata. Spezza la parte legnosa degli asparagi; taglia i gambi a pezzi di 3 cm tenendo da parte le punte. Taglia lo speck a listarelle."),
("Crisp the speck in a dry wide pan over medium heat for 3 minutes.","Rosola lo speck in una padella larga senza olio a fuoco medio per 3 minuti."),
("Add the asparagus stalks and 3 tablespoons of water, cover and cook 4 minutes; add the tips for 2 more minutes.","Aggiungi i gambi degli asparagi e 3 cucchiai d'acqua, copri e cuoci 4 minuti; aggiungi le punte per altri 2 minuti."),
("Pour in the cream and warm through. Cook the tagliatelle meanwhile.","Versa la panna e scalda. Intanto cuoci le tagliatelle."),
("Toss the drained pasta in the sauce with the parmesan and a splash of pasta water.","Salta la pasta scolata nel sugo con il parmigiano e un po' d'acqua di cottura."),
])
r('gnocchi_gorgonzola','Gnocchi with gorgonzola & walnuts','Gnocchi al gorgonzola e noci','LD',15,'Italian','','gnocchi 500|gorgonzola 100|milk 60|walnuts 20|pepper 1',[
("Bring a pot of salted water to the boil. Roughly chop the walnuts.","Porta a bollore una pentola d'acqua salata. Trita grossolanamente le noci."),
("Melt the gorgonzola with the milk in a wide pan over low heat, stirring, until smooth (about 3 minutes).","Sciogli il gorgonzola con il latte in una padella larga a fuoco basso, mescolando, finché è liscio (circa 3 minuti)."),
("Cook the gnocchi; as soon as they float, lift them with a slotted spoon into the sauce.","Cuoci gli gnocchi; appena vengono a galla, scolali con una schiumarola direttamente nella salsa."),
("Toss gently for 1 minute, adding a little cooking water if too thick. Serve with walnuts and black pepper.","Mescola delicatamente per 1 minuto, aggiungendo un po' d'acqua di cottura se è troppo densa. Servi con noci e pepe nero."),
])
r('risotto_radicchio','Radicchio & smoked scamorza risotto','Risotto al radicchio e scamorza','LD',35,'Italian','','rice 160|radicchio 200|scamorza 80|onion 60|veg_stock 2|butter 15|olive_oil 10',[
("Dissolve the stock cubes in {1000 ml} water and keep it hot. Shred the radicchio, dice the scamorza small and finely chop the onion.","Sciogli i dadi in {1000 ml} d'acqua e tieni il brodo caldo. Taglia il radicchio a striscioline, la scamorza a dadini piccoli e trita finemente la cipolla."),
("Cook the onion in the oil over medium-low heat for 4 minutes until soft. Add two-thirds of the radicchio and cook 3 minutes until wilted.","Cuoci la cipolla nell'olio a fuoco medio-basso per 4 minuti finché è morbida. Aggiungi due terzi del radicchio e cuoci 3 minuti finché appassisce."),
("Add the rice and toast 1 minute, stirring.","Aggiungi il riso e tostalo 1 minuto mescolando."),
("Add hot stock a ladle at a time, stirring often, for about 17 minutes until creamy and just al dente.","Aggiungi il brodo caldo un mestolo alla volta, mescolando spesso, per circa 17 minuti finché è cremoso e appena al dente."),
("Off the heat, stir in the butter and scamorza until melting. Rest 2 minutes and top with the remaining raw radicchio.","A fuoco spento manteca con burro e scamorza finché fila. Lascia riposare 2 minuti e completa con il radicchio crudo rimasto."),
])
r('orzo_salad','Pearl barley salad with feta','Insalata di orzo con feta','L',40,'Mediterranean','C','orzo 160|cherry_tomato 200|cucumber 1|feta 100|olives 40|basil 0.3|olive_oil 25',[
("Rinse the barley and boil it in salted water for 30–35 minutes until tender but still chewy.","Sciacqua l'orzo e lessalo in acqua salata per 30–35 minuti finché è tenero ma ancora consistente."),
("Drain, rinse under cold water and drain very well.","Scola, sciacqua sotto l'acqua fredda e scola benissimo."),
("Dice the cucumber, quarter the tomatoes, crumble the feta and halve the olives.","Taglia a cubetti il cetriolo, in quattro i pomodorini, sbriciola la feta e taglia a metà le olive."),
("Mix everything with the oil and torn basil. Season with pepper (the feta adds salt). Keeps 3 days in the fridge.","Mescola tutto con l'olio e il basilico spezzettato. Aggiungi pepe (la feta dà già sapidità). Si conserva 3 giorni in frigo."),
])
r('pasta_lenticchie','Pasta e lenticchie','Pasta e lenticchie','LD',30,'Italian','W','penne 120|lentils_tin 240|carrot 60|celery 40|onion 60|chopped_tom 150|veg_stock 1|rosemary 0.3|olive_oil 20',[
("Dissolve the stock cube in {800 ml} hot water. Finely chop the onion, carrot, celery and rosemary.","Sciogli il dado in {800 ml} di acqua calda. Trita finemente cipolla, carota, sedano e rosmarino."),
("Warm the oil in a pot over medium-low heat and cook the chopped vegetables for 8 minutes until soft.","Scalda l'olio in una pentola a fuoco medio-basso e cuoci il trito di verdure per 8 minuti finché è morbido."),
("Add the lentils and tomatoes, stir 2 minutes, then add {600 ml} stock and simmer 8 minutes.","Aggiungi lenticchie e pomodoro, mescola 2 minuti, poi aggiungi {600 ml} di brodo e cuoci 8 minuti."),
("Add the pasta and cook it in the pot for the packet time, stirring often and adding the remaining stock if it dries out.","Aggiungi la pasta e cuocila in pentola per il tempo indicato, mescolando spesso e aggiungendo il brodo rimasto se si asciuga."),
("Rest 3 minutes and serve with raw olive oil and black pepper.","Lascia riposare 3 minuti e servi con olio a crudo e pepe nero."),
])
r('pasta_patate','Pasta e patate with scamorza','Pasta e patate con scamorza','LD',35,'Italian','W','penne 140|potato 400|onion 60|celery 40|carrot 50|chopped_tom 100|scamorza 60|parmesan 20|veg_stock 1|olive_oil 20',[
("Dissolve the stock cube in {900 ml} hot water. Peel the potatoes and cut into 1 cm cubes. Finely chop the onion, celery and carrot; dice the scamorza.","Sciogli il dado in {900 ml} di acqua calda. Sbuccia le patate e tagliale a cubetti di 1 cm. Trita finemente cipolla, sedano e carota; taglia a dadini la scamorza."),
("Cook the chopped vegetables in the oil over medium-low heat for 6 minutes.","Cuoci il trito di verdure nell'olio a fuoco medio-basso per 6 minuti."),
("Add the potatoes and tomatoes, stir for 2 minutes, then add stock to just cover. Simmer 15 minutes until the potatoes start to break down.","Aggiungi patate e pomodoro, mescola per 2 minuti, poi aggiungi brodo fino a coprire. Cuoci 15 minuti finché le patate iniziano a sfaldarsi."),
("Add the pasta and cook it in the pot, stirring often and adding stock a little at a time, until al dente and creamy.","Aggiungi la pasta e cuocila in pentola, mescolando spesso e aggiungendo brodo poco alla volta, finché è al dente e cremosa."),
("Off the heat, stir in the scamorza and parmesan until stringy. Rest 2 minutes before serving.","A fuoco spento unisci scamorza e parmigiano finché filano. Lascia riposare 2 minuti prima di servire."),
])
r('zucchini_carbonara','Courgette carbonara','Carbonara di zucchine','LD',20,'Italian','','spaghetti 180|zucchini 300|egg 3|parmesan 40|olive_oil 15|pepper 2|salt 10',[
("Bring a large pot of salted water to the boil. Cut the courgettes into small cubes.","Porta a bollore una pentola capiente d'acqua salata. Taglia le zucchine a cubetti piccoli."),
("Fry the courgettes in the oil over medium-high heat for 8 minutes until golden; season with salt.","Rosola le zucchine nell'olio a fuoco medio-alto per 8 minuti finché sono dorate; salale."),
("Whisk 2 yolks and 1 whole egg with the parmesan and plenty of pepper.","Sbatti 2 tuorli e 1 uovo intero con il parmigiano e molto pepe."),
("Cook the spaghetti until al dente, keeping a mug of water. Drain into the courgette pan and toss; take off the heat for 30 seconds.","Cuoci gli spaghetti al dente, tenendo una tazza d'acqua. Scolali nella padella con le zucchine e mescola; togli dal fuoco per 30 secondi."),
("Add the egg mixture with 2–3 tablespoons of pasta water and toss quickly until creamy — keep it off the heat so the eggs don't scramble.","Aggiungi le uova con 2–3 cucchiai d'acqua di cottura e mescola velocemente finché è cremosa, lontano dal fuoco perché le uova non si rapprendano."),
])
