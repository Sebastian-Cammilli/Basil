R = []
def r(*a): R.append(a)

r('pizza_margherita','Homemade pizza margherita','Pizza margherita fatta in casa','D',40,'Italian','C','pizza_dough 400|passata 150|mozzarella 250|basil 0.3|olive_oil 15|salt 2',[
("Take the dough out of the fridge 20 minutes ahead. Heat the oven to its maximum (250°C or more) with a tray inside.","Togli la pasta dal frigo 20 minuti prima. Scalda il forno al massimo (250°C o più) con una teglia dentro."),
("Season the passata with salt and half the oil. Tear the mozzarella and leave it to drain in a sieve.","Condisci la passata con sale e metà dell'olio. Spezzetta la mozzarella e lasciala scolare in un colino."),
("Stretch the dough on baking paper with your fingertips (don't use a rolling pin — it squeezes out the air). Spread the passata, leaving a 1 cm border.","Stendi la pasta su carta forno con la punta delle dita (non usare il mattarello: fa uscire l'aria). Spalma la passata lasciando un bordo di 1 cm."),
("Slide the pizza on its paper onto the hot tray and bake 8 minutes.","Fai scivolare la pizza con la carta sulla teglia calda e cuoci 8 minuti."),
("Add the mozzarella and bake 4–6 minutes more until it melts and the crust is browned. Finish with basil and the remaining oil.","Aggiungi la mozzarella e cuoci altri 4–6 minuti finché fila e il cornicione è dorato. Completa con basilico e l'olio rimasto."),
])
r('pizza_prosciutto','Pizza with ham & mushrooms','Pizza prosciutto e funghi','D',40,'Italian','C','pizza_dough 400|passata 150|mozzarella 200|ham 100|mushroom 150|olive_oil 15|salt 2',[
("Take the dough out of the fridge 20 minutes ahead and heat the oven to maximum with a tray inside.","Togli la pasta dal frigo 20 minuti prima e scalda il forno al massimo con una teglia dentro."),
("Slice the mushrooms thinly and sauté them in half the oil over high heat for 4 minutes so they don't water the pizza. Salt lightly.","Affetta sottilmente i funghi e saltali con metà dell'olio a fuoco alto per 4 minuti, così non bagnano la pizza. Sala leggermente."),
("Stretch the dough on baking paper with your fingertips and spread with passata seasoned with salt and the remaining oil.","Stendi la pasta su carta forno con la punta delle dita e spalma la passata condita con sale e l'olio rimasto."),
("Bake 8 minutes, then add the drained mozzarella and mushrooms and bake 4–6 minutes more.","Cuoci 8 minuti, poi aggiungi mozzarella scolata e funghi e cuoci altri 4–6 minuti."),
("Lay the ham on top as soon as it comes out of the oven.","Adagia il prosciutto cotto appena la pizza esce dal forno."),
])
r('torta_salata','Spinach & ricotta savoury pie','Torta salata ricotta e spinaci','LD',45,'Italian','CW','puff_pastry 1|spinach_frozen 400|ricotta 250|egg 1|parmesan 30',[
("Heat the oven to 200°C. Thaw the spinach in a pan for 5 minutes, then let it cool and squeeze out all the water — this keeps the base crisp.","Scalda il forno a 200°C. Scongela gli spinaci in padella per 5 minuti, poi lasciali intiepidire e strizzali bene: così la base resta croccante."),
("Chop the spinach and mix with the ricotta, egg, parmesan, a pinch of salt and pepper.","Trita gli spinaci e mescolali con ricotta, uovo, parmigiano, un pizzico di sale e pepe."),
("Line a 24 cm tin with the pastry and its paper; prick the base with a fork.","Fodera una tortiera da 24 cm con la sfoglia e la sua carta; bucherella il fondo con una forchetta."),
("Spread the filling evenly and fold the pastry edges over the top.","Distribuisci il ripieno in modo uniforme e ripiega i bordi della sfoglia verso l'interno."),
("Bake 30–35 minutes on the lowest shelf until the pastry is deep golden. Cool 10 minutes before cutting. Good cold for lunch.","Cuoci 30–35 minuti sul ripiano più basso finché la sfoglia è ben dorata. Lascia intiepidire 10 minuti prima di tagliare. Ottima fredda a pranzo."),
])
r('pollo_cacciatora','Chicken cacciatore','Pollo alla cacciatora','D',50,'Italian','W','drumsticks 800|chopped_tom 400|onion 100|olives 40|rosemary 0.3|garlic 2|olive_oil 20|salt 4',[
("Pat the chicken dry and season with salt. Slice the onion and garlic.","Asciuga il pollo e salalo. Affetta cipolla e aglio."),
("Heat the oil in a wide pan with a lid over medium-high heat and brown the chicken for 8–10 minutes, turning, until golden all over. Set aside.","Scalda l'olio in un tegame largo con coperchio a fuoco medio-alto e rosola il pollo per 8–10 minuti, girandolo, finché è dorato su tutti i lati. Mettilo da parte."),
("Lower the heat, add the onion and cook 5 minutes, then the garlic and rosemary for 1 minute.","Abbassa la fiamma, aggiungi la cipolla e cuoci 5 minuti, poi aglio e rosmarino per 1 minuto."),
("Add the tomatoes, olives and {100 ml} water, return the chicken, cover and simmer 30 minutes, turning once, until the meat comes away from the bone.","Aggiungi pomodoro, olive e {100 ml} d'acqua, rimetti il pollo, copri e cuoci a fuoco dolce per 30 minuti, girando una volta, finché la carne si stacca dall'osso."),
("Uncover for the last 5 minutes if the sauce needs thickening. Serve with bread.","Scopri negli ultimi 5 minuti se il sugo va addensato. Servi con pane."),
])
r('tagliata','Beef tagliata with rocket & parmesan','Tagliata di manzo con rucola e parmigiano','D',15,'Italian','','beef_steak 400|rocket 80|parmesan 30|cherry_tomato 150|olive_oil 20|vinegar 10|salt 3',[
("Take the steak out of the fridge 20 minutes before cooking. Pat it dry and rub with a little oil.","Togli la carne dal frigo 20 minuti prima di cuocerla. Asciugala e ungila con poco olio."),
("Heat a griddle or heavy pan over high heat until smoking. Cook the steak 2–3 minutes per side for medium-rare (longer if thick or if you prefer it well done).","Scalda una piastra o una padella pesante a fuoco alto finché fuma. Cuoci la carne 2–3 minuti per lato per una cottura al sangue (di più se è spessa o la preferisci ben cotta)."),
("Rest the steak on a board for 5 minutes, then season with salt and slice thinly against the grain.","Lascia riposare la carne su un tagliere per 5 minuti, poi salala e tagliala a fette sottili contro fibra."),
("Lay the slices over rocket and halved tomatoes, add shaved parmesan and dress with the remaining oil and the balsamic vinegar.","Disponi le fette su rucola e pomodorini tagliati a metà, aggiungi scaglie di parmigiano e condisci con l'olio rimasto e l'aceto balsamico."),
])
r('bresaola_salad','Bresaola with rocket, parmesan & lemon','Bresaola, rucola e grana','L',10,'Italian','C','bresaola 120|rocket 60|parmesan 30|lemon 1|olive_oil 20|bread 100',[
("Arrange the bresaola slices on two plates, slightly overlapping.","Disponi le fette di bresaola su due piatti, leggermente sovrapposte."),
("Whisk the lemon juice with the oil and a pinch of pepper.","Sbatti il succo di limone con l'olio e un pizzico di pepe."),
("Pile the rocket in the middle, add parmesan shavings and spoon the dressing over everything just before eating. Serve with bread.","Metti la rucola al centro, aggiungi scaglie di parmigiano e versa il condimento su tutto appena prima di mangiare. Servi con pane."),
])
r('saltimbocca','Turkey saltimbocca with spinach','Saltimbocca di tacchino con spinaci','D',20,'Italian','','turkey 350|prosciutto 80|butter 20|flour 15|lemon 0.5|spinach 300|olive_oil 10',[
("Flatten the turkey slices between baking paper if thick. Lay a slice of prosciutto on each and secure with a toothpick. Dust the turkey side lightly with flour.","Batti le fette di tacchino tra due fogli di carta forno se sono spesse. Appoggia una fetta di prosciutto su ciascuna e fissala con uno stuzzicadenti. Infarina leggermente il lato del tacchino."),
("Wilt the spinach in a pan with the oil and a pinch of salt for 3 minutes; keep warm.","Fai appassire gli spinaci in padella con l'olio e un pizzico di sale per 3 minuti; tienili in caldo."),
("Melt the butter in a large pan over medium-high heat. Cook the saltimbocca prosciutto-side down for 1 minute, then turn and cook 2 minutes more.","Sciogli il burro in una padella larga a fuoco medio-alto. Cuoci i saltimbocca dal lato del prosciutto per 1 minuto, poi girali e cuoci altri 2 minuti."),
("Add the lemon juice and 3 tablespoons of water to the pan and swirl for 30 seconds to make a sauce. No extra salt — the prosciutto is salty.","Aggiungi succo di limone e 3 cucchiai d'acqua nella padella e muovila per 30 secondi per formare la salsa. Niente sale: il prosciutto è già salato."),
("Remove the toothpicks and serve with the spinach and the pan sauce.","Togli gli stuzzicadenti e servi con gli spinaci e il fondo di cottura."),
])
r('orata_forno','Baked sea bream with potatoes & fennel','Orata al forno con patate e finocchi','D',40,'Italian','','sea_bream 300|potato 400|fennel 300|lemon 1|olive_oil 25|parsley 0.3|salt 3',[
("Heat the oven to 200°C. Slice the potatoes 3 mm thick and the fennel into thin wedges.","Scalda il forno a 200°C. Taglia le patate a fette di 3 mm e il finocchio a spicchi sottili."),
("Toss potatoes and fennel with most of the oil and the salt in a baking dish and roast 25 minutes until tender and starting to brown.","Condisci patate e finocchio con quasi tutto l'olio e il sale in una pirofila e cuoci 25 minuti finché sono teneri e iniziano a colorirsi."),
("Lay the fish fillets skin-side up on top, brush with the remaining oil, add lemon slices and bake 10–12 minutes until the flesh is opaque.","Adagia sopra i filetti con la pelle verso l'alto, spennellali con l'olio rimasto, aggiungi fette di limone e cuoci 10–12 minuti finché la carne è opaca."),
("Sprinkle with parsley and a squeeze of lemon before serving.","Cospargi di prezzemolo e qualche goccia di limone prima di servire."),
])
r('cozze','Mussels in tomato & garlic','Cozze al pomodoro e aglio','D',30,'Italian','','mussels 1000|chopped_tom 200|garlic 2|parsley 0.3|chilli_flakes 0.5|olive_oil 20|bread 150',[
("Rinse the mussels under cold water, pull off any beards and throw away any with broken shells or that stay open when tapped.","Sciacqua le cozze sotto l'acqua fredda, togli il bisso e scarta quelle con il guscio rotto o che restano aperte se picchiettate."),
("Warm the oil in a large pot with a lid over medium heat with the sliced garlic and chilli for 1 minute.","Scalda l'olio in una pentola capiente con coperchio a fuoco medio con aglio a fette e peperoncino per 1 minuto."),
("Add the tomatoes and simmer 5 minutes.","Aggiungi il pomodoro e cuoci 5 minuti."),
("Turn up the heat, add the mussels, cover and cook 4–6 minutes, shaking the pot, until they open. Throw away any that stay closed.","Alza la fiamma, aggiungi le cozze, copri e cuoci 4–6 minuti scuotendo la pentola, finché si aprono. Scarta quelle che restano chiuse."),
("Sprinkle with parsley and serve in bowls with toasted bread for the juices. No salt needed.","Cospargi di prezzemolo e servi nelle ciotole con pane tostato per il sughetto. Non serve sale."),
])
r('fagioli_uccelletto','Fagioli all\'uccelletto (Tuscan beans in tomato)','Fagioli all\'uccelletto','LD',30,'Italian','W','cannellini 480|passata 250|garlic 2|rosemary 0.3|olive_oil 30|bread 100|salt 2',[
("Drain and rinse the beans. Lightly crush the garlic cloves.","Scola e sciacqua i fagioli. Schiaccia leggermente gli spicchi d'aglio."),
("Warm the oil in a pan over low heat with the garlic and rosemary for 2–3 minutes until fragrant (traditionally sage is used — add some if you have it).","Scalda l'olio in un tegame a fuoco basso con aglio e rosmarino per 2–3 minuti finché profumano (tradizionalmente si usa la salvia: aggiungila se ce l'hai)."),
("Add the beans and stir for 2 minutes to coat in the oil.","Aggiungi i fagioli e mescola per 2 minuti perché si insaporiscano nell'olio."),
("Add the passata, {50 ml} water and salt. Simmer gently for 15–20 minutes until thick.","Aggiungi passata, {50 ml} d'acqua e sale. Cuoci a fuoco dolce per 15–20 minuti finché si addensa."),
("Serve with toasted bread and a drizzle of raw oil. Classic with grilled sausages, too.","Servi con pane tostato e un filo d'olio a crudo. Classici anche con salsicce alla griglia."),
])
r('pollo_peperoni','Chicken with peppers','Pollo ai peperoni','D',45,'Italian','W','chicken_thigh 400|pepper_red 400|onion 100|chopped_tom 200|garlic 1|olive_oil 20|salt 3',[
("Cut the chicken into large pieces and season with salt. Cut the peppers into strips and slice the onion.","Taglia il pollo a pezzi grandi e salalo. Taglia i peperoni a strisce e affetta la cipolla."),
("Brown the chicken in the oil over medium-high heat for 6–8 minutes; set aside.","Rosola il pollo nell'olio a fuoco medio-alto per 6–8 minuti; mettilo da parte."),
("In the same pan cook the peppers and onion for 10 minutes, stirring, until soft. Add the sliced garlic for 1 minute.","Nella stessa padella cuoci peperoni e cipolla per 10 minuti, mescolando, finché sono morbidi. Aggiungi l'aglio a fette per 1 minuto."),
("Add the tomatoes, return the chicken, cover and simmer 20 minutes until cooked through and the sauce is thick.","Aggiungi il pomodoro, rimetti il pollo, copri e cuoci 20 minuti finché è cotto e il sugo è denso."),
])
r('ceci_bietole','Chickpea & chard soup','Zuppa di ceci e bietole','LD',35,'Italian','W','chickpeas 400|chard 300|onion 60|garlic 1|chopped_tom 150|veg_stock 1|olive_oil 20|bread 100',[
("Dissolve the stock cube in {800 ml} hot water. Wash the chard; cut the stalks into small pieces and roughly chop the leaves. Chop the onion and garlic.","Sciogli il dado in {800 ml} di acqua calda. Lava le bietole; taglia le coste a pezzetti e trita grossolanamente le foglie. Trita cipolla e aglio."),
("Cook the onion, garlic and chard stalks in the oil over medium-low heat for 6 minutes.","Cuoci cipolla, aglio e coste delle bietole nell'olio a fuoco medio-basso per 6 minuti."),
("Add the chickpeas, tomatoes and stock; simmer 15 minutes. Blend a ladleful and stir it back in for body.","Aggiungi ceci, pomodoro e brodo; cuoci 15 minuti. Frullane un mestolo e rimettilo in pentola per dare corpo."),
("Add the chard leaves and cook 5 minutes more until tender. Serve with toasted bread and raw olive oil.","Aggiungi le foglie di bietola e cuoci altri 5 minuti finché sono tenere. Servi con pane tostato e olio a crudo."),
])
r('zuppa_farro','Tuscan farro & bean soup','Zuppa di farro e fagioli','LD',45,'Italian','W','farro 120|borlotti 240|carrot 60|celery 40|onion 60|chopped_tom 150|veg_stock 1|olive_oil 20|rosemary 0.3',[
("Dissolve the stock cube in {1000 ml} hot water. Rinse the farro. Finely chop the onion, carrot, celery and rosemary.","Sciogli il dado in {1000 ml} di acqua calda. Sciacqua il farro. Trita finemente cipolla, carota, sedano e rosmarino."),
("Cook the chopped vegetables in the oil over medium-low heat for 8 minutes.","Cuoci il trito di verdure nell'olio a fuoco medio-basso per 8 minuti."),
("Add the farro and tomatoes, stir 2 minutes, then pour in the stock. Simmer partly covered for 25 minutes.","Aggiungi farro e pomodoro, mescola 2 minuti, poi versa il brodo. Cuoci semicoperto per 25 minuti."),
("Blend half the beans with a little stock and add them with the whole beans. Cook 10 minutes more until the farro is tender and the soup is thick.","Frulla metà dei fagioli con un po' di brodo e aggiungili con i fagioli interi. Cuoci altri 10 minuti finché il farro è tenero e la zuppa densa."),
("Serve with a generous drizzle of raw olive oil and black pepper.","Servi con un generoso filo d'olio a crudo e pepe nero."),
])
r('finocchi_arance','Fennel, orange & olive salad','Insalata di finocchi, arance e olive','L',10,'Italian','C','fennel 400|orange 2|olives 40|red_onion 30|olive_oil 20|bread 100|salt 2',[
("Trim the fennel and slice it as thinly as you can (a mandoline helps). Put it in cold water for 5 minutes to crisp up, then drain well.","Pulisci il finocchio e affettalo il più sottile possibile (aiuta una mandolina). Mettilo in acqua fredda per 5 minuti perché diventi croccante, poi scolalo bene."),
("Peel the oranges with a knife, removing the white pith, and slice into rounds. Save the juice.","Pela le arance al vivo con un coltello, eliminando la parte bianca, e tagliale a rondelle. Conserva il succo."),
("Slice the red onion very thinly.","Affetta molto sottilmente la cipolla rossa."),
("Arrange fennel, orange, onion and olives on a plate. Whisk the orange juice with the oil and salt and pour over. Serve with bread.","Disponi finocchio, arancia, cipolla e olive su un piatto. Sbatti il succo d'arancia con olio e sale e versalo sopra. Servi con pane."),
])
r('panzanella','Panzanella (Tuscan bread salad)','Panzanella','L',20,'Italian','C','bread 200|tomato 400|cucumber 1|red_onion 50|basil 0.3|olive_oil 30|vinegar 15|salt 3',[
("Tear the stale bread into chunks. Sprinkle with a little cold water and the vinegar so it softens but doesn't go mushy. (Traditionally soaked and squeezed — either works.)","Spezzetta il pane raffermo. Bagnalo con poca acqua fredda e l'aceto perché si ammorbidisca senza diventare molliccio. (Tradizionalmente si ammolla e si strizza: vanno bene entrambi.)"),
("Cut the tomatoes into chunks and put them in a bowl with the salt for 10 minutes so they release their juice.","Taglia i pomodori a pezzi e mettili in una ciotola con il sale per 10 minuti, così rilasciano il loro succo."),
("Slice the cucumber and red onion thinly.","Affetta sottilmente cetriolo e cipolla rossa."),
("Toss the bread with the tomatoes and their juice, cucumber, onion, torn basil and oil. Rest 15 minutes for the bread to soak up the flavours.","Mescola il pane con i pomodori e il loro succo, cetriolo, cipolla, basilico spezzettato e olio. Lascia riposare 15 minuti perché il pane assorba i sapori."),
])
r('asparagi_uova','Asparagus with fried eggs & parmesan','Asparagi alla Bismarck','LD',20,'Italian','','asparagus 500|egg 4|parmesan 30|butter 15|bread 100|salt 3',[
("Snap off the woody ends of the asparagus. Boil or steam them for 4–6 minutes, depending on thickness, until just tender. Drain and season with salt.","Spezza la parte legnosa degli asparagi. Lessali o cuocili al vapore per 4–6 minuti, a seconda dello spessore, finché sono appena teneri. Scolali e salali."),
("Divide the asparagus between two plates and sprinkle with half the parmesan.","Dividi gli asparagi su due piatti e cospargili con metà del parmigiano."),
("Melt the butter in a non-stick pan over medium heat and fry the eggs for 3 minutes until the whites are set and the yolks runny.","Sciogli il burro in una padella antiaderente a fuoco medio e cuoci le uova 3 minuti finché l'albume è rappreso e il tuorlo morbido."),
("Lay the eggs over the asparagus, pour over the butter from the pan, add the rest of the parmesan and pepper. Serve with bread for the yolks.","Adagia le uova sugli asparagi, versa sopra il burro della padella, aggiungi il parmigiano rimasto e pepe. Servi con pane per il tuorlo."),
])
