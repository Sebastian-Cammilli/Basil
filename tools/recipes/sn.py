# Snacks (merende): meals A = morning snack, E = evening snack. Quantities for 2.
R = []
def r(*a): R.append(a)
r('snack_apple_walnuts','Apple & walnuts','Mela e noci','AE',2,'Snack','C','apple 2|walnuts 30',None,[
("Wash the apples; slice them or eat them whole.","Lava le mele; affettale o mangiale intere."),
("Serve with a small handful of walnuts each — the fat and protein keep you full longer than fruit alone.","Servi con una piccola manciata di noci a testa: grassi e proteine saziano più a lungo della sola frutta."),
])
r('snack_yogurt_berries','Yogurt with berries & honey','Yogurt con frutti di bosco e miele','AE',3,'Snack','C','yogurt 250|berries 100|honey 10',None,[
("Spoon the yogurt into two small jars or bowls.","Versa lo yogurt in due barattolini o ciotoline."),
("Top with the berries and a drizzle of honey. For work, keep the berries in a separate box so they don't make the yogurt watery.","Aggiungi i frutti di bosco e un filo di miele. Se lo porti al lavoro, tieni i frutti in un contenitore a parte così lo yogurt non diventa acquoso."),
])
r('snack_banana_pb','Banana with peanut butter','Banana con burro di arachidi','AE',2,'Snack','C','banana 2|peanut_butter 30',None,[
("Peel and slice the bananas.","Sbuccia e affetta le banane."),
("Dip the slices in peanut butter or spread a thin layer on top. To take away, pack the peanut butter in a small pot.","Intingi le fette nel burro di arachidi o spalmane un velo sopra. Da portare via, metti il burro di arachidi in un vasetto."),
])
r('snack_ricotta_cakes','Rice cakes with ricotta & jam','Gallette con ricotta e marmellata','AE',3,'Snack','C','rice_cakes 4|ricotta 80|jam 20',None,[
("Stir the ricotta until creamy.","Lavora la ricotta finché è cremosa."),
("Spread it on the rice cakes and add a little jam. Assemble just before eating so they stay crisp.","Spalmala sulle gallette e aggiungi un po' di marmellata. Componi appena prima di mangiare perché restino croccanti."),
])
r('snack_hummus_veg','Hummus with veggie sticks','Hummus con bastoncini di verdure','AE',10,'Snack','C','chickpeas 120|lemon 0.5|garlic 0.5|olive_oil 15|carrot 150|cucumber 1|salt 1',None,[
("Blend the drained chickpeas with the lemon juice, garlic, oil, salt and 2–3 tablespoons of cold water until very smooth.","Frulla i ceci scolati con succo di limone, aglio, olio, sale e 2–3 cucchiai d'acqua fredda finché è molto liscio."),
("Cut the carrot and cucumber into sticks.","Taglia carota e cetriolo a bastoncini."),
("Pack the hummus in small pots with the sticks alongside. Keeps 3–4 days in the fridge.","Metti l'hummus in vasetti con i bastoncini accanto. Si conserva 3–4 giorni in frigo."),
])
r('snack_pane_pomodoro','Bread with tomato & olive oil','Pane e pomodoro','AE',5,'Snack','','bread 80|tomato 150|olive_oil 10|oregano 0.5|salt 1',None,[
("Toast or lightly grill the bread.","Tosta o abbrustolisci leggermente il pane."),
("Halve the tomato and rub the cut side over the bread so the pulp soaks in, or top with chopped tomato.","Taglia il pomodoro a metà e strofina il lato tagliato sul pane perché la polpa lo impregni, oppure aggiungi pomodoro a pezzetti."),
("Finish with olive oil, a pinch of salt and oregano.","Completa con olio, un pizzico di sale e origano."),
])
r('snack_orange_almonds','Orange & almonds','Arancia e mandorle','AE',3,'Snack','C','orange 2|almonds 30',None,[
("Peel the oranges and divide into segments (or pack them whole for work).","Sbuccia le arance e dividile in spicchi (o portale intere al lavoro)."),
("Serve with a small handful of almonds each.","Servi con una piccola manciata di mandorle a testa."),
])
r('snack_pear_parmesan','Pear with parmesan','Pera e parmigiano','AE',3,'Snack','C','pear 2|parmesan 40',None,[
("Core the pears and cut into wedges.","Togli il torsolo alle pere e tagliale a spicchi."),
("Break the parmesan into small chunks with a knife and serve together — a classic Italian pairing.","Spezza il parmigiano a scaglie con un coltello e servili insieme: un abbinamento classico italiano."),
])
r('snack_eggs_tomatoes','Boiled eggs & cherry tomatoes','Uova sode e pomodorini','AE',12,'Snack','C','egg 2|cherry_tomato 100|salt 1',None,[
("Lower the eggs into boiling water and cook for 9 minutes, then cool in cold water and peel.","Immergi le uova in acqua bollente e cuocile 9 minuti, poi raffreddale in acqua fredda e sgusciale."),
("Serve with the cherry tomatoes and a pinch of salt and pepper. Peeled eggs keep 2 days in the fridge.","Servi con i pomodorini e un pizzico di sale e pepe. Le uova sgusciate si conservano 2 giorni in frigo."),
])
r('snack_smoothie','Banana & berry smoothie','Frullato di banana e frutti di bosco','AE',5,'Snack','','banana 1|berries 100|milk 200',None,[
("Blend the banana, berries and milk until smooth (frozen berries make it colder and thicker).","Frulla banana, frutti di bosco e latte finché è liscio (con frutti di bosco surgelati viene più fresco e denso)."),
("Pour into glasses and drink straight away.","Versa nei bicchieri e bevi subito."),
])
r('snack_bresaola_rolls','Bresaola & rocket rolls','Involtini di bresaola e rucola','AE',5,'Snack','C','bresaola 60|rocket 20|parmesan 20|lemon 0.25',None,[
("Lay out the bresaola slices.","Stendi le fette di bresaola."),
("Put a few rocket leaves and a shaving of parmesan on each, add a drop of lemon juice and roll up tightly.","Metti su ciascuna qualche foglia di rucola e una scaglia di parmigiano, aggiungi una goccia di limone e arrotola stretto."),
])
r('snack_roasted_chickpeas','Crunchy roasted chickpeas','Ceci croccanti al forno','AE',35,'Snack','C','chickpeas 240|olive_oil 10|paprika 2|salt 1',None,[
("Heat the oven to 200°C. Drain, rinse and dry the chickpeas very well on a tea towel — dry chickpeas are crunchy chickpeas.","Scalda il forno a 200°C. Scola, sciacqua e asciuga benissimo i ceci con un canovaccio: ceci asciutti diventano croccanti."),
("Toss with the oil, paprika and salt and spread on a lined tray in one layer.","Condiscili con olio, paprika e sale e stendili in un solo strato su una teglia foderata."),
("Roast 25–30 minutes, shaking the tray halfway, until crisp. They crisp up more as they cool. Keep in a jar for 3 days.","Cuoci 25–30 minuti, scuotendo la teglia a metà, finché sono croccanti. Raffreddandosi lo diventano ancora di più. Si conservano in un barattolo per 3 giorni."),
])
r('snack_oat_cookies','Banana oat cookies (2 ingredients)','Biscotti di avena e banana','AE',25,'Snack','C','banana 1|oats 60|cinnamon 1',None,[
("Heat the oven to 180°C and line a tray. Mash the banana thoroughly with a fork.","Scalda il forno a 180°C e fodera una teglia. Schiaccia bene la banana con una forchetta."),
("Stir in the oats and cinnamon until evenly mixed; leave 5 minutes to firm up.","Unisci avena e cannella e mescola bene; lascia riposare 5 minuti perché si rassodi."),
("Shape into 6 small flat cookies and bake 15–18 minutes until golden at the edges. Cool on the tray — they firm up as they cool.","Forma 6 biscotti piccoli e piatti e cuoci 15–18 minuti finché sono dorati ai bordi. Lasciali raffreddare sulla teglia: si rassodano raffreddandosi."),
])
r('snack_mozzarella_tomatoes','Mozzarella & cherry tomatoes','Mozzarella e pomodorini','AE',3,'Snack','C','mozzarella 125|cherry_tomato 150|basil 0.2|olive_oil 5|salt 1',None,[
("Cut the mozzarella into chunks and halve the tomatoes.","Taglia la mozzarella a tocchetti e i pomodorini a metà."),
("Toss with torn basil, oil and a pinch of salt. For work, dress it just before eating.","Condisci con basilico spezzettato, olio e un pizzico di sale. Al lavoro, condiscila appena prima di mangiare."),
])
r('snack_pane_cioccolato','Bread with dark chocolate','Pane e cioccolato','AE',2,'Snack','C','bread 80|dark_chocolate 30',None,[
("Cut the bread into two pieces and break the chocolate into squares.","Taglia il pane in due pezzi e spezza il cioccolato a quadretti."),
("Eat them together, the Italian schoolchild's merenda — or warm the bread so the chocolate melts slightly.","Mangiali insieme, la classica merenda italiana; oppure scalda il pane perché il cioccolato si sciolga un po'."),
])
r('snack_avocado_cakes','Rice cakes with avocado','Gallette con avocado','AE',5,'Snack','','rice_cakes 4|avocado 1|lemon 0.5|chilli_flakes 0.25|salt 1',None,[
("Mash the avocado with lemon juice and salt.","Schiaccia l'avocado con succo di limone e sale."),
("Spread on the rice cakes and sprinkle with a pinch of chilli.","Spalmalo sulle gallette e cospargi con un pizzico di peperoncino."),
])
