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
        a.dialog().setTitle("🗑 " + trf("Threw away %s", Data.name(g).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK)))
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
        a.header(col, tr("Kitchen"), tr("What's at home, what you've cooked, and past weeks."));
        final long now = System.currentTimeMillis();
        final SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);

        // ---- fridge & cupboard
        a.section(col, "🧊 " + tr("Fridge & cupboard"));
        col.addView(a.t(tr("Leftovers from last week's shopping are added automatically when you plan a new week. Basil plans around them and takes them off the list."), 12, P.sub, false));
        final Map<String, FridgeItem> fridge = a.prefs.fridge();
        Kitchen.prune(fridge, now);
        LinearLayout fc = a.card(col);
        if (fridge.isEmpty()) fc.addView(a.t(tr("Nothing recorded yet."), 14, P.sub, false));
        List<FridgeItem> items = new ArrayList<FridgeItem>(fridge.values());
        Collections.sort(items, new Comparator<FridgeItem>() {
            public int compare(FridgeItem x, FridgeItem y) { return Long.compare(Kitchen.useBy(x), Kitchen.useBy(y)); }
        });
        for (final FridgeItem f : items) {
            final Ing g = Data.ING.get(f.id);
            if (g == null) continue;
            int left = Kitchen.daysLeft(f, now);
            LinearLayout r = a.row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, a.dp(5), 0, a.dp(5));
            final boolean coarse = Kitchen.coarse(g);
            TextView q = a.t(coarse ? levelName(Kitchen.level(f, g)) : Data.qty(f.qty, g.unit), 14, P.primary, true);
            q.setMinWidth(a.dp(70));
            r.addView(q);
            r.addView(a.t(Data.name(g), 15, P.text, false), a.weight());
            String when = left < 0 ? tr("check it") : left == 0 ? tr("use today") : left <= 2 ? trf("%d days left", left) : trf("until %s", df.format(new Date(Kitchen.useBy(f))));
            r.addView(a.t(when, 12, left <= 1 ? P.warn : P.sub, left <= 1));
            if (coarse) r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int l = Kitchen.stepDown(fridge, f, g);
                    a.dropUndoAction(); a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true);
                    a.toast(Data.name(g) + ": " + levelName(l));
                }
            });
            else r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    askQty(Data.name(g), g, f.qty, true, new Qty() {
                        public void set(double nq) {
                            if (nq <= 0) fridge.remove(f.id); else f.qty = nq;
                            a.dropUndoAction(); a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true);
                        }
                    });
                }
            });
            r.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { thrownAway(fridge, f, g); return true; }
            });
            fc.addView(r);
        }
        if (!fridge.isEmpty()) fc.addView(a.t(tr("Long-press something you threw away to note it."), 11, P.sub, false), a.topMargin(6));
        List<String> wi = new ArrayList<String>();
        List<double[]> wr = a.prefs.waste(now - 30L * 86400000L, wi);
        if (!wr.isEmpty()) fc.addView(a.t("🗑 " + trf("Thrown away in the last 30 days: %d items, about %s", wr.size(), Data.eur(Kitchen.wasteValue(wr, wi))), 12, P.warn, false), a.topMargin(4));
        List<String> often = Kitchen.oftenWasted(wi, 2);
        if (!often.isEmpty()) {
            List<String> names = new ArrayList<String>();
            for (String id : often) { Ing og = Data.ING.get(id); if (og != null && names.size() < 4) names.add(Data.name(og)); }
            fc.addView(a.t(trf("Most often: %s", android.text.TextUtils.join(", ", names)), 12, P.sub, false), a.topMargin(2));
        }
        FlowLayout fb = new FlowLayout(a, a.dp(8));
        fb.addView(a.smallButton("＋  " + tr("Add"), new View.OnClickListener() {
            public void onClick(View v) {
                pickIngredient(tr("Add to fridge & cupboard"), new IngPick() {
                    public void picked(final Ing g) {
                        askQty(Data.name(g), g, 0, false, new Qty() {
                            public void set(double nq) {
                                if (nq <= 0) return;
                                FridgeItem ex = fridge.get(g.id);
                                if (ex != null) { ex.qty += nq; ex.added = Math.min(ex.added, System.currentTimeMillis()); }
                                else fridge.put(g.id, new FridgeItem(g.id, nq, System.currentTimeMillis()));
                                a.dropUndoAction(); a.prefs.saveFridge(fridge); a.prefs.applyKitchen(a.S); a.show(true);
                            }
                        });
                    }
                });
            }
        }));
        fb.addView(a.smallButton("📷  " + tr("Scan"), new View.OnClickListener() {
            public void onClick(View v) { startScan(1); }
        }));
        if (!fridge.isEmpty()) fb.addView(a.smallButton("✓  " + tr("Quick check"), new View.OnClickListener() {
            public void onClick(View v) { kitchenAudit(null); }
        }));
        if (!fridge.isEmpty()) fb.addView(a.smallButton(tr("Clear all"), new View.OnClickListener() {
            public void onClick(View v) {
                a.confirm(tr("Clear the fridge list?"), tr("Basil will stop counting these items as at home."), tr("Clear"), new Runnable() {
                    public void run() { a.dropUndoAction(); a.prefs.saveFridge(new HashMap<String, FridgeItem>()); a.prefs.applyKitchen(a.S); a.show(true); }
                });
            }
        }));
        final TextView pf = a.chip(tr("Plan meals around what's at home"), a.S.planFromFridge);
        pf.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { a.S.planFromFridge = !a.S.planFromFridge; a.setChip(pf, a.S.planFromFridge); a.save(); }
        });
        fb.addView(pf);
        col.addView(fb, a.topMargin(8));
        col.addView(a.t(tr("Use-by dates are rough guides for opened food. Always check the pack and trust your nose."), 11, P.sub, false), a.topMargin(4));
        col.addView(a.t(tr("Oils, spices and sauces show Full / Half / Low: tap to step down when one runs low."), 11, P.sub, false), a.topMargin(2));

        // ---- freezer
        a.section(col, "❄️ " + tr("Freezer portions"));
        final List<FrozenPortion> fz = a.prefs.freezer();
        LinearLayout zc = a.card(col);
        if (fz.isEmpty()) zc.addView(a.t(tr("Freeze spare portions from a recipe page (❄️ Freeze portions)."), 14, P.sub, false));
        for (final FrozenPortion f : fz) {
            final Recipe r = Data.BY_ID.get(f.rid);
            if (r == null) continue;
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout tt = new LinearLayout(a);
            tt.setOrientation(LinearLayout.VERTICAL);
            tt.addView(a.t(Data.name(r), 15, P.text, false));
            int months = (int) ((now - f.added) / (30L * Kitchen.DAY));
            tt.addView(a.t(trf("frozen %s", df.format(new Date(f.added))) + (months >= 3 ? " · " + tr("best eaten soon") : ""), 12, months >= 3 ? P.warn : P.sub, false));
            row.addView(tt, a.weight());
            row.addView(a.stepper(f.portions, 0, 40, tr("portion"), tr("portions"), new MainActivity.Stepper() {
                public void set(int v) { f.portions = v; a.prefs.saveFreezer(fz); a.show(true); }
            }));
            zc.addView(row);
        }

        // ---- history (second pane on wide windows)
        col = a.side(col);
        a.section(col, "⭐ " + tr("Cooking history"));
        final List<Cooked> hist = a.prefs.history();
        LinearLayout hc = a.card(col);
        if (hist.isEmpty()) hc.addView(a.t(tr("Tap “✓ Cooked” on a meal in your plan to log and rate it. Basil then favours what you liked and avoids repeats."), 14, P.sub, false));
        for (int i = hist.size() - 1, n = 0; i >= 0 && n < 25; i--, n++) {
            final Cooked c = hist.get(i);
            final Recipe r = Data.BY_ID.get(c.rid);
            if (r == null) continue;
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(4), 0, a.dp(4));
            row.addView(a.t(df.format(new Date(c.time)), 12, P.sub, false), new LinearLayout.LayoutParams(a.dp(56), -2));
            row.addView(a.t(Data.name(r), 14, P.text, false), a.weight());
            row.addView(a.t(c.stars > 0 ? stars(c.stars) : tr("rate"), 14, P.gold, false));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    rate(Data.name(r), new MainActivity.Stepper() {
                        public void set(int st) { c.stars = st; a.prefs.saveHistory(hist); a.prefs.applyKitchen(a.S); a.show(true); }
                    });
                }
            });
            hc.addView(row);
        }

        // ---- past weeks
        a.section(col, "📅 " + tr("Past weeks"));
        final List<String> past = a.prefs.pastPlans();
        LinearLayout pc = a.card(col);
        if (past.isEmpty()) pc.addView(a.t(tr("Weeks you've planned will appear here so you can repeat one."), 14, P.sub, false));
        for (String pj : past) {
            final Plan p = Prefs.planFrom(pj);
            if (p == null) continue;
            List<String> names = new ArrayList<String>();
            for (List<Slot> d : p.days) for (Slot sl : d)
                if (Settings.isMain(sl.meal) && sl.rid != null && Data.BY_ID.containsKey(sl.rid) && names.size() < 4 && !sl.leftover && !sl.batch)
                    names.add(Data.name(Data.BY_ID.get(sl.rid)));
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, a.dp(6), 0, a.dp(6));
            row.addView(a.t(trf("Week of %s", df.format(new Date(p.start))), 15, P.text, true));
            row.addView(a.t(MainActivity.join(names, ", ") + "…", 12, P.sub, false));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { repeatWeek(p); }
            });
            pc.addView(row);
        }

        // ---- my prices
        a.section(col, "💶 " + tr("My prices"));
        final Map<String, Double> own = a.prefs.ownPrices();
        LinearLayout oc = a.card(col);
        if (own.isEmpty()) oc.addView(a.t(tr("Long-press an item on the shopping list to enter what it really costs at your shop."), 14, P.sub, false));
        for (final String key : new ArrayList<String>(own.keySet())) {
            String[] k = key.split(":", 2);
            Store st = Data.store(k[0]);
            Ing g = k.length > 1 ? Data.ING.get(k[1]) : null;
            if (st == null || g == null) continue;
            LinearLayout row = a.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(4), 0, a.dp(4));
            row.addView(a.t(Data.name(g) + " · " + st.name, 14, P.text, false), a.weight());
            row.addView(a.t(Data.eur(own.get(key)) + " / " + Data.qty(g.pack, g.unit), 13, P.primary, true));
            TextView x = a.t("✕", 15, P.sub, false);
            x.setPadding(a.dp(12), a.dp(4), a.dp(4), a.dp(4));
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { own.remove(key); a.prefs.saveOwnPrices(own); a.prefs.applyKitchen(a.S); a.show(true); }
            });
            row.addView(x);
            oc.addView(row);
        }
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
        String[] items = {trf("This week (from %s)", df.format(new Date(thisMon))), trf("Next week (from %s)", df.format(new Date(nextMon)))};
        a.dialog().setTitle(tr("Repeat this week?")).setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                long start = w == 0 ? thisMon : nextMon;
                a.beginNewPlan(start);
                a.plan = Kitchen.repeat(a.S, past, start, a.rnd);
                a.finishNewPlan(tr("Week repeated"));
            }
        }).setNegativeButton(tr("Cancel"), null).show();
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

    /** Long-press menu for a shopping-list line. */
    void lineMenu(final Line l) {
        final Store st = a.activeStore();
        List<String> opts = new ArrayList<String>();
        opts.add(tr("I always have this (pantry)"));
        opts.add(tr("I have some at home (fridge)"));
        if (st != null) opts.add(trf("Set my price at %s", st.name));
        a.dialog().setTitle(Data.name(l.ing)).setItems(opts.toArray(new String[0]), new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) { a.S.pantry.add(l.ing.id); a.save(); a.show(true); }
                else if (w == 1) {
                    askQty(Data.name(l.ing), l.ing, 0, false, new Qty() {
                        public void set(double q) {
                            if (q <= 0) return;
                            Map<String, FridgeItem> f = a.prefs.fridge();
                            FridgeItem ex = f.get(l.ing.id);
                            if (ex != null) ex.qty += q; else f.put(l.ing.id, new FridgeItem(l.ing.id, q, System.currentTimeMillis()));
                            a.dropUndoAction(); a.prefs.saveFridge(f); a.prefs.applyKitchen(a.S); a.show(true);
                        }
                    });
                } else if (st != null) askPrice(l, st);
            }
        }).setNegativeButton(tr("Cancel"), null).show();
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
        final LinearLayout c = a.card(col);
        c.addView(a.t("📍 " + tr("Best shop near you"), 15, P.text, true));
        String cached = a.prefs.cachedShops();
        if (cached != null && System.currentTimeMillis() - a.prefs.cachedShopsTime() < 3 * Kitchen.DAY) {
            double[] loc = a.prefs.cachedShopsLoc();
            showBranches(c, Shops.rank(Shops.parse(cached, loc[0], loc[1]), a.S, lines));
            c.addView(a.smallButton("↻  " + tr("Search again here"), new View.OnClickListener() {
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
            if (b == best) tags.add("👍 " + tr("best value"));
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
