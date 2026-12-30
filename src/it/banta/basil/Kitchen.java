package it.banta.basil;

import java.util.*;

class FridgeItem {
    String id;
    double qty;
    long added;
    long expires; // 0 = estimate from the ingredient's shelf life
    FridgeItem(String id, double qty, long added) { this.id = id; this.qty = qty; this.added = added; }
}

class Cooked {
    String rid;
    long time;
    int stars; // 0 = not rated
    Cooked(String rid, long time, int stars) { this.rid = rid; this.time = time; this.stars = stars; }
}

class FrozenPortion {
    String rid;
    int portions;
    long added;
    FrozenPortion(String rid, int portions, long added) { this.rid = rid; this.portions = portions; this.added = added; }
}

/** Fridge, history and freezer logic. Android-free so it can be tested on a desktop JVM. */
final class Kitchen {
    static final long DAY = 86400000L;

    /** Rough days an opened/leftover item keeps. Deliberately conservative. */
    static int shelfDays(Ing g) {
        String id = g.id;
        if (id.equals("parmesan") || id.equals("pecorino") || id.equals("butter")) return 30;
        if (id.equals("egg")) return 21;
        if (id.equals("potato") || id.equals("sweet_potato") || id.equals("onion") || id.equals("red_onion") || id.equals("garlic")) return 30;
        if (id.equals("carrot") || id.equals("cabbage") || id.equals("celery")) return 14;
        if (id.equals("lemon") || id.equals("lime") || id.equals("orange") || id.equals("apple") || id.equals("pear")) return 14;
        if (id.equals("pumpkin")) return 7;
        String c = g.cat;
        if (c.equals("Produce")) return 5;
        if (c.equals("Meat & Fish")) return 2;
        if (c.equals("Dairy, Eggs & Chilled")) return 4;
        if (c.equals("Bakery")) return 3;
        if (c.equals("Tins & Jars")) return 3;      // once opened
        if (c.equals("Frozen")) return 90;
        if (c.equals("Pasta, Rice & Grains")) return 180;
        if (c.equals("Other")) return 60;
        return 30;
    }

    static long useBy(FridgeItem f) {
        if (f.expires > 0) return f.expires;
        Ing g = Data.ING.get(f.id);
        return f.added + (g == null ? 7 : shelfDays(g)) * DAY;
    }

    static int daysLeft(FridgeItem f, long now) {
        return (int) Math.floor((useBy(f) - now) / (double) DAY);
    }

    /**
     * Work out what's left after a planned week: what was at home + what was bought − what the plan used.
     * If nothing was ticked on the list we assume everything on it was bought.
     */
    static Map<String, FridgeItem> rollover(Settings s, Plan old, Map<String, FridgeItem> fridge, Set<String> checked, long now) {
        Map<String, FridgeItem> out = new LinkedHashMap<String, FridgeItem>();
        for (FridgeItem f : fridge.values()) { FridgeItem c = new FridgeItem(f.id, f.qty, f.added); c.expires = f.expires; out.put(f.id, c); }
        if (old == null) return out;
        Settings tmp = copyForShopping(s, fridge);
        List<Line> lines = Shopping.build(tmp, old);
        boolean assumeAll = true;
        for (Line l : lines) if (checked.contains(l.ing.id)) { assumeAll = false; break; }
        Map<String, Double> need = Shopping.needs(tmp, old, null);
        Map<String, Double> bought = new HashMap<String, Double>();
        for (Line l : lines) {
            if (l.covered) continue;
            int packs = l.packs;
            if (s.bulkStaples && Shopping.staple(l)) packs = Shopping.weeks(l, 4).packs;
            // items already moved into the kitchen from the shopping list are in 'have'
            if (checked.contains("moved:" + l.ing.id)) continue;
            if (assumeAll || checked.contains(l.ing.id)) bought.put(l.ing.id, packs * l.ing.pack);
        }
        Set<String> ids = new LinkedHashSet<String>(need.keySet());
        ids.addAll(bought.keySet());
        for (String id : ids) {
            Ing g = Data.ING.get(id);
            if (g == null || g.cat.equals("Oils, Spices & Condiments")) continue;
            double have = out.containsKey(id) ? out.get(id).qty : 0;
            double b = bought.containsKey(id) ? bought.get(id) : 0;
            double n = need.containsKey(id) ? need.get(id) : 0;
            double left = have + b - n;
            if (left <= Math.max(g.pack * 0.08, g.unit.equals("pc") ? 0.25 : 15)) { out.remove(id); continue; }
            long added = b > 0 ? now : (out.containsKey(id) ? out.get(id).added : now);
            FridgeItem nf = new FridgeItem(id, round(left, g.unit), added);
            if (b <= 0 && out.containsKey(id)) nf.expires = out.get(id).expires;
            out.put(id, nf);
        }
        return out;
    }

    /* ---------------- coarse levels & the weekly check ---------------- */

    /** Oils, spices, sauces and condiments are tracked as Full / Half / Low instead of exact grams. */
    static boolean coarse(Ing g) { return g != null && g.cat.equals("Oils, Spices & Condiments"); }

    static final double[] LEVEL_FRACTION = {0, 0.2, 0.5, 1.0}; // Out, Low, Half, Full

    /** 3 = Full, 2 = Half, 1 = Low, 0 = Out, from the amount left against one pack. */
    static int level(FridgeItem f, Ing g) {
        double fr = f.qty / Math.max(1e-9, g.pack);
        return fr >= 0.75 ? 3 : fr >= 0.35 ? 2 : fr > 0 ? 1 : 0;
    }

    static double qtyForLevel(int level, Ing g) { return round(LEVEL_FRACTION[Math.max(0, Math.min(3, level))] * g.pack, g.unit); }

    /** Tapping a coarse item steps Full → Half → Low → Out (removed). Returns the new level. */
    static int stepDown(Map<String, FridgeItem> fridge, FridgeItem f, Ing g) {
        int l = level(f, g) - 1;
        if (l <= 0) { fridge.remove(f.id); return 0; }
        f.qty = Math.max(qtyForLevel(l, g), g.unit.equals("pc") ? 0.25 : 1);
        return l;
    }

    /**
     * How far real receipts run from Basil's estimates: the median of paid ÷ estimated over the last 6 receipts.
     * receipts = {time, estimate, actual}; needs 2 or more; kept between 0.5 and 2 so one odd shop can't skew it. 1 = no data.
     */
    static double receiptFactor(List<double[]> receipts) {
        List<Double> r = new ArrayList<Double>();
        for (double[] x : receipts) {
            if (r.size() >= 6) break;
            double q = receiptRatio(x);
            if (q > 0) r.add(q);
        }
        if (r.size() < 2) return 1;
        Collections.sort(r);
        int n = r.size();
        double m = n % 2 == 1 ? r.get(n / 2) : (r.get(n / 2 - 1) + r.get(n / 2)) / 2;
        return Math.max(0.5, Math.min(2, m));
    }

    /**
     * How far Basil's own price model was off on one receipt {time, estimate, actual, knownEst}. knownEst is the part
     * of the estimate that came from prices you typed (own prices): those are exact, so they're taken out of both
     * sides and only the modelled part is compared. Receipts from 2.4 and earlier have no knownEst (0) and compare
     * whole. Returns 0 for a receipt that can't be used.
     */
    static double receiptRatio(double[] x) {
        double est = x[1], paid = x[2], known = x.length > 3 ? x[3] : 0;
        if (est <= 1 || paid <= 0) return 0;
        double model = est - known;
        if (known > 0 && model >= 1 && paid > known) return (paid - known) / model;
        return paid / est;
    }

    /** A shop's likely total: own prices as typed, the modelled part corrected by that shop's receipt factor. */
    static double calibratedTotal(double known, double model, double factor) { return known + model * factor; }

    /**
     * The receipt factor for one shop: its own receipts when it has 2 or more, otherwise all receipts.
     * stores = the store id of each receipt (parallel to receipts).
     */
    static double receiptFactor(List<double[]> receipts, List<String> stores, String store) {
        if (store != null && stores != null) {
            List<double[]> mine = new ArrayList<double[]>();
            for (int i = 0; i < receipts.size() && i < stores.size(); i++) if (store.equals(stores.get(i))) mine.add(receipts.get(i));
            int usable = 0;
            for (double[] x : mine) if (receiptRatio(x) > 0) usable++;
            if (usable >= 2) return receiptFactor(mine);
        }
        return receiptFactor(receipts);
    }

    /** Ingredients thrown away at least `min` times in the rows given, most often first. */
    static List<String> oftenWasted(List<String> ings, int min) {
        final Map<String, Integer> n = new HashMap<String, Integer>();
        for (String g : ings) n.put(g, (n.containsKey(g) ? n.get(g) : 0) + 1);
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() >= min) out.add(e.getKey());
        Collections.sort(out, new Comparator<String>() {
            public int compare(String a, String b) { int c = n.get(b) - n.get(a); return c != 0 ? c : a.compareTo(b); }
        });
        return out;
    }

    /** Value of thrown-away food at shelf prices (EUR). qty and ingredient ids in parallel lists. */
    static double wasteValue(List<double[]> rows, List<String> ings) {
        double v = 0;
        for (int i = 0; i < rows.size(); i++) {
            Ing g = Data.ING.get(ings.get(i));
            if (g != null && g.pack > 0) v += rows.get(i)[1] / g.pack * g.price;
        }
        return v;
    }

    static final int KEEP = 0, HALF = 1, GONE = 2;

    /** The 30-second weekly check: keep as is, about half left, or gone. */
    static void audit(Map<String, FridgeItem> fridge, String id, int choice) {
        FridgeItem f = fridge.get(id);
        if (f == null) return;
        if (choice == GONE) { fridge.remove(id); return; }
        if (choice == HALF) {
            Ing g = Data.ING.get(id);
            double q = g == null ? f.qty / 2 : round(f.qty / 2, g.unit);
            if (q <= 0) fridge.remove(id); else f.qty = q;
        }
    }

    /** Offer the check before planning when there's enough at home and it wasn't done in the last 5 days. */
    static boolean auditDue(Map<String, FridgeItem> fridge, long lastAudit, long now) {
        return fridge.size() >= 3 && now - lastAudit > 5 * DAY;
    }

    static double round(double q, String unit) {
        if (unit.equals("pc")) return Math.round(q * 4) / 4.0;
        return Math.round(q / 5.0) * 5.0;
    }

    private static Settings copyForShopping(Settings s, Map<String, FridgeItem> fridge) {
        Settings t = new Settings();
        t.people = s.people; t.workDays = s.workDays; t.workLunches = s.workLunches;
        t.pantry = s.pantry; t.useUp = s.useUp; t.bulkStaples = s.bulkStaples;
        t.fridge = new HashMap<String, Double>();
        for (FridgeItem f : fridge.values()) t.fridge.put(f.id, f.qty);
        return t;
    }

    /** Drop items well past their use-by date. */
    static void prune(Map<String, FridgeItem> fridge, long now) {
        Iterator<FridgeItem> it = fridge.values().iterator();
        while (it.hasNext()) {
            FridgeItem f = it.next();
            Ing g = Data.ING.get(f.id);
            if (g == null || now > f.added + 2L * shelfDays(g) * DAY + 2 * DAY || f.qty <= 0) it.remove();
        }
    }

    /** Copy fridge + history data into the settings object the planner reads. */
    static void apply(Settings s, Map<String, FridgeItem> fridge, List<Cooked> history, long now) {
        s.fridge.clear(); s.fridgeUrgent.clear();
        for (FridgeItem f : fridge.values()) {
            s.fridge.put(f.id, f.qty);
            if (daysLeft(f, now) <= 2) s.fridgeUrgent.add(f.id);
        }
        Map<String, double[]> agg = new HashMap<String, double[]>();
        s.recent.clear();
        for (Cooked c : history) {
            if (c.stars > 0) {
                double[] a = agg.get(c.rid);
                if (a == null) { a = new double[2]; agg.put(c.rid, a); }
                a[0] += c.stars; a[1]++;
            }
            if (now - c.time < 14 * DAY) s.recent.add(c.rid);
        }
        s.ratings.clear();
        for (Map.Entry<String, double[]> e : agg.entrySet()) s.ratings.put(e.getKey(), e.getValue()[0] / e.getValue()[1]);
    }

    /** A new plan reusing the recipes of a past week, fitted to current meal settings. */
    static Plan repeat(Settings s, Plan past, long start, Random rnd) {
        Plan p = Planner.generate(s, null, rnd, start);
        for (int d = 0; d < 7; d++) for (Slot sl : p.days.get(d)) {
            for (Slot o : past.days.get(d))
                if (o.meal.equals(sl.meal) && o.rid != null && Data.BY_ID.containsKey(o.rid)) {
                    sl.rid = o.rid; sl.leftover = o.leftover; sl.batch = o.batch; sl.skip = false; sl.freezer = false;
                }
        }
        return p;
    }

    static double avgStars(List<Cooked> history, String rid) {
        double sum = 0; int n = 0;
        for (Cooked c : history) if (c.rid.equals(rid) && c.stars > 0) { sum += c.stars; n++; }
        return n == 0 ? 0 : sum / n;
    }

    static int timesCooked(List<Cooked> history, String rid) {
        int n = 0;
        for (Cooked c : history) if (c.rid.equals(rid)) n++;
        return n;
    }

    static long lastCooked(List<Cooked> history, String rid) {
        long t = 0;
        for (Cooked c : history) if (c.rid.equals(rid)) t = Math.max(t, c.time);
        return t;
    }

    /* ---------------- Cook & Log ---------------- */

    /**
     * Slots whose food is cooked in the same session as slot sl on day d: the next day's leftover lunch,
     * the rest of a batch-cooked chunk, and extra portions the user linked to later slots.
     * Does not include sl itself.
     */
    static List<int[]> linked(Plan p, int d, Slot sl) {
        List<int[]> out = new ArrayList<int[]>();
        if (sl.rid == null) return out;
        Slot lo = Planner.leftoverFrom(p, d, sl);
        if (lo != null) out.add(new int[]{d + 1, p.days.get(d + 1).indexOf(lo)});
        int[] b = Planner.batchInfo(p, d, sl);
        if (b != null && b[0] == d)
            for (int k = b[0] + 1; k <= b[1]; k++) { Slot x = Planner.find(p, k, "L"); if (x != null) out.add(new int[]{k, p.days.get(k).indexOf(x)}); }
        for (int k = d + 1; k < 7; k++)
            for (int j = 0; j < p.days.get(k).size(); j++) {
                Slot x = p.days.get(k).get(j);
                if (x.srcDay == d && sl.rid.equals(x.rid)) out.add(new int[]{k, j});
            }
        return out;
    }

    /** Is this slot eaten from food cooked earlier (so it has nothing to cook)? */
    static boolean fromEarlier(Plan p, int d, Slot sl) {
        if (sl.srcDay >= 0 || sl.leftover || sl.freezer) return true;
        int[] b = Planner.batchInfo(p, d, sl);
        return b != null && b[0] != d;
    }

    /** Ingredient amounts used when cooking slot sl and everything linked to it. */
    static LinkedHashMap<String, Double> cookAmounts(Settings s, Plan p, int d, Slot sl) {
        LinkedHashMap<String, Double> m = new LinkedHashMap<String, Double>();
        Recipe r = sl.rid == null ? null : Data.BY_ID.get(sl.rid);
        if (r == null) return m;
        double portions = s.servings(d, sl);
        for (int[] l : linked(p, d, sl)) portions += s.servings(l[0], p.days.get(l[0]).get(l[1]));
        for (Item it : r.items) {
            Double q = m.get(it.id);
            m.put(it.id, (q == null ? 0 : q) + it.qty * portions / 2.0);
        }
        return m;
    }

    static int cookPortions(Settings s, Plan p, int d, Slot sl) {
        int n = s.servings(d, sl);
        for (int[] l : linked(p, d, sl)) n += s.servings(l[0], p.days.get(l[0]).get(l[1]));
        return n;
    }

    /** Takes used amounts out of the fridge; items that run out are removed. Returns what was actually taken. */
    static Map<String, Double> deduct(Map<String, FridgeItem> fridge, Map<String, Double> used) {
        Map<String, Double> taken = new LinkedHashMap<String, Double>();
        for (Map.Entry<String, Double> e : used.entrySet()) {
            FridgeItem f = fridge.get(e.getKey());
            if (f == null || e.getValue() <= 0) continue;
            double t = Math.min(f.qty, e.getValue());
            f.qty -= t;
            taken.put(e.getKey(), t);
            Ing g = Data.ING.get(f.id);
            double min = g == null ? 0 : (g.unit.equals("pc") ? 0.2 : 5);
            if (f.qty <= min) fridge.remove(f.id);
        }
        return taken;
    }

    /** Marks the session's slots as cooked so the shopping list and next week's leftovers stop counting them. */
    static void markCooked(Plan p, int d, Slot sl) {
        sl.cooked = true;
        for (int[] l : linked(p, d, sl)) p.days.get(l[0]).get(l[1]).cooked = true;
    }

    /* ---------------- Use it up ---------------- */

    /** How much of a recipe the kitchen already covers. */
    static final class Stock {
        int have, total;
        double score;          // 0..1+, higher = cook this first
        boolean urgent;        // uses something that should be eaten within 2 days
        final List<String> missing = new ArrayList<String>();
    }

    static boolean staple(Ing g, Settings s) {
        return g.cat.equals("Oils, Spices & Condiments") || s.pantry.contains(g.id);
    }

    static Stock stock(Recipe r, Settings s, Map<String, FridgeItem> fridge, long now) {
        Stock st = new Stock();
        double boost = 0;
        for (Item it : r.items) {
            Ing g = Data.ING.get(it.id);
            if (g == null || staple(g, s)) continue;
            st.total++;
            FridgeItem f = fridge.get(it.id);
            double need = it.qty * s.people / 2.0;
            if (f != null && f.qty >= need * 0.5) {
                st.have++;
                int left = daysLeft(f, now);
                if (left <= 2) { boost += 0.25; st.urgent = true; }
                else if (left <= 4) boost += 0.1;
            } else st.missing.add(it.id);
        }
        st.score = (st.total == 0 ? 0 : st.have / (double) st.total) + boost;
        return st;
    }

    /** A recipe that uses up something that goes off soon. */
    static final class Idea { Recipe r; Stock st; }

    /** Lunches and dinners that use up what goes off soonest: best first, ties by id. Food past its use-by is never suggested. */
    static List<Idea> ideas(Settings s, Map<String, FridgeItem> all, long now, int n) {
        List<Idea> out = new ArrayList<Idea>();
        Map<String, FridgeItem> fridge = new HashMap<String, FridgeItem>();
        for (FridgeItem f : all.values()) if (daysLeft(f, now) >= 0) fridge.put(f.id, f);
        for (Recipe r : Data.RECIPES) {
            if (r.ready || (r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0) || !Data.fits(r, s)
                    || Data.unverifiedBlocked(r, s) || s.hidden.contains(r.id)) continue;
            Idea x = new Idea();
            x.r = r; x.st = stock(r, s, fridge, now);
            if (x.st.urgent) out.add(x);
        }
        Collections.sort(out, new Comparator<Idea>() {
            public int compare(Idea a, Idea b) { int c = Double.compare(b.st.score, a.st.score); return c != 0 ? c : a.r.id.compareTo(b.r.id); }
        });
        return out.size() > n ? new ArrayList<Idea>(out.subList(0, n)) : out;
    }
}
