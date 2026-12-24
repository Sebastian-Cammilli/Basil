package it.banta.basil;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.AlarmClock;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.*;

/** Plan tab: week of meals, today card, swaps, freezer and ready meals. */
abstract class PlanScreen extends Ui {

    /* ================= PLAN ================= */

    void buildPlan(LinearLayout col) {
        header(col, tr("This week"), summaryLine());
        if (plan != null && !isEmpty(plan)) {
            FlowLayout share = new FlowLayout(this, dp(8));
            share.addView(smallButton("↗ " + tr("Share the week"), new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Data.weekText(plan, S));
                    try { startActivity(Intent.createChooser(i, tr("Share the week"))); } catch (Exception e) { toast(tr("No app can open this")); }
                }
            }));
            col.addView(share, topMargin(2));
        }
        if (plan == null || isEmpty(plan)) {
            LinearLayout c = card(col);
            c.addView(t(tr("No plan yet"), 17, P.text, true));
            c.addView(t(tr("Basil picks meals that match your diet and builds the shopping list."), 14, P.sub, false));
            c.addView(button(tr("Build my week"), true, new View.OnClickListener() {
                public void onClick(View v) { regenerate(); }
            }), topMargin(12));
            return;
        }

        long now = System.currentTimeMillis();
        if (plan.start > 0 && now > plan.start + 7L * 86400000L) {
            LinearLayout c = card(col);
            c.setBackground(round(P.tint, 16, 0));
            c.addView(t(tr("This plan is for a past week."), 15, P.onTint, true));
            c.addView(button(tr("Plan this week"), true, new View.OnClickListener() {
                public void onClick(View v) { regenerate(Planner.mondayOf(System.currentTimeMillis())); }
            }), topMargin(10));
        }

        heroCard(col);

        // use-up card
        LinearLayout uc = card(col);
        LinearLayout ur = row();
        ur.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ut = new LinearLayout(this);
        ut.setOrientation(LinearLayout.VERTICAL);
        ut.addView(t("🧊 " + tr("Use up first"), 15, P.text, true));
        ut.addView(t(S.useUp.isEmpty() ? tr("Tell Basil what's in the fridge and it plans around it.") : namesOf(S.useUp, ""), 13, P.sub, false));
        ur.addView(ut, weight());
        ur.addView(smallButton(S.useUp.isEmpty() ? tr("Add") : tr("Change"), new View.OnClickListener() {
            public void onClick(View v) { pickUseUp(); }
        }));
        uc.addView(ur);

        LinearLayout actions = row();
        actions.addView(button("↻  " + tr("New week"), true, new View.OnClickListener() {
            public void onClick(View v) { chooseWeek(); }
        }), weight());
        actions.addView(space(8));
        actions.addView(button("🛒  " + tr("Shopping list"), false, new View.OnClickListener() {
            public void onClick(View v) { tab = 1; show(false); }
        }), weight());
        col.addView(actions, topMargin(4));

        // stats
        double kcal = 0, cost = 0; int meals = 0, days = 0, skipped = 0;
        Set<String> uniq = new HashSet<String>(); int nonB = 0;
        for (List<Slot> day : plan.days) {
            boolean any = false;
            for (Slot s : day) {
                if (s.skip) { skipped++; continue; }
                Recipe r = s.rid == null ? null : Data.BY_ID.get(s.rid);
                if (r == null) continue;
                kcal += r.kcal; cost += r.cost; meals++; any = true;
                if (!s.meal.equals("B") && !s.leftover) { nonB++; uniq.add(r.id); }
            }
            if (any) days++;
        }
        Store st = activeStore();
        double idx = st == null ? 1.0 : st.index;
        String stat = trf("%d meals · ≈%d kcal per person per day · ≈%s per serving",
                meals, Math.round(days == 0 ? 0 : kcal / days), Data.eur(meals == 0 ? 0 : cost / meals * idx));
        if (skipped > 0) stat += " · " + trf("%d skipped", skipped);
        if (!S.fitness.equals("none") && days > 0) {
            double prot = 0;
            for (List<Slot> dd : plan.days) for (Slot sl : dd) {
                Recipe r2 = sl.rid == null || sl.skip ? null : Data.BY_ID.get(sl.rid);
                if (r2 != null) prot += r2.prot;
            }
            stat += "\n💪 " + trf("≈%d g protein per day · target %d g", Math.round(prot / days), Math.round(S.proteinTarget()));
        }
        if (days > 0) {
            Nutrition.Targets t0 = Nutrition.targets(S);
            int sum = 0, nd = 0;
            for (int d = 0; d < 7; d++) {
                double[] sh = new double[1];
                Nutrition.Nut n = Nutrition.day(plan, d, sh);
                if (sh[0] > 0) { sum += Nutrition.score(Nutrition.penalty(n, t0, sh[0])); nd++; }
            }
            if (nd > 0) {
                int sc = Math.round(sum / (float) nd);
                stat += "\n⚖️ " + trf("Balance %d/100", sc) + (sc < 75 ? " · " + tr("see Nutrition for swaps") : "");
            }
        }
        col.addView(t(stat, 13, P.sub, false), topMargin(10));
        if (nonB - uniq.size() > 0) {
            col.addView(t(trf("Only %d dinner recipes fit your settings, so a few meals repeat this week.",
                    Planner.candidates(S, "D", false, false).size()), 13, P.sub, false), topMargin(2));
        }

        SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        Calendar today = Calendar.getInstance();
        final Nutrition.Targets nt = Nutrition.targets(S);
        for (int d = 0; d < 7; d++) {
            String label = Data.day(d);
            boolean isToday = false;
            if (plan.start > 0) {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(plan.start);
                c.add(Calendar.DAY_OF_MONTH, d);
                label += "  ·  " + df.format(c.getTime());
                isToday = c.get(Calendar.YEAR) == today.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR);
            }
            if (S.veggieDay(d)) label += "  ·  🌱";
            LinearLayout dh = row();
            dh.setGravity(Gravity.BOTTOM);
            dh.setPadding(dp(2), dp(18), 0, dp(6));
            dh.addView(t(label + (isToday ? "  ·  " + tr("Today") : ""), 15, P.primary, true), weight());
            double[] dsh = new double[1];
            Nutrition.Nut dn = Nutrition.day(plan, d, dsh);
            if (dsh[0] > 0) {
                int dsc = Nutrition.score(Nutrition.penalty(dn, nt, dsh[0]));
                TextView badge = t(Math.round(dn.kcal) + " kcal · ⚖️ " + dsc, 12, dsc >= 80 ? P.sub : dsc >= 60 ? P.gold : P.warn, dsc < 60);
                final long dayT = plan.start > 0 ? plan.start + d * 86400000L : System.currentTimeMillis();
                badge.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { tab = 3; nu.day = Math.min(dayT, System.currentTimeMillis()); show(false); }
                });
                dh.addView(badge);
            }
            // wide windows: Thursday to Sunday go in the second pane
            LinearLayout dc = d >= 3 ? side(col) : col;
            if (dc != col && d == 3) dh.setPadding(dp(2), dp(4), 0, dp(6));
            dc.addView(dh);
            if (isToday) todayView = dh;
            for (final Slot s : plan.days.get(d)) slotCard(dc, d, s, isToday);
        }
    }

    /* ---------------- Cook & Log ---------------- */

    /** Bottom sheet: check what came out of the kitchen (adjust amounts or swap an item), log your portion, rate. */
    void cookSheet(final int day, final Slot s, final Recipe r) {
        final Map<String, FridgeItem> fridge = prefs.fridge();
        final LinkedHashMap<String, Double> use = Kitchen.cookAmounts(S, plan, day, s);
        final int portions = Kitchen.cookPortions(S, plan, day, s);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(t(Data.name(r) + "  ·  " + Tr.pl("portions", portions, "%d portion", "%d portions"), 14, P.sub, false));
        body.addView(t(tr("Taken out of the kitchen"), 13, P.primary, true), topMargin(10));
        final List<String> ids = new ArrayList<String>();
        final List<String[]> swapTo = new ArrayList<String[]>();
        final List<android.widget.CheckBox> boxes = new ArrayList<android.widget.CheckBox>();
        final List<EditText> amounts = new ArrayList<EditText>();
        for (final Map.Entry<String, Double> e : use.entrySet()) {
            final Ing g = Data.ING.get(e.getKey());
            if (g == null) continue;
            final FridgeItem f = fridge.get(g.id);
            LinearLayout row = row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            final android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(f != null);
            row.addView(cb);
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            final TextView nm = t(Data.name(g), 15, P.text, false);
            tx.addView(nm);
            tx.addView(t(f != null ? trf("at home: %s", Data.qty(f.qty, g.unit)) : tr("not in your kitchen list"), 11, f != null ? P.sub : P.gold, false));
            row.addView(tx, weight());
            final EditText q = numField(Kitchen.round(e.getValue(), g.unit), g.unit);
            row.addView(q);
            row.addView(t(" " + (g.unit.equals("pc") ? "" : g.unit), 13, P.sub, false));
            final String[] sw = {g.id};
            if (!fridge.isEmpty()) {
                TextView swp = t("⇄", 18, P.primary, true);
                swp.setPadding(dp(10), dp(4), dp(4), dp(4));
                swp.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        final List<FridgeItem> opts = new ArrayList<FridgeItem>(fridge.values());
                        String[] names = new String[opts.size()];
                        for (int i = 0; i < names.length; i++) { Ing x = Data.ING.get(opts.get(i).id); names[i] = (x == null ? opts.get(i).id : Data.name(x)) + "  ·  " + Data.qty(opts.get(i).qty, x == null ? "g" : x.unit); }
                        dialog().setTitle(trf("Used instead of %s", Data.name(g))).setItems(names, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface di, int w) {
                                sw[0] = opts.get(w).id;
                                Ing x = Data.ING.get(sw[0]);
                                nm.setText(Data.name(g) + " → " + (x == null ? sw[0] : Data.name(x)));
                                cb.setChecked(true);
                            }
                        }).setNegativeButton(tr("Cancel"), null).show();
                    }
                });
                row.addView(swp);
            }
            ids.add(g.id); swapTo.add(sw); boxes.add(cb); amounts.add(q);
            body.addView(row);
        }
        body.addView(t(tr("Only ticked items are taken out. Items not in your kitchen list are skipped."), 11, P.sub, false), topMargin(4));

        body.addView(t(tr("Your portion"), 13, P.primary, true), topMargin(14));
        final double[] mine = {1};
        final String[] lbl = {tr("None"), "½", "1", "1½", "2"};
        final double[] val = {0, 0.5, 1, 1.5, 2};
        final FlowLayout pf = new FlowLayout(this, dp(8));
        final TextView[] chips = new TextView[lbl.length];
        for (int i = 0; i < lbl.length; i++) {
            final int k = i;
            chips[i] = chip(lbl[i], val[i] == 1);
            chips[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { mine[0] = val[k]; for (int j = 0; j < chips.length; j++) setChip(chips[j], j == k); }
            });
            pf.addView(chips[i]);
        }
        body.addView(pf, topMargin(4));
        body.addView(t(trf("%d kcal per portion · logged to Nutrition%s", Math.round(r.kcal), S.hcMeals && Health.connected(this) ? " " + tr("and Samsung Health") : ""), 11, P.sub, false), topMargin(4));

        body.addView(t(tr("How was it?"), 13, P.primary, true), topMargin(14));
        final int[] stars = {0};
        final LinearLayout sr = row();
        final TextView[] st = new TextView[5];
        for (int i = 0; i < 5; i++) {
            final int k = i + 1;
            st[i] = t("☆", 28, P.gold, false);
            st[i].setPadding(dp(2), 0, dp(8), 0);
            st[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { stars[0] = stars[0] == k ? 0 : k; for (int j = 0; j < 5; j++) st[j].setText(j < stars[0] ? "★" : "☆"); }
            });
            sr.addView(st[i]);
        }
        body.addView(sr);

        sheet(tr("Cook & Log"), body, tr("Done"), new Runnable() {
            public void run() {
                snap();
                Map<String, Double> take = new LinkedHashMap<String, Double>();
                for (int i = 0; i < ids.size(); i++) {
                    if (!boxes.get(i).isChecked()) continue;
                    double q = parseNum(amounts.get(i), 0);
                    if (q <= 0) continue;
                    String id = swapTo.get(i)[0];
                    Double old = take.get(id);
                    take.put(id, (old == null ? 0 : old) + q);
                }
                Map<String, Double> taken = Kitchen.deduct(fridge, take);
                prefs.saveFridge(fridge);
                Kitchen.markCooked(plan, day, s);
                prefs.savePlan(plan);
                long when = Math.min(System.currentTimeMillis(), plan.start + day * 86400000L + (s.meal.equals("D") ? 20 : 13) * 3600000L);
                List<Cooked> hist = prefs.history();
                hist.add(new Cooked(r.id, when, stars[0]));
                prefs.saveHistory(hist);
                if (mine[0] > 0) {
                    List<Nutrition.Entry> log = prefs.foodLog();
                    Nutrition.Entry e = Nutrition.fromRecipe(r, mine[0], s.meal, Nutrition.dayKey(plan.start + day * 86400000L), Nutrition.planRef(plan, day, s.meal));
                    nu.add(log, e);
                    prefs.saveFoodLog(log);
                }
                prefs.applyKitchen(S);
                show(true);
                showUndo(taken.isEmpty() ? tr("Cooked & logged") : trf("Cooked & logged · %d items taken from the kitchen", taken.size()));
            }
        });
    }

    /** Cook more now and eat it on later days: links future slots to this cooking session. */
    /** Guests or someone away for one meal: changes the shopping list and the reminder for that meal only. */
    void servingsSheet(final int day, final Slot s) {
        final int usual = S.workLunch(day, s.meal) ? S.workLunches : S.people;
        final String[] opts = new String[13];
        opts[0] = trf("As usual (%d)", usual);
        for (int i = 1; i <= 12; i++) opts[i] = i + (i == usual ? " ✓" : "");
        dialog().setTitle(tr("How many people for this meal?"))
                .setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        snap();
                        s.serv = w == 0 || w == usual ? 0 : w;
                        prefs.savePlan(plan);
                        show(true);
                        showUndo(s.serv > 0 ? trf("%d people for this meal", s.serv) : tr("Back to the usual servings"));
                    }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    void extraSheet(final int day, final Slot s, final Recipe r) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(t(tr("Pick the meals you'll eat this on. Basil cooks it once, shops for it once, takes it out of the kitchen once, and reminds you only on the cooking day."), 13, P.sub, false));
        if (!S.packable(r) && !r.pack.contains("W")) body.addView(t("⚠ " + tr("This dish doesn't keep especially well — 1–2 days in the fridge is best."), 12, P.gold, false), topMargin(6));
        final List<int[]> opts = new ArrayList<int[]>();
        final List<android.widget.CheckBox> boxes = new ArrayList<android.widget.CheckBox>();
        for (int d = day + 1; d < 7 && d <= day + 4; d++) {
            for (int j = 0; j < plan.days.get(d).size(); j++) {
                Slot x = plan.days.get(d).get(j);
                if (!Settings.isMain(x.meal) || x.cooked || x.locked && x.srcDay != day) continue;
                Recipe cur = Nutrition.recipe(x);
                android.widget.CheckBox cb = new android.widget.CheckBox(this);
                cb.setText(Data.day(d) + " · " + Data.mealName(x.meal) + (cur != null ? "  (" + Data.name(cur) + ")" : ""));
                cb.setTextColor(P.text);
                cb.setChecked(x.srcDay == day && r.id.equals(x.rid));
                body.addView(cb);
                opts.add(new int[]{d, j});
                boxes.add(cb);
            }
        }
        if (opts.isEmpty()) { toast(tr("No free meals later this week")); return; }
        sheet(trf("Extra portions of %s", Data.name(r)), body, tr("Done"), new Runnable() {
            public void run() {
                snap();
                int n = 0;
                for (int i = 0; i < opts.size(); i++) {
                    Slot x = plan.days.get(opts.get(i)[0]).get(opts.get(i)[1]);
                    if (boxes.get(i).isChecked()) {
                        x.rid = r.id; x.srcDay = day; x.locked = true; x.skip = false; x.leftover = false; x.batch = false; x.freezer = false;
                        n += S.servings(opts.get(i)[0], x);
                    } else if (x.srcDay == day) {
                        x.srcDay = -1; x.locked = false;
                        x.rid = Planner.pick(S, plan, opts.get(i)[0], x.meal, r.id, rnd);
                    }
                }
                s.extra = n;
                s.locked = true;
                prefs.savePlan(plan);
                show(true);
                showUndo(n == 0 ? tr("No extra portions") : Tr.pl("portions", n, "%d portion", "%d portions") + " " + tr("extra for later in the week"));
            }
        });
    }

    /** Gradient "today" card at the top of the plan. */
    void heroCard(LinearLayout col) {
        long now = System.currentTimeMillis();
        int pd = Nutrition.planDay(plan, now);
        if (pd < 0) return;
        final int white = 0xFFFFFFFF, soft = 0xCCFFFFFF;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(Look.gradient(P, dp(24)));
        c.setElevation(3 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(2), dp(8), dp(2), dp(8));
        col.addView(c, lp);
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hello = h < 12 ? tr("Good morning") : h < 18 ? tr("Good afternoon") : tr("Good evening");
        c.addView(t(hello, 22, white, true));
        c.addView(t(new SimpleDateFormat("EEEE d MMMM", Data.it ? Locale.ITALIAN : Locale.UK).format(new Date(now)) + "  ·  " + tr("today's food"), 13, soft, false));

        LinearLayout body = row();
        body.setGravity(Gravity.CENTER_VERTICAL);
        double[] sh = new double[1];
        Nutrition.Nut n = Nutrition.day(plan, pd, sh);
        Health.Day hd = Health.available() && Health.connected(this) ? Health.cached(this, Nutrition.dayKey(now)) : null;
        Nutrition.Targets T = Nutrition.targets(S, hd == null ? -1 : hd.activeKcal);
        Nutrition.Nut eaten = Nutrition.total(prefs.foodLog(), Nutrition.dayKey(now));
        boolean tracking = eaten.kcal > 0;
        double shown = tracking ? eaten.kcal : n.kcal;
        Look.Ring ring = new Look.Ring(this, (float) (shown / T.kcal), 0x33FFFFFF, white, white, soft,
                String.valueOf(Math.round(shown)), tracking ? trf("of %d eaten", T.kcal) : trf("of %d planned", T.kcal));
        body.addView(ring, new LinearLayout.LayoutParams(fdp(104), fdp(104)));
        body.addView(space(14));
        LinearLayout meals = new LinearLayout(this);
        meals.setOrientation(LinearLayout.VERTICAL);
        for (Slot sl : plan.days.get(pd)) {
            final Recipe r = Nutrition.recipe(sl);
            if (r == null) continue;
            LinearLayout mr = row();
            mr.setGravity(Gravity.CENTER_VERTICAL);
            mr.setPadding(0, dp(3), 0, dp(3));
            mr.addView(t(Look.emoji(r), 15, white, false));
            mr.addView(space(8));
            TextView mt = t(Data.name(r), 14, white, false);
            mt.setSingleLine(true);
            mt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mr.addView(mt, weight());
            mr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openDetail(r); } });
            meals.addView(mr);
        }
        body.addView(meals, weight());
        c.addView(body, topMargin(12));

        List<String> chips = new ArrayList<String>();
        chips.add("🥦 " + trf("%s portions fruit & veg", Nutrition.portions(n.fv)));
        chips.add("💪 " + Math.round(n.prot) + " g " + tr("protein"));
        if (hd != null && hd.steps >= 0) chips.add("👟 " + String.format(Locale.ITALY, "%,d", hd.steps));
        if (hd != null && hd.activeKcal > 0) chips.add("🔥 " + Math.round(hd.activeKcal) + " kcal");
        FlowLayout fl = new FlowLayout(this, dp(6));
        for (String ch : chips) {
            TextView x = t(ch, 12, white, false);
            x.setPadding(dp(10), dp(5), dp(10), dp(5));
            x.setBackground(round(0x26FFFFFF, 14, 0));
            fl.addView(x);
        }
        c.addView(fl, topMargin(12));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = 3; nu.day = System.currentTimeMillis(); show(false); } });
    }

    void slotCard(LinearLayout col, final int day, final Slot s, boolean today) {
        final Recipe r = s.rid == null ? null : Data.BY_ID.get(s.rid);
        LinearLayout c = card(col);
        if (today) c.setBackground(ripple(P.card, 16, P.primary));
        LinearLayout top = row();
        String lbl = Data.mealName(s.meal).toUpperCase(Data.it ? Locale.ITALIAN : Locale.UK);
        final boolean work = S.workLunch(day, s.meal);
        if (work) lbl += "  ·  🥡 " + tr("packed").toUpperCase(Data.it ? Locale.ITALIAN : Locale.UK);
        if (s.locked) lbl += "  ·  🔒 " + tr("locked");
        TextView meal = t(lbl, 11, P.sub, true);
        meal.setLetterSpacing(0.06f);
        top.addView(meal, weight());
        if (r != null && !s.skip && S.favs.contains(r.id)) top.addView(t("★", 14, P.gold, false));
        c.addView(top);

        if (s.skip) {
            c.addView(t(tr("Skipped — eating out or leftovers"), 16, P.sub, false), topMargin(2));
            if (r != null) c.addView(t(trf("Was: %s · not on the shopping list", Data.name(r)), 12, P.sub, false), topMargin(2));
            LinearLayout btns = row();
            btns.addView(smallButton("↩  " + tr("Undo skip"), new View.OnClickListener() {
                public void onClick(View v) { s.skip = false; prefs.savePlan(plan); show(true); }
            }));
            c.addView(btns, topMargin(10));
            return;
        }
        if (r == null) {
            c.addView(t(tr("No recipe matches your settings for this meal"), 15, P.warn, false));
            return;
        }
        LinearLayout nr = row();
        nr.setGravity(Gravity.CENTER_VERTICAL);
        nr.addView(Look.thumb(this, r, 48));
        nr.addView(space(12));
        LinearLayout nt = new LinearLayout(this);
        nt.setOrientation(LinearLayout.VERTICAL);
        nt.addView(t(Data.name(r), 17, P.text, true));
        nt.addView(t(meta(r), 12, P.sub, false), topMargin(2));
        nr.addView(nt, weight());
        c.addView(nr, topMargin(6));
        if (s.freezer) c.addView(t("❄️ " + tr("From your freezer — thaw in the fridge the night before. Not on the shopping list."), 13, P.primary, false), topMargin(4));
        if (r.ready) c.addView(t("🛒 " + tr("Ready meal — just heat and eat"), 13, P.primary, false), topMargin(4));
        int[] bi = s.freezer ? null : Planner.batchInfo(plan, day, s);
        if (bi != null) {
            int n = (bi[1] - bi[0] + 1) * S.workLunches;
            String span = bi[0] == bi[1] ? Data.day(bi[0]) : Data.day(bi[0]).substring(0, 3) + "–" + Data.day(bi[1]).substring(0, 3);
            if (bi[0] == day) c.addView(t("🍲 " + trf("Batch: cook %d portions the evening before, for %s. Keeps in the fridge in sealed boxes.", n, span), 13, P.primary, false), topMargin(4));
            else c.addView(t("🍲 " + trf("From your batch cooked for %s — just reheat", span), 13, P.primary, false), topMargin(4));
        } else if (s.srcDay >= 0) {
            c.addView(t("🍱 " + trf("Extra portion cooked on %s — just reheat", Data.day(s.srcDay)), 13, P.primary, false), topMargin(4));
        } else if (s.leftover) {
            c.addView(t("🥡 " + tr("Leftovers from yesterday's dinner — nothing extra to cook"), 13, P.primary, false), topMargin(4));
        } else if (work) {
            c.addView(t("🥡 " + trf("Pack %d %s the evening before", S.workLunches, S.workLunches == 1 ? tr("portion") : tr("portions")), 13, P.primary, false), topMargin(4));
        }
        final Slot fed = s.freezer ? null : Planner.leftoverFrom(plan, day, s);
        if (fed != null) {
            c.addView(t("🥡 " + trf("Cook %d servings: %d for tomorrow's packed lunch", S.people + S.workLunches, S.workLunches), 13, P.primary, false), topMargin(4));
        }
        if (s.extra > 0) c.addView(t("🍱 " + Tr.pl("portions", s.extra, "%d portion", "%d portions") + " " + tr("extra for later in the week"), 13, P.primary, false), topMargin(4));
        if (s.cooked) c.addView(t("✓ " + tr("Cooked — ingredients taken out of the kitchen"), 13, P.primary, true), topMargin(4));
        final String ref = Nutrition.planRef(plan, day, s.meal);
        final boolean eaten = loggedRefs().contains(ref);
        FlowLayout btns = new FlowLayout(this, dp(8));
        final boolean earlier = Kitchen.fromEarlier(plan, day, s);
        if (!s.cooked && !earlier && !r.ready) btns.addView(button("🍳  " + tr("Cook & Log"), true, new View.OnClickListener() {
            public void onClick(View v) { cookSheet(day, s, r); }
        }));
        if (!eaten && (s.cooked || earlier || r.ready)) btns.addView(button("🍽  " + tr("Eaten"), true, new View.OnClickListener() {
            public void onClick(View v) { nu.eatenDialog(prefs.foodLog(), r, s.meal, Nutrition.dayKey(plan.start + day * 86400000L), ref); }
        }));
        if (eaten) btns.addView(t("✓ " + tr("Logged"), 13, P.primary, true));
        if (!s.cooked) btns.addView(smallButton("⇄  " + tr("Swap"), new View.OnClickListener() {
            public void onClick(View v) {
                snap();
                String old = s.rid;
                s.rid = null;
                s.leftover = false;
                s.batch = false;
                s.freezer = false;
                s.rid = Planner.pick(S, plan, day, s.meal, old, rnd);
                if (s.rid == null) s.rid = old;
                s.locked = false;
                if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
                prefs.savePlan(plan);
                show(true);
                showUndo(tr("Meal swapped"));
            }
        }));
        btns.addView(smallButton(s.locked ? "🔓  " + tr("Unlock") : "🔒  " + tr("Lock"), new View.OnClickListener() {
            public void onClick(View v) { s.locked = !s.locked; prefs.savePlan(plan); show(true); }
        }));
        btns.addView(smallButton("⊘  " + tr("Skip"), new View.OnClickListener() {
            public void onClick(View v) {
                snap();
                s.skip = true;
                if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
                prefs.savePlan(plan);
                show(true);
                showUndo(tr("Meal skipped"));
            }
        }));
        if (!s.cooked && !earlier) btns.addView(smallButton("👥  " + (s.serv > 0 ? people(s.serv) : tr("Servings")), new View.OnClickListener() {
            public void onClick(View v) { servingsSheet(day, s); }
        }));
        if (Settings.isMain(s.meal) && !s.cooked && !earlier && !r.ready && day < 6) btns.addView(smallButton("🍱  " + tr("Extra portions"), new View.OnClickListener() {
            public void onClick(View v) { extraSheet(day, s, r); }
        }));
        if (Settings.isMain(s.meal) && !s.freezer && !s.cooked) {
            final List<FrozenPortion> fz = prefs.freezer();
            boolean any = false;
            for (FrozenPortion f : fz) if (f.portions > 0 && Data.BY_ID.containsKey(f.rid)) any = true;
            if (any) btns.addView(smallButton("❄️  " + tr("From freezer"), new View.OnClickListener() {
                public void onClick(View v) { useFreezer(day, s, fz); }
            }));
            btns.addView(smallButton("🛒  " + tr("Ready meal"), new View.OnClickListener() {
                public void onClick(View v) { pickReady(day, s); }
            }));
        }
        c.addView(btns, topMargin(10));
        final int servings = fed != null ? S.people + S.workLunches
                : bi != null && bi[0] == day ? (bi[1] - bi[0] + 1) * S.workLunches : S.servings(day, s);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openDetail(r, servings); }
        });
    }

    void useFreezer(final int day, final Slot s, final List<FrozenPortion> fz) {
        final List<FrozenPortion> avail = new ArrayList<FrozenPortion>();
        List<String> names = new ArrayList<String>();
        for (FrozenPortion f : fz) if (f.portions > 0 && Data.BY_ID.containsKey(f.rid)) {
            avail.add(f);
            names.add(Data.name(Data.BY_ID.get(f.rid)) + "  ·  " + f.portions + " " + (f.portions == 1 ? tr("portion") : tr("portions")));
        }
        dialog().setTitle(tr("Eat from the freezer"))
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        snap();
                        FrozenPortion f = avail.get(w);
                        int need = Math.min(f.portions, S.servings(day, s));
                        f.portions -= need;
                        if (f.portions <= 0) fz.remove(f);
                        prefs.saveFreezer(fz);
                        s.rid = f.rid; s.freezer = true; s.locked = true; s.leftover = false; s.batch = false; s.skip = false;
                        if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
                        prefs.savePlan(plan);
                        show(true);
                        showUndo(tr("Freezer portion planned"));
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    /** Ready meals are never planned automatically; this is the only way in. */
    void pickReady(final int day, final Slot s) {
        final List<Recipe> ready = new ArrayList<Recipe>();
        List<String> names = new ArrayList<String>();
        for (Recipe r : Data.RECIPES) if (r.ready && Data.fitsCore(r, S) && !S.hidden.contains(r.id)) {
            ready.add(r);
            names.add(Data.name(r) + "  ·  ≈" + Data.eur(r.cost * S.servings(day, s) * (activeStore() == null ? 1 : activeStore().index)));
        }
        if (ready.isEmpty()) { toast(tr("No ready meals fit your diet settings")); return; }
        dialog().setTitle(tr("Pick a ready meal"))
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        snap();
                        s.rid = ready.get(w).id; s.locked = true; s.leftover = false; s.batch = false; s.freezer = false; s.skip = false;
                        if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
                        prefs.savePlan(plan);
                        show(true);
                        showUndo(tr("Ready meal added and locked 🔒"));
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    void regenerate() { regenerate(Planner.weekStart(System.currentTimeMillis())); }

    void regenerate(long start) {
        beginNewPlan(start);
        plan = Planner.generate(S, plan, rnd, start);
        finishNewPlan(tr("New week planned"));
    }

    /** Before replacing the plan: when moving on to a later week, carry leftovers into the fridge and archive the old week. */
    void beginNewPlan(long start) {
        snap();
        if (plan != null && start > plan.start && !isEmpty(plan)) {
            Map<String, FridgeItem> f = Kitchen.rollover(S, plan, prefs.fridge(), prefs.checked(), System.currentTimeMillis());
            prefs.saveFridge(f);
            prefs.addPastPlan(plan);
            prefs.applyKitchen(S);
        }
    }

    void finishNewPlan(String msg) {
        prefs.savePlan(plan);
        prefs.saveChecked(new HashSet<String>());
        tab = 0;
        detail = null;
        show(false);
        showUndo(msg);
    }

    void chooseWeek() {
        if (Kitchen.auditDue(prefs.fridge(), prefs.metaLong("auditAt"), System.currentTimeMillis())) {
            prefs.putMetaLong("auditAt", System.currentTimeMillis()); // ask at most once every few days, even if skipped
            ex.kitchenAudit(new Runnable() { public void run() { chooseWeekNow(); } });
            return;
        }
        chooseWeekNow();
    }

    void chooseWeekNow() {
        SimpleDateFormat df = new SimpleDateFormat("EEE d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        long now = System.currentTimeMillis();
        final long thisMon = Planner.mondayOf(now), nextMon = thisMon + 7L * 86400000L;
        String[] items = {trf("This week (from %s)", df.format(new Date(thisMon))), trf("Next week (from %s)", df.format(new Date(nextMon)))};
        dialog().setTitle(tr("Plan a new week?"))
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { regenerate(w == 0 ? thisMon : nextMon); }
                })
                .setNegativeButton(tr("Cancel"), null).show();
        toast(tr("Unlocked meals will be replaced. Locked meals 🔒 stay."));
    }

    void pickUseUp() {
        final List<Ing> all = new ArrayList<Ing>();
        for (Ing g : Data.ING.values())
            if (!g.cat.equals("Oils, Spices & Condiments") && !S.pantry.contains(g.id)) all.add(g);
        Collections.sort(all, new Comparator<Ing>() {
            public int compare(Ing a, Ing b) { return Data.name(a).compareToIgnoreCase(Data.name(b)); }
        });
        String[] names = new String[all.size()];
        final boolean[] on = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) { names[i] = Data.name(all.get(i)); on[i] = S.useUp.contains(all.get(i).id); }
        dialog().setTitle(tr("What do you need to use up?"))
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int w, boolean c) { on[w] = c; }
                })
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        S.useUp.clear();
                        for (int i = 0; i < all.size(); i++) if (on[i]) S.useUp.add(all.get(i).id);
                        save();
                        show(true);
                        if (!S.useUp.isEmpty() && plan != null && !isEmpty(plan)) {
                            final long start = plan.start > 0 ? plan.start : Planner.weekStart(System.currentTimeMillis());
                            confirm(tr("Re-plan around these?"), tr("Unlocked meals will be replaced. Locked meals 🔒 stay.") + "\n\n"
                                    + tr("Items you're using up are left off the shopping list."), tr("Re-plan"),
                                    new Runnable() { public void run() { regenerate(start); } });
                        }
                    }
                })
                .setNeutralButton(tr("Clear"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { S.useUp.clear(); save(); show(true); }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    boolean isEmpty(Plan p) {
        for (List<Slot> d : p.days) if (!d.isEmpty()) return false;
        return true;
    }

    String summaryLine() {
        StringBuilder sb = new StringBuilder();
        sb.append(people(S.people)).append(" · ").append(dietName(S.diet));
        for (String e : S.excl) sb.append(" · ").append(tr("no")).append(" ").append(exclName(e).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK));
        if (S.budget) sb.append(" · ").append(tr("budget"));
        if (!S.workDays.isEmpty() && S.lunch) sb.append(" · 🥡 ").append(S.workLunches == 0 ? tr("lunch bought at work") : tr("packed lunches"));
        return sb.toString();
    }

    String people(int n) { return n + " " + (n == 1 ? tr("person") : tr("people")); }

}
