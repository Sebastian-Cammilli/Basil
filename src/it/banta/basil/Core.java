package it.banta.basil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.*;

/* ---------- Model ---------- */

class Ing {
    String id, name, nameIt, cat, unit, flags;
    double pack, price, kcal, prot;
    double carb, fat, fibre, sugar, salt, fv; // same basis as kcal; fv = grams of fruit/veg
}

class Item {
    String id;
    double qty;
    Item(String id, double qty) { this.id = id; this.qty = qty; }
}

class Recipe {
    String id, name, nameIt, meals, cuisine, pack = "";
    String forkOf;   // id of the built-in recipe this one was duplicated from
    int time;
    final List<Item> items = new ArrayList<Item>();
    final List<String> steps = new ArrayList<String>();
    final List<String> stepsIt = new ArrayList<String>();
    String flags = "";
    double kcal, prot, cost; // per serving; cost in EUR at price index 1.00
    double carb, fat, fibre, sugar, salt, fv; // per serving
    boolean custom;
    boolean ready;  // supermarket ready meal: never planned automatically
    String source;  // credit for adapted / imported recipes
    /** Imported lines Basil couldn't link to an ingredient: their allergens and diet flags are unknown until checked. */
    final List<String> unverified = new ArrayList<String>();
}

class Store {
    final String id, name;
    final double index;
    Store(String id, String name, double index) { this.id = id; this.name = name; this.index = index; }
}

class Settings {
    String diet = "omnivore";
    Set<String> excl = new LinkedHashSet<String>();
    Set<String> dislikes = new LinkedHashSet<String>();
    Set<String> stores = new LinkedHashSet<String>();
    Set<String> pantry = new LinkedHashSet<String>(Arrays.asList("salt", "pepper", "olive_oil"));
    Set<String> favs = new LinkedHashSet<String>();
    int people = 2;
    boolean breakfast = false, lunch = true, dinner = true;
    int weekdayMax = 45; // 0 = no limit
    String activeStore = "";
    boolean onboarded = false;
    boolean budget = false;
    String theme = "system"; // system | light | dark
    int accent = 0;
    String lang = "auto";    // auto | en | it
    Set<Integer> workDays = new TreeSet<Integer>(); // 0=Mon..6=Sun: lunch is packed
    boolean workCold = false;  // true = no microwave at work
    int workLunches = 1;       // packed lunches per work day (0 = buy lunch at work)
    boolean leftovers = true;  // cook extra at dinner for the next day's packed lunch
    Set<String> hidden = new LinkedHashSet<String>(); // recipes the user never wants suggested
    Set<String> useUp = new LinkedHashSet<String>();  // ingredients at home to use first
    boolean seasonal = true;                          // favour produce in season in Italy
    boolean snackMorning = false, snackEvening = false;
    boolean batch = false;       // batch-cook work lunches (one dish covers 2–3 work days)
    boolean keepsWell = false;   // favour ingredients that store well (tins, grains, frozen)
    boolean bulkStaples = false; // shopping list: stock up staples for 4 weeks
    String fitness = "none";     // none | muscle | cut
    int weightKg = 70;
    // nutrition
    String sex = "x";            // f | m | x (prefer not to say: average of both formulas)
    int age = 30, heightCm = 170;
    int activity = 1;            // 0 sedentary .. 3 very active
    String weightGoal = "keep";  // keep | lose | gain
    int kcalCustom = 0;          // 0 = estimate
    boolean balanced = true;     // planner balances each day's nutrition
    boolean trainingDays = false; // different targets on training and rest days (needs watch data)
    boolean gapFlags = true;      // show recurring nutrient-gap notes
    boolean remindLead = true;   // advance-prep reminders (soak, marinate, thaw)
    boolean hcMeals = true;      // send logged meals & water to Health Connect
    boolean hcActivity = false;  // daily calorie target follows watch activity

    // runtime data loaded alongside settings (stored under separate keys)
    Map<String, Double> fridge = new HashMap<String, Double>();      // ingredient id -> quantity at home
    Set<String> fridgeUrgent = new HashSet<String>();                 // fridge items close to use-by
    Map<String, Double> ratings = new HashMap<String, Double>();     // recipe id -> average stars
    Set<String> recent = new HashSet<String>();                      // cooked in the last 14 days
    Map<String, Double> ownPrices = new HashMap<String, Double>();   // "store:ingredient" -> price per pack
    List<String> aisleOrder = new ArrayList<String>();               // custom category order
    boolean planFromFridge = true;
    boolean remindPrep = false, remindDinner = false;
    int prepTime = 20 * 60, dinnerTime = 17 * 60 + 30;               // minutes after midnight

    double proteinTarget() { return fitness.equals("muscle") ? weightKg * 1.8 : fitness.equals("cut") ? weightKg * 2.0 : 0; }
    Set<String> religion = new LinkedHashSet<String>(); // halal, kosher
    Set<String> style = new LinkedHashSet<String>();    // lowcarb, light, protein (hard filters)
    int veggieDays = 0;     // vegetarian days per week
    int fishPerWeek = 0;    // target fish/seafood meals per week
    boolean loveSpicy = false;
    Set<String> cuisinesLove = new LinkedHashSet<String>();
    Set<String> cuisinesAvoid = new LinkedHashSet<String>();
    Map<String, String> catStore = new LinkedHashMap<String, String>(); // aisle → store id for a split shop ("" or missing = main shop)

    static final int[] VEGGIE_ORDER = {0, 2, 4, 6, 1, 3, 5}; // Mon, Wed, Fri, Sun, Tue, Thu, Sat
    boolean veggieDay(int d) {
        for (int i = 0; i < Math.min(7, veggieDays); i++) if (VEGGIE_ORDER[i] == d) return true;
        return false;
    }
    static boolean isMain(String meal) { return meal.equals("L") || meal.equals("D"); }
    static boolean isSnack(String meal) { return meal.equals("A") || meal.equals("E"); }

    boolean workLunch(int day, String meal) { return (meal.equals("L") || meal.equals("A")) && workDays.contains(day); }

    boolean packable(Recipe r) {
        return workCold ? r.pack.contains("C") : (r.pack.contains("C") || r.pack.contains("W"));
    }

    int servings(int day, Slot sl) { return sl.serv > 0 ? sl.serv : workLunch(day, sl.meal) ? workLunches : people; }

    /** Days the shopping list covers (0 = Monday of the plan … 6): a partial-week shop, e.g. a mid-week top-up. */
    int shopFrom = 0, shopTo = 6;
    long shopStart;   // the plan week the window was chosen for: a new week shops for every day again
    boolean shopDay(Plan p, int d) {
        if (p == null || p.start != shopStart) return true;
        return d >= Math.max(0, shopFrom) && d <= Math.min(6, Math.max(shopFrom, shopTo));
    }

    Set<Character> blocked() {
        Set<Character> b = new HashSet<Character>();
        if (diet.equals("pescatarian")) add(b, "MP");
        else if (diet.equals("vegetarian")) add(b, "MPFS");
        else if (diet.equals("vegan")) add(b, "MPFSDEH");
        for (String e : excl) {
            if (e.equals("F")) add(b, "FS"); else add(b, e);
        }
        if (religion.contains("halal")) add(b, "P");
        if (religion.contains("kosher")) add(b, "PS");
        return b;
    }
    private static void add(Set<Character> b, String s) { for (char c : s.toCharArray()) b.add(c); }

    List<String> meals() {
        List<String> m = new ArrayList<String>();
        if (breakfast) m.add("B");
        if (snackMorning) m.add("A");
        if (lunch) m.add("L");
        if (snackEvening) m.add("E");
        if (dinner) m.add("D");
        return m;
    }
}

class Slot {
    String meal; // B L D
    String rid;
    boolean locked, skip, leftover, batch, freezer;
    boolean cooked;   // cooked & deducted from the kitchen via Cook & Log
    int srcDay = -1;  // extra portion cooked on this day (user-linked leftovers)
    int extra;        // on the cooking slot: number of extra portions made for later slots
    int serv;         // servings for this one meal (guests, someone away); 0 = the usual number
    Slot(String meal, String rid, boolean locked) { this.meal = meal; this.rid = rid; this.locked = locked; }
}

class Plan {
    int month = 0; // month used for seasonality (transient)
    long created;
    long start; // millis of the Monday the plan starts on
    final List<List<Slot>> days = new ArrayList<List<Slot>>();
    Plan() { for (int i = 0; i < 7; i++) days.add(new ArrayList<Slot>()); }
}

/* ---------- Data ---------- */

/** A swap that works in most recipes (assets/substitutions.txt). */
class Swap {
    String from, to, note, noteIt;
    double ratio; // grams of "to" per gram of "from"
}

final class Data {
    static final Map<String, List<Swap>> SWAPS = new HashMap<String, List<Swap>>();

    /**
     * The week as plain text to share (messages, notes): one block per day, each planned meal with its recipe,
     * leftovers, freezer portions, packed lunches and per-meal servings marked. Same output as core.js B.weekText.
     */
    static String weekText(Plan p, Settings s) {
        StringBuilder sb = new StringBuilder("🌿 Basil · " + Tr.t("Week plan") + "\n");
        for (int d = 0; d < 7 && d < p.days.size(); d++) {
            StringBuilder day = new StringBuilder();
            for (Slot sl : p.days.get(d)) {
                String what;
                if (sl.skip) what = Tr.t("eating out");
                else {
                    Recipe r = sl.rid == null ? null : BY_ID.get(sl.rid);
                    if (r == null) continue;
                    what = name(r);
                    if (sl.freezer) what += " (" + Tr.t("from the freezer") + ")";
                    else if (sl.leftover || sl.srcDay >= 0) what += " (" + Tr.t("leftovers") + ")";
                }
                String tags = "";
                if (!sl.skip && s.workLunch(d, sl.meal)) tags += " 🍱";
                if (sl.serv > 0) tags += " · " + sl.serv + " 👤";
                day.append("· ").append(mealName(sl.meal)).append(": ").append(what).append(tags).append("\n");
            }
            if (day.length() > 0) sb.append("\n").append(day(d)).append("\n").append(day);
        }
        return sb.toString().trim();
    }

    static void parseSwaps(java.io.Reader rd) throws java.io.IOException {
        SWAPS.clear();
        java.io.BufferedReader br = new java.io.BufferedReader(rd);
        String line;
        while ((line = br.readLine()) != null) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\\|", -1);
            if (f.length < 5) continue;
            Swap w = new Swap();
            w.from = f[0]; w.to = f[1]; w.note = f[3]; w.noteIt = f[4];
            try { w.ratio = Double.parseDouble(f[2]); } catch (NumberFormatException e) { continue; }
            List<Swap> l = SWAPS.get(w.from);
            if (l == null) { l = new ArrayList<Swap>(); SWAPS.put(w.from, l); }
            l.add(w);
        }
    }

    /** Swaps for an ingredient that suit these settings: the replacement breaks no allergy, diet or dislike. */
    static List<Swap> swaps(String id, Settings s) {
        List<Swap> out = new ArrayList<Swap>();
        List<Swap> l = SWAPS.get(id);
        if (l == null) return out;
        Set<Character> b = s.blocked();
        for (Swap w : l) {
            Ing g = ING.get(w.to);
            if (g == null || s.dislikes.contains(w.to)) continue;
            boolean ok = true;
            for (char c : g.flags.toCharArray()) if (b.contains(c)) ok = false;
            if (ok) out.add(w);
        }
        return out;
    }

    static final LinkedHashMap<String, Ing> ING = new LinkedHashMap<String, Ing>();
    static final List<Recipe> RECIPES = new ArrayList<Recipe>();
    static final Map<String, Recipe> BY_ID = new HashMap<String, Recipe>();
    static final String[] CATS = {"Produce", "Meat & Fish", "Dairy, Eggs & Chilled", "Bakery",
            "Pasta, Rice & Grains", "Tins & Jars", "Oils, Spices & Condiments", "Frozen", "Other"};
    static final String[] DAYS_EN = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    static final String[] DAYS_IT = {"Lunedì", "Martedì", "Mercoledì", "Giovedì", "Venerdì", "Sabato", "Domenica"};
    static String day(int d) { return it ? DAYS_IT[d] : DAYS_EN[d]; }

    // Store price index relative to an average Italian supermarket (1.00). Rough, not live data.
    static final Store[] STORES = {
            new Store("esselunga", "Esselunga", 1.06),
            new Store("coop", "Coop", 1.00),
            new Store("conad", "Conad", 1.00),
            new Store("carrefour", "Carrefour", 1.02),
            new Store("pam", "Pam", 1.03),
            new Store("despar", "Despar / Interspar", 1.04),
            new Store("lidl", "Lidl", 0.86),
            new Store("eurospin", "Eurospin", 0.84),
            new Store("aldi", "Aldi", 0.87),
            new Store("penny", "Penny", 0.88),
            new Store("md", "MD", 0.85),
            new Store("naturasi", "NaturaSì (organic)", 1.35),
    };

    static Store store(String id) {
        for (Store s : STORES) if (s.id.equals(id)) return s;
        return null;
    }

    static boolean loaded() { return !RECIPES.isEmpty(); }

    static boolean it = false;

    static String name(Ing g) { return it ? g.nameIt : g.name; }
    static String name(Recipe r) { return it && r.nameIt != null ? r.nameIt : r.name; }
    static List<String> steps(Recipe r) { return it && r.stepsIt.size() == r.steps.size() ? r.stepsIt : r.steps; }

    /** Overlay Italian recipe names and steps. */
    static synchronized void parseItalian(Reader rd) throws IOException {
        BufferedReader br = new BufferedReader(rd);
        String line; Recipe cur = null;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", -1);
            if (p[0].equals("R")) {
                cur = BY_ID.get(p[1]);
                if (cur == null) throw new IOException("italian: unknown recipe " + p[1]);
                cur.nameIt = p[2]; cur.stepsIt.clear();
            } else if (p[0].equals("S") && cur != null) cur.stepsIt.add(p[1]);
        }
        for (Recipe r : RECIPES)
            if (r.nameIt == null || r.stepsIt.size() != r.steps.size())
                throw new IOException("italian: incomplete " + r.id + " " + r.stepsIt.size() + "/" + r.steps.size());
    }

    static synchronized void parse(Reader ingredients, Reader recipes) throws IOException {
        ING.clear(); RECIPES.clear(); BY_ID.clear();
        BufferedReader br = new BufferedReader(ingredients);
        String line; int n = 0;
        while ((line = br.readLine()) != null) {
            n++;
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", -1);
            if (p.length < 9) throw new IOException("ingredients line " + n + ": " + line);
            Ing g = new Ing();
            g.id = p[0]; g.name = p[1]; g.cat = p[2]; g.unit = p[3];
            g.pack = Double.parseDouble(p[4]); g.price = Double.parseDouble(p[5]);
            g.kcal = Double.parseDouble(p[6]); g.prot = Double.parseDouble(p[7]); g.flags = p[8];
            g.nameIt = p.length > 9 && !p[9].isEmpty() ? p[9] : g.name;
            if (p.length > 15) {
                g.carb = Double.parseDouble(p[10]); g.fat = Double.parseDouble(p[11]); g.fibre = Double.parseDouble(p[12]);
                g.sugar = Double.parseDouble(p[13]); g.salt = Double.parseDouble(p[14]); g.fv = Double.parseDouble(p[15]);
            }
            ING.put(g.id, g);
        }
        br = new BufferedReader(recipes);
        Recipe cur = null; n = 0;
        while ((line = br.readLine()) != null) {
            n++;
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", -1);
            if (p[0].equals("R")) {
                cur = new Recipe();
                cur.id = p[1]; cur.name = p[2]; cur.meals = p[3]; cur.time = Integer.parseInt(p[4]); cur.cuisine = p[5];
                cur.pack = p.length > 6 ? p[6] : "";
                cur.ready = cur.cuisine.equals("Ready meal");
                if (BY_ID.containsKey(cur.id)) throw new IOException("duplicate recipe " + cur.id);
                RECIPES.add(cur); BY_ID.put(cur.id, cur);
            } else if (p[0].equals("I") && cur != null) {
                for (int i = 1; i < p.length; i++) {
                    String[] q = p[i].trim().split(" ");
                    if (!ING.containsKey(q[0])) throw new IOException("recipe " + cur.id + ": unknown ingredient " + q[0]);
                    cur.items.add(new Item(q[0], Double.parseDouble(q[1])));
                }
            } else if (p[0].equals("S") && cur != null) {
                cur.steps.add(p[1]);
            } else if (p[0].equals("C") && cur != null) {
                cur.source = p[1];
            } else throw new IOException("recipes line " + n + ": " + line);
        }
        for (Recipe r : RECIPES) finish(r);
    }

    static void finish(Recipe r) {
        StringBuilder f = new StringBuilder();
        double k = 0, pr = 0, cost = 0, ca = 0, fa = 0, fi = 0, su = 0, sa = 0, fv = 0;
        for (Item it : r.items) {
            Ing g = ING.get(it.id);
            for (char c : g.flags.toCharArray()) if (f.indexOf(String.valueOf(c)) < 0) f.append(c);
            double mult = g.unit.equals("pc") ? it.qty : it.qty / 100.0;
            k += mult * g.kcal; pr += mult * g.prot;
            ca += mult * g.carb; fa += mult * g.fat; fi += mult * g.fibre; su += mult * g.sugar; sa += (it.id.equals("salt") && it.qty >= 8 ? 0.02 : mult) * g.salt; fv += mult * g.fv; // salt >= 8 g is pasta water: ~2 g ends up eaten
            cost += it.qty / g.pack * g.price;
        }
        r.flags = f.toString(); r.kcal = k / 2.0; r.prot = pr / 2.0; r.cost = cost / 2.0;
        r.carb = ca / 2.0; r.fat = fa / 2.0; r.fibre = fi / 2.0; r.sugar = su / 2.0; r.salt = sa / 2.0; r.fv = fv / 2.0;
    }

    /** Replace all user recipes with this list (quantities already normalised to 2 servings). */
    static synchronized void setCustom(List<Recipe> list) {
        Iterator<Recipe> itr = RECIPES.iterator();
        while (itr.hasNext()) { Recipe r = itr.next(); if (r.custom) { itr.remove(); BY_ID.remove(r.id); } }
        for (Recipe r : list) {
            r.custom = true;
            if (r.nameIt == null) r.nameIt = r.name;
            r.stepsIt.clear(); r.stepsIt.addAll(r.steps);
            finish(r);
            RECIPES.add(r); BY_ID.put(r.id, r);
        }
    }

    /* ----- seasonality (Italy): months each produce item is in season, 1–12 ----- */
    static final Map<String, int[]> SEASON = new HashMap<String, int[]>();
    static {
        season("tomato", 6, 9); season("cherry_tomato", 6, 9); season("zucchini", 5, 9); season("aubergine", 6, 9);
        season("pepper_red", 6, 9); season("cucumber", 6, 9); season("green_beans", 6, 9); season("berries", 6, 9);
        season("asparagus", 4, 6); season("pumpkin", 9, 1); season("kale", 11, 3); season("broccoli", 10, 4);
        season("cauliflower", 10, 4); season("leek", 10, 3); season("fennel", 10, 4); season("radicchio", 11, 3);
        season("chard", 10, 5); season("spinach", 10, 5); season("orange", 11, 4); season("pear", 9, 2);
        season("apple", 8, 3); season("sweet_potato", 10, 2); season("cabbage", 10, 4);
    }
    private static void season(String id, int from, int to) { SEASON.put(id, new int[]{from, to}); }

    static boolean inSeason(String id, int month) {
        int[] r = SEASON.get(id);
        if (r == null) return true;
        return r[0] <= r[1] ? month >= r[0] && month <= r[1] : month >= r[0] || month <= r[1];
    }

    /** Seasonal produce in this recipe that is out of season this month. */
    static List<String> outOfSeason(Recipe r, int month) {
        List<String> l = new ArrayList<String>();
        for (Item it : r.items) if (SEASON.containsKey(it.id) && !inSeason(it.id, month)) l.add(it.id);
        return l;
    }

    static int inSeasonCount(Recipe r, int month) {
        int n = 0;
        for (Item it : r.items) if (SEASON.containsKey(it.id) && inSeason(it.id, month)) n++;
        return n;
    }

    static int month(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.MONTH) + 1;
    }

    static boolean fits(Recipe r, Settings s) { return fitsCore(r, s) && fitsStyle(r, s); }

    /**
     * An imported recipe with lines Basil couldn't read may hide an allergen or meat: with allergies, a diet or religious
     * rules set it is never planned automatically until those lines are checked (adding it by hand still works).
     */
    static boolean unverifiedBlocked(Recipe r, Settings s) { return !r.unverified.isEmpty() && !s.blocked().isEmpty(); }

    /** Allergies, diet, religious rules, dislikes, hidden recipes and avoided cuisines: never relaxed. */
    static boolean fitsCore(Recipe r, Settings s) {
        if (s.hidden.contains(r.id)) return false;
        if (s.cuisinesAvoid.contains(r.cuisine)) return false;
        Set<Character> b = s.blocked();
        for (char c : r.flags.toCharArray()) if (b.contains(c)) return false;
        for (Item it : r.items) if (s.dislikes.contains(it.id)) return false;
        if (s.religion.contains("kosher") && r.flags.indexOf('M') >= 0 && r.flags.indexOf('D') >= 0) return false;
        return true;
    }

    /** Eating-style filters (low-carb, lighter, high-protein): relaxed by the planner if nothing fits. */
    static boolean fitsStyle(Recipe r, Settings s) {
        if (s.style.isEmpty()) return true;
        boolean snack = r.meals.indexOf('A') >= 0 || r.meals.indexOf('E') >= 0;
        if (s.style.contains("lowcarb") && starch(r) > (snack ? 20 : 40)) return false;
        if (s.style.contains("light") && r.kcal > (snack ? 250 : 550)) return false;
        if (s.style.contains("protein") && !snack && r.prot < 25) return false;
        return true;
    }

    static final Set<String> STARCH = new HashSet<String>(Arrays.asList("spaghetti", "penne", "lasagne_sheets", "gnocchi",
            "noodles", "rice", "basmati", "couscous", "farro", "polenta", "oats", "quinoa", "flour", "breadcrumbs", "bread",
            "wraps", "potato", "sweet_potato", "orzo", "tagliatelle", "orecchiette", "fette", "rice_cakes", "pizza_dough", "puff_pastry"));
    static final Map<String, Double> PIECE_G = new HashMap<String, Double>();
    static { PIECE_G.put("wraps", 60.0); PIECE_G.put("fette", 10.0); PIECE_G.put("rice_cakes", 8.0); PIECE_G.put("puff_pastry", 230.0); }

    /** Grams of starchy base (pasta, rice, bread, potatoes…) per serving. */
    static double starch(Recipe r) {
        double g = 0;
        for (Item it : r.items) if (STARCH.contains(it.id)) {
            Double pc = PIECE_G.get(it.id);
            g += pc != null ? it.qty * pc : it.qty;
        }
        return g / 2.0;
    }

    /** Human-readable reasons why a recipe doesn't fit (empty if it fits). */
    static String whyNot(Recipe r, Settings s) {
        List<String> l = new ArrayList<String>();
        Set<Character> b = s.blocked();
        for (Item it : r.items) {
            Ing g = ING.get(it.id);
            boolean bad = s.dislikes.contains(it.id);
            for (char c : g.flags.toCharArray()) if (b.contains(c)) bad = true;
            if (bad) l.add(name(g));
        }
        if (s.religion.contains("kosher") && r.flags.indexOf('M') >= 0 && r.flags.indexOf('D') >= 0) l.add(Tr.t("meat with dairy (kosher)"));
        if (s.cuisinesAvoid.contains(r.cuisine)) l.add(Tr.t("a cuisine you avoid"));
        if (s.hidden.contains(r.id)) l.add(Tr.t("hidden by you"));
        boolean snack = r.meals.indexOf('A') >= 0 || r.meals.indexOf('E') >= 0;
        if (s.style.contains("lowcarb") && starch(r) > (snack ? 20 : 40)) l.add(Tr.t("too starchy for low-carb"));
        if (s.style.contains("light") && r.kcal > (snack ? 250 : 550)) l.add(Tr.t("too many calories for lighter meals"));
        if (s.style.contains("protein") && !snack && r.prot < 25) l.add(Tr.t("under 25 g protein"));
        StringBuilder sb = new StringBuilder();
        for (String x : l) { if (sb.length() > 0) sb.append(", "); sb.append(x); }
        return sb.toString();
    }

    static List<String> labels(Recipe r) {
        List<String> l = new ArrayList<String>();
        String f = r.flags;
        boolean veg = !hasAny(f, "MPFS");
        if (veg && !hasAny(f, "DEH")) l.add("Vegan"); else if (veg) l.add("Vegetarian");
        else if (!hasAny(f, "MP")) l.add("Pescatarian");
        if (!f.contains("G")) l.add("Gluten-free");
        if (!f.contains("D")) l.add("Dairy-free");
        if (!f.contains("N") && !f.contains("K")) l.add("Nut-free");
        if (starch(r) <= 40 && r.meals.indexOf('A') < 0 && r.meals.indexOf('E') < 0) l.add("Low-carb");
        if (r.prot >= 25) l.add("High-protein");
        if (Nutrition.balancedPlate(r)) l.add("Balanced plate");
        if (r.fv >= 160) l.add(r.fv >= 240 ? "3+ veg portions" : "2 veg portions");
        if (f.contains("X")) l.add("Spicy");
        return l;
    }

    static boolean hasAny(String f, String chars) {
        for (char c : chars.toCharArray()) if (f.indexOf(c) >= 0) return true;
        return false;
    }

    static String mealName(String m) {
        return Tr.t(m.equals("B") ? "Breakfast" : m.equals("A") ? "Morning snack" : m.equals("E") ? "Evening snack" : m.equals("L") ? "Lunch" : "Dinner");
    }

    static String qty(double q, String unit) {
        if (unit.equals("pc")) {
            if (Math.abs(q - Math.round(q)) < 0.01) return String.valueOf(Math.round(q));
            return trim(q);
        }
        if (q >= 1000) return trim(q / 1000.0) + (unit.equals("ml") ? " l" : " kg");
        return Math.round(q) + " " + unit;
    }

    static String trim(double d) {
        String s = String.format(Locale.US, "%.1f", d);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static final java.util.regex.Pattern QTY = java.util.regex.Pattern.compile("\\{(\\d+) (ml|g)\\}");

    /** Replace {600 ml} placeholders with the amount scaled to the chosen servings (recipes are written for 2). */
    static String step(String raw, int servings) { return step(raw, (double) servings); }


    private static final java.util.regex.Pattern TIME = java.util.regex.Pattern.compile(
            "(\\d+)(?:\\s*[–-]\\s*\\d+)?\\s*(minutes?|minuti?|min|hours?|or[ae])\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Longest duration mentioned in a step, in minutes (0 if none). */
    static int stepMinutes(String text) {
        java.util.regex.Matcher m = TIME.matcher(text);
        int best = 0;
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            String u = m.group(2).toLowerCase(Locale.ROOT);
            if (u.startsWith("h") || u.startsWith("or")) n *= 60;
            best = Math.max(best, n); // the main cooking time is the longest one mentioned
        }
        return best;
    }

    private static final java.util.regex.Pattern WORD_TIME = java.util.regex.Pattern.compile(
            "\\b(half an hour|mezz'?ora|an hour|un'? ?ora|a quarter of an hour|un quarto d'ora)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Every distinct duration in a step, in minutes, in the order they appear (for timer chips). Ranges use the shorter end. */
    static List<Integer> stepTimes(String text) {
        TreeMap<Integer, Integer> at = new TreeMap<Integer, Integer>();
        java.util.regex.Matcher m = TIME.matcher(text);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            String u = m.group(2).toLowerCase(Locale.ROOT);
            if (u.startsWith("h") || u.startsWith("or")) n *= 60;
            if (n > 0 && n <= 24 * 60) at.put(m.start(), n);
        }
        java.util.regex.Matcher w = WORD_TIME.matcher(text);
        while (w.find()) {
            String x = w.group(1).toLowerCase(Locale.ROOT);
            int n = x.startsWith("half") || x.startsWith("mezz") ? 30 : x.contains("quart") ? 15 : 60;
            at.put(w.start(), n);
        }
        List<Integer> out = new ArrayList<Integer>();
        for (int n : at.values()) if (!out.contains(n)) out.add(n);
        return out;
    }

    /** Only explicit long-lead wording counts: "soak up the sauce" or "thaw for 10 minutes" must not trigger a reminder. */
    private static final java.util.regex.Pattern LEAD = java.util.regex.Pattern.compile(
            "overnight|the night before|the day before|per tutta la notte|la sera prima|il giorno prima|"
                    + "(?:thaw|defrost)[^.]{0,30}(?:in the fridge)|scongela[^.]{0,30}(?:in frigo)", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern LONG_REST = java.util.regex.Pattern.compile(
            "(?:rest|chill|rise|prove|soak|marinat|refrigerat|riposare|lievitare|ammoll|marin|frigo)[^.]{0,40}?(\\d+)\\s*(?:hours?|ore)", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Hours of advance prep a recipe needs (soaking, marinating, thawing, long rests); 0 if none. Index of that step in leadStep[0]. */
    static int leadHours(Recipe r, int[] leadStep) {
        int best = 0, at = -1;
        for (int i = 0; i < r.steps.size(); i++) {
            String st = r.steps.get(i);
            int h = 0;
            java.util.regex.Matcher m = LEAD.matcher(st);
            if (m.find()) h = m.group().toLowerCase(Locale.ROOT).startsWith("thaw") || m.group().toLowerCase(Locale.ROOT).startsWith("defrost") || m.group().toLowerCase(Locale.ROOT).startsWith("scongel") ? 12 : 10;
            java.util.regex.Matcher l = LONG_REST.matcher(st);
            if (l.find()) { int n = Integer.parseInt(l.group(1)); if (n >= 2) h = Math.max(h, Math.min(12, n)); }
            if (h > best) { best = h; at = i; }
        }
        if (leadStep != null && leadStep.length > 0) leadStep[0] = at;
        return best;
    }

    /** Scale {N ml}/{N g} placeholders for any (fractional) number of servings. */
    static String step(String raw, double servings) {
        java.util.regex.Matcher m = QTY.matcher(raw);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            double v = Integer.parseInt(m.group(1)) * servings / 2.0;
            long r = v >= 100 ? Math.round(v / 10.0) * 10 : Math.round(v / 5.0) * 5;
            if (r < 5) r = 5;
            m.appendReplacement(sb, qty(r, m.group(2)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String eur(double d) { return String.format(Locale.ITALY, "€%.2f", d); }
}

/* ---------- Planner ---------- */

final class Planner {
    private static final Set<String> PERISHABLE = new HashSet<String>(Arrays.asList(
            "Produce", "Meat & Fish", "Dairy, Eggs & Chilled", "Bakery"));

    static List<Recipe> candidates(Settings s, String meal, boolean weekday, boolean strictTime) {
        return candidates(s, meal, weekday, strictTime, false);
    }

    static List<Recipe> candidates(Settings s, String meal, boolean weekday, boolean strictTime, boolean work) {
        return candidates(s, meal, weekday, strictTime, work, true, false);
    }

    static List<Recipe> candidates(Settings s, String meal, boolean weekday, boolean strictTime, boolean work, boolean useStyle, boolean veggie) {
        List<Recipe> out = new ArrayList<Recipe>();
        for (Recipe r : Data.RECIPES) {
            if (r.ready) continue;
            if (Data.unverifiedBlocked(r, s)) continue;
            if (work) {
                // packed lunch: any lunch or dinner recipe that travels well
                if (meal.equals("A")) { if (r.meals.indexOf('A') < 0) continue; }
                else if (r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0) continue;
                if (!s.packable(r)) continue;
                if (s.batch && meal.equals("L") && r.pack.indexOf('W') < 0) continue;
            } else if (r.meals.indexOf(meal.charAt(0)) < 0) continue;
            if (!Data.fitsCore(r, s)) continue;
            if (useStyle && !Data.fitsStyle(r, s)) continue;
            if (veggie && !meal.equals("B") && Data.hasAny(r.flags, "MFS")) continue;
            if (strictTime && weekday && s.weekdayMax > 0 && Settings.isMain(meal) && r.time > s.weekdayMax) continue;
            out.add(r);
        }
        return out;
    }

    /**
     * Perishable ingredients the week's chosen meals buy but don't finish: id → amount left in the last open pack.
     * Pantry staples and non-perishables are ignored (a tin or bag of rice keeps).
     */
    static Map<String, Double> leftoverPacks(Settings s, Plan p) {
        Map<String, Double> need = new HashMap<String, Double>();
        for (int d = 0; d < 7 && d < p.days.size(); d++) for (Slot sl : p.days.get(d)) {
            Recipe r = sl.rid == null || sl.skip || sl.leftover || sl.freezer ? null : Data.BY_ID.get(sl.rid);
            if (r == null) continue;
            double scale = s.servings(d, sl) / 2.0;
            for (Item it : r.items) {
                Ing g = Data.ING.get(it.id);
                if (g == null || !PERISHABLE.contains(g.cat) || s.pantry.contains(it.id)) continue;
                Double q = need.get(it.id);
                need.put(it.id, (q == null ? 0 : q) + it.qty * scale);
            }
        }
        Map<String, Double> left = new HashMap<String, Double>();
        for (Map.Entry<String, Double> e : need.entrySet()) {
            Ing g = Data.ING.get(e.getKey());
            double packs = Math.ceil(e.getValue() / g.pack - 1e-9);
            double rest = packs * g.pack - e.getValue();
            if (rest > g.pack * 0.1) left.put(e.getKey(), rest);
        }
        return left;
    }

    /** Planner bonus (0–1.5) for a recipe that uses up what's left of open perishable packs. */
    static double packReuse(Recipe r, Map<String, Double> leftover, double scale) {
        double b = 0;
        for (Item it : r.items) {
            Double rest = leftover.get(it.id);
            if (rest == null) continue;
            Ing g = Data.ING.get(it.id);
            double used = Math.min(it.qty * scale, rest);
            b += 1.2 * used / g.pack;
        }
        return Math.min(1.5, b);
    }

    static String protein(Recipe r) {
        for (Item it : r.items) if (Data.ING.get(it.id).cat.equals("Meat & Fish")) return it.id;
        return null;
    }

    static String base(Recipe r) {
        for (Item it : r.items) {
            String id = it.id;
            if (id.equals("spaghetti") || id.equals("penne") || id.equals("lasagne_sheets") || id.equals("gnocchi")) return "pasta";
            if (id.equals("rice") || id.equals("basmati")) return "rice";
            if (id.equals("wraps")) return "wraps";
        }
        return null;
    }

    /** Monday of this week, or of next week if today is Saturday or Sunday. */
    static long weekStart(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        int dow = c.get(Calendar.DAY_OF_WEEK); // SUNDAY=1 .. SATURDAY=7
        int fromMon = (dow + 5) % 7;            // Mon=0 .. Sun=6
        c.add(Calendar.DAY_OF_MONTH, fromMon >= 5 ? 7 - fromMon : -fromMon);
        return c.getTimeInMillis();
    }

    /** Monday of the week containing this moment. */
    static long mondayOf(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        int fromMon = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        c.add(Calendar.DAY_OF_MONTH, -fromMon);
        return c.getTimeInMillis();
    }

    static Plan generate(Settings s, Plan old, Random rnd) {
        return generate(s, old, rnd, weekStart(System.currentTimeMillis()));
    }

    static Plan generate(Settings s, Plan old, Random rnd, long start) {
        Plan p = new Plan();
        p.created = System.currentTimeMillis();
        p.start = start;
        p.month = Data.month(start + 3L * 86400000L);
        List<String> meals = s.meals();
        // keep locked slots first so the rest can work around them
        for (int d = 0; d < 7; d++) {
            for (String m : meals) {
                if (s.workLunch(d, m) && s.workLunches == 0) continue; // buying lunch/snack at work
                Slot keep = null;
                if (old != null) for (Slot o : old.days.get(d))
                    if (o.meal.equals(m) && o.locked && Data.BY_ID.containsKey(o.rid)) keep = o;
                Slot ns = keep != null ? new Slot(m, keep.rid, true) : new Slot(m, null, false);
                if (keep != null) { ns.skip = keep.skip; ns.leftover = keep.leftover; }
                p.days.get(d).add(ns);
            }
        }
        String batchRid = null; int batchCount = 0, lastBatchDay = -9;
        for (int d = 0; d < 7; d++)
            for (Slot sl : p.days.get(d))
                if (sl.rid == null) {
                    boolean workL = sl.meal.equals("L") && s.workLunch(d, sl.meal);
                    if (workL && s.batch) {
                        if (batchRid != null && batchCount < 3 && d == lastBatchDay + 1) {
                            sl.rid = batchRid; batchCount++;
                        } else {
                            sl.rid = pick(s, p, d, sl.meal, null, rnd);
                            batchRid = sl.rid; batchCount = 1;
                        }
                        sl.batch = sl.rid != null;
                        lastBatchDay = d;
                        continue;
                    }
                    if (workL && linkLeftover(s, p, d, sl)) continue;
                    sl.rid = pick(s, p, d, sl.meal, null, rnd);
                }
        return p;
    }

    /** For a batch slot: the first day of its batch and how many work days it covers. */
    static int[] batchInfo(Plan p, int d, Slot sl) {
        if (!sl.batch || sl.rid == null) return null;
        int start = d;
        while (start > 0) { Slot prev = find(p, start - 1, "L"); if (prev != null && prev.batch && sl.rid.equals(prev.rid)) start--; else break; }
        int end = d;
        while (end < 6) { Slot nx = find(p, end + 1, "L"); if (nx != null && nx.batch && sl.rid.equals(nx.rid)) end++; else break; }
        return new int[]{start, end};
    }

    static Slot find(Plan p, int d, String meal) {
        if (d < 0 || d > 6) return null;
        for (Slot sl : p.days.get(d)) if (sl.meal.equals(meal)) return sl;
        return null;
    }

    /** Make a work lunch the leftovers of the previous evening's dinner, if that works. */
    static boolean linkLeftover(Settings s, Plan p, int d, Slot lunch) {
        if (!s.leftovers || s.batch || !lunch.meal.equals("L")) return false;
        Slot dinner = find(p, d - 1, "D");
        if (dinner == null || dinner.skip || dinner.rid == null) return false;
        Recipe r = Data.BY_ID.get(dinner.rid);
        if (r == null || !s.packable(r) || !Data.fits(r, s)) return false;
        if (s.veggieDay(d) && Data.hasAny(r.flags, "MFS")) return false;
        lunch.rid = r.id;
        lunch.leftover = true;
        return true;
    }

    /** After dinner on day d changed (swap/skip/replace), keep the next day's leftover lunch consistent. */
    static void relink(Settings s, Plan p, int d, Random rnd) {
        Slot lunch = find(p, d + 1, "L");
        if (lunch == null || !lunch.leftover || lunch.locked) return;
        lunch.rid = null;
        lunch.leftover = false;
        if (!linkLeftover(s, p, d + 1, lunch)) lunch.rid = pick(s, p, d + 1, "L", null, rnd);
    }

    /** Portions cooked with this meal for the freezer: the extra ones no later meal of the week uses. */
    static int frozen(Settings s, Plan p, int d, Slot sl) {
        if (sl.extra <= 0 || sl.rid == null) return 0;
        int n = sl.extra;
        for (int k = d + 1; k < 7; k++) for (Slot x : p.days.get(k)) if (x.srcDay == d && sl.rid.equals(x.rid)) n -= s.servings(k, x);
        return Math.max(0, n);
    }

    /**
     * Puts another recipe in a slot and undoes its links: later meals that were to eat this one's extra portions become
     * normal meals (cooked and shopped for), and an extra portion no longer eaten here is no longer cooked.
     * Call relink() afterwards for a dinner.
     */
    static void replace(Settings s, Plan p, int d, Slot sl, String rid) {
        if (sl.srcDay >= 0 && sl.srcDay < 7) {
            for (Slot o : p.days.get(sl.srcDay))
                if (o.extra > 0 && o.rid != null && o.rid.equals(sl.rid)) { o.extra = Math.max(0, o.extra - s.servings(d, sl)); break; }
        }
        if (sl.extra > 0 && sl.rid != null)
            for (int k = d + 1; k < 7; k++) for (Slot x : p.days.get(k))
                if (x.srcDay == d && sl.rid.equals(x.rid)) { x.srcDay = -1; x.locked = false; }
        sl.rid = rid; sl.srcDay = -1; sl.extra = 0;
        sl.leftover = sl.batch = sl.freezer = sl.cooked = sl.skip = sl.locked = false;
    }

    /** The lunch slot fed by this dinner's leftovers, or null. */
    static Slot leftoverFrom(Plan p, int d, Slot dinner) {
        if (!dinner.meal.equals("D") || dinner.skip) return null;
        Slot lunch = find(p, d + 1, "L");
        if (lunch != null && lunch.leftover && !lunch.skip && dinner.rid != null && dinner.rid.equals(lunch.rid)) return lunch;
        return null;
    }

    /** Pick a recipe for day d / meal m given the rest of the plan. */
    static String pick(Settings s, Plan p, int d, String meal, String avoid, Random rnd) {
        List<Recipe> r = rank(s, p, d, meal, avoid, rnd);
        return r.isEmpty() ? null : r.get(0).id;
    }

    /** The best few different recipes for a slot (what "Swap" offers); never the one already there. */
    static List<String> options(Settings s, Plan p, int d, String meal, String avoid, int n, Random rnd) {
        List<String> out = new ArrayList<String>();
        for (Recipe r : rank(s, p, d, meal, avoid, rnd)) if (out.size() < n && !r.id.equals(avoid)) out.add(r.id);
        return out;
    }

    /** Every candidate for a slot, best first (a stable sort, so ties keep recipe order). */
    static List<Recipe> rank(Settings s, Plan p, int d, String meal, String avoid, Random rnd) {
        boolean weekday = d < 5;
        boolean work = s.workLunch(d, meal);
        boolean veg = s.veggieDay(d);
        // progressively relax: cooking time, packability, eating style, vegetarian day
        List<Recipe> c = candidates(s, meal, weekday, true, work, true, veg);
        if (c.isEmpty()) c = candidates(s, meal, weekday, false, work, true, veg);
        if (c.isEmpty() && work) c = candidates(s, meal, weekday, false, false, true, veg);
        if (c.isEmpty()) c = candidates(s, meal, weekday, false, work, false, veg);
        if (c.isEmpty()) c = candidates(s, meal, weekday, false, false, false, veg);
        if (c.isEmpty() && veg) c = candidates(s, meal, weekday, false, false, false, false);
        if (c.isEmpty()) return c;
        int fishSoFar = 0;
        for (List<Slot> day : p.days) for (Slot sl : day) {
            if (sl.rid == null || sl.skip || sl.leftover || !Settings.isMain(sl.meal)) continue;
            Recipe fr = Data.BY_ID.get(sl.rid);
            if (fr != null && Data.hasAny(fr.flags, "FS")) fishSoFar++;
        }
        // dinner before a packed-lunch day: favour dishes that make good leftovers
        boolean feedsLunch = meal.equals("D") && s.leftovers && !s.batch && d < 6 && s.workDays.contains(d + 1)
                && s.workLunches > 0 && s.lunch;

        Map<String, Integer> used = new HashMap<String, Integer>();
        Set<String> chosenIngs = new HashSet<String>();
        for (List<Slot> day : p.days) for (Slot sl : day) {
            if (sl.rid == null || sl.skip || sl.leftover) continue;
            Integer u = used.get(sl.rid);
            used.put(sl.rid, u == null ? 1 : u + 1);
            Recipe r = Data.BY_ID.get(sl.rid);
            if (r != null) for (Item it : r.items) chosenIngs.add(it.id);
        }

        Map<String, Double> leftover = leftoverPacks(s, p);
        final Map<String, Double> scores = new HashMap<String, Double>();
        for (Recipe r : c) {
            double sc = rnd.nextDouble();
            if (s.favs.contains(r.id)) sc += 0.6;
            if (s.budget) sc -= (r.cost - 2.0) * 0.45;
            if (feedsLunch && s.packable(r)) sc += 1.2;
            if (s.seasonal) {
                int m = p.month > 0 ? p.month : Data.month(p.start > 0 ? p.start : System.currentTimeMillis());
                sc -= 0.6 * Data.outOfSeason(r, m).size();
                sc += 0.15 * Math.min(2, Data.inSeasonCount(r, m));
            }
            if (!s.useUp.isEmpty()) {
                int hits = 0;
                for (Item it : r.items) if (s.useUp.contains(it.id)) hits++;
                if (hits > 0) {
                    // strong pull the first time an ingredient appears, weaker after it's already used
                    int fresh = 0;
                    for (Item it : r.items) if (s.useUp.contains(it.id) && !chosenIngs.contains(it.id)) fresh++;
                    sc += 1.5 * fresh + 0.3 * (hits - fresh);
                }
            }
            Integer u = used.get(r.id);
            if (u != null) sc -= (Settings.isMain(meal) ? 3.0 : 0.8) * u;
            if (Settings.isMain(meal) && fishSoFar < s.fishPerWeek && Data.hasAny(r.flags, "FS")) sc += 1.2;
            if (s.loveSpicy && r.flags.indexOf('X') >= 0) sc += 0.5;
            if (s.cuisinesLove.contains(r.cuisine)) sc += 0.6;
            Double rating = s.ratings.get(r.id);
            if (rating != null) sc += rating <= 1.5 ? -3 : (rating - 3) * 0.4;
            if (s.recent.contains(r.id) && Settings.isMain(meal)) sc -= 1.8;
            if (s.planFromFridge && !s.fridge.isEmpty()) {
                double fb = 0;
                for (Item it : r.items) {
                    if (!s.fridge.containsKey(it.id) || chosenIngs.contains(it.id) || s.pantry.contains(it.id)) continue;
                    Ing g = Data.ING.get(it.id);
                    if (g.cat.equals("Oils, Spices & Condiments")) continue;
                    fb += s.fridgeUrgent.contains(it.id) ? 1.0 : 0.4;
                }
                sc += Math.min(1.5, fb);
            }
            if (s.keepsWell && Settings.isMain(meal)) {
                int fresh = 0;
                for (Item it : r.items) if (PERISHABLE.contains(Data.ING.get(it.id).cat)) fresh++;
                sc += 0.8 * (1.0 - fresh / (double) Math.max(1, r.items.size()));
            }
            if (!s.fitness.equals("none")) {
                sc += Math.max(-0.6, Math.min(1.2, (r.prot - (Settings.isMain(meal) ? 22 : 8)) * 0.05));
                if (s.fitness.equals("cut") && Settings.isMain(meal)) sc -= Math.max(0, r.kcal - 550) * 0.004;
                if (s.fitness.equals("muscle") && Settings.isMain(meal)) sc += Math.min(0.4, Math.max(0, r.kcal - 550) * 0.002);
            }
            if (s.balanced) sc += Math.max(-2.0, Math.min(0.8, 0.5 * Nutrition.fit(s, p, d, meal, r)));
            if (r.id.equals(avoid)) sc -= 10;
            // reuse the rest of perishable packs already being bought this week (250 g ricotta for one dish → use the other half)
            sc += packReuse(r, leftover, s.people / 2.0);
            if (Settings.isMain(meal)) {
                String pr = protein(r), b = base(r);
                for (int dd = Math.max(0, d - 1); dd <= Math.min(6, d + 1); dd++) {
                    for (Slot sl : p.days.get(dd)) {
                        if (sl.rid == null || sl.skip || !Settings.isMain(sl.meal) || (dd == d && sl.meal.equals(meal))) continue;
                        Recipe o = Data.BY_ID.get(sl.rid);
                        if (o == null) continue;
                        if (pr != null && pr.equals(protein(o))) sc -= 0.8;
                        if (dd == d && b != null && b.equals(base(o))) sc -= 0.5;
                    }
                }
            }
            scores.put(r.id, sc);
        }
        List<Recipe> ranked = new ArrayList<Recipe>(c);
        Collections.sort(ranked, new Comparator<Recipe>() {
            public int compare(Recipe a, Recipe b) { return Double.compare(scores.get(b.id), scores.get(a.id)); }
        });
        return ranked;
    }
}

/* ---------- Shopping ---------- */

class Line {
    Ing ing;
    double qty, fromFridge;
    boolean covered;
    int packs;
    double cost; // at index 1.00
    List<String> usedIn = new ArrayList<String>();
}

final class Shopping {
    /** Total quantity of each ingredient the plan needs (pantry excluded, freezer/skip slots excluded). */
    static LinkedHashMap<String, Double> needs(Settings s, Plan p, Map<String, List<String>> usedIn) {
        LinkedHashMap<String, Double> need = new LinkedHashMap<String, Double>();
        if (p == null) return need;
        for (int d = 0; d < 7; d++) for (Slot sl : p.days.get(d)) {
            if (!s.shopDay(p, d)) continue;
            // cooked slots are done: their ingredients were used (and taken out of the kitchen by Cook & Log)
            Recipe r = sl.rid == null || sl.skip || sl.freezer || sl.cooked ? null : Data.BY_ID.get(sl.rid);
            if (r == null) continue;
            double scale = (s.servings(d, sl) + Planner.frozen(s, p, d, sl)) / 2.0;
            for (Item it : r.items) {
                if (s.pantry.contains(it.id) || s.useUp.contains(it.id)) continue;
                Double q = need.get(it.id);
                need.put(it.id, (q == null ? 0 : q) + it.qty * scale);
                if (usedIn != null) {
                    List<String> u = usedIn.get(it.id);
                    if (u == null) { u = new ArrayList<String>(); usedIn.put(it.id, u); }
                    if (!u.contains(Data.name(r))) u.add(Data.name(r));
                }
            }
        }
        return need;
    }

    static List<String> categoryOrder(Settings s) {
        List<String> o = new ArrayList<String>();
        for (String c : s.aisleOrder) if (Arrays.asList(Data.CATS).contains(c) && !o.contains(c)) o.add(c);
        for (String c : Data.CATS) if (!o.contains(c)) o.add(c);
        return o;
    }

    static List<Line> build(Settings s, Plan p) {
        Map<String, List<String>> used = new HashMap<String, List<String>>();
        LinkedHashMap<String, Double> need = needs(s, p, used);
        List<Line> all = new ArrayList<Line>();
        for (Map.Entry<String, Double> e : need.entrySet()) {
            Line l = new Line();
            l.ing = Data.ING.get(e.getKey());
            l.usedIn = used.get(e.getKey());
            double have = s.fridge.containsKey(e.getKey()) ? s.fridge.get(e.getKey()) : 0;
            l.fromFridge = Math.min(have, e.getValue());
            l.qty = e.getValue() - l.fromFridge;
            l.covered = l.qty <= l.ing.pack * 0.02; // fridge covers (almost) everything
            all.add(l);
        }
        List<Line> out = new ArrayList<Line>();
        for (String cat : categoryOrder(s)) for (Line l : all) if (l.ing.cat.equals(cat)) out.add(l);
        for (Line l : out) {
            l.packs = l.covered ? 0 : (int) Math.ceil(l.qty / l.ing.pack - 1e-9);
            if (!l.covered && l.packs < 1) l.packs = 1;
            l.cost = l.packs * l.ing.price;
        }
        return out;
    }

    /** Cost of a line at a store: your own price if you set one, otherwise the estimate. */
    static double cost(Settings s, Line l, Store st) {
        if (st != null) {
            Double own = s.ownPrices.get(st.id + ":" + l.ing.id);
            if (own != null) return l.packs * own;
        }
        return l.cost * (st == null ? 1.0 : st.index);
    }

    /** The shop a line is bought at when the list is split by aisle: that aisle's shop if it's one of yours, else main. */
    static Store storeFor(Settings s, Line l, Store main) {
        String id = s.catStore.get(l.ing.cat);
        if (id == null || id.isEmpty() || !s.stores.contains(id)) return main;
        Store st = Data.store(id);
        return st == null ? main : st;
    }

    static boolean split(Settings s, Store main) {
        for (Map.Entry<String, String> e : s.catStore.entrySet())
            if (!e.getValue().isEmpty() && s.stores.contains(e.getValue()) && (main == null || !e.getValue().equals(main.id))) return true;
        return false;
    }

    /**
     * One shop's basket: {known, model} = the cost of the lines bought there from your own typed prices, and from
     * Basil's price model. With a split list only that shop's lines count; otherwise every line is bought at main.
     */
    static double[] basket(Settings s, List<Line> lines, Store main, Store st) {
        double known = 0, model = 0;
        boolean split = split(s, main);
        for (Line l : lines) {
            Store at = split ? storeFor(s, l, main) : main;
            if (at != st && (at == null || st == null || !at.id.equals(st.id))) continue;
            if (st != null && s.ownPrices.containsKey(st.id + ":" + l.ing.id)) known += cost(s, l, st);
            else model += cost(s, l, st);
        }
        return new double[]{known, model};
    }

    /** Total with the split, and per shop (in the order shops first appear). */
    static LinkedHashMap<Store, Double> splitTotals(Settings s, List<Line> lines, Store main) {
        LinkedHashMap<Store, Double> m = new LinkedHashMap<Store, Double>();
        for (Line l : lines) {
            Store st = storeFor(s, l, main);
            Double t = m.get(st);
            m.put(st, (t == null ? 0 : t) + cost(s, l, st));
        }
        return m;
    }

    /** What's left over after the recipes use what they need (e.g. 70 g of a 250 g ricotta), in the ingredient's unit. */
    static double spare(Line l) {
        if (l.covered || l.packs <= 0) return 0;
        double sp = l.packs * l.ing.pack - l.qty;
        if (l.ing.unit.equals("pc")) return sp >= 1 ? Math.floor(sp) : 0;
        return sp >= Math.max(5, l.ing.pack * 0.1) ? Kitchen.round(sp, l.ing.unit) : 0;
    }

    static double total(Settings s, List<Line> lines, Store st) {
        double t = 0;
        for (Line l : lines) t += cost(s, l, st);
        return t;
    }

    static final Set<String> STAPLE_CATS = new HashSet<String>(Arrays.asList(
            "Pasta, Rice & Grains", "Tins & Jars", "Oils, Spices & Condiments", "Frozen"));

    static boolean staple(Line l) { return STAPLE_CATS.contains(l.ing.cat); }

    /** Same line scaled to several weeks of use, re-rounded to whole packs. */
    static Line weeks(Line l, int weeks) {
        Line n = new Line();
        n.ing = l.ing; n.qty = l.qty * weeks; n.usedIn = l.usedIn; n.fromFridge = l.fromFridge; n.covered = l.covered;
        if (l.covered) return n;
        n.packs = (int) Math.ceil(n.qty / n.ing.pack - 1e-9);
        if (n.packs < 1) n.packs = 1;
        n.cost = n.packs * n.ing.price;
        return n;
    }

    static double total(List<Line> lines, double index) {
        double t = 0;
        for (Line l : lines) t += l.cost * index;
        return t;
    }

    /** What to pick up, in a few words: "2 × 500 g", "3", "1 × pack of 6". */
    static String buyText(Line l) {
        Ing g = l.ing;
        if (g.unit.equals("pc")) return g.pack > 1 ? l.packs + " × " + Tr.t("pack of") + " " + Data.qty(g.pack, "pc") : String.valueOf(l.packs);
        return l.packs + " × " + Data.qty(g.pack, g.unit);
    }

    static String packText(Line l) {
        Ing g = l.ing;
        String need = Data.qty(l.qty, g.unit) + " " + Tr.t("needed");
        String buy = buyText(l);
        String s = need + "  ·  " + Tr.t("buy") + " " + buy;
        double sp = spare(l);
        if (sp > 0) s += "  ·  " + String.format(Tr.t("%s spare"), Data.qty(sp, g.unit));
        if (l.fromFridge > 0.5) s += "  ·  " + String.format(Tr.t("%s from your fridge"), Data.qty(l.fromFridge, g.unit));
        return s;
    }
}
