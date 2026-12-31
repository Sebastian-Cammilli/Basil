package it.banta.basil;

import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.*;

/** Kitchen tab, recipe import from links, nearest-shop finder. Uses MainActivity's UI helpers. */
final class Extras {
    final MainActivity a;
    Extras(MainActivity a) { this.a = a; }

    static String tr(String s) { return Tr.t(s); }
    static String trf(String s, Object... x) { return String.format(Locale.ROOT, Tr.t(s), x); }

    interface IngPick { void picked(Ing g); }
    interface Qty { void set(double q); }

    /* ======================= KITCHEN TAB ======================= */

    /** Records thrown-away food (all or half of it) and takes it out of the kitchen. */
    void thrownAway(final Map<String, FridgeItem> fridge, final FridgeItem f, final Ing g) {
        String[] opts = {trf("All of it (%s)", Data.qty(f.qty, g.unit)), tr("About half"), tr("Cancel")};
        a.dialog().setTitle(trf("Threw away %s", Data.name(g).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK)))
                .setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 2) return;
                        double q = w == 0 ? f.qty : Kitchen.round(f.qty / 2, g.unit);
                        final FridgeItem before = new FridgeItem(f.id, f.qty, f.added);
                        before.expires = f.expires;
                        FridgeItem after = null;
                        if (w != 0 && f.qty - q > 0) { after = new FridgeItem(f.id, f.qty - q, f.added); after.expires = f.expires; }
                        // waste row + kitchen change in one transaction (Db.wasteAndFridge)
                        final long t = a.prefs.wasteAndFridge(g.id, q, Kitchen.daysLeft(f, System.currentTimeMillis()) < 0 ? "expired" : "", after);
                        a.prefs.applyKitchen(a.S);
                        a.show(true);
                        a.showUndoAction(tr("Marked as thrown away"), new Runnable() {
                            public void run() { a.prefs.undoWaste(t, before.id, before); a.prefs.applyKitchen(a.S); }
                        });
                    }
                }).show();
    }

    void buildKitchen(LinearLayout col) {
        final Pal P = a.P;
        final long now = System.currentTimeMillis();
        final SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        a.title(tr("Kitchen"), null,
                a.iconBtn(R.drawable.ic_scan, tr("Scan"), new View.OnClickListener() { public void onClick(View v) { startScan(1); } }),
                a.iconBtn(R.drawable.ic_plus, tr("Add food"), new View.OnClickListener() { public void onClick(View v) { addFood(); } }),
                a.iconBtn(R.drawable.ic_more, tr("More"), new View.OnClickListener() { public void onClick(View v) { kitchenMenu(); } }));
        final Map<String, FridgeItem> fridge = a.prefs.fridge();
        Kitchen.prune(fridge, now);
        List<FridgeItem> soon = new ArrayList<FridgeItem>(), rest = new ArrayList<FridgeItem>();
        for (FridgeItem f : fridge.values()) if (Data.ING.containsKey(f.id)) (Kitchen.daysLeft(f, now) <= 2 ? soon : rest).add(f);
        Comparator<FridgeItem> byDate = new Comparator<FridgeItem>() {
            public int compare(FridgeItem x, FridgeItem y) { return Long.compare(Kitchen.useBy(x), Kitchen.useBy(y)); }
        };
        Collections.sort(soon, byDate);
        Collections.sort(rest, byDate);
        if (soon.isEmpty() && rest.isEmpty()) {
            LinearLayout c = a.card(col);
            c.addView(a.t(tr("Nothing in the kitchen yet"), 16, P.text, true));
            c.addView(a.t(tr("Things you put away from the shopping list show up here, and plans use them first."), 13, P.sub, false));
            c.addView(a.ib(R.drawable.ic_plus, tr("Add food"), Ui.SMALL_MAIN, new View.OnClickListener() { public void onClick(View v) { addFood(); } }), a.wrapTop(10));
        }
        if (!soon.isEmpty()) {
            a.head(col, trf("Use soon (%d)", soon.size()), null);
            LinearLayout c = listCard(col);
            for (FridgeItem f : soon) foodRow(c, f, now);
            List<Kitchen.Idea> ideas = Kitchen.ideas(a.S, fridge, now, 3);
            if (!ideas.isEmpty()) {
                a.head(col, tr("Cook with these"), null);
                LinearLayout ic = listCard(col);
                for (final Kitchen.Idea x : ideas) {
                    LinearLayout r = a.item(ic, new View.OnClickListener() { public void onClick(View v) { a.openDetail(x.r); } });
                    r.addView(Look.thumb(a, x.r, 46));
                    r.addView(a.space(12));
                    LinearLayout tx = a.texts(Data.name(x.r), true, trf("Uses up: %s", a.usesUp(x.r, fridge)), P.primary);
                    tx.addView(a.t(trf("%d of %d ingredients at home", x.st.have, x.st.total), 13, P.sub, false));
                    r.addView(tx, a.weight());
                    r.addView(a.iconBtn(R.drawable.ic_cal, tr("Add to plan"), P.sub, new View.OnClickListener() { public void onClick(View v) { a.addToPlan(x.r); } }));
                }
            }
        }
        if (!rest.isEmpty()) {
            a.head(col, trf("Fridge & cupboard (%d)", rest.size()), a.ib(R.drawable.ic_check, tr("Quick check"), Ui.LINK, new View.OnClickListener() {
                public void onClick(View v) { kitchenAudit(null); }
            }));
            LinearLayout c = listCard(col);
            for (FridgeItem f : rest) foodRow(c, f, now);
            TextView n = a.t(tr("Oils, spices and sauces show Full / Half / Low.") + " " + tr("Use-by dates are rough guides for opened food. Always check the pack and trust your nose."), 12, P.sub, false);
            n.setPadding(a.dp(4), a.dp(4), a.dp(4), 0);
            col.addView(n);
        }

        // ---- freezer (second pane on wide windows)
        col = a.side(col);
        a.head(col, tr("Freezer"), a.ib(R.drawable.ic_plus, tr("Add portions"), Ui.LINK, new View.OnClickListener() {
            public void onClick(View v) {
                a.nu.pickRecipe(null, new NutriScreen.RecipePick() { public void picked(Recipe r) { a.freezePortions(r); } });
            }
        }));
        final List<FrozenPortion> fz = a.prefs.freezer();
        LinearLayout zc = listCard(col);
        for (final FrozenPortion f : fz) {
            final Recipe r = Data.BY_ID.get(f.rid);
            if (r == null || f.portions <= 0) continue;
            LinearLayout row = a.item(zc, null);
            int months = (int) ((now - f.added) / (30L * Kitchen.DAY));
            row.addView(a.texts(Data.name(r), true, trf("frozen %s", df.format(new Date(f.added))) + (months >= 3 ? " · " + tr("best eaten soon") : ""), months >= 3 ? P.warn : P.sub), a.weight());
            row.addView(a.stepper(f.portions, 0, 40, "", "", new MainActivity.Stepper() {
                public void set(int v) {
                    a.snap();
                    f.portions = v;
                    if (v == 0) fz.remove(f);
                    a.prefs.saveFreezer(fz);
                    a.show(true);
                    if (v == 0) a.showUndo(tr("Removed")); else a.dropUndoAction();
                }
            }));
        }
        if (zc.getChildCount() == 0) {
            TextView e = a.t(tr("Extra portions you freeze appear here; plans can use them on busy days."), 13, P.sub, false);
            e.setPadding(0, a.dp(10), a.dp(10), a.dp(10));
            zc.addView(e);
        }

        // ---- what happened: waste, cooking, prices
        List<String> wi = new ArrayList<String>();
        List<double[]> wr = a.prefs.waste(now - 30L * 86400000L, wi);
        if (!wr.isEmpty()) {
            LinearLayout b = a.fold(col, "waste", tr("Thrown away"), trf("Thrown away in the last 30 days: %d items, about %s", wr.size(), Data.eur(Kitchen.wasteValue(wr, wi))));
            if (b != null) {
                List<String> names = new ArrayList<String>();
                for (String id : Kitchen.oftenWasted(wi, 2)) { Ing og = Data.ING.get(id); if (og != null && names.size() < 4) names.add(Data.name(og)); }
                if (!names.isEmpty()) b.addView(a.t(trf("Most often: %s", MainActivity.join(names, ", ")), 13, P.sub, false));
                LinearLayout l = a.box();
                for (String id : new LinkedHashSet<String>(wi)) {
                    Ing g = Data.ING.get(id);
                    if (g == null || l.getChildCount() > 24) continue;
                    int k = 0;
                    for (String o : wi) if (o.equals(id)) k++;
                    LinearLayout r = a.item(l, null);
                    r.addView(a.t(Data.name(g), 15, P.text, false), a.weight());
                    if (k > 1) r.addView(a.t("×" + k, 13, P.sub, false));
                }
                b.addView(l);
            }
        }
        final List<Cooked> hist = a.prefs.history();
        Cooked newest = null;
        for (Cooked c : hist) if (Data.BY_ID.containsKey(c.rid) && (newest == null || c.time > newest.time)) newest = c;
        if (newest != null) {
            LinearLayout b = a.fold(col, "history", tr("Recently cooked"), Data.name(Data.BY_ID.get(newest.rid)) + " · " + df.format(new Date(newest.time)));
            if (b != null) for (int i = hist.size() - 1, n = 0; i >= 0 && n < 25; i--) {
                final Cooked c = hist.get(i);
                final Recipe r = Data.BY_ID.get(c.rid);
                if (r == null) continue;
                n++;
                LinearLayout row = a.item(b, new View.OnClickListener() {
                    public void onClick(View v) {
                        rate(Data.name(r), new MainActivity.Stepper() {
                            public void set(int st) { c.stars = st; a.prefs.saveHistory(hist); a.prefs.applyKitchen(a.S); a.show(true); }
                        });
                    }
                });
                row.addView(a.texts(Data.name(r), false, df.format(new Date(c.time)), P.sub), a.weight());
                row.addView(a.t(c.stars > 0 ? stars(c.stars) : tr("rate"), 14, P.gold, false));
            }
        }
        final Map<String, Double> own = a.prefs.ownPrices();
        if (!own.isEmpty()) {
            LinearLayout b = a.fold(col, "prices", trf("My prices (%d)", own.size()), tr("Prices you typed replace Basil's estimates."));
            if (b != null) for (final String key : new ArrayList<String>(own.keySet())) {
                String[] k = key.split(":", 2);
                Store st = Data.store(k[0]);
                Ing g = k.length > 1 ? Data.ING.get(k[1]) : null;
                if (st == null || g == null) continue;
                final double was = own.get(key);
                LinearLayout row = a.item(b, null);
                row.addView(a.texts(Data.name(g), false, st.name, P.sub), a.weight());
                row.addView(a.t(Data.eur(was) + " / " + Data.qty(g.pack, g.unit), 14, P.primary, true));
                row.addView(a.iconBtn(R.drawable.ic_close, tr("Remove"), P.sub, new View.OnClickListener() {
                    public void onClick(View v) {
                        own.remove(key); a.prefs.saveOwnPrices(own); a.prefs.applyKitchen(a.S); a.show(true);
                        a.showUndoAction(tr("Removed"), new Runnable() {
                            public void run() { Map<String, Double> m = a.prefs.ownPrices(); m.put(key, was); a.prefs.saveOwnPrices(m); a.prefs.applyKitchen(a.S); }
                        });
                    }
                }));
            }
        }
    }

    private LinearLayout listCard(LinearLayout col) {
        LinearLayout c = a.card(col);
        c.setPadding(a.dp(14), a.dp(2), a.dp(6), a.dp(2));
        return c;
    }

    void kitchenMenu() {
        List<Ui.Act> l = new ArrayList<Ui.Act>();
        Ui.Act pf = new Ui.Act(R.drawable.ic_leaf, tr("Plan meals around what's at home"), null, new Runnable() { public void run() { a.S.planFromFridge = !a.S.planFromFridge; a.save(); } });
        pf.on = a.S.planFromFridge;
        l.add(pf);
        l.add(new Ui.Act(R.drawable.ic_cal, tr("Repeat a past week"), null, new Runnable() { public void run() { pastWeeks(); } }));
        if (!a.prefs.fridge().isEmpty()) {
            Ui.Act c = new Ui.Act(R.drawable.ic_trash, tr("Clear the fridge list?"), tr("Basil will stop counting these items as at home."), new Runnable() {
                public void run() { a.snap(); a.prefs.saveFridge(new HashMap<String, FridgeItem>()); a.prefs.applyKitchen(a.S); a.show(true); a.showUndo(tr("Removed")); }
            });
            c.danger = true;
            l.add(c);
        }
        a.menu(tr("Kitchen"), null, l);
    }

    void addFood() {
        pickIngredient(tr("Add to fridge & cupboard"), new IngPick() {
            public void picked(final Ing g) {
                askQty(Data.name(g), g, 0, false, new Qty() {
                    public void set(double nq) {
                        if (nq <= 0) return;
                        Map<String, FridgeItem> fridge = a.prefs.fridge();
                        FridgeItem ex = fridge.get(g.id);
                        if (ex != null) { ex.qty += nq; ex.added = Math.min(ex.added, System.currentTimeMillis()); }
                        else fridge.put(g.id, new FridgeItem(g.id, nq, System.currentTimeMillis()));
                        a.dropUndoAction(); a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true);
                    }
                });
            }
        });
    }

    private void foodRow(LinearLayout card, final FridgeItem f, long now) {
        final Pal P = a.P;
        final Ing g = Data.ING.get(f.id);
        int left = Kitchen.daysLeft(f, now);
        LinearLayout r = a.item(card, new View.OnClickListener() { public void onClick(View v) { editFood(f, g); } });
        String when = left < 0 ? tr("past its use-by") : left == 0 ? tr("use today") : Tr.pl("days_left", left, "%d day left", "%d days left");
        r.addView(a.texts(Data.name(g), true, when + (a.S.useUp.contains(f.id) ? " · " + tr("Use first") : ""), left <= 1 ? P.warn : P.sub), a.weight());
        r.addView(a.t(Kitchen.coarse(g) ? levelName(Kitchen.level(f, g)) : Data.qty(f.qty, g.unit), 15, P.text, true));
        r.addView(a.space(6));
        r.addView(a.icon(R.drawable.ic_next, P.sub, 16));
        r.addView(a.space(6));
    }

    /** One sheet for everything about a food: how much, use-by, use first, eaten up or thrown away. */
    void editFood(final FridgeItem f0, final Ing g) {
        final Pal P = a.P;
        final Map<String, FridgeItem> fridge = a.prefs.fridge();
        final FridgeItem f = fridge.get(f0.id);
        if (f == null) { a.show(true); return; }
        final boolean coarse = Kitchen.coarse(g);
        final int level0 = Math.max(1, Kitchen.level(f, g));
        final int[] level = {level0};
        final long[] until = {f.expires};
        LinearLayout b = a.box();
        final EditText q = a.numField(f.qty, g.unit.equals("pc") ? tr("pieces") : g.unit);
        if (coarse) {
            FlowLayout lf = new FlowLayout(a, a.dp(8));
            final TextView[] cs = new TextView[3];
            for (int i = 0; i < 3; i++) {
                final int k = 3 - i, at = i;
                cs[i] = a.chip(levelName(k), k == level[0]);
                cs[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { level[0] = k; for (int j = 0; j < 3; j++) a.setChip(cs[j], j == at); } });
                lf.addView(cs[i]);
            }
            b.addView(lf, a.topMargin(6));
        } else {
            LinearLayout r = a.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(a.t(tr("Amount") + " (" + (g.unit.equals("pc") ? tr("pieces") : g.unit) + ")", 15, P.text, false), a.weight());
            r.addView(q, new LinearLayout.LayoutParams(a.fdp(96), -2));
            b.addView(r);
        }
        final SimpleDateFormat df = new SimpleDateFormat("EEE d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        LinearLayout ur = a.row();
        ur.setGravity(Gravity.CENTER_VERTICAL);
        ur.addView(a.t(tr("Use by"), 15, P.text, false), a.weight());
        final TextView ub = a.smallButton((f.expires > 0 ? "" : "≈ ") + df.format(new Date(Kitchen.useBy(f))), null);
        ub.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final Calendar c = Calendar.getInstance();
                c.setTimeInMillis(until[0] > 0 ? until[0] : Kitchen.useBy(f));
                new android.app.DatePickerDialog(a, new android.app.DatePickerDialog.OnDateSetListener() {
                    public void onDateSet(android.widget.DatePicker p, int y, int m, int d) {
                        c.set(y, m, d, 12, 0, 0);
                        until[0] = c.getTimeInMillis();
                        ub.setText(df.format(c.getTime()));
                    }
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
            }
        });
        ur.addView(ub);
        b.addView(ur, a.topMargin(10));
        final android.widget.CheckBox use = new android.widget.CheckBox(a);
        use.setText(tr("Use this up first in plans"));
        use.setTextColor(P.text);
        use.setTextSize(15);
        use.setChecked(a.S.useUp.contains(f.id));
        b.addView(use, a.topMargin(6));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        FlowLayout fl = new FlowLayout(a, a.dp(8));
        fl.addView(a.ib(R.drawable.ic_check, tr("Finished"), Ui.SMALL, new View.OnClickListener() {
            public void onClick(View v) { d[0].dismiss(); a.snap(); fridge.remove(f.id); a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true); a.showUndo(tr("Removed")); }
        }));
        fl.addView(a.ib(R.drawable.ic_trash, tr("Threw it away"), Ui.SMALL_WARN, new View.OnClickListener() {
            public void onClick(View v) { d[0].dismiss(); thrownAway(fridge, f, g); }
        }));
        b.addView(fl, a.topMargin(8));
        d[0] = a.sheet(Data.name(g), b, tr("Save"), new Runnable() {
            public void run() {
                a.snap();
                boolean gone = false;
                if (coarse) { if (level[0] != level0) f.qty = Math.max(Kitchen.qtyForLevel(level[0], g), g.unit.equals("pc") ? 0.25 : 1); }
                else { double v = MainActivity.parseNum(q, f.qty); if (v <= 0) { fridge.remove(f.id); gone = true; } else f.qty = v; }
                f.expires = until[0];
                if (use.isChecked() && !gone) a.S.useUp.add(f.id); else a.S.useUp.remove(f.id);
                a.save();
                a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true);
                if (gone) a.showUndo(tr("Removed"));
            }
        });
    }

    /** Weeks you've planned before: tap one to have it again. */
    void pastWeeks() {
        SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        List<Ui.Act> l = new ArrayList<Ui.Act>();
        for (String pj : a.prefs.pastPlans()) {
            final Plan p = Prefs.planFrom(pj);
            if (p == null) continue;
            List<String> names = new ArrayList<String>();
            for (List<Slot> d : p.days) for (Slot sl : d)
                if (Settings.isMain(sl.meal) && sl.rid != null && Data.BY_ID.containsKey(sl.rid) && names.size() < 3 && !sl.leftover && !sl.batch)
                    names.add(Data.name(Data.BY_ID.get(sl.rid)));
            l.add(new Ui.Act(0, trf("Week of %s", df.format(new Date(p.start))), MainActivity.join(names, ", ") + "…", new Runnable() { public void run() { repeatWeek(p); } }));
        }
        if (l.isEmpty()) { a.toast(tr("No past weeks yet")); return; }
        a.menu(tr("Repeat a past week"), null, l);
    }

    static String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) sb.append(i <= n ? "★" : "☆");
        return sb.toString();
    }

    void rate(String title, final MainActivity.Stepper cb) {
        String[] opts = {"★★★★★  " + tr("Loved it"), "★★★★☆  " + tr("Very good"), "★★★☆☆  " + tr("Fine"), "★★☆☆☆  " + tr("Not great"), "★☆☆☆☆  " + tr("Never again")};
        a.dialog().setTitle(title).setItems(opts, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { cb.set(5 - w); }
        }).setNegativeButton(tr("Skip"), null).show();
    }

    /** Log a meal as cooked (dated on its plan day) and offer a rating. */
    void markCooked(final Recipe r, long when) {
        final List<Cooked> hist = a.prefs.history();
        final Cooked c = new Cooked(r.id, Math.min(when, System.currentTimeMillis()), 0);
        hist.add(c);
        a.prefs.saveHistory(hist);
        a.prefs.applyKitchen(a.S);
        a.show(true);
        rate(trf("How was %s?", Data.name(r)), new MainActivity.Stepper() {
            public void set(int st) { c.stars = st; a.prefs.saveHistory(hist); a.prefs.applyKitchen(a.S); a.show(true); }
        });
    }

    void repeatWeek(final Plan past) {
        SimpleDateFormat df = new SimpleDateFormat("EEE d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        long nowMon = Planner.mondayOf(System.currentTimeMillis());
        final long thisMon = nowMon, nextMon = nowMon + 7L * 86400000L;
        List<Ui.Act> l = new ArrayList<Ui.Act>();
        for (int i = 0; i < 2; i++) {
            final long start = i == 0 ? thisMon : nextMon;
            l.add(new Ui.Act(0, i == 0 ? trf("This week (from %s)", df.format(new Date(start))) : trf("Next week (from %s)", df.format(new Date(start))), null, new Runnable() {
                public void run() {
                    a.beginNewPlan(start);
                    a.plan = Kitchen.repeat(a.S, past, start, a.rnd);
                    a.finishNewPlan(tr("Week repeated"));
                }
            }));
        }
        a.menu(tr("Repeat this week?"), null, l);
    }

    String levelName(int l) { return l >= 3 ? tr("Full") : l == 2 ? tr("Half") : l == 1 ? tr("Low") : tr("Out"); }

    /**
     * The 30-second weekly check: every item with Keep / Half / Gone, so the list matches the kitchen again without
     * editing items one by one. after runs when done or skipped (e.g. go on to plan the week).
     */
    void kitchenAudit(final Runnable after) {
        final Pal P = a.P;
        final Map<String, FridgeItem> fridge = a.prefs.fridge();
        final Map<String, Integer> choice = new HashMap<String, Integer>();
        LinearLayout b = new LinearLayout(a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.addView(a.t(tr("Is it still there? Anything you don't touch stays as it is."), 13, P.sub, false));
        List<FridgeItem> items = new ArrayList<FridgeItem>(fridge.values());
        Collections.sort(items, new Comparator<FridgeItem>() {
            public int compare(FridgeItem x, FridgeItem y) { return Long.compare(Kitchen.useBy(x), Kitchen.useBy(y)); }
        });
        for (final FridgeItem f : items) {
            final Ing g = Data.ING.get(f.id);
            if (g == null) continue;
            LinearLayout r = a.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, a.dp(6), 0, a.dp(6));
            LinearLayout nm = new LinearLayout(a);
            nm.setOrientation(LinearLayout.VERTICAL);
            nm.addView(a.t(Data.name(g), 15, P.text, false));
            nm.addView(a.t(Kitchen.coarse(g) ? levelName(Kitchen.level(f, g)) : Data.qty(f.qty, g.unit), 12, P.sub, false));
            r.addView(nm, a.weight());
            final String[] labels = {tr("Keep"), tr("Half"), tr("Gone")};
            final TextView[] cs = new TextView[3];
            for (int i = 0; i < 3; i++) {
                final int k = i;
                cs[i] = a.chip(labels[i], i == 0);
                cs[i].setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { choice.put(f.id, k); for (int j = 0; j < 3; j++) a.setChip(cs[j], j == k); }
                });
                r.addView(cs[i]);
                if (i < 2) r.addView(a.space(4));
            }
            b.addView(r);
        }
        final boolean[] done = {false};
        android.app.Dialog d = a.sheet(tr("Quick kitchen check"), b, tr("Done"), new Runnable() {
            public void run() {
                done[0] = true;
                int changed = 0;
                for (Map.Entry<String, Integer> e : choice.entrySet()) if (e.getValue() != Kitchen.KEEP) { Kitchen.audit(fridge, e.getKey(), e.getValue()); changed++; }
                a.dropUndoAction(); a.prefs.saveFridge(fridge);
                a.prefs.putMetaLong("auditAt", System.currentTimeMillis());
                a.prefs.applyKitchen(a.S);
                a.toast(changed == 0 ? tr("Kitchen checked") : trf("%d items updated", changed));
                if (after != null) after.run(); else a.show(true);
            }
        });
        // skipped (Cancel, back or tap outside): still go on
        if (after != null) d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface di) { if (!done[0]) after.run(); }
        });
    }

    /* ======================= PICKERS ======================= */

    void pickIngredient(String title, final IngPick cb) {
        final List<Ing> all = new ArrayList<Ing>();
        for (Ing g : Data.ING.values()) if (!g.id.startsWith("rm_")) all.add(g);
        Collections.sort(all, new Comparator<Ing>() {
            public int compare(Ing x, Ing y) { return Data.name(x).compareToIgnoreCase(Data.name(y)); }
        });
        final List<Ing> shown = new ArrayList<Ing>(all);
        final List<String> names = new ArrayList<String>();
        for (Ing g : shown) names.add(Data.name(g));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(16), a.dp(8), a.dp(16), 0);
        final EditText search = a.field("", tr("Search ingredients"), InputType.TYPE_CLASS_TEXT);
        box.addView(search);
        ListView lv = new ListView(a);
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, names);
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, a.dp(360)));
        final AlertDialog dlg = a.dialog().setTitle(title).setView(box).setNegativeButton(tr("Cancel"), null).create();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) { }
            public void afterTextChanged(Editable e) {
                String q = Importer.norm(e.toString().trim());
                shown.clear(); names.clear();
                for (Ing g : all)
                    if (q.isEmpty() || Importer.norm(g.name).contains(q) || Importer.norm(g.nameIt).contains(q)) { shown.add(g); names.add(Data.name(g)); }
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) { dlg.dismiss(); cb.picked(shown.get(pos)); }
        });
        dlg.show();
    }

    void askQty(String title, Ing g, double current, boolean allowZero, final Qty cb) {
        final EditText e = a.field(current > 0 ? Data.trim(current) : "", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        String unit = g.unit.equals("pc") ? tr("pieces") : g.unit;
        e.setHint(unit);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e);
        AlertDialog.Builder b = a.dialog().setTitle(title + " (" + unit + ")").setView(box)
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try { cb.set(Double.parseDouble(e.getText().toString().replace(',', '.'))); }
                        catch (Exception ex) { a.toast(tr("Enter a number")); }
                    }
                })
                .setNegativeButton(tr("Cancel"), null);
        if (allowZero) b.setNeutralButton(tr("Remove"), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { cb.set(0); }
        });
        b.show();
    }

    /** The ⋯ menu (or long press) of a shopping-list line. */
    void lineMenu(final Line l) {
        final Store st = a.S.stores.isEmpty() ? null : Shopping.storeFor(a.S, l, a.activeStore());
        List<Ui.Act> o = new ArrayList<Ui.Act>();
        if (st != null) o.add(new Ui.Act(R.drawable.ic_receipt, trf("Set my price at %s", st.name), null, new Runnable() { public void run() { askPrice(l, st); } }));
        o.add(new Ui.Act(R.drawable.ic_home, tr("I always have this (pantry)"), null, new Runnable() {
            public void run() {
                a.S.pantry.add(l.ing.id); a.save(); a.show(true);
                a.showUndoAction(tr("Added to your staples"), new Runnable() { public void run() { a.S.pantry.remove(l.ing.id); a.save(); } });
            }
        }));
        o.add(new Ui.Act(R.drawable.ic_kitchen, tr("I have some at home (fridge)"), null, new Runnable() {
            public void run() {
                askQty(Data.name(l.ing), l.ing, 0, false, new Qty() {
                    public void set(double q) {
                        if (q <= 0) return;
                        a.snap();
                        Map<String, FridgeItem> f = a.prefs.fridge();
                        FridgeItem ex = f.get(l.ing.id);
                        if (ex != null) ex.qty += q; else f.put(l.ing.id, new FridgeItem(l.ing.id, q, System.currentTimeMillis()));
                        a.prefs.saveFridge(f); a.prefs.applyKitchen(a.S); a.show(true);
                        a.showUndo(tr("Added to the kitchen"));
                    }
                });
            }
        }));
        o.add(new Ui.Act(R.drawable.ic_leaf, tr("Use what I have first"), null, new Runnable() {
            public void run() {
                a.S.useUp.add(l.ing.id); a.save(); a.show(true);
                a.showUndoAction(tr("Off the list: plans use what you have first"), new Runnable() { public void run() { a.S.useUp.remove(l.ing.id); a.save(); } });
            }
        }));
        a.menu(Data.name(l.ing), Shopping.packText(l) + (l.usedIn.isEmpty() ? "" : "\n" + tr("Used in") + ": " + MainActivity.join(l.usedIn, ", ")), o);
    }

    /** Your own price for one pack at a shop (tap a price on the list, or from the long-press menu). */
    void askPrice(final Line l, final Store st) {
        {
            {
                {
                    // one-tap entry: the keyboard opens on the number
                    final EditText e = a.field("", "€", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    Double cur = a.S.ownPrices.get(st.id + ":" + l.ing.id);
                    if (cur != null) e.setText(String.format(Locale.ROOT, "%.2f", cur));
                    FrameLayout box = new FrameLayout(a);
                    box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
                    box.addView(e);
                    a.dialog().setTitle(trf("Price per %s at %s", Data.qty(l.ing.pack, l.ing.unit), st.name)).setView(box)
                            .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dd, int ww) {
                                    try {
                                        double v = Double.parseDouble(e.getText().toString().replace(',', '.').replace("€", "").trim());
                                        Map<String, Double> own = a.prefs.ownPrices();
                                        own.put(st.id + ":" + l.ing.id, v);
                                        a.prefs.saveOwnPrices(own); a.prefs.applyKitchen(a.S); a.show(true);
                                    } catch (Exception ex) { a.toast(tr("Enter a number")); }
                                }
                            }).setNegativeButton(tr("Cancel"), null).show();
                }
            }
        }
    }

    /* ======================= IMPORT FROM LINK ======================= */

    void askImportUrl(String prefill) {
        String clip = prefill;
        if (clip == null) {
            try {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                CharSequence t = cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).getText() : null;
                if (t != null && t.toString().trim().startsWith("http")) clip = t.toString().trim();
            } catch (Exception ignored) { }
        }
        final EditText e = a.field(clip == null ? "" : clip, "https://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e);
        a.dialog().setTitle(tr("Import a recipe from a link"))
                .setMessage(tr("Works with most recipe sites (GialloZafferano, BBC Good Food, NYT Cooking and many blogs). Tip: share a page from your browser straight to Basil."))
                .setView(box)
                .setPositiveButton(tr("Import"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { importUrl(e.getText().toString().trim()); }
                })
                .setNeutralButton(tr("Paste text"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { askImportText(); }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    /** For sites that block apps, or a recipe from a message: paste its text or the page source. */
    void askImportText() {
        String clip = "";
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            CharSequence t = cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).getText() : null;
            if (t != null && !t.toString().trim().startsWith("http")) clip = t.toString();
        } catch (Exception ignored) { }
        final EditText e = a.field(clip, tr("Title, then ingredients one per line, then the steps"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMinLines(6);
        e.setMaxLines(12);
        e.setGravity(android.view.Gravity.TOP);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e);
        a.dialog().setTitle(tr("Paste a recipe"))
                .setMessage(tr("Paste the recipe text, or a page's source. Basil matches the ingredients and you check the rest."))
                .setView(box)
                .setPositiveButton(tr("Import"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Importer.Parsed p = Importer.parseText(e.getText().toString());
                        if (p == null) { a.toast(tr("No recipe found in that text")); return; }
                        if (p.name == null || p.name.trim().isEmpty()) p.name = tr("Imported recipe");
                        openImported(p);
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    static String firstUrl(String text) {
        if (text == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(text);
        return m.find() ? m.group() : null;
    }

    void importUrl(final String url) {
        if (url == null || !url.startsWith("http")) { a.toast(tr("That doesn't look like a link")); return; }
        a.toast(tr("Reading the recipe…"));
        new Thread(new Runnable() {
            public void run() {
                String err = null; Importer.Parsed p = null;
                try {
                    String html = http(url, null);
                    p = Importer.parse(html, url);
                    if (p == null) err = tr("No recipe data found on that page. Some sites don't publish it — you can still add it with “New recipe”.");
                } catch (Exception ex) { err = tr("Couldn't open the page") + " (" + ex.getClass().getSimpleName() + ")"; }
                final String fe = err; final Importer.Parsed fp = p;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (fe != null) { a.dialog().setTitle(tr("Import failed")).setMessage(fe).setPositiveButton("OK", null).show(); return; }
                        openImported(fp);
                    }
                });
            }
        }).start();
    }

    void openImported(Importer.Parsed p) {
        MainActivity.Draft d = new MainActivity.Draft();
        d.name = p.name;
        d.servings = p.servings;
        d.time = Math.min(300, Math.max(5, Math.round(p.minutes / 5f) * 5));
        d.meals = "LD";
        d.source = p.host;
        StringBuilder steps = new StringBuilder();
        for (String s : p.steps) { if (steps.length() > 0) steps.append('\n'); steps.append(s); }
        d.steps = steps.toString();
        Map<String, Item> merged = new LinkedHashMap<String, Item>();
        for (String line : p.ingredients) {
            Importer.Match m = Importer.match(line);
            if (m.id == null) { d.unmatched.add(line); continue; }
            if (m.guessed) d.guessed.add(line);
            Item ex = merged.get(m.id);
            if (ex != null) ex.qty += m.qty; else merged.put(m.id, new Item(m.id, m.qty));
        }
        d.items.addAll(merged.values());
        a.draft = d;
        a.tab = 2;
        a.detail = null;
        a.show(false);
    }

    static String http(String url, String postBody) throws Exception { return http(url, postBody, null); }

    static String http(String url, String postBody, String userAgent) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", userAgent != null ? userAgent : "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Mobile Safari/537.36 Basil/" + BuildInfo.VERSION);
        c.setRequestProperty("Accept-Language", "it-IT,it;q=0.9,en;q=0.8");
        if (postBody != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.getOutputStream().write(postBody.getBytes("UTF-8"));
        }
        int code = c.getResponseCode();
        if (code >= 400) throw new java.io.IOException("HTTP " + code);
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) > 0 && sb.length() < 3_000_000) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    /* ======================= NEAREST & CHEAPEST SHOP ======================= */

    static final int REQ_LOCATION = 51;

    void shopFinderCard(final LinearLayout col, final List<Line> lines) {
        final Pal P = a.P;
        final LinearLayout c = a.box();
        col.addView(c, a.topMargin(16));
        c.addView(a.t(tr("Best shop near you"), 15, P.text, true));
        String cached = a.prefs.cachedShops();
        if (cached != null && System.currentTimeMillis() - a.prefs.cachedShopsTime() < 3 * Kitchen.DAY) {
            double[] loc = a.prefs.cachedShopsLoc();
            showBranches(c, Shops.rank(Shops.parse(cached, loc[0], loc[1]), a.S, lines));
            c.addView(a.smallButton(tr("Search again here"), new View.OnClickListener() {
                public void onClick(View v) { locate(); }
            }), a.wrapTop(8));
        } else {
            c.addView(a.t(tr("Uses your location and OpenStreetMap to compare nearby branches of the chains Basil knows, weighing distance against this list's estimated cost."), 12, P.sub, false), a.topMargin(2));
            c.addView(a.smallButton(tr("Find shops near me"), new View.OnClickListener() {
                public void onClick(View v) { locate(); }
            }), a.wrapTop(8));
        }
    }

    void showBranches(LinearLayout c, List<Shops.Branch> br) {
        final Pal P = a.P;
        if (br.isEmpty()) { c.addView(a.t(tr("No known supermarket chains found within 5 km."), 13, P.sub, false), a.topMargin(4)); return; }
        Shops.Branch nearest = br.get(0), cheapest = br.get(0);
        for (Shops.Branch b : br) { if (b.km < nearest.km) nearest = b; if (b.total < cheapest.total) cheapest = b; }
        Shops.Branch best = br.get(0);
        int shown = 0;
        for (final Shops.Branch b : br) {
            if (shown++ >= 6) break;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, a.dp(6), 0, a.dp(6));
            List<String> tags = new ArrayList<String>();
            if (b == best) tags.add(tr("best value"));
            if (b == nearest) tags.add(tr("nearest"));
            if (b == cheapest) tags.add(tr("cheapest"));
            row.addView(a.t(b.store.name + "  ·  " + String.format(Locale.ROOT, "%.1f km", b.km) + "  ·  ≈" + Data.eur(b.total), 15, P.text, b == best));
            String sub = (b.address.isEmpty() ? b.name : b.address) + (tags.isEmpty() ? "" : "  ·  " + MainActivity.join(tags, " · "));
            row.addView(a.t(sub, 12, b == best ? P.primary : P.sub, false));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    a.S.activeStore = b.store.id; a.prefs.applyKitchen(a.S);
                    if (!a.S.stores.contains(b.store.id)) a.S.stores.add(b.store.id);
                    a.save();
                    a.open("geo:" + b.lat + "," + b.lon + "?q=" + b.lat + "," + b.lon + "(" + Uri.encode(b.store.name) + ")");
                }
            });
            c.addView(row);
        }
        c.addView(a.t(tr("“Best value” adds about €1 per km to the estimated total. Tap a shop to select it and open directions."), 11, P.sub, false), a.topMargin(4));
    }

    void locate() {
        if (a.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        final LocationManager lm = (LocationManager) a.getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        try {
            for (String prov : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(prov);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) { }
        if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60 * 1000L) { fetchShops(best.getLatitude(), best.getLongitude()); return; }
        a.toast(tr("Finding your location…"));
        try {
            final String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            final Location fallback = best;
            final boolean[] done = {false};
            lm.requestSingleUpdate(prov, new LocationListener() {
                public void onLocationChanged(Location l) { if (!done[0]) { done[0] = true; fetchShops(l.getLatitude(), l.getLongitude()); } }
                public void onStatusChanged(String p, int s, Bundle b) { }
                public void onProviderEnabled(String p) { }
                public void onProviderDisabled(String p) { }
            }, a.getMainLooper());
            new android.os.Handler(a.getMainLooper()).postDelayed(new Runnable() {
                public void run() {
                    if (done[0]) return;
                    done[0] = true;
                    if (fallback != null) fetchShops(fallback.getLatitude(), fallback.getLongitude());
                    else a.toast(tr("Couldn't get your location. Is location turned on?"));
                }
            }, 20000);
        } catch (Exception e) {
            if (best != null) fetchShops(best.getLatitude(), best.getLongitude());
            else a.toast(tr("Couldn't get your location. Is location turned on?"));
        }
    }

    void fetchShops(final double lat, final double lon) {
        a.toast(tr("Looking for supermarkets nearby…"));
        new Thread(new Runnable() {
            public void run() {
                String json = null;
                try {
                    json = http("https://overpass-api.de/api/interpreter", "data=" + URLEncoder.encode(Shops.query(lat, lon, 3000), "UTF-8"));
                    if (Shops.parse(json, lat, lon).isEmpty())
                        json = http("https://overpass-api.de/api/interpreter", "data=" + URLEncoder.encode(Shops.query(lat, lon, 5000), "UTF-8"));
                } catch (Exception ignored) { }
                final String fj = json;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (fj == null) { a.toast(tr("Couldn't reach OpenStreetMap. Try again later.")); return; }
                        a.prefs.cacheShops(fj, lat, lon);
                        a.show(true);
                    }
                });
            }
        }).start();
    }

    /* ======================= BARCODES (Open Food Facts) ======================= */

    static final int REQ_SCAN = 72;
    int scanPurpose; // 0 nutrition log, 1 kitchen, 2 shopping list

    void startScan(int purpose) {
        scanPurpose = purpose;
        a.startActivityForResult(new Intent(a, ScanActivity.class), REQ_SCAN);
    }

    interface ProductCb { void got(Food.Product p); }

    /** Cache first (works offline), then Open Food Facts; caches what it finds. */
    void lookup(final String code, final ProductCb cb) {
        final Db db = Db.get(a);
        String cached = db.product(code);
        if (cached != null) { cb.got(Food.Product.fromCache(cached, db.productIng(code))); return; }
        a.toast(tr("Looking up the product…"));
        new Thread(new Runnable() {
            public void run() {
                Food.Product p = null;
                String err = null;
                try {
                    String json = http(Food.url(code), null, Food.UA);
                    p = Food.parse(json, code, Data.it);
                    if (p != null) db.saveProduct(code, p.name, p.brand, p.toJson(), p.ing);
                } catch (java.io.FileNotFoundException nf) {
                    p = null; // 404: unknown product
                } catch (Exception ex) { err = ex.getClass().getSimpleName(); }
                final Food.Product fp = p; final String fe = err;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (fe != null) { a.toast(tr("Can't reach Open Food Facts right now. Products you've scanned before still work offline.")); cb.got(null); return; }
                        if (fp == null) a.toast(tr("This product isn't on Open Food Facts yet."));
                        cb.got(fp);
                    }
                });
            }
        }).start();
    }

    void handleScan(final String code) {
        lookup(code, new ProductCb() {
            public void got(Food.Product p) {
                if (scanPurpose == 0) logProduct(code, p);
                else if (scanPurpose == 1) confirmIngredient(code, p, new IngPick() { public void picked(Ing g) { kitchenFromScan(g); } });
                else confirmIngredient(code, p, new IngPick() { public void picked(Ing g) { tickFromScan(g); } });
            }
        });
    }

    /** Nutrition: amount eaten → meal → log, using the product's label values. */
    void logProduct(final String code, final Food.Product p) {
        if (p == null || !p.hasNutrition) {
            a.toast(tr("No nutrition values for this product. Use a quick entry instead."));
            a.nu.quickEntry(a.prefs.foodLog(), Nutrition.dayKey(a.nu.day));
            return;
        }
        final EditText e = a.numField(p.servingG > 0 ? p.servingG : 100, "g");
        e.setGravity(Gravity.START);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e);
        a.dialog().setTitle(p.label())
                .setMessage(trf("%d kcal per 100 g · how much did you have (g or ml)?", Math.round(p.per100.kcal)))
                .setView(box)
                .setPositiveButton(tr("Next"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final double g = Ui.parseNum(e, 0);
                        if (g <= 0) { a.toast(tr("Enter a number")); return; }
                        a.nu.chooseMeal(new MainActivity.Stepper() {
                            public void set(int m) {
                                List<Nutrition.Entry> log = a.prefs.foodLog();
                                Nutrition.Entry en = new Nutrition.Entry();
                                en.day = Nutrition.dayKey(a.nu.day); en.meal = String.valueOf(NutriScreen.MEAL_ORDER.charAt(m));
                                en.name = p.label() + " · " + Data.qty(g, "g"); en.ref = "ean:" + code; en.time = System.currentTimeMillis();
                                en.n = p.forGrams(g);
                                a.nu.add(log, en);
                                a.prefs.saveFoodLog(log);
                                a.show(true);
                            }
                        });
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    /** Kitchen / shopping: which Basil ingredient is this product? Remembered for next time. */
    void confirmIngredient(final String code, final Food.Product p, final IngPick cb) {
        final Ing guess = p == null || p.ing == null ? null : Data.ING.get(p.ing);
        final IngPick remember = new IngPick() {
            public void picked(Ing g) {
                Db db = Db.get(a);
                if (db.product(code) == null) {
                    Food.Product q = p != null ? p : new Food.Product();
                    if (q.code == null) { q.code = code; q.name = code; }
                    db.saveProduct(code, q.name, q.brand, q.toJson(), g.id);
                } else db.setProductIng(code, g.id);
                cb.picked(g);
            }
        };
        if (guess == null) { pickIngredient(p == null ? trf("Which ingredient is %s?", code) : trf("Which ingredient is %s?", p.label()), remember); return; }
        a.dialog().setTitle(p.label())
                .setMessage(trf("Is this %s?", Data.name(guess).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK)))
                .setPositiveButton(tr("Yes"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { remember.picked(guess); } })
                .setNeutralButton(tr("Choose another"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { pickIngredient(trf("Which ingredient is %s?", p.label()), remember); }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    void kitchenFromScan(final Ing g) {
        askQty(Data.name(g), g, g.pack, false, new Qty() {
            public void set(double q) {
                if (q <= 0) return;
                Map<String, FridgeItem> f = a.prefs.fridge();
                FridgeItem ex = f.get(g.id);
                if (ex != null) { ex.qty += q; ex.added = System.currentTimeMillis(); }
                else f.put(g.id, new FridgeItem(g.id, q, System.currentTimeMillis()));
                a.dropUndoAction(); a.prefs.saveFridge(f); a.prefs.applyKitchen(a.S); a.show(true);
                a.toast(trf("Added to the Kitchen: %s", Data.name(g)));
            }
        });
    }

    void tickFromScan(Ing g) {
        boolean onList = false;
        for (Line l : Shopping.build(a.S, a.plan)) if (l.ing.id.equals(g.id) && !l.covered) onList = true;
        if (!onList) { a.toast(trf("%s isn't on this week's list", Data.name(g))); return; }
        Set<String> ck = a.prefs.checked();
        ck.add(g.id);
        a.prefs.saveChecked(ck);
        a.show(true);
        a.toast(trf("Ticked: %s", Data.name(g)));
    }
}
