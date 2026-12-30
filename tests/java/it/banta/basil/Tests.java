package it.banta.basil;

import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.*;

/**
 * Plain-JVM unit tests (no JUnit available offline). Run by build.sh; exits 1 on any failure.
 * Usage: java it.banta.basil.Tests <assets dir>
 */
public class Tests {
    static int run, failed;
    static String suite = "";

    static void check(boolean ok, String what) {
        run++;
        if (!ok) { failed++; System.out.println("  FAIL [" + suite + "] " + what); }
    }

    static void near(double a, double b, double tol, String what) { check(Math.abs(a - b) <= tol, what + " (got " + a + ", want " + b + ")"); }

    public static void main(String[] args) throws Exception {
        String A = args.length > 0 ? args[0] : "assets";
        Data.parse(new InputStreamReader(new FileInputStream(A + "/ingredients.txt"), "UTF-8"),
                new InputStreamReader(new FileInputStream(A + "/recipes.txt"), "UTF-8"));
        Data.parseItalian(new InputStreamReader(new FileInputStream(A + "/recipes_it.txt"), "UTF-8"));
        Data.parseSwaps(new InputStreamReader(new FileInputStream(A + "/substitutions.txt"), "UTF-8"));

        suite = "data"; data();
        suite = "nutrition"; nutrition();
        suite = "scaling"; scaling();
        suite = "units"; units();
        suite = "timers"; timers();
        suite = "importer"; importer();
        suite = "migration"; migration();
        suite = "kitchen"; kitchen();
        suite = "planner"; planner();
        suite = "cook&log"; cookLog();
        suite = "cook mode"; cookMode();
        suite = "training days"; trainingDays();
        suite = "gaps"; gapsTest();
        suite = "barcode"; barcode();
        suite = "open food facts"; off();
        suite = "importer fallbacks"; importerFallbacks();
        TestsV21.all();
        TestsV30.all();
        for (Runnable r : EXTRA) r.run();

        System.out.println("Tests: " + (run - failed) + "/" + run + " passed");
        if (failed > 0) System.exit(1);
    }

    /** Later phases register more suites here. */
    static final List<Runnable> EXTRA = new ArrayList<Runnable>();

    static void data() {
        check(Data.RECIPES.size() >= 226, "recipe count " + Data.RECIPES.size());
        int noIt = 0;
        for (Recipe r : Data.RECIPES) if (r.nameIt == null || r.nameIt.isEmpty() || r.stepsIt.size() != r.steps.size()) noIt++;
        check(noIt == 0, noIt + " recipes without full Italian text");
        for (Recipe r : Data.RECIPES) {
            double e = 4 * r.prot + 4 * r.carb + 9 * r.fat + 2 * r.fibre;
            if (r.kcal > 100) check(Math.abs(e - r.kcal) / r.kcal < 0.22, r.id + " energy adds up (" + Math.round(r.kcal) + " vs " + Math.round(e) + ")");
        }
    }

    static void nutrition() {
        Settings s = new Settings();
        s.sex = "f"; s.age = 26; s.weightKg = 62; s.heightCm = 168; s.activity = 1; s.weightGoal = "keep"; s.fitness = "none";
        // Mifflin–St Jeor: 10*62 + 6.25*168 - 5*26 - 161 = 1379; * 1.375 = 1896 -> 1900
        check(Nutrition.estimateKcal(s) == 1900, "estimate kcal " + Nutrition.estimateKcal(s));
        s.weightGoal = "lose";
        check(Nutrition.estimateKcal(s) == 1610, "lose goal -15% " + Nutrition.estimateKcal(s));
        s.weightGoal = "keep"; s.kcalCustom = 2200;
        check(Nutrition.targets(s).kcal == 2200, "custom target wins");
        s.kcalCustom = 0;
        Nutrition.Targets t = Nutrition.targets(s);
        near(t.protMin, Math.max(0.9 * 62, s.proteinTarget()), 0.01, "protein minimum");
        near(t.carbLo, 1900 * 0.45 / 4, 0.01, "carb low");
        // a day exactly on target has (almost) no penalty
        Nutrition.Nut n = new Nutrition.Nut();
        n.kcal = t.kcal; n.prot = t.protMin; n.carb = (t.carbLo + t.carbHi) / 2; n.fat = (t.fatLo + t.fatHi) / 2;
        n.fibre = t.fibreMin; n.sugar = t.sugarMax / 2; n.salt = 3; n.fv = t.fvMin;
        check(Nutrition.penalty(n, t, 1) < 0.05, "on-target penalty " + Nutrition.penalty(n, t, 1));
        n.fv = 0;
        check(Nutrition.penalty(n, t, 1) > 1.0, "no veg is penalised");
        // ingredient-level nutrition scales linearly
        Ing pasta = Data.ING.get("spaghetti");
        near(Nutrition.of(pasta, 200).kcal, pasta.kcal * 2, 0.01, "200 g pasta energy");
        // balancing helps on average
        long mon = Planner.mondayOf(new GregorianCalendar(2026, 11, 14, 12, 0).getTimeInMillis());
        double off = 0, on = 0;
        for (int i = 0; i < 10; i++) {
            Settings a = new Settings(); a.breakfast = true; a.balanced = false;
            Settings b = new Settings(); b.breakfast = true; b.balanced = true;
            off += weekScore(a, Planner.generate(a, null, new Random(i), mon));
            on += weekScore(b, Planner.generate(b, null, new Random(i), mon));
        }
        check(on > off + 10, "balanced planning scores higher (" + Math.round(on / 10) + " vs " + Math.round(off / 10) + ")");
    }

    static double weekScore(Settings s, Plan p) {
        Nutrition.Targets t = Nutrition.targets(s);
        double sum = 0;
        for (int d = 0; d < 7; d++) { double[] sh = new double[1]; Nutrition.Nut n = Nutrition.day(p, d, sh); sum += Nutrition.score(Nutrition.penalty(n, t, sh[0])); }
        return sum / 7;
    }

    static void scaling() {
        check(Data.step("Add {600 ml} water", 2).equals("Add 600 ml water"), "2 servings unchanged");
        check(Data.step("Add {600 ml} water", 4).equals("Add 1.2 l water"), "4 servings: " + Data.step("Add {600 ml} water", 4));
        check(Data.step("Add {150 g} flour", 1).equals("Add 75 g flour"), "1 serving halves: " + Data.step("Add {150 g} flour", 1));
        check(Data.step("Add {1000 ml} water", 3).equals("Add 1.5 l water"), "litres: " + Data.step("Add {1000 ml} water", 3));
    }

    static void units() {
        check(Data.qty(1500, "g").equals("1.5 kg"), "g -> kg");
        check(Data.qty(250, "ml").equals("250 ml"), "ml stays");
        check(Data.qty(2000, "ml").equals("2 l"), "ml -> l");
        check(Data.qty(3, "pc").equals("3"), "pieces");
        // the same ingredient across recipes merges into one shopping line
        Settings s = new Settings();
        Plan p = new Plan();
        p.start = Planner.mondayOf(System.currentTimeMillis());
        p.days.get(0).add(new Slot("D", "spaghetti_pomodoro", false));
        p.days.get(1).add(new Slot("D", "aglio_olio", false));
        List<Line> lines = Shopping.build(s, p);
        int spag = 0; double qty = 0;
        for (Line l : lines) if (l.ing.id.equals("spaghetti")) { spag++; qty = l.qty; }
        double want = 0;
        for (String rid : new String[]{"spaghetti_pomodoro", "aglio_olio"})
            for (Item it : Data.BY_ID.get(rid).items) if (it.id.equals("spaghetti")) want += it.qty * s.people / 2.0;
        check(spag == 1, "spaghetti merged into one line (" + spag + ")");
        near(qty, want, 0.5, "merged spaghetti quantity");
    }

    static void timers() {
        check(Data.stepMinutes("Simmer for 15 minutes") == 15, "15 minutes");
        check(Data.stepMinutes("Cuoci per 20 minuti") == 20, "20 minuti");
        check(Data.stepMinutes("Rest 1 hour") == 60, "1 hour");
        check(Data.stepMinutes("Lascia riposare 2 ore") == 120, "2 ore");
        check(Data.stepMinutes("Bake 25–30 min") == 25 || Data.stepMinutes("Bake 25–30 min") == 30, "range");
        check(Data.stepMinutes("Serve hot") == 0, "no time");
    }

    static void importer() {
        String html = "<html><head><script type=\"application/ld+json\">{\"@context\":\"https://schema.org\",\"@graph\":[{\"@type\":\"WebPage\"},"
                + "{\"@type\":\"Recipe\",\"name\":\"Pasta e ceci\",\"recipeYield\":\"4 servings\",\"totalTime\":\"PT40M\","
                + "\"recipeIngredient\":[\"320 g pasta corta\",\"400 g ceci in scatola\",\"2 spicchi di aglio\",\"1 rametto di rosmarino\",\"30 ml olio extravergine\"],"
                + "\"recipeInstructions\":[{\"@type\":\"HowToStep\",\"text\":\"Rosolate l'aglio nell'olio.\"},{\"@type\":\"HowToStep\",\"text\":\"Aggiungete i ceci e cuocete 10 minuti.\"}]}]}"
                + "</script></head><body>blog filler</body></html>";
        Importer.Parsed p = Importer.parse(html, "https://example.it/ricetta");
        check(p != null, "JSON-LD recipe found in @graph");
        if (p != null) {
            check(p.name.equals("Pasta e ceci"), "name");
            check(p.servings == 4, "servings " + p.servings);
            check(p.minutes == 40, "minutes " + p.minutes);
            check(p.ingredients.size() == 5, "ingredients " + p.ingredients.size());
            check(p.steps.size() == 2, "steps " + p.steps.size());
        }
        Importer.Match m = Importer.match("400 g ceci in scatola");
        check("chickpeas".equals(m.id) && Math.abs(m.qty - 400) < 1, "chickpeas 400 g (" + m.id + " " + m.qty + ")");
        m = Importer.match("2 cloves garlic");
        check("garlic".equals(m.id) && Math.abs(m.qty - 2) < 0.01, "garlic 2 (" + m.id + " " + m.qty + ")");
        m = Importer.match("1 x 400g can chopped tomatoes");
        check("chopped_tom".equals(m.id) && Math.abs(m.qty - 400) < 1, "tin of tomatoes (" + m.id + " " + m.qty + ")");
        check(Importer.parse("<html><body>no recipe here</body></html>", "https://x.y") == null, "no recipe -> null");
    }

    static void migration() {
        // v1.9 formats as they were stored in SharedPreferences
        Map<String, FridgeItem> f = Legacy.fridge("{\"carrot\":[300,1765000000000],\"egg\":[4.0,1765100000000]}");
        check(f.size() == 2 && f.get("carrot").qty == 300 && f.get("egg").added == 1765100000000L, "fridge");
        check(f.get("carrot").expires == 0, "old fridge rows have no expiry");
        Map<String, FridgeItem> back = Legacy.fridge(Legacy.fridgeJson(f));
        check(back.get("egg").qty == 4 && back.get("carrot").added == 1765000000000L, "fridge round-trip");
        List<Nutrition.Entry> log = Legacy.foodLog("[[\"20261214\",\"L\",\"Dal\",\"plan:20261214:L\",1765700000000,520.5,22,80,12,14,6,1.2,300]]");
        check(log.size() == 1 && log.get(0).n.kcal == 520.5 && log.get(0).meal.equals("L") && log.get(0).n.fv == 300, "food log row");
        check(Legacy.history("[[\"dal\",1765700000000,4],[\"carbonara\",1765800000000]]").size() == 2, "history (rating optional)");
        check(Legacy.history("[[\"carbonara\",1765800000000]]").get(0).stars == 0, "missing rating = 0");
        check(Legacy.freezer("[[\"dal\",3,1765700000000]]").get(0).portions == 3, "freezer");
        check(Legacy.water("{\"20261214\":5}").get("20261214") == 5, "water");
        check(Legacy.weights("[[1765700000000,61.4]]").get(0)[1] == 61.4, "weights");
        check(Legacy.doubles("{\"lidl:spaghetti\":0.89}").get("lidl:spaghetti") == 0.89, "own prices");
        check(Legacy.strings("[\"Produce\",\"Bakery\"]").size() == 2, "aisle order");
        List<Recipe> rs = Legacy.recipes("[{\"id\":\"my1\",\"name\":\"Nonna's soup\",\"meals\":\"LD\",\"time\":40,\"pack\":\"W\",\"items\":[[\"carrot\",200],[\"unknown_thing\",5]],\"steps\":[\"Chop\",\"Simmer\"]}]");
        check(rs.size() == 1 && rs.get(0).items.size() == 1 && rs.get(0).steps.size() == 2, "custom recipe (unknown ingredient dropped)");
        // plan: old format (no new fields) reads, new fields round-trip
        Plan p = Legacy.plan("{\"created\":1765700000000,\"start\":1765753200000,\"days\":[[{\"meal\":\"L\",\"rid\":\"dal\",\"locked\":true,\"leftover\":true}],[{\"meal\":\"D\",\"rid\":null,\"skip\":true}],[],[],[],[],[]]}");
        check(p != null && p.days.get(0).get(0).locked && p.days.get(0).get(0).leftover && p.days.get(1).get(0).rid == null, "v1.9 plan");
        check(p.days.get(0).get(0).srcDay == -1 && !p.days.get(0).get(0).cooked, "new slot fields default");
        p.days.get(0).get(0).cooked = true; p.days.get(0).get(0).extra = 2; p.days.get(1).get(0).srcDay = 0;
        Plan q = Legacy.plan(Legacy.planJson(p));
        check(q.days.get(0).get(0).cooked && q.days.get(0).get(0).extra == 2 && q.days.get(1).get(0).srcDay == 0 && q.start == p.start, "plan round-trip with new fields");
        List<Nutrition.Entry> dup = Legacy.foodLog("[[\"20261214\",\"L\",\"A\",\"\",1000,1,0,0,0,0,0,0,0],[\"20261214\",\"D\",\"B\",\"\",1000,2,0,0,0,0,0,0,0],[\"20261214\",\"D\",\"C\",\"\",1000,3,0,0,0,0,0,0,0]]");
        List<Nutrition.Entry> uq = Legacy.uniqueTimes(dup);
        Set<Long> times = new HashSet<Long>(); for (Nutrition.Entry x : uq) times.add(x.time);
        check(uq.size() == 3 && times.size() == 3, "same-millisecond entries all kept with unique times");
        check(Legacy.plan("not json") == null && Legacy.fridge("garbage").isEmpty(), "corrupt values don't crash");
    }

    static void kitchen() {
        Settings s = new Settings();
        long mon = Planner.mondayOf(new GregorianCalendar(2026, 11, 7, 12, 0).getTimeInMillis());
        Plan p = Planner.generate(s, null, new Random(1), mon);
        Map<String, FridgeItem> f = Kitchen.rollover(s, p, new HashMap<String, FridgeItem>(), new HashSet<String>(), mon + 7 * 86400000L);
        check(!f.isEmpty(), "leftovers after a week of shopping");
        for (FridgeItem x : f.values()) check(x.qty > 0, "positive leftover " + x.id);
        FridgeItem e = new FridgeItem("carrot", 100, 1000);
        e.expires = 5000;
        check(Kitchen.useBy(e) == 5000, "explicit expiry wins");
    }

    static void planner() {
        Settings s = new Settings();
        s.diet = "vegetarian";
        long mon = Planner.mondayOf(System.currentTimeMillis());
        Plan p = Planner.generate(s, null, new Random(3), mon);
        int meat = 0, ready = 0;
        for (List<Slot> d : p.days) for (Slot sl : d) {
            Recipe r = Data.BY_ID.get(sl.rid);
            if (r == null) continue;
            if (r.flags.contains("M") || r.flags.contains("F")) meat++;
            if (r.ready) ready++;
        }
        check(meat == 0, "vegetarian plan has no meat or fish (" + meat + ")");
        check(ready == 0, "ready meals never auto-planned");
    }

    static void cookLog() {
        Settings s = new Settings();
        s.people = 2;
        Plan p = new Plan();
        p.start = Planner.mondayOf(System.currentTimeMillis());
        Slot din = new Slot("D", "dal", false);
        Slot lunch = new Slot("L", "dal", false); lunch.leftover = true;      // classic next-day leftover
        Slot extra = new Slot("D", "dal", true); extra.srcDay = 0;            // user-linked extra portion on Thursday
        p.days.get(0).add(din); p.days.get(1).add(lunch); p.days.get(3).add(extra);
        check(Kitchen.linked(p, 0, din).size() == 2, "dinner feeds the leftover lunch and the linked extra (" + Kitchen.linked(p, 0, din).size() + ")");
        check(Kitchen.fromEarlier(p, 1, lunch) && Kitchen.fromEarlier(p, 3, extra) && !Kitchen.fromEarlier(p, 0, din), "eaten-from-earlier slots");
        check(Kitchen.cookPortions(s, p, 0, din) == 6, "6 portions cooked once");
        Recipe dal = Data.BY_ID.get("dal");
        double lentils = 0; for (Item it : dal.items) if (it.id.equals("red_lentils")) lentils = it.qty;
        Map<String, Double> use = Kitchen.cookAmounts(s, p, 0, din);
        near(use.get("red_lentils"), lentils * 3, 0.01, "amounts scale to all portions");
        // shopping counts the dish once in total and drops it after cooking
        double before = Shopping.needs(s, p, null).get("red_lentils");
        near(before, lentils * 3, 0.01, "shopping counts every portion once");
        Map<String, FridgeItem> f = new HashMap<String, FridgeItem>();
        f.put("red_lentils", new FridgeItem("red_lentils", 500, 1));
        f.put("onion", new FridgeItem("onion", 10, 1));
        Map<String, Double> taken = Kitchen.deduct(f, use);
        near(taken.get("red_lentils"), lentils * 3, 0.01, "deducted the used lentils");
        check(!f.containsKey("onion") || f.get("onion").qty < 10, "onion used up or reduced");
        Kitchen.markCooked(p, 0, din);
        check(din.cooked && lunch.cooked && extra.cooked, "whole session marked cooked");
        check(!Shopping.needs(s, p, null).containsKey("red_lentils"), "cooked meals leave the shopping list");
        // use it up
        Map<String, FridgeItem> fr = new HashMap<String, FridgeItem>();
        for (Item it : dal.items) fr.put(it.id, new FridgeItem(it.id, it.qty * 2, System.currentTimeMillis()));
        Kitchen.Stock st = Kitchen.stock(dal, s, fr, System.currentTimeMillis());
        check(st.have == st.total && st.missing.isEmpty() && st.score >= 1, "everything at home -> 100%");
        Kitchen.Stock none = Kitchen.stock(dal, s, new HashMap<String, FridgeItem>(), System.currentTimeMillis());
        check(none.have == 0 && none.missing.size() == none.total, "nothing at home -> all missing");
        FridgeItem old = new FridgeItem("red_lentils", 400, System.currentTimeMillis()); old.expires = System.currentTimeMillis() + 86400000L;
        Map<String, FridgeItem> one = new HashMap<String, FridgeItem>(); one.put("red_lentils", old);
        check(Kitchen.stock(dal, s, one, System.currentTimeMillis()).urgent, "expiring item flags the recipe as urgent");
    }

    static void cookMode() {
        check(Data.stepTimes("Simmer 10 minutes, then rest 5 min").equals(java.util.Arrays.asList(10, 5)), "two timers in order " + Data.stepTimes("Simmer 10 minutes, then rest 5 min"));
        check(Data.stepTimes("Cuoci 25–30 minuti").equals(java.util.Arrays.asList(25)), "range uses shorter end");
        check(Data.stepTimes("Lascia lievitare 2 ore").equals(java.util.Arrays.asList(120)), "2 ore");
        check(Data.stepTimes("Bake for half an hour").equals(java.util.Arrays.asList(30)), "half an hour");
        check(Data.stepTimes("Cuoci per mezz'ora").equals(java.util.Arrays.asList(30)), "mezz'ora");
        check(Data.stepTimes("Leave for an hour").equals(java.util.Arrays.asList(60)), "an hour");
        check(Data.stepTimes("Serve with lemon").isEmpty(), "no times");
        check(Data.stepTimes("Cook 3 minutes, stir, cook 3 minutes more").size() == 1, "duplicates collapse");
        // lead times
        Recipe oats = Data.BY_ID.get("overnight_oats");
        int[] at = new int[1];
        check(oats != null && Data.leadHours(oats, at) >= 8 && at[0] >= 0, "overnight oats need advance prep (" + (oats == null ? -1 : Data.leadHours(oats, at)) + "h)");
        Recipe quick = Data.BY_ID.get("aglio_olio");
        check(Data.leadHours(quick, null) == 0, "aglio e olio needs no advance prep");
        int with = 0; for (Recipe r : Data.RECIPES) if (Data.leadHours(r, null) > 0) with++;
        check(with >= 3 && with < 30, "a sensible number of recipes need lead time (" + with + ")");
        // fractional scaling
        check(Data.step("Add {200 g} rice", 2.5).equals("Add 250 g rice"), "2.5 servings: " + Data.step("Add {200 g} rice", 2.5));
        check(Data.step("Add {200 g} rice", 2).equals(Data.step("Add {200 g} rice", 2.0)), "int and double agree");
    }

    static void trainingDays() {
        Settings s = new Settings();
        s.sex = "f"; s.age = 26; s.weightKg = 62; s.heightCm = 168; s.activity = 1;
        int base = Nutrition.targets(s).kcal;
        check(Nutrition.targets(s, 400, 45, true).kcal == base, "off by default");
        s.trainingDays = true;
        Nutrition.Targets tr = Nutrition.targets(s, 420, 50, true), rest = Nutrition.targets(s, 120, 0, false);
        check(tr.dayType == 1 && rest.dayType == 0, "day types");
        check(tr.kcal > base && rest.kcal < base, "training more, rest less (" + tr.kcal + " / " + base + " / " + rest.kcal + ")");
        near(tr.protMin, 1.6 * 62, 0.01, "training protein 1.6 g/kg");
        near(rest.protMin, Math.max(0.9 * 62, 1.2 * 62), 0.01, "rest protein 1.2 g/kg");
        check(Nutrition.targets(s, -1, 0, false).dayType == -1, "no watch data: unchanged");
        s.fitness = "muscle";
        near(Nutrition.targets(s, 420, 50, true).protMin, 2.0 * 62, 0.01, "muscle goal 2 g/kg on training days");
    }

    static Nutrition.Entry ent(String day, double kcal, double prot, double fibre, double fv) {
        Nutrition.Entry e = new Nutrition.Entry();
        e.day = day; e.meal = "L"; e.name = "x"; e.ref = ""; e.time = day.hashCode();
        e.n.kcal = kcal; e.n.prot = prot; e.n.fibre = fibre; e.n.fv = fv;
        return e;
    }

    static void gapsTest() {
        Settings s = new Settings(); s.weightKg = 62;
        Nutrition.Targets t = Nutrition.targets(s);
        long today = new GregorianCalendar(2026, 11, 14, 12, 0).getTimeInMillis();
        List<Nutrition.Entry> log = new ArrayList<Nutrition.Entry>();
        Map<String, Integer> water = new HashMap<String, Integer>();
        for (int i = 0; i < 6; i++) {
            String k = Nutrition.dayKey(today - i * 86400000L);
            log.add(ent(k, t.kcal, t.protMin * 0.6, t.fibreMin, t.fvMin));      // protein low every day
            water.put(k, 2);
        }
        List<Nutrition.Gap> g = Nutrition.gaps(log, water, t, today);
        Set<String> what = new HashSet<String>(); for (Nutrition.Gap x : g) what.add(x.what);
        check(what.contains("protein") && what.contains("water"), "recurring protein and water gaps " + what);
        check(!what.contains("fibre") && !what.contains("fv"), "fibre and veg fine");
        List<Nutrition.Entry> few = new ArrayList<Nutrition.Entry>(log.subList(0, 3));
        check(Nutrition.gaps(few, null, t, today).isEmpty(), "needs at least 4 logged days");
    }

    /** Draws an EAN-13 into a luminance buffer with noise and blur; optionally rotated 90 degrees. */
    static byte[] render(String code, int scale, int w, int h, boolean rotate, long seed) {
        boolean[] mods = Barcode.modules13(code);
        Random rnd = new Random(seed);
        int[] row = new int[w];
        int start = (w - mods.length * scale) / 2;
        for (int x = 0; x < w; x++) {
            int m = (x - start) / scale;
            boolean dark = x >= start && m < mods.length && mods[m];
            row[x] = dark ? 40 : 215;
        }
        int[] blur = new int[w];
        for (int x = 0; x < w; x++) blur[x] = (row[Math.max(0, x - 1)] + row[x] + row[Math.min(w - 1, x + 1)]) / 3;
        int W = rotate ? h : w, H = rotate ? w : h;
        byte[] img = new byte[W * H];
        for (int yy = 0; yy < h; yy++) for (int x = 0; x < w; x++) {
            int v = Math.max(0, Math.min(255, blur[x] + rnd.nextInt(41) - 20 + (x * 30 / w)));
            if (rotate) img[x * W + yy] = (byte) v; else img[yy * W + x] = (byte) v;
        }
        return img;
    }

    static void barcode() {
        check(Barcode.checksum("8001505005707"), "valid EAN-13 checksum");
        check(!Barcode.checksum("8001505005708"), "invalid checksum rejected");
        check(Barcode.checksum("96385074"), "valid EAN-8 checksum");
        check("0036000291452".equals(Barcode.normalise("036000291452")), "UPC-A typed -> EAN-13");
        check(Barcode.normalise("1234") == null, "garbage typed -> null");
        String[] codes = {"8001505005707", "3017620422003", "5000159407236", "0036000291452"};
        for (String c : codes) {
            byte[] img = render(c, 3, 640, 120, false, c.hashCode());
            check(c.equals(Barcode.decode(img, 640, 120, 640)), "decode rows " + c + " -> " + Barcode.decode(img, 640, 120, 640));
            byte[] rot = render(c, 3, 640, 120, true, c.hashCode() + 1);
            check(c.equals(Barcode.decode(rot, 120, 640, 120)), "decode columns " + c);
        }
        byte[] small = render("8001505005707", 2, 400, 80, false, 7);
        check("8001505005707".equals(Barcode.decode(small, 400, 80, 400)), "2 px per module");
        byte[] blank = new byte[640 * 120];
        Arrays.fill(blank, (byte) 200);
        check(Barcode.decode(blank, 640, 120, 640) == null, "blank frame -> null");
        Random r = new Random(1);
        byte[] noise = new byte[640 * 120];
        int falsePos = 0;
        for (int k = 0; k < 20; k++) { r.nextBytes(noise); if (Barcode.decode(noise, 640, 120, 640) != null) falsePos++; }
        check(falsePos == 0, "random noise gives no code (" + falsePos + ")");
    }

    static void off() {
        String json = "{\"code\":\"8001234567890\",\"status\":1,\"product\":{\"code\":\"8001234567890\",\"product_name\":\"Ceci lessati\",\"product_name_en\":\"Cooked chickpeas\","
                + "\"brands\":\"Valfrutta, Conserve Italia\",\"quantity\":\"400 g\",\"serving_quantity\":\"120\","
                + "\"nutriments\":{\"energy-kcal_100g\":119,\"proteins_100g\":7.1,\"carbohydrates_100g\":15.6,\"sugars_100g\":0.5,\"fat_100g\":2.4,\"fiber_100g\":5.8,\"salt_100g\":0.5}}}";
        Food.Product it = Food.parse(json, "8001234567890", true);
        check(it != null && it.name.equals("Ceci lessati") && it.brand.equals("Valfrutta"), "Italian name, first brand");
        Food.Product en = Food.parse(json, "8001234567890", false);
        check(en.name.equals("Cooked chickpeas"), "English name");
        near(it.per100.kcal, 119, 0.01, "kcal/100 g");
        near(it.servingG, 120, 0.01, "serving size");
        check("chickpeas".equals(it.ing), "matched to Basil's chickpeas (" + it.ing + ")");
        Nutrition.Nut n = it.forGrams(200);
        near(n.kcal, 238, 0.01, "200 g energy");
        near(n.fv, 200, 0.01, "chickpeas count as veg portions");
        Food.Product back = Food.Product.fromCache(it.toJson(), it.ing);
        near(back.per100.prot, 7.1, 0.001, "cache round-trip");
        check(Food.parse("{\"status\":0,\"status_verbose\":\"product not found\"}", "1", true) == null, "unknown product -> null");
        String kj = "{\"status\":1,\"product\":{\"product_name\":\"Biscotti\",\"nutriments\":{\"energy_100g\":2000,\"sodium_100g\":0.2}}}";
        Food.Product k = Food.parse(kj, "1", false);
        near(k.per100.kcal, 2000 / 4.184, 0.1, "kJ-only converted");
        near(k.per100.salt, 0.5, 0.001, "sodium -> salt");
    }

    static void importerFallbacks() {
        String micro = "<html><body><nav>Home | Recipes</nav><div itemscope itemtype=\"https://schema.org/Recipe\">"
                + "<h1 itemprop=\"name\">Lemon chicken</h1><meta itemprop=\"totalTime\" content=\"PT45M\"><span itemprop=\"recipeYield\">Serves 4</span>"
                + "<ul><li itemprop=\"recipeIngredient\">600 g chicken thighs</li><li itemprop=\"recipeIngredient\">2 lemons</li><li itemprop=\"recipeIngredient\">3 cloves garlic</li></ul>"
                + "<div itemprop=\"recipeInstructions\"><ol><li>Heat the oven to 200C.</li><li>Roast for 40 minutes.</li></ol></div></div>"
                + "<script>var ads = 1;</script><footer>Subscribe!</footer></body></html>";
        Importer.Parsed p = Importer.parse(micro, "https://www.example.com/lemon-chicken");
        check(p != null && p.name.equals("Lemon chicken"), "microdata name");
        if (p != null) {
            check(p.ingredients.size() == 3 && p.steps.size() == 2, "microdata ingredients/steps " + p.ingredients.size() + "/" + p.steps.size());
            check(p.servings == 4 && p.minutes == 45, "microdata yield/time " + p.servings + "/" + p.minutes);
            check(p.host.equals("example.com"), "host");
        }
        String plain = "<html><head><meta property=\"og:title\" content=\"Pasta e fagioli della nonna\"></head><body>"
                + "<p>My grandmother used to make this every Sunday... (long story)</p>"
                + "<h2>Ingredienti</h2><ul><li>200 g di pasta mista</li><li>400 g di borlotti</li><li>1 cipolla</li></ul>"
                + "<h2>Procedimento</h2><p>Soffriggi la cipolla.</p><p>Aggiungi i fagioli e cuoci 20 minuti.</p><p>Unisci la pasta.</p>"
                + "<h2>Commenti</h2><p>Buonissima!</p></body></html>";
        p = Importer.parse(plain, "https://blog.example.it/pasta");
        check(p != null && p.name.startsWith("Pasta e fagioli"), "heading fallback name");
        if (p != null) {
            check(p.ingredients.size() == 3, "heading fallback ingredients " + p.ingredients.size());
            check(p.steps.size() == 3, "steps stop at the next heading (" + p.steps.size() + ")");
            check(!p.steps.toString().contains("Buonissima"), "comments are not steps");
        }
        check(Importer.stripFiller("<p>a</p><script>x()</script><!-- c --><p>b</p>").replaceAll("\\s+", "").equals("<p>a</p><p>b</p>"), "filler stripped");
    }
}
