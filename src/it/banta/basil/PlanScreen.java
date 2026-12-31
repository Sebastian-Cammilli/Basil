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

    Locale loc() { return Data.it ? Locale.ITALIAN : Locale.UK; }
    long dayMs(int d) {
        Calendar c = Calendar.getInstance(); // calendar days, so the clock change never shifts a date
        c.setTimeInMillis(plan.start);
        c.add(Calendar.DAY_OF_MONTH, d);
        return c.getTimeInMillis();
    }
    String day3(int d) { return Data.day(d).substring(0, 3); }

    void buildPlan(LinearLayout col) {
        boolean has = plan != null && !isEmpty(plan);
        title(tr("This week"), null, has ? iconBtn(R.drawable.ic_more, tr("Week"), new View.OnClickListener() { public void onClick(View v) { weekMenu(); } }) : null);
        if (!has) {
            LinearLayout c = card(col);
            c.addView(t(tr("No plan yet"), 18, P.text, true));
            c.addView(t(tr("Basil picks meals that match your diet and builds the shopping list."), 14, P.sub, false));
            c.addView(button(tr("Plan my week"), true, new View.OnClickListener() { public void onClick(View v) { regenerate(); } }), topMargin(12));
            return;
        }
        long now = System.currentTimeMillis();
        final int ti = Nutrition.planDay(plan, now), d = planDay >= 0 && planDay < 7 ? planDay : Math.max(ti, 0);
        dayStrip(ti, d);
        if (plan.start > 0 && now > plan.start + 7L * 86400000L) {
            LinearLayout c = card(col);
            c.setBackground(round(P.tint, 18, 0));
            c.addView(t(tr("This plan is for a past week."), 15, P.onTint, true));
            c.addView(button(tr("Plan this week"), true, new View.OnClickListener() {
                public void onClick(View v) { regenerate(Planner.mondayOf(System.currentTimeMillis())); }
            }), topMargin(10));
        }
        dayHead(col, d, ti);
        for (Slot s : plan.days.get(d)) slotCard(col, d, s, ti);
        if (plan.days.get(d).isEmpty()) card(col).addView(t(tr("Nothing planned"), 14, P.sub, false));
        weekCard(side(col), d, ti);
    }

    boolean dayLogged(int d, boolean skipCounts) {
        boolean any = false;
        for (Slot s : plan.days.get(d)) {
            if (s.skip || s.rid == null) { any |= skipCounts; continue; }
            any = true;
            if (!loggedRefs().contains(Nutrition.planRef(plan, d, s.meal))) return false;
        }
        return any;
    }

    /** The week in one row: tap a day. Stays in place while the meals scroll. */
    void dayStrip(int ti, int d) {
        LinearLayout r = row();
        SimpleDateFormat num = new SimpleDateFormat("d", loc());
        for (int k = 0; k < 7; k++) {
            final int day = k;
            boolean on = k == d, today = k == ti;
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER_HORIZONTAL);
            b.setPadding(0, dp(6), 0, dp(6));
            b.setBackground(on ? ripple(P.primary, 16) : ripple(0x00000000, 16, today ? P.primary : 0));
            TextView nm = t(day3(k), 12, on ? P.onPrimary : P.sub, false), n = t(num.format(new Date(dayMs(k))), 17, on ? P.onPrimary : P.text, true);
            nm.setSingleLine(true);
            nm.setGravity(Gravity.CENTER);
            n.setGravity(Gravity.CENTER);
            b.addView(nm);
            b.addView(n);
            View mark = new View(this);
            boolean done = dayLogged(k, false);
            if (done || today) mark.setBackground(round(on ? P.onPrimary : P.primary, 3, 0));
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(dp(done ? 16 : 5), dp(5));
            ml.topMargin = dp(2);
            b.addView(mark, ml);
            b.setContentDescription(Data.day(k) + " " + n.getText() + (today ? ", " + tr("Today") : "") + (done ? ", " + tr("Eaten") : ""));
            b.setSelected(on);
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { planDay = day; show(false); } });
            LinearLayout.LayoutParams lp = weight();
            lp.setMargins(dp(2), 0, dp(2), 0);
            r.addView(b, lp);
        }
        under.addView(r, topMargin(2));
        under.addView(space(1), new LinearLayout.LayoutParams(1, dp(4)));
    }

    void weekMenu() {
        List<Act> l = new ArrayList<Act>();
        l.add(new Act(R.drawable.ic_sync, tr("Plan a new week"), tr("Locked meals stay."), new Runnable() { public void run() { chooseWeek(); } }));
        l.add(new Act(R.drawable.ic_leaf, tr("Use up first"), S.useUp.isEmpty() ? tr("Tell Basil what's in the fridge and it plans around it.") : namesOf(S.useUp, ""), new Runnable() { public void run() { pickUseUp(); } }));
        l.add(new Act(R.drawable.ic_nutrition, tr("Rebalance my week"), null, new Runnable() { public void run() { nu.rebalance(); } }));
        l.add(new Act(R.drawable.ic_cal, tr("Repeat a past week"), null, new Runnable() { public void run() { ex.pastWeeks(); } }));
        l.add(new Act(R.drawable.ic_share, tr("Share the week"), null, new Runnable() { public void run() { shareText(tr("Share the week"), Data.weekText(plan, S)); } }));
        menu(tr("Week"), null, l);
    }

    /** Date, balance and, for today, what's eaten so far. */
    void dayHead(LinearLayout col, final int d, int ti) {
        double[] sh = new double[1];
        Nutrition.Nut n = Nutrition.day(plan, d, sh);
        int score = sh[0] > 0 ? Nutrition.score(Nutrition.penalty(n, Nutrition.targets(S), sh[0])) : -1;
        String date = new SimpleDateFormat("EEEE d MMM", loc()).format(new Date(dayMs(d)));
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(4), dp(6), 0, dp(4));
        r.addView(t(d == ti ? tr("Today") + " · " + date : date.substring(0, 1).toUpperCase(loc()) + date.substring(1), 18, P.text, true), weight());
        if (score >= 0 && S.balanced) {
            TextView b = t(trf("Balance %d/100", score), 12, score < 55 ? P.warn : P.onTint, true);
            b.setPadding(dp(10), dp(4), dp(10), dp(4));
            b.setBackground(round(score < 55 ? P.warnBg : P.tint, 12, 0));
            r.addView(b);
        }
        col.addView(r);
        if (d != ti) {
            TextView v = t(trf("%d kcal planned", Math.round(n.kcal)) + " · " + trf("%d g protein", Math.round(n.prot)), 13, P.sub, false);
            v.setPadding(dp(4), 0, 0, dp(4));
            col.addView(v);
            return;
        }
        heroCard(col, d, n);
    }

    void heroCard(LinearLayout col, final int d, Nutrition.Nut planned) {
        final long now = System.currentTimeMillis();
        final String key = Nutrition.dayKey(now);
        final int white = 0xFFFFFFFF, soft = 0xD9FFFFFF;
        LinearLayout c = row();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(Look.gradient(P, dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(4));
        col.addView(c, lp);
        Health.Day hd = Health.available() && Health.connected(this) ? Health.cached(this, key) : null;
        final Nutrition.Targets T = hd == null ? Nutrition.targets(S) : Nutrition.targets(S, hd.activeKcal, hd.exMinutes, hd.strength);
        Nutrition.Nut eaten = Nutrition.total(prefs.foodLog(), key);
        c.addView(new Look.Ring(this, (float) (eaten.kcal / T.kcal), 0x40FFFFFF, white, white, soft, String.valueOf(Math.round(eaten.kcal)), trf("of %d", T.kcal)),
                new LinearLayout.LayoutParams(dp(88), dp(88)));
        c.addView(space(14));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(t(eaten.kcal > 0 ? trf("%d kcal left today", Math.max(0, Math.round(T.kcal - eaten.kcal))) : trf("%d kcal planned", Math.round(planned.kcal)), 16, white, true));
        tx.addView(t(trf("%d of %d g protein", Math.round(eaten.prot), Math.round(T.protMin)), 13, soft, false));
        FlowLayout fl = new FlowLayout(this, dp(6));
        final int w = prefs.water(key);
        View wp = pill(R.drawable.ic_drop, w + " / " + T.water + "  +", new View.OnClickListener() {
            public void onClick(View v) { prefs.saveWater(key, w + 1); if (S.hcMeals) Health.writeWater(PlanScreen.this, key, w + 1); show(true); }
        });
        wp.setContentDescription(tr("Water") + " " + w + " / " + T.water + ", +1");
        fl.addView(wp);
        if (hd != null && hd.steps >= 0) fl.addView(pill(R.drawable.ic_goal, String.format(Locale.ITALY, "%,d", hd.steps) + " " + tr("steps"), new View.OnClickListener() {
            public void onClick(View v) { nu.day = now; goTab(3); }
        }));
        final List<Slot> todo = new ArrayList<Slot>();
        for (Slot s : plan.days.get(d)) if (Nutrition.recipe(s) != null && !loggedRefs().contains(Nutrition.planRef(plan, d, s.meal))) todo.add(s);
        if (todo.size() > 1) fl.addView(pill(R.drawable.ic_check, tr("Log all as eaten"), new View.OnClickListener() {
            public void onClick(View v) { nu.logSlots(d, todo); }
        }));
        tx.addView(fl, topMargin(8));
        c.addView(tx, weight());
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { nu.day = now; goTab(3); } });
    }

    private View pill(int res, String label, View.OnClickListener l) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(dp(36));
        b.setPadding(dp(10), dp(4), dp(12), dp(4));
        b.setBackground(ripple(0x33FFFFFF, 18));
        b.addView(icon(res, 0xFFFFFFFF, 16));
        b.addView(space(6));
        b.addView(t(label, 13, 0xFFFFFFFF, true), new LinearLayout.LayoutParams(-2, -2));
        b.setOnClickListener(l);
        return b;
    }

    /** The whole week, main meals only, and its totals. */
    void weekCard(LinearLayout col, int cur, int ti) {
        head(col, tr("The whole week"), null);
        LinearLayout c = card(col);
        c.setPadding(dp(6), dp(6), dp(6), dp(6));
        SimpleDateFormat df = new SimpleDateFormat("d MMM", loc());
        for (int d = 0; d < 7; d++) {
            final int day = d;
            LinearLayout r = item(c, new View.OnClickListener() { public void onClick(View v) { planDay = day; show(false); } });
            r.setPadding(dp(10), dp(7), dp(10), dp(7));
            if (d == cur) r.setBackground(ripple(P.tint, 12));
            LinearLayout dl = new LinearLayout(this);
            dl.setOrientation(LinearLayout.VERTICAL);
            dl.addView(t(day3(d), 15, d == ti ? P.primary : P.text, true));
            dl.addView(t(df.format(new Date(dayMs(d))), 12, P.sub, false));
            r.addView(dl, new LinearLayout.LayoutParams(fdp(56), -2));
            LinearLayout ml = new LinearLayout(this);
            ml.setOrientation(LinearLayout.VERTICAL);
            List<Slot> mains = new ArrayList<Slot>();
            for (Slot s : plan.days.get(d)) if (Settings.isMain(s.meal)) mains.add(s);
            if (mains.isEmpty()) mains = plan.days.get(d);
            for (Slot s : mains) {
                Recipe x = s.rid == null ? null : Data.BY_ID.get(s.rid);
                TextView v = t(x == null ? tr("Nothing planned") : Look.emoji(x) + "  " + Data.name(x), 14, x == null || s.skip ? P.sub : P.text, false);
                v.setSingleLine(true);
                v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                if (s.skip) v.setPaintFlags(v.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                ml.addView(v);
            }
            r.addView(ml, weight());
            if (dayLogged(d, false)) r.addView(icon(R.drawable.ic_check, P.primary, 20));
        }
        TextView st = t(weekStats(), 13, P.sub, false);
        st.setPadding(dp(4), dp(4), dp(4), dp(8));
        col.addView(st);
        col.addView(ib(R.drawable.ic_sync, tr("Plan a new week"), BIG, new View.OnClickListener() { public void onClick(View v) { chooseWeek(); } }), topMargin(4));
    }

    String weekStats() {
        double kcal = 0, cost = 0; int meals = 0, days = 0, skipped = 0, sum = 0, nd = 0, others = 0;
        Set<String> uniq = new HashSet<String>();
        for (int d = 0; d < 7; d++) {
            boolean any = false;
            for (Slot s : plan.days.get(d)) {
                if (s.skip) { skipped++; continue; }
                Recipe r = s.rid == null ? null : Data.BY_ID.get(s.rid);
                if (r == null) continue;
                kcal += r.kcal; cost += r.cost; meals++; any = true;
                if (Settings.isMain(s.meal) && !Kitchen.fromEarlier(plan, d, s)) { others++; uniq.add(r.id); }
            }
            if (any) days++;
            double[] sh = new double[1];
            Nutrition.Nut n = Nutrition.day(plan, d, sh);
            if (sh[0] > 0) { sum += Nutrition.score(Nutrition.penalty(n, Nutrition.targets(S), sh[0])); nd++; }
        }
        Store st = activeStore();
        String out = trf("%d meals · ≈%d kcal per person per day · ≈%s per serving", meals, Math.round(days == 0 ? 0 : kcal / days), Data.eur(meals == 0 ? 0 : cost / meals * (st == null ? 1.0 : st.index)));
        if (nd > 0) out += " · " + trf("Balance %d/100", Math.round(sum / (float) nd));
        if (skipped > 0) out += " · " + trf("%d skipped", skipped);
        if (others > uniq.size()) out += "\n" + trf("Only %d dinner recipes fit your settings, so a few meals repeat this week.", Planner.candidates(S, "D", false, false).size());
        return out;
    }

    /* ---------------- Cook & Log ---------------- */

    /** Bottom sheet: check what came out of the kitchen (adjust amounts or swap an item), log your portion, rate. */
    void cookSheet(final int day, final Slot s, final Recipe r) {
        final Map<String, FridgeItem> fridge = prefs.fridge();
        final LinkedHashMap<String, Double> use = Kitchen.cookAmounts(S, plan, day, s);
        final int portions = Kitchen.cookPortions(S, plan, day, s);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(t(Tr.pl("portions", portions, "%d portion", "%d portions"), 14, P.sub, false));
        // what's at home first; the rest in one line that opens if something else was used instead
        final LinearLayout there = new LinearLayout(this), missing = new LinearLayout(this);
        there.setOrientation(LinearLayout.VERTICAL);
        missing.setOrientation(LinearLayout.VERTICAL);
        missing.setVisibility(View.GONE);
        List<String> gone = new ArrayList<String>();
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
            tx.addView(t(f != null ? trf("at home: %s", Data.qty(f.qty, g.unit)) : tr("not in your kitchen list"), 12, P.sub, false));
            row.addView(tx, weight());
            final EditText q = numField(Kitchen.round(e.getValue(), g.unit), g.unit);
            row.addView(q);
            row.addView(t(" " + (g.unit.equals("pc") ? "" : g.unit), 13, P.sub, false));
            final String[] sw = {g.id};
            if (!fridge.isEmpty()) {
                View swp = iconBtn(R.drawable.ic_swap, trf("Used instead of %s", Data.name(g)), P.sub, null);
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
            if (f != null) there.addView(row); else { missing.addView(row); gone.add(Data.name(g).toLowerCase(loc())); }
        }
        if (there.getChildCount() > 0) {
            body.addView(t(tr("Taken out of the kitchen"), 14, P.text, true), topMargin(10));
            body.addView(there);
        }
        if (!gone.isEmpty()) {
            body.addView(t(trf("Not in your kitchen list: %s", join(gone, ", ")), 13, P.sub, false), topMargin(8));
            if (!fridge.isEmpty()) {
                final View more = ib(R.drawable.ic_swap, tr("I used something else instead"), LINK, null);
                more.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { more.setVisibility(View.GONE); missing.setVisibility(View.VISIBLE); } });
                body.addView(more, wrapTop(0));
                body.addView(missing);
            }
        }

        body.addView(t(tr("Your portion"), 14, P.text, true), topMargin(16));
        final boolean already = loggedRefs().contains(Nutrition.planRef(plan, day, s.meal)); // logged before cooking: not twice
        final double[] mine = {already ? 0 : 1};
        final String[] lbl = {tr("None"), "½", "1", "1½", "2"};
        final double[] val = {0, 0.5, 1, 1.5, 2};
        final FlowLayout pf = new FlowLayout(this, dp(8));
        final TextView[] chips = new TextView[lbl.length];
        for (int i = 0; i < lbl.length; i++) {
            final int k = i;
            chips[i] = chip(lbl[i], val[i] == mine[0]);
            chips[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { mine[0] = val[k]; for (int j = 0; j < chips.length; j++) setChip(chips[j], j == k); }
            });
            pf.addView(chips[i]);
        }
        body.addView(pf, topMargin(4));
        body.addView(t(trf("%d kcal per portion · logged to Nutrition%s", Math.round(r.kcal), S.hcMeals && Health.connected(this) ? " " + tr("and Samsung Health") : ""), 11, P.sub, false), topMargin(4));

        body.addView(t(tr("How was it?"), 14, P.text, true), topMargin(16));
        final int[] stars = {0};
        final LinearLayout sr = row();
        final TextView[] st = new TextView[5];
        for (int i = 0; i < 5; i++) {
            final int k = i + 1;
            st[i] = t("☆", 28, P.gold, false);
            st[i].setPadding(dp(4), dp(2), dp(10), dp(2));
            st[i].setContentDescription(k + " / 5");
            st[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { stars[0] = stars[0] == k ? 0 : k; for (int j = 0; j < 5; j++) st[j].setText(j < stars[0] ? "★" : "☆"); }
            });
            sr.addView(st[i]);
        }
        body.addView(sr);

        sheet(Data.name(r), body, tr("Done"), new Runnable() {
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
                long when = Math.min(System.currentTimeMillis(), dayMs(day) + (s.meal.equals("D") ? 20 : 13) * 3600000L);
                List<Cooked> hist = prefs.history();
                hist.add(new Cooked(r.id, when, stars[0]));
                prefs.saveHistory(hist);
                if (mine[0] > 0) {
                    List<Nutrition.Entry> log = prefs.foodLog();
                    Nutrition.Entry e = Nutrition.fromRecipe(r, mine[0], s.meal, Nutrition.dayKey(dayMs(day)), Nutrition.planRef(plan, day, s.meal));
                    nu.add(log, e);
                    prefs.saveFoodLog(log);
                }
                prefs.applyKitchen(S);
                show(true);
                showUndo(taken.isEmpty() ? tr("Cooked & logged") : trf("Cooked & logged · %d items taken from the kitchen", taken.size()));
            }
        });
    }

    /** Guests or someone away for one meal: changes the shopping list and the reminder for that meal only. */
    void servingsSheet(final int day, final Slot s) {
        final int usual = S.workLunch(day, s.meal) ? S.workLunches : S.people;
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.addView(t(tr("Guests, or someone away: only this meal changes."), 13, P.sub, false));
        FlowLayout f = new FlowLayout(this, dp(8));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        for (int i = 0; i <= 12; i++) {
            final int w = i;
            TextView c = chip(i == 0 ? trf("As usual (%d)", usual) : String.valueOf(i), i == s.serv);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d[0].dismiss();
                    snap();
                    s.serv = w == 0 || w == usual ? 0 : w;
                    prefs.savePlan(plan);
                    show(true);
                    showUndo(s.serv > 0 ? trf("%d people for this meal", s.serv) : tr("Back to the usual servings"));
                }
            });
            f.addView(c);
        }
        b.addView(f, topMargin(10));
        d[0] = sheet(tr("How many people for this meal?"), b, null, null);
    }

    /** Cook more now and eat it on later days, or freeze it: links future slots to this cooking session. */
    void extraSheet(final int day, final Slot s, final Recipe r) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(t(tr("Pick the meals you'll eat this on. Basil cooks it once, shops for it once, takes it out of the kitchen once, and reminds you only on the cooking day."), 13, P.sub, false));
        if (!S.packable(r) && !r.pack.contains("W")) body.addView(t(tr("This dish doesn't keep especially well — 1–2 days in the fridge is best."), 12, P.gold, false), topMargin(6));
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
        final int had = Planner.frozen(S, plan, day, s);
        LinearLayout fr = row();
        fr.setGravity(Gravity.CENTER_VERTICAL);
        fr.addView(t(tr("Portions to freeze"), 15, P.text, false), weight());
        final EditText fz = numField(had, "0");
        fz.setInputType(InputType.TYPE_CLASS_NUMBER);
        fr.addView(fz, new LinearLayout.LayoutParams(fdp(72), -2));
        body.addView(fr, topMargin(8));
        sheet(trf("Extra portions of %s", Data.name(r)), body, tr("Done"), new Runnable() {
            public void run() {
                snap();
                int n = 0, frozen = (int) Math.max(0, Math.min(20, parseNum(fz, 0)));
                for (int i = 0; i < opts.size(); i++) {
                    int d = opts.get(i)[0];
                    Slot x = plan.days.get(d).get(opts.get(i)[1]);
                    if (boxes.get(i).isChecked()) {
                        if (x.srcDay != day || !r.id.equals(x.rid)) Planner.replace(S, plan, d, x, r.id);
                        x.srcDay = day; x.locked = true;
                        n += S.servings(d, x);
                    } else if (x.srcDay == day) {
                        x.srcDay = -1; x.locked = false;
                        x.rid = Planner.pick(S, plan, d, x.meal, r.id, rnd);
                    }
                }
                if (frozen != had) { // the freezer list follows the number, whichever way it changes
                    List<FrozenPortion> fl = prefs.freezer();
                    FrozenPortion last = null;
                    for (FrozenPortion f : fl) if (f.rid.equals(r.id) && (last == null || f.added > last.added)) last = f;
                    if (last != null) { last.portions = Math.max(0, last.portions + frozen - had); if (last.portions == 0) fl.remove(last); }
                    else if (frozen > had) fl.add(new FrozenPortion(r.id, frozen - had, System.currentTimeMillis()));
                    prefs.saveFreezer(fl);
                }
                n += frozen;
                s.extra = n;
                if (n > 0) s.locked = true;
                prefs.savePlan(plan);
                show(true);
                showUndo(n == 0 ? tr("No extra portions") : Tr.pl("portions", n, "%d portion", "%d portions") + " " + tr("extra for later in the week"));
            }
        });
    }

    /** One line that says where the food comes from, when it isn't simply "cook it". */
    String mealNote(int day, Slot s, Recipe r) {
        if (s.freezer) return tr("From your freezer — thaw in the fridge the night before. Not on the shopping list.");
        if (r.ready) return tr("Ready meal — just heat and eat");
        int[] bi = Planner.batchInfo(plan, day, s);
        if (bi != null) {
            String span = bi[0] == bi[1] ? Data.day(bi[0]) : day3(bi[0]) + "–" + day3(bi[1]);
            return bi[0] == day ? trf("Batch: cook %d portions the evening before, for %s. Keeps in the fridge in sealed boxes.", Kitchen.cookPortions(S, plan, day, s), span)
                    : trf("From your batch cooked for %s — just reheat", span);
        }
        if (s.srcDay >= 0) return trf("Extra portion cooked on %s — just reheat", Data.day(s.srcDay));
        if (s.leftover) return tr("Leftovers from yesterday's dinner — nothing extra to cook");
        int n = Kitchen.cookPortions(S, plan, day, s), own = S.servings(day, s);
        if (!s.cooked && n > own) return trf("Cook %d portions: %d are for later", n, n - own);
        return "";
    }

    void slotCard(LinearLayout col, final int day, final Slot s, int ti) {
        final Recipe r = s.rid == null ? null : Data.BY_ID.get(s.rid);
        final String ref = Nutrition.planRef(plan, day, s.meal);
        final boolean eaten = r != null && loggedRefs().contains(ref), earlier = Kitchen.fromEarlier(plan, day, s), now = day <= ti || ti < 0;
        LinearLayout c = card(col);
        c.setPadding(dp(14), dp(12), dp(6), dp(12));
        View.OnClickListener open = new View.OnClickListener() {
            public void onClick(View v) { if (r == null) slotMenu(day, s); else openDetail(r, earlier ? S.servings(day, s) : Kitchen.cookPortions(S, plan, day, s)); }
        };
        LinearLayout top = row();
        top.setOnClickListener(open);
        if (r != null) { View th = Look.thumb(this, r, 48); if (eaten || s.skip) th.setAlpha(0.6f); top.addView(th); top.addView(space(12)); }
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        String lbl = Data.mealName(s.meal) + (S.workLunch(day, s.meal) ? " · " + tr("packed") : "") + (s.serv > 0 ? " · " + people(s.serv) : "");
        LinearLayout lr = row();
        lr.setGravity(Gravity.CENTER_VERTICAL);
        lr.addView(t(lbl, 13, P.sub, false));
        if (s.locked) { lr.addView(space(5)); View lk = icon(R.drawable.ic_lock, P.sub, 14); lk.setContentDescription(tr("locked")); lr.addView(lk); }
        tx.addView(lr);
        TextView nm = t(r == null ? tr("Nothing planned") : Data.name(r), 16, s.skip || r == null ? P.sub : P.text, true);
        if (s.skip) nm.setPaintFlags(nm.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        tx.addView(nm);
        if (r != null) tx.addView(t(r.time + " min · " + Math.round(r.kcal) + " kcal", 13, P.sub, false));
        top.addView(tx, weight());
        top.addView(iconBtn(R.drawable.ic_more, tr("More") + ": " + Data.mealName(s.meal), P.sub, new View.OnClickListener() { public void onClick(View v) { slotMenu(day, s); } }));
        c.addView(top);
        FlowLayout b = new FlowLayout(this, dp(8));
        if (s.skip) {
            b.addView(smallButton(tr("Plan it again"), new View.OnClickListener() { public void onClick(View v) { toggleSkip(day, s); } }));
            c.addView(b, topMargin(10));
            return;
        }
        String note = r == null ? "" : mealNote(day, s, r);
        if (!note.isEmpty()) c.addView(t(note, 13, P.primary, false), topMargin(8));
        final boolean quick = s.meal.equals("B") || Settings.isSnack(s.meal);
        if (eaten) {
            LinearLayout done = row();
            done.setGravity(Gravity.CENTER_VERTICAL);
            done.setMinimumHeight(dp(28));
            done.addView(icon(R.drawable.ic_check, P.primary, 18));
            done.addView(space(6));
            done.addView(t(s.cooked ? tr("Cooked and eaten") : tr("Eaten"), 14, P.primary, true));
            b.addView(done);
        } else if (r != null && (s.cooked || earlier || r.ready)) b.addView(ib(R.drawable.ic_check, tr("Eaten"), now ? SMALL_MAIN : SMALL, new View.OnClickListener() {
            public void onClick(View v) { nu.eatenDialog(prefs.foodLog(), r, s.meal, Nutrition.dayKey(dayMs(day)), ref); }
        }));
        else if (r != null) b.addView(ib(quick ? R.drawable.ic_check : R.drawable.ic_pot, quick ? tr("Eaten") : tr("Cook"), now ? SMALL_MAIN : SMALL, new View.OnClickListener() {
            public void onClick(View v) { cookSheet(day, s, r); }
        }));
        if (!eaten && !s.cooked) b.addView(ib(R.drawable.ic_swap, r == null ? tr("Choose a recipe…") : tr("Swap"), SMALL, new View.OnClickListener() {
            public void onClick(View v) { swapSheet(day, s); }
        }));
        c.addView(b, topMargin(10));
    }

    void toggleSkip(int day, Slot s) {
        snap();
        s.skip = !s.skip;
        if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
        prefs.savePlan(plan);
        show(true);
        showUndo(s.skip ? tr("Meal skipped") : tr("Back in the plan"));
    }

    /** Puts a recipe in a slot. Meals that were to eat the old one's extra portions become normal meals again. */
    void setSlot(int day, Slot s, String rid, String msg) {
        if (rid == null) return;
        snap();
        Planner.replace(S, plan, day, s, rid);
        if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
        prefs.savePlan(plan);
        show(true);
        showUndo(msg);
    }

    /** What a recipe uses that should be eaten within two days (never food already past its use-by). */
    String usesUp(Recipe r, Map<String, FridgeItem> fridge) {
        List<String> l = new ArrayList<String>();
        long now = System.currentTimeMillis();
        for (Item it : r.items) {
            FridgeItem f = fridge.get(it.id);
            if (f == null || Data.ING.get(it.id) == null) continue;
            int n = Kitchen.daysLeft(f, now);
            if (n >= 0 && n <= 2) l.add(Data.name(Data.ING.get(it.id)).toLowerCase(loc()));
        }
        return join(l, ", ");
    }

    /** Swap: a few good choices, best first, instead of one random meal. */
    void swapSheet(final int day, final Slot s) {
        Recipe cur = s.rid == null ? null : Data.BY_ID.get(s.rid);
        LinearLayout b = new LinearLayout(this), list = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        list.setOrientation(LinearLayout.VERTICAL);
        if (cur != null) b.addView(t(trf("Now: %s", Data.name(cur)), 13, P.sub, false));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        List<String> ids = Planner.options(S, plan, day, s.meal, s.rid, 4, rnd);
        Map<String, FridgeItem> fridge = prefs.fridge();
        for (final String id : ids) {
            Recipe r = Data.BY_ID.get(id);
            LinearLayout row = item(list, new View.OnClickListener() { public void onClick(View v) { d[0].dismiss(); setSlot(day, s, id, tr("Meal swapped")); } });
            row.addView(Look.thumb(this, r, 44));
            row.addView(space(12));
            LinearLayout tx = texts((S.favs.contains(id) ? "♥ " : "") + Data.name(r), true, r.time + " min · " + Math.round(r.kcal) + " kcal · " + tr(r.cuisine), P.sub);
            String uses = usesUp(r, fridge);
            if (!uses.isEmpty()) tx.addView(t(trf("Uses up: %s", uses), 13, P.primary, true));
            row.addView(tx, weight());
        }
        if (ids.isEmpty()) b.addView(t(tr("No other recipe fits your settings for this meal."), 14, P.sub, false), topMargin(8));
        b.addView(list, topMargin(4));
        FlowLayout f = new FlowLayout(this, dp(8));
        if (!ids.isEmpty()) f.addView(ib(R.drawable.ic_dice, tr("Surprise me"), SMALL, new View.OnClickListener() {
            public void onClick(View v) { d[0].dismiss(); setSlot(day, s, Planner.pick(S, plan, day, s.meal, s.rid, rnd), tr("Meal swapped")); }
        }));
        f.addView(ib(R.drawable.ic_recipes, tr("All recipes…"), SMALL, new View.OnClickListener() {
            public void onClick(View v) {
                d[0].dismiss();
                nu.pickRecipe(s.meal, new NutriScreen.RecipePick() { public void picked(Recipe r) { setSlot(day, s, r.id, tr("Meal swapped")); } });
            }
        }));
        if (Settings.isMain(s.meal)) f.addView(ib(R.drawable.ic_shop, tr("Ready meal"), SMALL, new View.OnClickListener() {
            public void onClick(View v) { d[0].dismiss(); pickReady(day, s); }
        }));
        b.addView(f, topMargin(12));
        d[0] = sheet(cur == null ? tr("Choose a recipe…") : tr("Swap"), b, null, null);
    }

    /** Everything else you can do with a meal. */
    void slotMenu(final int day, final Slot s) {
        final Recipe r = s.rid == null ? null : Data.BY_ID.get(s.rid);
        final boolean earlier = Kitchen.fromEarlier(plan, day, s), main = Settings.isMain(s.meal);
        final String ref = Nutrition.planRef(plan, day, s.meal);
        List<Act> l = new ArrayList<Act>();
        if (r != null) l.add(new Act(R.drawable.ic_book, tr("Open recipe"), null, new Runnable() { public void run() { openDetail(r, earlier ? S.servings(day, s) : Kitchen.cookPortions(S, plan, day, s)); } }));
        if (r != null && !s.cooked && !earlier && !r.ready) l.add(new Act(R.drawable.ic_pot, tr("Cook & Log"), null, new Runnable() { public void run() { cookSheet(day, s, r); } }));
        if (r != null && !loggedRefs().contains(ref)) l.add(new Act(R.drawable.ic_check, tr("Eaten"), tr("Only logs it: nothing leaves the kitchen."), new Runnable() {
            public void run() { nu.eatenDialog(prefs.foodLog(), r, s.meal, Nutrition.dayKey(dayMs(day)), ref); }
        }));
        if (!s.cooked) l.add(new Act(R.drawable.ic_swap, tr("Swap"), null, new Runnable() { public void run() { swapSheet(day, s); } }));
        if (r != null) l.add(new Act(R.drawable.ic_lock, s.locked ? tr("Unlock") : tr("Lock"), tr("Locked meals stay when you plan a new week."), new Runnable() {
            public void run() { dropUndoAction(); s.locked = !s.locked; prefs.savePlan(plan); show(true); }
        }));
        l.add(new Act(R.drawable.ic_skip, s.skip ? tr("Plan it again") : tr("Skip this meal"), null, new Runnable() { public void run() { toggleSkip(day, s); } }));
        if (r != null && !s.cooked && !earlier) l.add(new Act(R.drawable.ic_people, tr("Servings") + (s.serv > 0 ? ": " + s.serv : ""), tr("Guests, or someone away: only this meal changes."), new Runnable() { public void run() { servingsSheet(day, s); } }));
        if (r != null && main && !s.cooked && !earlier && !r.ready) l.add(new Act(R.drawable.ic_box, tr("Extra portions"), tr("Cook once, eat again later or freeze some."), new Runnable() { public void run() { extraSheet(day, s, r); } }));
        if (main && !s.freezer && !s.cooked) for (FrozenPortion f : prefs.freezer()) if (f.portions > 0 && Data.BY_ID.containsKey(f.rid)) {
            l.add(new Act(R.drawable.ic_snow, tr("Eat from the freezer"), null, new Runnable() { public void run() { useFreezer(day, s, prefs.freezer()); } }));
            break;
        }
        menu(Data.day(day) + " · " + Data.mealName(s.meal), null, l);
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
                        Planner.replace(S, plan, day, s, f.rid);
                        s.freezer = true; s.locked = true;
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
                        Planner.replace(S, plan, day, s, ready.get(w).id);
                        s.locked = true;
                        if (s.meal.equals("D")) Planner.relink(S, plan, day, rnd);
                        prefs.savePlan(plan);
                        show(true);
                        showUndo(tr("Ready meal added and locked"));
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
        planDay = -1;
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
        SimpleDateFormat df = new SimpleDateFormat("EEE d MMM", loc());
        final long thisMon = Planner.mondayOf(System.currentTimeMillis()), nextMon = thisMon + 7L * 86400000L;
        List<Act> l = new ArrayList<Act>();
        l.add(new Act(R.drawable.ic_cal, trf("This week (from %s)", df.format(new Date(thisMon))), tr("Locked meals stay."), new Runnable() { public void run() { regenerate(thisMon); } }));
        l.add(new Act(R.drawable.ic_next, trf("Next week (from %s)", df.format(new Date(nextMon))), null, new Runnable() { public void run() { regenerate(nextMon); } }));
        menu(tr("Plan a new week"), null, l);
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
                            confirm(tr("Re-plan around these?"), tr("Unlocked meals will be replaced. Locked meals stay.") + "\n\n"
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

    String people(int n) { return n + " " + (n == 1 ? tr("person") : tr("people")); }

}
