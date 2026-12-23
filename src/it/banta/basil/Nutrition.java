package it.banta.basil;

import java.util.*;

/** Nutrient totals, daily targets, plan balance scoring, swap suggestions and a food log. */
final class Nutrition {
    private Nutrition() { }

    /** A bundle of nutrients (per serving, per meal or per day). */
    static final class Nut {
        double kcal, prot, carb, fat, fibre, sugar, salt, fv;
        void add(Nut o, double m) {
            kcal += o.kcal * m; prot += o.prot * m; carb += o.carb * m; fat += o.fat * m;
            fibre += o.fibre * m; sugar += o.sugar * m; salt += o.salt * m; fv += o.fv * m;
        }
        Nut copy() { Nut n = new Nut(); n.add(this, 1); return n; }
    }

    static Nut of(Recipe r) {
        Nut n = new Nut();
        n.kcal = r.kcal; n.prot = r.prot; n.carb = r.carb; n.fat = r.fat;
        n.fibre = r.fibre; n.sugar = r.sugar; n.salt = r.salt; n.fv = r.fv;
        return n;
    }

    static Nut of(Ing g, double qty) {
        double m = g.unit.equals("pc") ? qty : qty / 100.0;
        Nut n = new Nut();
        n.kcal = g.kcal * m; n.prot = g.prot * m; n.carb = g.carb * m; n.fat = g.fat * m;
        n.fibre = g.fibre * m; n.sugar = g.sugar * m; n.salt = g.salt * m; n.fv = g.fv * m;
        return n;
    }

    /* ---------------- targets ---------------- */

    static final double[] ACTIVITY = {1.2, 1.375, 1.55, 1.725};

    static final class Targets {
        int kcal;
        double protMin, carbLo, carbHi, fatLo, fatHi, fibreMin, sugarMax, saltMax, fvMin;
        int water; // glasses of 250 ml
        boolean custom;
        int dayType = -1; // 1 training, 0 rest, -1 not adjusted
    }

    /** Resting energy (Mifflin–St Jeor) × activity, adjusted for the goal. */
    static int estimateKcal(Settings s) {
        double bmr = 10 * s.weightKg + 6.25 * s.heightCm - 5 * s.age
                + (s.sex.equals("m") ? 5 : s.sex.equals("f") ? -161 : -78);
        double tdee = bmr * ACTIVITY[Math.max(0, Math.min(3, s.activity))];
        String goal = goal(s);
        if (goal.equals("lose")) tdee *= 0.85;
        else if (goal.equals("gain")) tdee *= 1.10;
        return (int) (Math.round(tdee / 10.0) * 10);
    }

    /**
     * Adaptive energy estimate from what was actually eaten and how weight moved: average logged kcal per logged day
     * minus the weight trend (least-squares slope, kg/day) × 7700 kcal/kg. dayKcal = kcal per logged day (yyyyMMdd)
     * inside the window, weights = {time ms, kg} inside the window. Needs ≥ 14 logged days and ≥ 3 weigh-ins spanning
     * ≥ 14 days; returns {kcal/day, logged days, weigh-in span in days} or null. Same maths as core.js B.adaptiveTdee.
     */
    static int[] adaptiveTdee(Map<String, Double> dayKcal, List<double[]> weights) {
        int days = 0; double sum = 0;
        for (Double k : dayKcal.values()) if (k != null && k >= 500) { days++; sum += k; } // a near-empty day is a forgotten log
        if (days < 14 || weights == null || weights.size() < 3) return null;
        double t0 = weights.get(0)[0], mx = 0, my = 0, tMin = Double.MAX_VALUE, tMax = -Double.MAX_VALUE;
        for (double[] w : weights) { double x = (w[0] - t0) / 86400000.0; mx += x; my += w[1]; tMin = Math.min(tMin, w[0]); tMax = Math.max(tMax, w[0]); }
        int n = weights.size();
        mx /= n; my /= n;
        double span = (tMax - tMin) / 86400000.0;
        if (span < 14) return null;
        double sxy = 0, sxx = 0;
        for (double[] w : weights) { double x = (w[0] - t0) / 86400000.0 - mx; sxy += x * (w[1] - my); sxx += x * x; }
        double slope = sxx == 0 ? 0 : sxy / sxx;
        double tdee = sum / days - slope * 7700;
        if (tdee < 1000 || tdee > 6000) return null;
        return new int[]{(int) (Math.round(tdee / 10.0) * 10), days, (int) Math.round(span)};
    }

    /** The adaptive estimate turned into a target for the current goal (same factors as estimateKcal). */
    static int adaptiveTarget(Settings s, int tdee) {
        String g = goal(s);
        double k = g.equals("lose") ? tdee * 0.85 : g.equals("gain") ? tdee * 1.10 : tdee;
        return (int) (Math.round(k / 10.0) * 10);
    }

    /** Weight goal; the gym setting wins when it's on. */
    static String goal(Settings s) {
        if (s.fitness.equals("cut")) return "lose";
        if (s.fitness.equals("muscle")) return "gain";
        return s.weightGoal;
    }

    static Targets targets(Settings s) {
        Targets t = new Targets();
        t.custom = s.kcalCustom > 0;
        t.kcal = t.custom ? s.kcalCustom : estimateKcal(s);
        // Italian LARN reference ranges; WHO for salt and fruit & veg
        t.protMin = Math.max(0.9 * s.weightKg, s.proteinTarget());
        t.carbLo = t.kcal * 0.45 / 4; t.carbHi = t.kcal * 0.60 / 4;
        t.fatLo = t.kcal * 0.20 / 9; t.fatHi = t.kcal * 0.35 / 9;
        if (s.style.contains("lowcarb")) { t.carbLo = t.kcal * 0.10 / 4; t.carbHi = t.kcal * 0.30 / 4; t.fatHi = t.kcal * 0.55 / 9; }
        t.fibreMin = Math.max(25, t.kcal / 1000.0 * 12.6);
        t.sugarMax = t.kcal * 0.15 / 4;
        t.saltMax = 5;
        t.fvMin = 400;
        t.water = s.sex.equals("m") ? 10 : 8;
        return t;
    }

    /** Day target when it follows the watch: resting × 1.2 plus most of the active calories burned. */
    static Targets targets(Settings s, double activeKcal) {
        if (!s.hcActivity || activeKcal < 0 || s.kcalCustom > 0) return targets(s);
        int keep = s.activity;
        s.activity = 0;
        Targets t = targets(s);
        s.activity = keep;
        int k = t.kcal + (int) Math.round(activeKcal * 0.8 / 10.0) * 10;
        double f = k / (double) t.kcal;
        t.kcal = k;
        t.carbLo *= f; t.carbHi *= f; t.fatLo *= f; t.fatHi *= f; t.sugarMax *= f;
        t.fibreMin = Math.max(25, t.kcal / 1000.0 * 12.6);
        return t;
    }

    /** Day type from watch data: 1 = training day, 0 = rest day, -1 = unknown. */
    static int dayType(double activeKcal, int exMinutes, boolean strength) {
        if (activeKcal < 0 && exMinutes <= 0) return -1;
        return strength || exMinutes >= 20 || activeKcal >= 350 ? 1 : 0;
    }

    /**
     * Targets for one day using watch data. With "training/rest days" on, a training day gets ~10% more energy and
     * at least 1.6 g/kg protein (2.0 when building muscle or cutting), a rest day ~8% less energy and at least 1.2 g/kg.
     */
    static Targets targets(Settings s, double activeKcal, int exMinutes, boolean strength) {
        Targets t = targets(s, activeKcal);
        if (!s.trainingDays) return t;
        int type = dayType(activeKcal, exMinutes, strength);
        if (type < 0) return t;
        t.dayType = type;
        if (s.kcalCustom == 0 && !s.hcActivity) {
            double f = type == 1 ? 1.10 : 0.92;
            t.kcal = (int) (Math.round(t.kcal * f / 10.0) * 10);
            t.carbLo *= f; t.carbHi *= f; t.fatLo *= f; t.fatHi *= f; t.sugarMax *= f;
        }
        double perKg = type == 1 ? (s.fitness.equals("none") ? 1.6 : 2.0) : 1.2;
        t.protMin = Math.max(t.protMin, perKg * s.weightKg);
        return t;
    }

    /** How today's calorie target is made up, so the maths can be checked: Base + Watch ± Goal ± Day = Target. */
    static final class Breakdown {
        int base, goal, watch, day, total;
        boolean custom, watchUsed;
    }

    /** Same numbers as targets(s, activeKcal, exMinutes, strength).kcal, split into parts. activeKcal < 0 = no watch data. */
    static Breakdown breakdown(Settings s, double activeKcal, int exMinutes, boolean strength) {
        Breakdown b = new Breakdown();
        if (s.kcalCustom > 0) { b.custom = true; b.base = b.total = s.kcalCustom; return b; }
        b.watchUsed = s.hcActivity && activeKcal >= 0;
        int keep = s.activity;
        if (b.watchUsed) s.activity = 0;
        int estimate = estimateKcal(s);
        double bmr = 10 * s.weightKg + 6.25 * s.heightCm - 5 * s.age + (s.sex.equals("m") ? 5 : s.sex.equals("f") ? -161 : -78);
        b.base = (int) (Math.round(bmr * ACTIVITY[Math.max(0, Math.min(3, s.activity))] / 10.0) * 10);
        s.activity = keep;
        b.goal = estimate - b.base;
        b.watch = b.watchUsed ? (int) Math.round(activeKcal * 0.8 / 10.0) * 10 : 0;
        int k = estimate + b.watch;
        if (s.trainingDays && !s.hcActivity) {
            int type = dayType(activeKcal, exMinutes, strength);
            if (type >= 0) b.day = (int) (Math.round(k * (type == 1 ? 1.10 : 0.92) / 10.0) * 10) - k;
        }
        b.total = k + b.day;
        return b;
    }

    /* ---------------- recurring gaps ---------------- */

    /** A pattern over the last week of logging, e.g. protein low on 5 of 6 logged days. */
    static final class Gap {
        String what; int days, of;
        Gap(String what, int days, int of) { this.what = what; this.days = days; this.of = of; }
    }

    /**
     * Gaps that recur on most logged days of the 7 ending at 'day' (needs at least 4 logged days).
     * what: protein, fibre, fv (fruit & veg), water, kcal_low.
     */
    static List<Gap> gaps(List<Entry> log, Map<String, Integer> water, Targets t, long day) {
        List<Gap> out = new ArrayList<Gap>();
        int logged = 0, prot = 0, fib = 0, fv = 0, wat = 0, low = 0, waterDays = 0;
        for (int i = 0; i < 7; i++) {
            String k = dayKey(day - i * 86400000L);
            Nut n = new Nut();
            boolean any = false;
            for (Entry e : log) if (e.day.equals(k)) { n.add(e.n, 1); any = true; }
            Integer w = water == null ? null : water.get(k);
            if (w != null && w > 0) { waterDays++; if (w < t.water * 0.6) wat++; }
            if (!any || n.kcal < 600) continue; // a barely-logged day says nothing
            logged++;
            if (n.prot < t.protMin * 0.85) prot++;
            if (n.fibre < t.fibreMin * 0.7) fib++;
            if (n.fv < t.fvMin * 0.6) fv++;
            if (n.kcal < t.kcal * 0.7) low++;
        }
        if (logged >= 4) {
            int need = Math.max(4, (int) Math.ceil(logged * 0.6));
            if (prot >= need) out.add(new Gap("protein", prot, logged));
            if (fib >= need) out.add(new Gap("fibre", fib, logged));
            if (fv >= need) out.add(new Gap("fv", fv, logged));
            if (low >= need) out.add(new Gap("kcal_low", low, logged));
        }
        if (waterDays >= 4 && wat >= Math.max(4, (int) Math.ceil(waterDays * 0.6))) out.add(new Gap("water", wat, waterDays));
        return out;
    }

    /** Typical share of the day's energy for each meal. */
    static double share(String meal) {
        switch (meal.charAt(0)) {
            case 'B': return 0.20;
            case 'A': case 'E': return 0.075;
            default: return 0.325;
        }
    }

    /** Share of a day covered by the meals the planner fills (e.g. 0.8 without breakfast). */
    static double plannedShare(Settings s) {
        double sh = 0;
        for (String m : s.meals()) sh += share(m);
        return Math.min(1.0, sh);
    }

    /* ---------------- plan totals & balance ---------------- */

    static Recipe recipe(Slot sl) {
        if (sl == null || sl.skip || sl.rid == null) return null;
        return Data.BY_ID.get(sl.rid);
    }

    /** Per-person totals for one day of the plan; share = fraction of the day those meals cover. */
    static Nut day(Plan p, int d, double[] shareOut) {
        Nut n = new Nut();
        double sh = 0;
        for (Slot sl : p.days.get(d)) {
            Recipe r = recipe(sl);
            if (r == null) continue;
            n.add(of(r), 1);
            sh += share(sl.meal);
        }
        if (shareOut != null) shareOut[0] = Math.min(1.0, sh);
        return n;
    }

    /** 0 = perfect. Compares totals against the targets scaled to the share of the day covered. */
    static double penalty(Nut n, Targets t, double share) {
        if (share <= 0) return 0;
        double pen = 0;
        double k = t.kcal * share;
        double dk = Math.abs(n.kcal - k) / k;
        pen += 2.0 * Math.max(0, dk - 0.10);
        if (n.prot < t.protMin * share) pen += 1.5 * (t.protMin * share - n.prot) / (t.protMin * share);
        double kc = Math.max(1, n.kcal);
        double cp = n.carb * 4 / kc, fp = n.fat * 9 / kc;
        double cLo = t.carbLo * 4 / t.kcal, cHi = t.carbHi * 4 / t.kcal, fLo = t.fatLo * 9 / t.kcal, fHi = t.fatHi * 9 / t.kcal;
        if (cp < cLo) pen += 2.0 * (cLo - cp); else if (cp > cHi) pen += 2.0 * (cp - cHi);
        if (fp < fLo) pen += 2.0 * (fLo - fp); else if (fp > fHi) pen += 3.0 * (fp - fHi);
        if (n.fibre < t.fibreMin * share) pen += 1.0 * (t.fibreMin * share - n.fibre) / (t.fibreMin * share);
        if (n.fv < t.fvMin * share) pen += 1.5 * (t.fvMin * share - n.fv) / (t.fvMin * share);
        if (n.sugar > t.sugarMax * share) pen += 1.0 * (n.sugar - t.sugarMax * share) / (t.sugarMax * share);
        if (n.salt > t.saltMax * share) pen += 1.0 * (n.salt - t.saltMax * share) / (t.saltMax * share);
        return pen;
    }

    /** 0–100 for display. */
    static int score(double pen) { return (int) Math.round(100 * Math.exp(-0.9 * pen)); }

    /** Planner bonus: how well this recipe completes the day so far (higher is better). */
    static double fit(Settings s, Plan p, int d, String meal, Recipe r) {
        Targets t = targets(s);
        Nut n = new Nut();
        double sh = 0;
        for (Slot sl : p.days.get(d)) {
            if (sl.meal.equals(meal)) continue;
            Recipe o = recipe(sl);
            if (o == null) continue;
            n.add(of(o), 1); sh += share(sl.meal);
        }
        n.add(of(r), 1); sh += share(meal);
        double pen = penalty(n, t, Math.min(1, sh));
        // vegetables always count a little extra, and a balanced plate for main meals
        double bonus = Math.min(0.5, r.fv / 400.0);
        if (Settings.isMain(meal) && balancedPlate(r)) bonus += 0.3;
        return -1.2 * pen + bonus;
    }

    /** Protein source + a decent portion of veg; for main meals. */
    static boolean balancedPlate(Recipe r) {
        if (r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0) return false;
        double kc = Math.max(1, r.kcal);
        return r.prot >= 15 && r.fv >= 80 && r.fat * 9 / kc <= 0.45 && r.kcal >= 300 && r.kcal <= 900;
    }

    /* ---------------- suggestions ---------------- */

    static final class Tip {
        String text;      // already translated
        int day = -1;
        Slot slot;        // slot to swap (null = plain advice)
        String swapRid;
        double gain;
    }

    /** The biggest gaps in a planned day, with one swap that helps most where possible. */
    static List<Tip> review(Settings s, Plan p, int d) {
        List<Tip> out = new ArrayList<Tip>();
        Targets t = targets(s);
        double[] sh = new double[1];
        Nut n = day(p, d, sh);
        if (sh[0] <= 0) return out;
        double base = penalty(n, t, sh[0]);
        double k = t.kcal * sh[0];
        List<String> issues = new ArrayList<String>();
        if (n.fv < t.fvMin * sh[0] * 0.75) issues.add(String.format(Tr.t("Low on fruit & veg: %s of %s portions"), portions(n.fv), portions(t.fvMin * sh[0])));
        if (n.prot < t.protMin * sh[0] * 0.85) issues.add(String.format(Tr.t("Protein a bit low: %d of %d g"), Math.round(n.prot), Math.round(t.protMin * sh[0])));
        if (n.kcal > k * 1.15) issues.add(String.format(Tr.t("About %d kcal over your target for these meals"), Math.round(n.kcal - k)));
        else if (n.kcal < k * 0.80) issues.add(String.format(Tr.t("About %d kcal under your target for these meals"), Math.round(k - n.kcal)));
        if (n.fat * 9 / Math.max(1, n.kcal) > t.fatHi * 9 / t.kcal + 0.03) issues.add(Tr.t("High in fat"));
        if (n.fibre < t.fibreMin * sh[0] * 0.7) issues.add(String.format(Tr.t("Low in fibre: %d of %d g"), Math.round(n.fibre), Math.round(t.fibreMin * sh[0])));
        if (n.salt > t.saltMax * sh[0] * 1.2) issues.add(String.format(Tr.t("Salty: ≈%s g salt before seasoning"), one(n.salt)));
        if (n.sugar > t.sugarMax * sh[0] * 1.2) issues.add(Tr.t("High in sugars"));
        if (issues.isEmpty()) return out;

        Tip head = new Tip();
        head.day = d;
        head.text = MainActivityText.join(issues, " · ");
        out.add(head);

        Tip sw = bestSwap(s, p, d, t, base);
        if (sw != null) out.add(sw);
        else {
            Tip a = new Tip();
            a.day = d;
            if (n.fv < t.fvMin * sh[0] * 0.75) a.text = Tr.t("Add a side salad or a portion of veg, and fruit as a snack.");
            else if (n.prot < t.protMin * sh[0] * 0.85) a.text = Tr.t("Add Greek yogurt, eggs or a tin of beans to one meal.");
            else if (n.kcal < k * 0.80) a.text = Tr.t("Add a snack: fruit with nuts or yogurt.");
            else a.text = Tr.t("Go a little lighter on oil, cheese and portions of pasta or bread.");
            out.add(a);
        }
        return out;
    }

    static String portions(double fvGrams) {
        double p = fvGrams / 80.0;
        return p >= 9.95 ? String.valueOf(Math.round(p)) : String.format(Locale.ROOT, "%.1f", p).replace(".0", "");
    }

    static String one(double v) { return String.format(Locale.ROOT, "%.1f", v); }

    static boolean swappable(Slot sl) { return sl.rid != null && !sl.skip && !sl.locked && !sl.leftover && !sl.batch && !sl.freezer; }

    static Tip bestSwap(Settings s, Plan p, int d, Targets t, double base) {
        Set<String> inWeek = new HashSet<String>();
        for (List<Slot> day : p.days) for (Slot sl : day) if (sl.rid != null && !sl.skip) inWeek.add(sl.rid);
        Tip best = null;
        boolean weekday = d < 5;
        for (Slot sl : p.days.get(d)) {
            if (!swappable(sl)) continue;
            Recipe cur = Data.BY_ID.get(sl.rid);
            if (cur == null) continue;
            boolean work = s.workLunch(d, sl.meal);
            List<Recipe> cands = Planner.candidates(s, sl.meal, weekday, true, work, true, s.veggieDay(d));
            for (Recipe r : cands) {
                if (r.id.equals(sl.rid) || inWeek.contains(r.id) || s.hidden.contains(r.id)) continue;
                Double rating = s.ratings.get(r.id);
                if (rating != null && rating <= 2) continue;
                String keep = sl.rid;
                sl.rid = r.id;
                double[] sh = new double[1];
                double pen = penalty(day(p, d, sh), t, sh[0]);
                sl.rid = keep;
                double gain = base - pen;
                if (s.favs.contains(r.id)) gain += 0.05;
                if (gain > 0.12 && (best == null || gain > best.gain)) {
                    best = new Tip();
                    best.day = d; best.slot = sl; best.swapRid = r.id; best.gain = gain;
                    best.text = String.format(Tr.t("Swap %s: %s → %s"), Data.mealName(sl.meal).toLowerCase(Locale.ROOT), Data.name(cur), Data.name(r));
                }
            }
        }
        return best;
    }

    /** Greedy pass over the week: apply the best swap per day while it clearly helps. Returns swaps made. */
    static int rebalance(Settings s, Plan p, Random rnd) {
        Targets t = targets(s);
        int swaps = 0;
        for (int d = 0; d < 7; d++) {
            for (int round = 0; round < 2; round++) {
                double[] sh = new double[1];
                double base = penalty(day(p, d, sh), t, sh[0]);
                if (sh[0] <= 0 || base < 0.15) break;
                Tip tip = bestSwap(s, p, d, t, base);
                if (tip == null || tip.gain < 0.15) break;
                tip.slot.rid = tip.swapRid;
                if (tip.slot.meal.equals("D")) Planner.relink(s, p, d, rnd);
                swaps++;
            }
        }
        return swaps;
    }

    /* ---------------- food log ---------------- */

    static final class Entry {
        String day;    // yyyyMMdd
        String meal;   // B A L E D or X (other)
        String name;
        String ref;    // "plan:<start>:<d>:<meal>" for planned meals, recipe id, ingredient id or ""
        Nut n = new Nut();
        long time;
    }

    /* ---------------- one-tap repeats ---------------- */

    /**
     * Things you log again and again (coffee, the usual snack): entries eaten at least twice since sinceKey, excluding
     * planned meals, most frequent first. Each result is the latest entry of that name, to copy as is.
     */
    static List<Entry> frequent(List<Entry> log, String sinceKey, int max) {
        Map<String, Integer> count = new HashMap<String, Integer>();
        Map<String, Entry> latest = new HashMap<String, Entry>();
        for (Entry e : log) {
            if (e.day.compareTo(sinceKey) < 0 || (e.ref != null && e.ref.startsWith("plan:")) || e.name == null) continue;
            String k = e.name.trim().toLowerCase(Locale.ROOT);
            Integer c = count.get(k);
            count.put(k, c == null ? 1 : c + 1);
            Entry l = latest.get(k);
            if (l == null || e.time > l.time) latest.put(k, e);
        }
        List<Entry> out = new ArrayList<Entry>();
        for (Map.Entry<String, Integer> c : count.entrySet()) if (c.getValue() >= 2) out.add(latest.get(c.getKey()));
        final Map<String, Integer> fc = count;
        Collections.sort(out, new Comparator<Entry>() {
            public int compare(Entry x, Entry y) {
                int d = fc.get(y.name.trim().toLowerCase(Locale.ROOT)) - fc.get(x.name.trim().toLowerCase(Locale.ROOT));
                return d != 0 ? d : Long.compare(y.time, x.time);
            }
        });
        return out.size() > max ? new ArrayList<Entry>(out.subList(0, max)) : out;
    }

    /** Non-planned entries from one day (e.g. yesterday), oldest first, for "same as yesterday". */
    static List<Entry> onDay(List<Entry> log, String key) {
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : log) if (e.day.equals(key) && (e.ref == null || !e.ref.startsWith("plan:"))) out.add(e);
        Collections.sort(out, new Comparator<Entry>() { public int compare(Entry x, Entry y) { return Long.compare(x.time, y.time); } });
        return out;
    }

    /** A copy of an entry for another day and time. */
    static Entry copy(Entry t, String day, long time) {
        Entry e = new Entry();
        e.day = day; e.meal = t.meal; e.name = t.name; e.ref = t.ref == null ? "" : t.ref; e.time = time;
        e.n.add(t.n, 1);
        return e;
    }

    static String dayKey(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return String.format(Locale.ROOT, "%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static Nut total(List<Entry> log, String day) {
        Nut n = new Nut();
        for (Entry e : log) if (e.day.equals(day)) n.add(e.n, 1);
        return n;
    }

    static String planRef(Plan p, int d, String meal) { return "plan:" + dayKey(p.start + d * 86400000L) + ":" + meal; }

    static boolean logged(List<Entry> log, String ref) {
        for (Entry e : log) if (ref.equals(e.ref)) return true;
        return false;
    }

    /** Index of the plan day for a calendar day, or -1. */
    static int planDay(Plan p, long t) {
        if (p == null || p.start <= 0) return -1;
        String k = dayKey(t);
        for (int d = 0; d < 7; d++) if (dayKey(p.start + d * 86400000L).equals(k)) return d;
        return -1;
    }

    static Entry fromRecipe(Recipe r, double servings, String meal, String day, String ref) {
        Entry e = new Entry();
        e.day = day; e.meal = meal; e.ref = ref; e.time = System.currentTimeMillis();
        e.name = Data.name(r) + (Math.abs(servings - 1) > 0.01 ? " ×" + trimNum(servings) : "");
        e.n.add(of(r), servings);
        return e;
    }

    static Entry fromIng(Ing g, double qty, String meal, String day) {
        Entry e = new Entry();
        e.day = day; e.meal = meal; e.ref = g.id; e.time = System.currentTimeMillis();
        e.name = Data.name(g) + " · " + Data.qty(qty, g.unit);
        e.n = of(g, qty);
        return e;
    }

    static String trimNum(double v) {
        return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    /** Average daily totals over days that have any log entries in the 7 days ending on 'day'. */
    static Nut weekAverage(List<Entry> log, long day, int[] daysOut) {
        Nut sum = new Nut();
        int days = 0;
        for (int i = 0; i < 7; i++) {
            String k = dayKey(day - i * 86400000L);
            boolean any = false;
            for (Entry e : log) if (e.day.equals(k)) { sum.add(e.n, 1); any = true; }
            if (any) days++;
        }
        if (days > 0) { Nut a = new Nut(); a.add(sum, 1.0 / days); sum = a; }
        if (daysOut != null) daysOut[0] = days;
        return sum;
    }

    /** Keep roughly the last six months. */
    static void prune(List<Entry> log, long now) {
        String cut = dayKey(now - 186L * 86400000L);
        Iterator<Entry> it = log.iterator();
        while (it.hasNext()) if (it.next().day.compareTo(cut) < 0) it.remove();
    }
}

/** Tiny string helper so Nutrition does not depend on the Activity. */
final class MainActivityText {
    static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) { if (sb.length() > 0) sb.append(sep); sb.append(s); }
        return sb.toString();
    }
}
