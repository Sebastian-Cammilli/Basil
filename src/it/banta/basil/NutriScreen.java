package it.banta.basil;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.*;

/** Nutrition tab: daily tracking against targets, week charts, plan balance and weight. */
final class NutriScreen {
    final MainActivity a;
    long day = System.currentTimeMillis();

    NutriScreen(MainActivity a) { this.a = a; }

    static String tr(String s) { return Tr.t(s); }
    static String trf(String s, Object... x) { return String.format(Locale.ROOT, Tr.t(s), x); }
    static final long DAY = 86400000L;
    static final String MEAL_ORDER = "BALEDX";

    Locale loc() { return Data.it ? Locale.ITALIAN : Locale.UK; }

    void build(LinearLayout col) {
        final Pal P = a.P;
        a.header(col, tr("Nutrition"), tr("Track what you eat and keep your meals balanced."));
        final Health.Day hd = Health.available() ? Health.cached(a, Nutrition.dayKey(day)) : null;
        final Nutrition.Targets T = hd == null ? Nutrition.targets(a.S) : Nutrition.targets(a.S, hd.activeKcal, hd.exMinutes, hd.strength);
        autoSync();

        // ---- date navigation
        final String key = Nutrition.dayKey(day);
        final boolean isToday = key.equals(Nutrition.dayKey(System.currentTimeMillis()));
        LinearLayout nav = a.row();
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = a.t("‹", 26, P.primary, true);
        prev.setPadding(a.dp(14), 0, a.dp(14), a.dp(2));
        prev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { day -= DAY; a.show(true); } });
        nav.addView(prev);
        String lbl = (isToday ? tr("Today") + ", " : "") + new SimpleDateFormat("EEEE d MMMM", loc()).format(new Date(day));
        TextView dl = a.t(lbl, 16, P.text, true);
        dl.setGravity(Gravity.CENTER);
        dl.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { day = System.currentTimeMillis(); a.show(true); } });
        nav.addView(dl, a.weight());
        TextView next = a.t("›", 26, isToday ? P.line : P.primary, true);
        next.setPadding(a.dp(14), 0, a.dp(14), a.dp(2));
        if (!isToday) next.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { day += DAY; a.show(true); } });
        nav.addView(next);
        col.addView(nav, a.topMargin(4));

        final List<Nutrition.Entry> log = a.prefs.foodLog();
        Nutrition.Nut n = Nutrition.total(log, key);
        int[] avgDays = new int[1];
        final Nutrition.Nut avg = Nutrition.weekAverage(log, day, avgDays);
        final boolean showAvg = avgDays[0] >= 2;

        // ---- totals
        LinearLayout sc = a.card(col);
        LinearLayout kr = a.row();
        kr.setGravity(Gravity.CENTER_VERTICAL);
        long left = Math.round(T.kcal - n.kcal);
        Look.Ring ring = new Look.Ring(a, (float) (n.kcal / T.kcal), P.line, n.kcal > T.kcal * 1.1 ? P.warn : P.primary, P.text, P.sub,
                String.valueOf(Math.round(n.kcal)), "/ " + T.kcal + " kcal");
        kr.addView(ring, new LinearLayout.LayoutParams(a.fdp(120), a.fdp(120)));
        kr.addView(a.space(14));
        LinearLayout kt = new LinearLayout(a);
        kt.setOrientation(LinearLayout.VERTICAL);
        kt.addView(a.t(left >= 0 ? trf("%d left", left) : trf("%d over", -left), 22, left >= 0 ? P.primary : P.warn, true));
        kt.addView(a.t(tr("kcal for today"), 12, P.sub, false));
        if (showAvg) kt.addView(a.t(trf("7-day average %d kcal", Math.round(avg.kcal)), 12, P.sub, false));
        if (T.dayType == 1) kt.addView(a.t("🏋️ " + tr("Training day targets"), 12, P.primary, true), a.topMargin(4));
        else if (T.dayType == 0) kt.addView(a.t("🛋 " + tr("Rest day targets"), 12, P.sub, true), a.topMargin(4));
        kt.addView(a.t(breakdownLine(hd), 11, P.sub, false), a.topMargin(4));
        LinearLayout mini = a.row();
        mini.addView(miniStat(Math.round(n.prot) + "g", tr("Protein"), P.primary), a.weight());
        mini.addView(miniStat(Math.round(n.carb) + "g", tr("Carbs"), P.gold), a.weight());
        mini.addView(miniStat(Math.round(n.fat) + "g", tr("Fat"), P.warn), a.weight());
        kt.addView(mini, a.topMargin(10));
        kr.addView(kt, a.weight());
        sc.addView(kr);
        adaptiveRow(sc, log);
        sc.addView(macro(tr("Protein"), n.prot, T.protMin, 0, "g", 'm', showAvg ? avg.prot : -1), a.topMargin(16));
        sc.addView(macro(tr("Carbs"), n.carb, T.carbLo, T.carbHi, "g", 'r', showAvg ? avg.carb : -1), a.topMargin(8));
        sc.addView(macro(tr("Fat"), n.fat, T.fatLo, T.fatHi, "g", 'r', showAvg ? avg.fat : -1), a.topMargin(8));
        sc.addView(macro(tr("Fibre"), n.fibre, T.fibreMin, 0, "g", 'm', showAvg ? avg.fibre : -1), a.topMargin(8));
        sc.addView(macro(tr("Sugars"), n.sugar, T.sugarMax, 0, "g", 'x', showAvg ? avg.sugar : -1), a.topMargin(8));
        sc.addView(macro(tr("Salt"), n.salt, T.saltMax, 0, "g", 'x', showAvg ? avg.salt : -1), a.topMargin(8));
        sc.addView(macro(tr("Fruit & veg"), n.fv / 80.0, T.fvMin / 80.0, 0, tr("portions"), 'm', showAvg ? avg.fv / 80.0 : -1), a.topMargin(8));

        // water
        final int w = a.prefs.water(key);
        LinearLayout wr = a.row();
        wr.setGravity(Gravity.CENTER_VERTICAL);
        StringBuilder drops = new StringBuilder();
        for (int i = 0; i < Math.max(T.water, w); i++) drops.append(i < w ? "💧" : "○");
        wr.addView(a.t(tr("Water") + "  " + w + "/" + T.water, 14, P.text, true));
        wr.addView(a.t("  " + drops, 13, P.primary, false), a.weight());
        TextView minus = roundBtn("−"), plus = roundBtn("+");
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (w > 0) { a.prefs.saveWater(key, w - 1); if (a.S.hcMeals) Health.deleteWater(a, key, w); a.show(true); } } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            a.prefs.saveWater(key, w + 1); if (a.S.hcMeals) Health.writeWater(a, key, w + 1); a.show(true); } });
        wr.addView(minus, new LinearLayout.LayoutParams(a.fdp(36), a.fdp(36)));
        wr.addView(a.space(6));
        wr.addView(plus, new LinearLayout.LayoutParams(a.fdp(36), a.fdp(36)));
        sc.addView(wr, a.topMargin(12));
        sc.addView(a.t(tr("One glass ≈ 250 ml."), 11, P.sub, false));
        gapCard(col, log, T);

        watchCard(a.side(col), hd, T);

        // ---- from the plan
        final int pd = Nutrition.planDay(a.plan, day);
        if (pd >= 0) {
            a.section(col, "📅 " + tr("Planned for this day"));
            LinearLayout pc = a.card(col);
            final List<Slot> todo = new ArrayList<Slot>();
            for (final Slot sl : a.plan.days.get(pd)) {
                final Recipe r = Nutrition.recipe(sl);
                LinearLayout row = a.row();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, a.dp(5), 0, a.dp(5));
                LinearLayout tt = new LinearLayout(a);
                tt.setOrientation(LinearLayout.VERTICAL);
                tt.addView(a.t(Data.mealName(sl.meal), 12, P.sub, false));
                tt.addView(a.t(r == null ? tr("skipped") : Data.name(r), 15, r == null ? P.sub : P.text, false));
                if (r != null) tt.addView(a.t(Math.round(r.kcal) + " kcal · " + tr("P") + " " + Math.round(r.prot) + " g · " + trf("%s portions fruit & veg", Nutrition.portions(r.fv)), 12, P.sub, false));
                row.addView(tt, a.weight());
                if (r != null) {
                    final String ref = Nutrition.planRef(a.plan, pd, sl.meal);
                    final boolean done = Nutrition.logged(log, ref);
                    if (!done) todo.add(sl);
                    TextView b = a.chip(done ? "✓ " + tr("Eaten") : tr("Eaten?"), done);
                    b.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (done) { removeRef(log, ref); a.prefs.saveFoodLog(log); a.show(true); }
                            else eatenDialog(log, r, sl.meal, key, ref);
                        }
                    });
                    row.addView(b);
                }
                pc.addView(row);
            }
            if (todo.size() > 1) pc.addView(a.smallButton("✓  " + tr("Log all as eaten"), new View.OnClickListener() {
                public void onClick(View v) {
                    for (Slot sl : todo) {
                        Recipe r = Nutrition.recipe(sl);
                        if (r != null) add(log, Nutrition.fromRecipe(r, 1, sl.meal, key, Nutrition.planRef(a.plan, pd, sl.meal)));
                    }
                    a.prefs.saveFoodLog(log); a.show(true);
                }
            }), a.wrapTop(8));
            if (Nutrition.plannedShare(a.S) < 0.99)
                pc.addView(a.t(tr("Meals Basil doesn't plan (like breakfast, if it's off) can be added below."), 11, P.sub, false), a.topMargin(6));
        }

        // ---- logged
        a.section(col, "🍽 " + tr("What you ate"));
        LinearLayout lc = a.card(col);
        List<Nutrition.Entry> today = new ArrayList<Nutrition.Entry>();
        for (Nutrition.Entry e : log) if (e.day.equals(key)) today.add(e);
        Collections.sort(today, new Comparator<Nutrition.Entry>() {
            public int compare(Nutrition.Entry x, Nutrition.Entry y) {
                int c = MEAL_ORDER.indexOf(x.meal) - MEAL_ORDER.indexOf(y.meal);
                return c != 0 ? c : Long.compare(x.time, y.time);
            }
        });
        if (today.isEmpty()) lc.addView(a.t(tr("Nothing logged yet. Tick planned meals above, or add food below."), 14, P.sub, false));
        String lastMeal = null;
        for (final Nutrition.Entry e : today) {
            if (!e.meal.equals(lastMeal)) {
                lc.addView(a.t(mealLabel(e.meal), 12, P.primary, true), a.topMargin(lastMeal == null ? 0 : 8));
                lastMeal = e.meal;
            }
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(3), 0, a.dp(3));
            row.addView(a.t(e.name, 14, P.text, false), a.weight());
            row.addView(a.t(Math.round(e.n.kcal) + " kcal", 13, P.sub, false));
            TextView x = a.t("✕", 15, P.sub, false);
            x.setPadding(a.dp(12), a.dp(4), a.dp(4), a.dp(4));
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { remove(log, e); a.prefs.saveFoodLog(log); a.show(true); }
            });
            row.addView(x);
            lc.addView(row);
        }
        FlowLayout ab = new FlowLayout(a, a.dp(8));
        ab.addView(a.smallButton("＋  " + tr("Food"), new View.OnClickListener() {
            public void onClick(View v) {
                a.ex.pickIngredient(tr("Add food"), new Extras.IngPick() {
                    public void picked(final Ing g) {
                        askAmount(g, new Extras.Qty() {
                            public void set(final double q) {
                                if (q <= 0) return;
                                chooseMeal(new MainActivity.Stepper() {
                                    public void set(int m) { add(log, Nutrition.fromIng(g, q, String.valueOf(MEAL_ORDER.charAt(m)), key)); a.prefs.saveFoodLog(log); a.show(true); }
                                });
                            }
                        });
                    }
                });
            }
        }));
        ab.addView(a.smallButton("＋  " + tr("Recipe"), new View.OnClickListener() {
            public void onClick(View v) {
                pickRecipe(new RecipePick() {
                    public void picked(Recipe r) { eatenDialog(log, r, null, key, r.id); }
                });
            }
        }));
        ab.addView(a.smallButton("📷  " + tr("Scan"), new View.OnClickListener() {
            public void onClick(View v) { a.ex.startScan(0); }
        }));
        ab.addView(a.smallButton("＋  " + tr("Quick entry"), new View.OnClickListener() {
            public void onClick(View v) { quickEntry(log, key); }
        }));
        col.addView(ab, a.topMargin(8));
        quickLog(col, log, key);

        // ---- last 7 days (second pane on wide windows)
        final LinearLayout right = a.side(col);
        a.section(right, "📈 " + tr("Last 7 days"));
        LinearLayout wc = a.card(right);
        float[] vals = new float[7];
        String[] labels = new String[7];
        SimpleDateFormat dd = new SimpleDateFormat("EEE", loc());
        for (int i = 6; i >= 0; i--) {
            long t = day - i * DAY;
            vals[6 - i] = (float) Nutrition.total(log, Nutrition.dayKey(t)).kcal;
            labels[6 - i] = dd.format(new Date(t)).substring(0, Math.min(3, dd.format(new Date(t)).length()));
        }
        Chart ch = new Chart(a, P, vals, labels, T.kcal, false);
        wc.addView(ch, new LinearLayout.LayoutParams(-1, a.fdp(150)));
        int[] nd = new int[1];
        Nutrition.Nut wk = Nutrition.weekAverage(log, day, nd);
        if (nd[0] == 0) wc.addView(a.t(tr("Log a few days to see your averages."), 13, P.sub, false), a.topMargin(6));
        else {
            wc.addView(a.t(trf("Average over %d logged days", nd[0]), 13, P.text, true), a.topMargin(6));
            wc.addView(a.t(Math.round(wk.kcal) + " kcal · " + tr("protein") + " " + Math.round(wk.prot) + " g · " + tr("fibre") + " " + Math.round(wk.fibre) + " g · "
                    + trf("%s portions fruit & veg", Nutrition.portions(wk.fv)), 13, P.sub, false));
            List<String> notes = new ArrayList<String>();
            if (wk.prot < T.protMin * 0.9) notes.add(tr("protein is under target"));
            if (wk.fv < T.fvMin * 0.75) notes.add(tr("fruit & veg are low"));
            if (wk.fibre < T.fibreMin * 0.75) notes.add(tr("fibre is low"));
            if (wk.salt > T.saltMax * 1.1) notes.add(tr("salt is high"));
            if (wk.sugar > T.sugarMax * 1.1) notes.add(tr("sugars are high"));
            if (wk.kcal > 0 && wk.fat * 9 / wk.kcal > 0.38) notes.add(tr("fat is on the high side"));
            if (!notes.isEmpty()) wc.addView(a.t("⚠ " + MainActivity.join(notes, ", "), 13, P.warn, false), a.topMargin(4));
            else wc.addView(a.t("👍 " + tr("Nicely balanced on average."), 13, P.primary, false), a.topMargin(4));
        }

        // ---- plan balance
        if (a.plan != null && !a.isEmpty(a.plan)) planBalance(right, T);

        // ---- weight
        weight(right);

        col.addView(a.t(tr("Values are estimates per serving from standard food tables (CREA, USDA), so treat them as a guide. Salt doesn't include what you add at the table. Targets use Italian LARN reference ranges and WHO advice for salt and fruit & veg. If you follow a diet from a doctor or dietitian, set your own calorie target in Settings."), 11, P.sub, false), a.topMargin(14));
    }

    /* ---------- Galaxy Watch / Samsung Health via Health Connect ---------- */

    boolean syncing;

    void autoSync() {
        if (syncing || !Health.available() || !Health.connected(a)) return;
        final String key = Nutrition.dayKey(day);
        Health.Day d = Health.cached(a, key);
        boolean today = key.equals(Nutrition.dayKey(System.currentTimeMillis()));
        if (d.synced > 0 && (!today || System.currentTimeMillis() - d.synced < 5 * 60 * 1000L)) return;
        sync(key, false);
    }

    void sync(String key, final boolean manual) {
        syncing = true;
        Health.sync(a, key, new Health.Done() {
            public void done(Health.Day d, double kg, long when, String error) {
                syncing = false;
                if (kg > 0) applyWeight(kg, when);
                if (manual) a.toast(error == null ? tr("Synced with Health Connect") : tr("Health Connect error") + ": " + error);
                if (a.tab == 3 && a.detail == null) a.show(true);
            }
        });
    }

    /** A newer weight from the watch or a smart scale goes into Basil's weight log. */
    void applyWeight(double kg, long when) {
        List<double[]> ws = a.prefs.weights();
        if (!ws.isEmpty()) {
            double[] last = ws.get(ws.size() - 1);
            if (last[0] >= when - 60000 || (Nutrition.dayKey((long) last[0]).equals(Nutrition.dayKey(when)) && Math.abs(last[1] - kg) < 0.05)) return;
            if (Nutrition.dayKey((long) last[0]).equals(Nutrition.dayKey(when))) ws.remove(ws.size() - 1);
        }
        ws.add(new double[]{when, Math.round(kg * 10) / 10.0});
        a.prefs.saveWeights(ws);
        a.S.weightKg = (int) Math.round(kg);
        a.save();
    }

    void watchCard(LinearLayout col, Health.Day d, Nutrition.Targets T) {
        final Pal P = a.P;
        a.section(col, "⌚ " + tr("Galaxy Watch & Samsung Health"));
        LinearLayout c = a.card(col);
        if (!Health.available()) {
            c.addView(a.t(tr("Needs Android 14 or newer (Health Connect is built in from Android 14)."), 13, P.sub, false));
            return;
        }
        if (!Health.connected(a)) {
            c.addView(a.t(tr("Bring in steps, active calories, workouts, weight and water from your Galaxy Watch, and send the meals you log here to Samsung Health."), 14, P.text, false));
            c.addView(a.t(tr("First, in Samsung Health: Settings → Health Connect → turn on syncing and allow Steps, Active calories, Exercise, Weight, Water and Nutrition."), 12, P.sub, false), a.topMargin(6));
            c.addView(a.button(tr("Connect Health Connect"), true, new View.OnClickListener() {
                public void onClick(View v) { Health.request(a); }
            }), a.topMargin(10));
            return;
        }
        LinearLayout tiles = a.row();
        tiles.addView(tile("👟", d.steps < 0 ? "–" : String.format(Locale.ITALY, "%,d", d.steps), tr("steps")), a.weight());
        tiles.addView(a.space(8));
        tiles.addView(tile("🔥", d.activeKcal < 0 ? "–" : String.valueOf(Math.round(d.activeKcal)), tr("active kcal")), a.weight());
        tiles.addView(a.space(8));
        tiles.addView(tile("🏋️", d.exMinutes <= 0 ? "–" : d.exMinutes + "′", tr("workout")), a.weight());
        c.addView(tiles);
        if (!d.workouts.isEmpty()) c.addView(a.t(d.workouts, 13, P.text, false), a.topMargin(8));
        if (d.strength) c.addView(a.t("💪 " + trf("Strength session today: aim for at least %d g of protein, with some within a couple of hours after training.", Math.round(T.protMin)), 12, P.primary, false), a.topMargin(4));
        if (d.waterL > 0) c.addView(a.t("💧 " + trf("%s L of water in Health Connect today (all apps)", String.format(Locale.ROOT, "%.1f", d.waterL)), 12, P.sub, false), a.topMargin(4));
        if (a.S.hcActivity && d.activeKcal >= 0 && a.S.kcalCustom == 0)
            c.addView(a.t("🎯 " + trf("Today's target %d kcal follows your activity", T.kcal), 12, P.primary, false), a.topMargin(4));
        String when = d.synced > 0 ? new SimpleDateFormat("HH:mm", loc()).format(new Date(d.synced)) : "–";
        LinearLayout br = a.row();
        br.setGravity(Gravity.CENTER_VERTICAL);
        br.addView(a.t(trf("Synced %s", when), 11, P.sub, false), a.weight());
        final String key = Nutrition.dayKey(day);
        br.addView(a.smallButton("↻  " + tr("Sync"), new View.OnClickListener() {
            public void onClick(View v) { sync(key, true); }
        }));
        br.addView(a.space(6));
        br.addView(a.smallButton(tr("Access"), new View.OnClickListener() {
            public void onClick(View v) { Health.openSettings(a); }
        }));
        c.addView(br, a.topMargin(8));
        c.addView(a.t(tr("The watch syncs to Samsung Health on its own schedule, so the latest steps can take a while to appear."), 11, P.sub, false), a.topMargin(4));
    }

    View tile(String icon, String value, String label) {
        final Pal P = a.P;
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(a.dp(6), a.dp(10), a.dp(6), a.dp(10));
        t.setBackground(a.round(P.tint, 14, 0));
        TextView i = a.t(icon, 18, P.text, false); i.setGravity(Gravity.CENTER);
        TextView v = a.t(value, 18, P.onTint, true); v.setGravity(Gravity.CENTER);
        TextView l = a.t(label, 11, P.onTint, false); l.setGravity(Gravity.CENTER);
        t.addView(i); t.addView(v); t.addView(l);
        return t;
    }

    /* ---------- recurring gaps ---------- */

    /** "From your log": the energy you really use, from 4 weeks of eating and weighing; one tap makes it the target. */
    void adaptiveRow(LinearLayout sc, List<Nutrition.Entry> log) {
        final Pal P = a.P;
        long now = System.currentTimeMillis(), from = now - 28L * 86400000L;
        String fromDay = Nutrition.dayKey(from), today = Nutrition.dayKey(now);
        Map<String, Double> dk = new HashMap<String, Double>();
        for (Nutrition.Entry e : log) if (e.day.compareTo(fromDay) >= 0 && e.day.compareTo(today) < 0) {
            Double k = dk.get(e.day);
            dk.put(e.day, (k == null ? 0 : k) + e.n.kcal);
        }
        List<double[]> ws = new ArrayList<double[]>();
        for (double[] w : a.prefs.weights()) if (w[0] >= from) ws.add(w);
        int[] ad = Nutrition.adaptiveTdee(dk, ws);
        if (ad == null) return;
        final int target = Nutrition.adaptiveTarget(a.S, ad[0]);
        Nutrition.Targets cur = Nutrition.targets(a.S);
        LinearLayout r = a.row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(a.t("📈 " + trf("From your log: you use about %d kcal a day (%d days logged, weight over %d days).", ad[0], ad[1], ad[2]), 12, P.sub, false), a.weight());
        if (Math.abs(target - cur.kcal) >= 50) r.addView(a.smallButton(trf("Use %d", target), new View.OnClickListener() {
            public void onClick(View v) {
                a.S.kcalCustom = target;
                a.save();
                a.toast(trf("Daily target set to %d kcal (change it in Settings)", target));
                a.show(true);
            }
        }));
        sc.addView(r, a.topMargin(10));
    }

    void gapCard(LinearLayout col, List<Nutrition.Entry> log, Nutrition.Targets T) {
        if (!a.S.gapFlags) return;
        String hidden = a.prefs.db().cache("gapsHidden");
        if (hidden != null && System.currentTimeMillis() < Long.parseLong(hidden)) return;
        Map<String, Integer> water = a.prefs.waterFrom(Nutrition.dayKey(day - 8 * DAY));
        List<Nutrition.Gap> gaps = Nutrition.gaps(log, water, T, day);
        if (gaps.isEmpty()) return;
        final Pal P = a.P;
        LinearLayout c = a.card(col);
        c.setBackground(a.round(Pal.blend(P.gold, P.card, P.dark ? 0.85f : 0.88f), 20, 0));
        c.addView(a.t("💡 " + tr("Patterns this week"), 14, P.text, true));
        for (Nutrition.Gap g : gaps) {
            String head, tip;
            if (g.what.equals("protein")) { head = trf("Protein under target on %d of %d logged days.", g.days, g.of); tip = tr("Eggs, Greek yogurt, legumes, fish or tofu in one more meal a day would close most of it."); }
            else if (g.what.equals("fibre")) { head = trf("Fibre low on %d of %d logged days.", g.days, g.of); tip = tr("Wholegrain bread or pasta, legumes, and fruit with the skin on all help."); }
            else if (g.what.equals("fv")) { head = trf("Fruit & veg low on %d of %d logged days.", g.days, g.of); tip = tr("A side salad or veg with lunch and fruit as a snack add two or three portions."); }
            else if (g.what.equals("water")) { head = trf("Water under 60%% of your target on %d of %d days.", g.days, g.of); tip = tr("Keep a bottle in sight and tap + each time you refill a glass."); }
            else { head = trf("Well under your calorie target on %d of %d logged days.", g.days, g.of); tip = tr("If that isn't on purpose, check that every meal is being logged, or add a snack."); }
            c.addView(a.t(head, 13, P.text, false), a.topMargin(6));
            c.addView(a.t(tip, 12, P.sub, false));
        }
        LinearLayout br = a.row();
        br.setGravity(Gravity.END);
        br.addView(a.smallButton(tr("Hide for a week"), new View.OnClickListener() {
            public void onClick(View v) { a.prefs.db().putCache("gapsHidden", String.valueOf(System.currentTimeMillis() + 7 * DAY)); a.show(true); }
        }));
        c.addView(br, a.topMargin(8));
    }

    /* ---------- plan balance ---------- */

    void planBalance(LinearLayout col, Nutrition.Targets T) {
        final Pal P = a.P;
        a.section(col, "⚖️ " + tr("Your planned week"));
        double share = Nutrition.plannedShare(a.S);
        if (share < 0.99) col.addView(a.t(trf("Planned meals cover about %d%% of your day, so targets are scaled to match.", Math.round(share * 100)), 12, P.sub, false));
        LinearLayout c = a.card(col);
        SimpleDateFormat dd = new SimpleDateFormat("EEE d", loc());
        int sum = 0, days = 0;
        for (int d = 0; d < 7; d++) {
            double[] sh = new double[1];
            Nutrition.Nut n = Nutrition.day(a.plan, d, sh);
            if (sh[0] <= 0) continue;
            int score = Nutrition.score(Nutrition.penalty(n, T, sh[0]));
            sum += score; days++;
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(6), 0, a.dp(2));
            row.addView(a.t(dd.format(new Date(a.plan.start + d * DAY)), 14, P.text, true), new LinearLayout.LayoutParams(a.dp(64), -2));
            row.addView(a.t(Math.round(n.kcal) + " kcal · " + Math.round(n.prot) + " g " + tr("protein") + " · " + Nutrition.portions(n.fv) + " 🥦", 13, P.sub, false), a.weight());
            row.addView(a.t(score + "", 15, score >= 80 ? P.primary : score >= 60 ? P.gold : P.warn, true));
            c.addView(row);
            List<Nutrition.Tip> tips = Nutrition.review(a.S, a.plan, d);
            for (int ti = 0; ti < tips.size(); ti++) {
                final Nutrition.Tip tip = tips.get(ti);
                LinearLayout tr2 = a.row();
                tr2.setGravity(Gravity.CENTER_VERTICAL);
                tr2.setPadding(a.dp(64), 0, 0, a.dp(2));
                tr2.addView(a.t(tip.slot == null ? tip.text : "↻ " + tip.text, 12, ti == 0 ? P.warn : P.text, false), a.weight());
                if (tip.slot != null) {
                    TextView b = a.smallButton(tr("Swap"), new View.OnClickListener() {
                        public void onClick(View v) {
                            a.snap();
                            tip.slot.rid = tip.swapRid;
                            if (tip.slot.meal.equals("D")) Planner.relink(a.S, a.plan, tip.day, a.rnd);
                            a.prefs.savePlan(a.plan);
                            a.show(true);
                            a.showUndo(tr("Meal swapped"));
                        }
                    });
                    tr2.addView(b);
                }
                c.addView(tr2);
            }
        }
        if (days > 0) {
            int avg = Math.round(sum / (float) days);
            c.addView(a.t(trf("Balance score %d/100", avg) + "  ·  " + (avg >= 85 ? tr("well balanced") : avg >= 65 ? tr("room to improve") : tr("unbalanced")), 14, avg >= 85 ? P.primary : P.text, true), a.topMargin(8));
        }
        c.addView(a.smallButton("⚖️  " + tr("Rebalance my week"), new View.OnClickListener() {
            public void onClick(View v) {
                a.snap();
                int n = Nutrition.rebalance(a.S, a.plan, a.rnd);
                if (n == 0) { a.toast(tr("Already as balanced as your settings allow")); return; }
                a.prefs.savePlan(a.plan);
                a.show(true);
                a.showUndo(Tr.pl("meals_swapped", n, "%d meal swapped", "%d meals swapped"));
            }
        }), a.wrapTop(8));
        c.addView(a.t(tr("The score compares each day with your calorie, protein, carb, fat, fibre, sugar, salt and fruit & veg targets. Locked meals, leftovers and batch-cooked lunches are never swapped."), 11, P.sub, false), a.topMargin(6));
    }

    /* ---------- weight ---------- */

    void weight(LinearLayout col) {
        final Pal P = a.P;
        a.section(col, "⚖️ " + tr("Weight"));
        final List<double[]> ws = a.prefs.weights();
        LinearLayout c = a.card(col);
        if (ws.isEmpty()) c.addView(a.t(tr("Log your weight now and then to see the trend. It also keeps your calorie and protein targets up to date."), 13, P.sub, false));
        else {
            double last = ws.get(ws.size() - 1)[1];
            SimpleDateFormat df = new SimpleDateFormat("d MMM", loc());
            String line = String.format(Locale.ROOT, "%.1f kg", last) + "  ·  " + df.format(new Date((long) ws.get(ws.size() - 1)[0]));
            double[] ref = null;
            for (double[] e : ws) if (e[0] >= System.currentTimeMillis() - 31 * DAY) { ref = e; break; }
            if (ref != null && ref != ws.get(ws.size() - 1)) {
                double diff = last - ref[1];
                line += "  ·  " + String.format(Locale.ROOT, "%+.1f kg", diff) + " " + tr("in 30 days");
            }
            c.addView(a.t(line, 15, P.text, true));
            if (ws.size() >= 2) {
                int k = Math.min(ws.size(), 20);
                float[] v = new float[k];
                String[] lb = new String[k];
                for (int i = 0; i < k; i++) { double[] e = ws.get(ws.size() - k + i); v[i] = (float) e[1]; lb[i] = (i == 0 || i == k - 1) ? df.format(new Date((long) e[0])) : ""; }
                c.addView(new Chart(a, P, v, lb, 0, true), new LinearLayout.LayoutParams(-1, a.fdp(110)));
            }
        }
        LinearLayout br = a.row();
        br.addView(a.smallButton("＋  " + tr("Log weight"), new View.OnClickListener() {
            public void onClick(View v) {
                final EditText e = a.field(ws.isEmpty() ? String.valueOf(a.S.weightKg) : String.format(Locale.ROOT, "%.1f", ws.get(ws.size() - 1)[1]), "kg",
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                FrameLayout box = new FrameLayout(a);
                box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
                box.addView(e);
                a.dialog().setTitle(tr("Today's weight (kg)")).setView(box)
                        .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int x) {
                                try {
                                    double kg = Double.parseDouble(e.getText().toString().replace(',', '.'));
                                    if (kg < 25 || kg > 350) throw new NumberFormatException();
                                    String k = Nutrition.dayKey(System.currentTimeMillis());
                                    if (!ws.isEmpty() && Nutrition.dayKey((long) ws.get(ws.size() - 1)[0]).equals(k)) ws.remove(ws.size() - 1);
                                    ws.add(new double[]{System.currentTimeMillis(), kg});
                                    a.prefs.saveWeights(ws);
                                    a.S.weightKg = (int) Math.round(kg);
                                    a.save();
                                    a.show(true);
                                } catch (Exception ex) { a.toast(tr("Enter a number")); }
                            }
                        }).setNegativeButton(tr("Cancel"), null).show();
            }
        }));
        if (!ws.isEmpty()) {
            br.addView(a.space(8));
            br.addView(a.smallButton(tr("Undo last"), new View.OnClickListener() {
                public void onClick(View v) { ws.remove(ws.size() - 1); a.prefs.saveWeights(ws); a.show(true); }
            }));
        }
        c.addView(br, a.topMargin(8));
    }

    /* ---------- helpers ---------- */

    View miniStat(String v, String label, int color) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(a.t(v, 15, color, true));
        l.addView(a.t(label, 11, a.P.sub, false));
        return l;
    }

    TextView roundBtn(String s) {
        TextView b = a.t(s, 18, a.P.primary, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(a.ripple(a.P.tint, 18));
        return b;
    }

    /** "Base 1850 + Watch 320 − Goal 280 = 1890 kcal" */
    String breakdownLine(Health.Day hd) {
        Nutrition.Breakdown b = hd == null ? Nutrition.breakdown(a.S, -1, 0, false) : Nutrition.breakdown(a.S, hd.activeKcal, hd.exMinutes, hd.strength);
        if (b.custom) return trf("Your own target: %d kcal", b.total);
        StringBuilder sb = new StringBuilder(tr("Base")).append(' ').append(b.base);
        if (b.watch != 0) sb.append(" + ").append(tr("Watch")).append(' ').append(b.watch);
        if (b.goal != 0) sb.append(b.goal > 0 ? " + " : " − ").append(tr("Goal")).append(' ').append(Math.abs(b.goal));
        if (b.day != 0) sb.append(b.day > 0 ? " + " : " − ").append(b.day > 0 ? tr("Training") : tr("Rest")).append(' ').append(Math.abs(b.day));
        return sb.append(" = ").append(b.total).append(" kcal").toString();
    }

    View bar(double frac, int color) { return bar(frac, color, -1); }

    /** Progress bar with an optional tick for the 7-day average (avgFrac < 0: none). */
    View bar(final double frac, final int color, final double avgFrac) {
        final Pal P = a.P;
        final float dens = a.getResources().getDisplayMetrics().density;
        View v = new View(a) {
            final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight(), top = h - 8 * dens, r = 4 * dens;
                p.setColor(P.line);
                c.drawRoundRect(new android.graphics.RectF(0, top, w, h), r, r, p);
                float f = (float) Math.max(0, Math.min(1, frac));
                if (f > 0) { p.setColor(color); c.drawRoundRect(new android.graphics.RectF(0, top, Math.max(2 * r, w * f), h), r, r, p); }
                if (avgFrac >= 0) {
                    float x = (float) Math.max(1.5 * dens, Math.min(w - 1.5 * dens, w * Math.min(1, avgFrac)));
                    p.setColor(P.text);
                    p.setStrokeWidth(2.5f * dens);
                    c.drawLine(x, 0, x, h, p);
                }
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, a.dp(avgFrac >= 0 ? 12 : 8)));
        v.setMinimumHeight(a.dp(avgFrac >= 0 ? 12 : 8));
        return v;
    }

    /** kind: m = at least lo, x = at most lo, r = between lo and hi. */
    View macro(String name, double v, double lo, double hi, String unit, char kind) { return macro(name, v, lo, hi, unit, kind, -1); }

    View macro(String name, double v, double lo, double hi, String unit, char kind, double avg) {
        final Pal P = a.P;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r = a.row();
        r.addView(a.t(name, 13, P.text, false), a.weight());
        String target;
        int color;
        double frac;
        boolean portions = !unit.equals("g");
        String vs = portions ? String.format(Locale.ROOT, "%.1f", v).replace(".0", "") : String.valueOf(Math.round(v));
        if (kind == 'm') {
            target = "≥ " + (portions ? Math.round(lo) : Math.round(lo)) + " " + unit;
            color = v >= lo ? P.primary : P.gold; frac = v / lo;
        } else if (kind == 'x') {
            target = "≤ " + (lo < 10 ? String.format(Locale.ROOT, "%.0f", lo) : String.valueOf(Math.round(lo))) + " " + unit;
            color = v > lo ? P.warn : P.primary; frac = v / lo;
            if (unit.equals("g") && lo < 10) vs = String.format(Locale.ROOT, "%.1f", v);
        } else {
            target = Math.round(lo) + "–" + Math.round(hi) + " " + unit;
            color = v > hi ? P.warn : v >= lo ? P.primary : P.gold; frac = v / hi;
        }
        r.addView(a.t(vs + "  ", 13, P.text, true));
        r.addView(a.t(target, 12, P.sub, false));
        box.addView(r);
        double denom = kind == 'r' ? hi : lo;
        box.addView(bar(frac, color, avg >= 0 && denom > 0 ? avg / denom : -1), a.topMargin(3));
        if (avg >= 0) box.addView(a.t("│ " + trf("7-day avg %s", portions || (unit.equals("g") && lo < 10 && kind == 'x') ? String.format(Locale.ROOT, "%.1f", avg) : String.valueOf(Math.round(avg))), 10, P.sub, false));
        return box;
    }

    String mealLabel(String m) { return m.equals("X") ? tr("Other") : Data.mealName(m); }

    void chooseMeal(final MainActivity.Stepper cb) {
        String[] names = new String[MEAL_ORDER.length()];
        for (int i = 0; i < names.length; i++) names[i] = mealLabel(String.valueOf(MEAL_ORDER.charAt(i)));
        a.dialog().setTitle(tr("Which meal?")).setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { cb.set(w); }
        }).setNegativeButton(tr("Cancel"), null).show();
    }

    void removeRef(List<Nutrition.Entry> log, String ref) {
        Iterator<Nutrition.Entry> it = log.iterator();
        while (it.hasNext()) {
            Nutrition.Entry e = it.next();
            if (ref.equals(e.ref)) { it.remove(); if (a.S.hcMeals) Health.deleteMeal(a, e); }
        }
    }

    static long lastTime;

    /** One-tap chips: your usual items, and the unplanned things you had yesterday. */
    void quickLog(LinearLayout col, final List<Nutrition.Entry> log, final String key) {
        final long now = System.currentTimeMillis();
        List<Nutrition.Entry> freq = Nutrition.frequent(log, Nutrition.dayKey(day - 30 * DAY), 6);
        final List<Nutrition.Entry> yest = Nutrition.onDay(log, Nutrition.dayKey(day - DAY));
        if (freq.isEmpty() && yest.isEmpty()) return;
        col.addView(a.t(tr("Log again with one tap"), 12, a.P.sub, true), a.topMargin(10));
        FlowLayout fl = new FlowLayout(a, a.dp(6));
        for (final Nutrition.Entry t : freq) {
            TextView ch = a.chip("↺ " + t.name + " · " + Math.round(t.n.kcal), false);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    add(log, Nutrition.copy(t, key, key.equals(Nutrition.dayKey(now)) ? System.currentTimeMillis() : day));
                    a.prefs.saveFoodLog(log);
                    a.toast(trf("Logged %s", t.name));
                    a.show(true);
                }
            });
            fl.addView(ch);
        }
        if (!yest.isEmpty()) {
            TextView ch = a.chip("📋 " + trf("Same as yesterday (%d)", yest.size()), false);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    long t0 = key.equals(Nutrition.dayKey(now)) ? System.currentTimeMillis() : day;
                    for (int i = 0; i < yest.size(); i++) add(log, Nutrition.copy(yest.get(i), key, t0 + i));
                    a.prefs.saveFoodLog(log);
                    a.toast(trf("Logged %s", trf("Same as yesterday (%d)", yest.size())));
                    a.show(true);
                }
            });
            fl.addView(ch);
        }
        col.addView(fl, a.topMargin(4));
    }

    /** Adds to the log (not saved yet) and sends it to Health Connect when allowed. */
    void add(List<Nutrition.Entry> log, Nutrition.Entry e) {
        if (e.time <= lastTime) e.time = lastTime + 1;
        lastTime = e.time;
        log.add(e);
        if (a.S.hcMeals) Health.writeMeal(a, e);
    }

    void remove(List<Nutrition.Entry> log, Nutrition.Entry e) {
        log.remove(e);
        if (a.S.hcMeals) Health.deleteMeal(a, e);
    }

    /** How much of a recipe was eaten: half, one, one and a half or two servings. */
    void eatenDialog(final List<Nutrition.Entry> log, final Recipe r, final String meal, final String key, final String ref) {
        final double[] amt = {0.5, 1, 1.5, 2};
        String[] opts = {tr("Half a serving"), tr("One serving"), tr("One and a half servings"), tr("Two servings"), "🍲 " + tr("A share of the whole pot…")};
        a.dialog().setTitle(Data.name(r) + " · " + Math.round(r.kcal) + " kcal / " + tr("serving"))
                .setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, final int w) {
                        if (w == 4) { potShare(log, r, meal, key, ref); return; }
                        if (meal != null) { add(log, Nutrition.fromRecipe(r, amt[w], meal, key, ref)); a.prefs.saveFoodLog(log); a.show(true); return; }
                        chooseMeal(new MainActivity.Stepper() {
                            public void set(int m) { add(log, Nutrition.fromRecipe(r, amt[w], String.valueOf(MEAL_ORDER.charAt(m)), key, ref)); a.prefs.saveFoodLog(log); a.show(true); }
                        });
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    /** "I had about a third of the pot": servings = pot size × share, for when portions weren't even. */
    void potShare(final List<Nutrition.Entry> log, final Recipe r, final String meal, final String key, final String ref) {
        final Pal P = a.P;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(a.t(tr("The pot was for (servings):"), 13, P.sub, false));
        final EditText pot = a.field(String.valueOf(a.S.people), "", InputType.TYPE_CLASS_NUMBER);
        box.addView(pot);
        final double[] share = {0.25, 1 / 3.0, 0.5, 2 / 3.0, 0.75, 1};
        final String[] names = {"¼", "⅓", "½", "⅔", "¾", tr("All of it")};
        final android.widget.RadioGroup g = new android.widget.RadioGroup(a);
        g.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            android.widget.RadioButton b = new android.widget.RadioButton(a);
            b.setText(names[i]);
            b.setTextColor(P.text);
            b.setId(100 + i);
            g.addView(b);
        }
        g.check(101);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.addView(g);
        box.addView(a.t(tr("How much of it did you eat?"), 13, P.sub, false), a.topMargin(8));
        box.addView(hs);
        a.dialog().setTitle("🍲 " + Data.name(r)).setView(box)
                .setPositiveButton(tr("Log it"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int n;
                        try { n = Integer.parseInt(pot.getText().toString().trim()); } catch (Exception e) { a.toast(tr("Enter a number")); return; }
                        if (n < 1 || n > 40) { a.toast(tr("Enter a number")); return; }
                        final double sv = Math.round(n * share[Math.max(0, g.getCheckedRadioButtonId() - 100)] * 100) / 100.0;
                        if (meal != null) { add(log, Nutrition.fromRecipe(r, sv, meal, key, ref)); a.prefs.saveFoodLog(log); a.show(true); a.toast(trf("Logged %s servings", Data.trim(sv))); return; }
                        chooseMeal(new MainActivity.Stepper() {
                            public void set(int m) { add(log, Nutrition.fromRecipe(r, sv, String.valueOf(MEAL_ORDER.charAt(m)), key, ref)); a.prefs.saveFoodLog(log); a.show(true); }
                        });
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    void askAmount(final Ing g, final Extras.Qty cb) {
        final EditText e = a.field("", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        boolean pc = g.unit.equals("pc");
        e.setHint(pc ? tr("pieces") : g.unit);
        if (!pc) e.setText(g.cat.equals("Oils, Spices & Condiments") ? "10" : g.cat.equals("Produce") ? "150" : "100");
        else e.setText("1");
        e.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e);
        String per = pc ? Math.round(g.kcal) + " kcal / " + tr("piece") : Math.round(g.kcal) + " kcal / 100 " + g.unit;
        a.dialog().setTitle(Data.name(g)).setMessage(tr("How much did you eat?") + "  (" + per + ")").setView(box)
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try { cb.set(Double.parseDouble(e.getText().toString().replace(',', '.'))); }
                        catch (Exception ex) { a.toast(tr("Enter a number")); }
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    void quickEntry(final List<Nutrition.Entry> log, final String key) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        final EditText name = a.field("", tr("What was it? e.g. Pizza out"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditText kcal = a.field("", "kcal", InputType.TYPE_CLASS_NUMBER);
        final EditText prot = a.field("", tr("protein g (optional)"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText carb = a.field("", tr("carbs g (optional)"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText fat = a.field("", tr("fat g (optional)"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(name); box.addView(kcal); box.addView(prot); box.addView(carb); box.addView(fat);
        a.dialog().setTitle(tr("Quick entry")).setView(box)
                .setPositiveButton(tr("Next"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final Nutrition.Entry e = new Nutrition.Entry();
                        try { e.n.kcal = Double.parseDouble(kcal.getText().toString().trim()); }
                        catch (Exception ex) { a.toast(tr("Enter the calories")); return; }
                        e.n.prot = num(prot); e.n.carb = num(carb); e.n.fat = num(fat);
                        e.name = name.getText().toString().trim().isEmpty() ? tr("Quick entry") : name.getText().toString().trim();
                        e.day = key; e.ref = ""; e.time = System.currentTimeMillis();
                        chooseMeal(new MainActivity.Stepper() {
                            public void set(int m) { e.meal = String.valueOf(MEAL_ORDER.charAt(m)); add(log, e); a.prefs.saveFoodLog(log); a.show(true); }
                        });
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    static double num(EditText e) {
        try { return Double.parseDouble(e.getText().toString().replace(',', '.').trim()); } catch (Exception x) { return 0; }
    }

    interface RecipePick { void picked(Recipe r); }

    void pickRecipe(final RecipePick cb) {
        final List<Recipe> all = new ArrayList<Recipe>(Data.RECIPES);
        Collections.sort(all, new Comparator<Recipe>() {
            public int compare(Recipe x, Recipe y) { return Data.name(x).compareToIgnoreCase(Data.name(y)); }
        });
        final List<Recipe> shown = new ArrayList<Recipe>(all);
        final List<String> names = new ArrayList<String>();
        for (Recipe r : shown) names.add(Data.name(r));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(16), a.dp(8), a.dp(16), 0);
        final EditText search = a.field("", tr("Search recipes"), InputType.TYPE_CLASS_TEXT);
        box.addView(search);
        ListView lv = new ListView(a);
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, names);
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, a.dp(360)));
        final AlertDialog dlg = a.dialog().setTitle(tr("Add a recipe you ate")).setView(box).setNegativeButton(tr("Cancel"), null).create();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) { }
            public void afterTextChanged(Editable e) {
                String q = Importer.norm(e.toString().trim());
                shown.clear(); names.clear();
                for (Recipe r : all) if (q.isEmpty() || Importer.norm(Data.name(r)).contains(q)) { shown.add(r); names.add(Data.name(r)); }
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) { dlg.dismiss(); cb.picked(shown.get(pos)); }
        });
        dlg.show();
    }

    /** Small bar chart (with a target line) or line chart, drawn directly. */
    static final class Chart extends View {
        final Pal P; final float[] v; final String[] lb; final float target; final boolean line;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float dens;
        Chart(Context c, Pal P, float[] v, String[] lb, float target, boolean line) {
            super(c);
            this.P = P; this.v = v; this.lb = lb; this.target = target; this.line = line;
            dens = c.getResources().getDisplayMetrics().density;
        }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), bottom = h - 18 * dens, top = 14 * dens;
            float max = target, min = 0;
            for (float x : v) max = Math.max(max, x);
            if (line) {
                min = Float.MAX_VALUE; max = -Float.MAX_VALUE;
                for (float x : v) { min = Math.min(min, x); max = Math.max(max, x); }
                float pad = Math.max(0.5f, (max - min) * 0.2f); min -= pad; max += pad;
            }
            if (max <= min) max = min + 1;
            p.setTextSize(11 * dens);
            p.setTextAlign(Paint.Align.CENTER);
            int n = v.length;
            float slot = w / n;
            if (!line) {
                for (int i = 0; i < n; i++) {
                    float bh = (v[i] - min) / (max - min) * (bottom - top);
                    boolean over = target > 0 && v[i] > target * 1.1f;
                    p.setColor(v[i] <= 0 ? P.line : over ? P.warn : P.primary);
                    float x0 = i * slot + slot * 0.22f, x1 = (i + 1) * slot - slot * 0.22f;
                    cv.drawRoundRect(new RectF(x0, bottom - Math.max(bh, 2 * dens), x1, bottom), 4 * dens, 4 * dens, p);
                    p.setColor(P.sub);
                    cv.drawText(lb[i], i * slot + slot / 2, h - 4 * dens, p);
                    if (v[i] > 0) cv.drawText(String.valueOf(Math.round(v[i])), i * slot + slot / 2, bottom - bh - 4 * dens, p);
                }
                if (target > 0) {
                    float ty = bottom - (target - min) / (max - min) * (bottom - top);
                    p.setColor(P.gold);
                    p.setStrokeWidth(1.5f * dens);
                    for (float x = 0; x < w; x += 10 * dens) cv.drawLine(x, ty, Math.min(w, x + 5 * dens), ty, p);
                }
            } else {
                p.setStrokeWidth(2.5f * dens);
                float px = 0, py = 0;
                for (int i = 0; i < n; i++) {
                    float x = n == 1 ? w / 2 : 12 * dens + i * (w - 24 * dens) / (n - 1);
                    float y = bottom - (v[i] - min) / (max - min) * (bottom - top);
                    p.setColor(P.primary);
                    if (i > 0) cv.drawLine(px, py, x, y, p);
                    cv.drawCircle(x, y, 3.5f * dens, p);
                    px = x; py = y;
                    if (!lb[i].isEmpty()) {
                        p.setColor(P.sub);
                        p.setTextAlign(i == 0 ? Paint.Align.LEFT : Paint.Align.RIGHT);
                        cv.drawText(lb[i], x, h - 4 * dens, p);
                    }
                }
            }
        }
    }
}
