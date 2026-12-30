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

/** Shop tab: shopping list, store comparison, sharing. */
abstract class ShopScreen extends PlanScreen {

    /* ================= SHOP ================= */

    Store activeStore() {
        Store a = Data.store(S.activeStore);
        if (a != null && S.stores.contains(a.id)) return a;
        return cheapestStore();
    }

    /** Which days this list is for: the whole week, either half, or from today (a mid-week top-up). */
    void shopWindow(LinearLayout col) {
        int today = plan.start > 0 ? (int) Math.floor((System.currentTimeMillis() - plan.start) / 86400000.0) : 0;
        final int[][] w = {{0, 6}, {0, 2}, {3, 6}, {Math.max(0, Math.min(6, today)), 6}};
        String[] names = {tr("Whole week"), Data.day(0) + "–" + Data.day(2), Data.day(3) + "–" + Data.day(6), tr("From today")};
        FlowLayout f = new FlowLayout(this, dp(6));
        for (int i = 0; i < w.length; i++) {
            if (i == 3 && (today <= 0 || today > 6)) continue;
            final int[] x = w[i];
            boolean cur = S.shopStart == plan.start ? S.shopFrom == x[0] && S.shopTo == x[1] : i == 0;
            TextView c = chip(names[i], cur && (i != 3 || x[0] != 0));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.shopFrom = x[0]; S.shopTo = x[1]; S.shopStart = plan.start; save(); show(true); }
            });
            f.addView(c);
        }
        col.addView(f, topMargin(4));
        if (S.shopStart == plan.start && (S.shopFrom > 0 || S.shopTo < 6)) col.addView(t("📅 " + trf("Only meals from %s to %s", Data.day(S.shopFrom), Data.day(S.shopTo)), 12, P.sub, false), topMargin(4));
    }

    /** What the shop really cost: logged receipts show how far Basil's estimates run, and correct the next one. */
    /**
     * What the shop really cost. Each receipt belongs to one shop and is compared with that shop's own part of the
     * list (with a split list, only the lines bought there), and prices you typed yourself are kept out of the
     * correction, since they're already exact.
     */
    void receiptCard(LinearLayout right, final List<Line> lines, final Store act) {
        final List<String> rs = new ArrayList<String>();
        final List<double[]> rec = prefs.receipts(rs);
        // the shops this list is bought at: the split's shops, or just the main one
        final List<Store> shops = new ArrayList<Store>();
        if (Shopping.split(S, act)) { for (Store st : Shopping.splitTotals(S, lines, act).keySet()) if (st != null) shops.add(st); }
        else if (act != null) shops.add(act);
        double likely = 0, plain = 0;
        boolean calibrated = false;
        for (Store st : shops) {
            double[] b = Shopping.basket(S, lines, act, st);
            double f = Kitchen.receiptFactor(rec, rs, st.id);
            if (f != 1) calibrated = true;
            likely += Kitchen.calibratedTotal(b[0], b[1], f);
            plain += b[0] + b[1];
        }
        LinearLayout c = card(right);
        c.addView(t("🧾 " + tr("Receipts"), 15, P.text, true));
        if (calibrated) {
            if (shops.size() == 1) {
                double f = Kitchen.receiptFactor(rec, rs, shops.get(0).id);
                int pct = (int) Math.round((f - 1) * 100);
                c.addView(t(pct >= 0 ? trf("Your receipts run %d%% above Basil's estimates.", pct) : trf("Your receipts run %d%% below Basil's estimates.", -pct), 13, P.sub, false), topMargin(2));
            } else c.addView(t(tr("Corrected shop by shop from your receipts."), 13, P.sub, false), topMargin(2));
            c.addView(t(trf("This list will likely cost about %s.", Data.eur(likely)), 14, P.primary, true), topMargin(2));
        } else c.addView(t(tr("After shopping, note what you paid: Basil learns how close its estimates are."), 12, P.sub, false), topMargin(2));
        SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
        for (int i = 0; i < Math.min(3, rec.size()); i++) {
            final double[] x = rec.get(i);
            final String sid = rs.get(i);
            Store st = Data.store(sid);
            LinearLayout r = row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(t(df.format(new Date((long) x[0])) + " · " + (st == null ? sid : st.name) + " · " + Data.eur(x[2]) + "  (" + trf("estimate %s", Data.eur(x[1])) + ")", 12, P.sub, false), weight());
            TextView del = t("🗑", 14, P.sub, false);
            del.setPadding(dp(10), dp(6), dp(6), dp(6));
            del.setContentDescription(tr("Delete this receipt?"));
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.deleteReceipt((long) x[0]);
                    show(true);
                    // undo puts it back with the same time, so sync sees no change at all
                    showUndoAction(tr("Receipt deleted"), new Runnable() { public void run() { prefs.restoreReceipt(x, sid); } });
                }
            });
            r.addView(del);
            c.addView(r, topMargin(2));
        }
        c.addView(smallButton("＋ " + tr("What did I pay?"), new View.OnClickListener() {
            public void onClick(View v) {
                if (shops.size() <= 1) { askPaid(lines, act, shops.isEmpty() ? null : shops.get(0)); return; }
                // a split list: one receipt per shop, so ask which shop this receipt is from
                String[] names = new String[shops.size()];
                for (int i = 0; i < shops.size(); i++) {
                    double[] b = Shopping.basket(S, lines, act, shops.get(i));
                    names[i] = shops.get(i).name + " · " + trf("estimate %s", Data.eur(b[0] + b[1]));
                }
                dialog().setTitle(tr("Which shop is this receipt from?")).setItems(names, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { askPaid(lines, act, shops.get(w)); }
                }).setNegativeButton(tr("Cancel"), null).show();
            }
        }), wrapTop(8));
    }

    void askPaid(final List<Line> lines, Store act, final Store st) {
        final double[] b = Shopping.basket(S, lines, act, st);
        final EditText e = field("", "€", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        FrameLayout box = new FrameLayout(ShopScreen.this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e);
        dialog().setTitle(tr("What did I pay?")).setMessage(trf("Basil estimated %s at %s.", Data.eur(b[0] + b[1]), st == null ? tr("your shop") : st.name)).setView(box)
                .setPositiveButton(tr("Save"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        double paid;
                        try { paid = Double.parseDouble(e.getText().toString().replace(',', '.').replace("€", "").trim()); } catch (Exception ex2) { toast(tr("Enter a number")); return; }
                        if (paid <= 0 || paid > 5000) { toast(tr("Enter a number")); return; }
                        prefs.addReceipt(st == null ? "" : st.id, Math.round((b[0] + b[1]) * 100) / 100.0, paid, Math.round(b[0] * 100) / 100.0);
                        toast(tr("Receipt saved"));
                        show(true);
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    void buildShop(LinearLayout col) {
        String range = "";
        if (plan != null && plan.start > 0) {
            SimpleDateFormat df = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
            range = df.format(new Date(plan.start)) + " – " + df.format(new Date(plan.start + 6L * 86400000L)) + " · ";
        }
        header(col, tr("Shopping list"), range + people(S.people));
        if (plan == null || isEmpty(plan)) {
            LinearLayout c = card(col);
            c.addView(t(tr("Build a weekly plan first — the list is made from it."), 15, P.text, false));
            return;
        }
        shopWindow(col);
        final List<Line> lines = new ArrayList<Line>();
        final Set<String> bulkIds = new HashSet<String>();
        List<Line> stapleLines = new ArrayList<Line>();
        final List<Line> covered = new ArrayList<Line>();
        for (Line l : Shopping.build(S, plan)) {
            if (l.covered) { covered.add(l); continue; }
            if (S.bulkStaples && Shopping.staple(l)) { stapleLines.add(Shopping.weeks(l, 4)); bulkIds.add(l.ing.id); }
            else lines.add(l);
        }
        lines.addAll(stapleLines);

        // on the inner Fold screen: the list on the left; shops, trolley, extras and what's at home on the right
        final LinearLayout right = side(col);
        if (right != col) header(right, tr("Shops & trolley"), tr("Totals, your own prices and what's already bought."));

        // ---- store comparison
        List<Store> stores = new ArrayList<Store>();
        for (String id : S.stores) { Store st = Data.store(id); if (st != null) stores.add(st); }
        LinearLayout sc = card(right);
        if (stores.isEmpty()) {
            sc.addView(t(tr("Estimated total"), 13, P.sub, false));
            sc.addView(t(Data.eur(Shopping.total(S, lines, null)), 24, P.text, true));
            sc.addView(t(tr("Add your supermarkets in Settings to compare them."), 13, P.sub, false), topMargin(4));
        } else {
            Store cheapest = cheapestStore(lines);
            final Store act = activeStore();
            sc.addView(t(tr("Estimated total by supermarket"), 13, P.sub, false));
            FlowLayout fl = new FlowLayout(this, dp(8));
            for (final Store st : stores) {
                String lbl = st.name + "  " + Data.eur(Shopping.total(S, lines, st)) + (st == cheapest && stores.size() > 1 ? "  ✓ " + tr("cheapest") : "");
                TextView ch = chip(lbl, st == act);
                ch.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { S.activeStore = st.id; prefs.saveSettings(S); prefs.applyKitchen(S); show(true); }
                });
                fl.addView(ch);
            }
            sc.addView(fl, topMargin(8));
            if (Shopping.split(S, act)) {
                StringBuilder sb = new StringBuilder();
                double tot = 0;
                for (java.util.Map.Entry<Store, Double> e : Shopping.splitTotals(S, lines, act).entrySet()) {
                    sb.append(sb.length() > 0 ? " + " : "").append(e.getKey() == null ? "?" : e.getKey().name).append(' ').append(Data.eur(e.getValue()));
                    tot += e.getValue();
                }
                sc.addView(t(trf("Split shop: %s", Data.eur(tot)), 15, P.primary, true), topMargin(8));
                sc.addView(t(sb.toString(), 12, P.sub, false));
            }
            FlowLayout links = new FlowLayout(this, dp(8));
            if (stores.size() > 1) links.addView(smallButton("🏪 " + tr("Split by aisle…"), new View.OnClickListener() {
                public void onClick(View v) { splitSheet(); }
            }));
            links.addView(smallButton(trf("%s offers this week", act.name), new View.OnClickListener() {
                public void onClick(View v) {
                    open("https://www.google.com/search?q=" + Uri.encode("volantino offerte " + act.name + " questa settimana"));
                }
            }));
            sc.addView(links, topMargin(10));
        }
        receiptCard(right, lines, stores.isEmpty() ? null : activeStore());
        ex.shopFinderCard(right, lines);
        if (!lines.isEmpty()) col.addView(smallButton("📷  " + tr("Scan to tick off"), new View.OnClickListener() {
            public void onClick(View v) { ex.startScan(2); }
        }), wrapTop(8));

        // ---- actions
        final Set<String> checked = prefs.checked();
        final List<String> extras = prefs.extras();
        LinearLayout acts = row();
        acts.addView(button(tr("Share list"), false, new View.OnClickListener() {
            public void onClick(View v) { shareList(lines, extras, false); }
        }), weight());
        acts.addView(space(8));
        acts.addView(button(tr("Copy"), false, new View.OnClickListener() {
            public void onClick(View v) { shareList(lines, extras, true); }
        }), weight());
        acts.addView(space(8));
        acts.addView(button(tr("Untick all"), false, new View.OnClickListener() {
            public void onClick(View v) { prefs.saveChecked(new HashSet<String>()); show(true); }
        }), weight());
        col.addView(acts, topMargin(10));

        int done = 0;
        for (Line l : lines) if (checked.contains(l.ing.id)) done++;
        col.addView(t(trf("%d of %d items in the trolley · long-press an item for pantry, fridge or your own price", done, lines.size()), 12, P.sub, false), topMargin(10));

        // unticked items by aisle, ticked items collected at the bottom
        String cat = null;
        LinearLayout c = null;
        List<Line> inTrolley = new ArrayList<Line>();
        boolean bulkHeader = false;
        for (final Line l : lines) {
            if (checked.contains(l.ing.id)) { inTrolley.add(l); continue; }
            if (bulkIds.contains(l.ing.id) && !bulkHeader) {
                bulkHeader = true;
                sectionHeader(col, "📦 " + tr("Staples: stock up for 4 weeks"));
                col.addView(t(tr("Quantities cover about 4 weeks of this plan. Next week, long-press anything you still have to leave it off."), 12, P.sub, false));
                cat = null;
            }
            if (!l.ing.cat.equals(cat)) {
                cat = l.ing.cat;
                Store at = Shopping.split(S, activeStore()) ? Shopping.storeFor(S, l, activeStore()) : null;
                sectionHeader(col, tr(cat) + (at != null ? "  ·  🏪 " + at.name : ""));
                c = card(col);
                c.setPadding(dp(4), dp(4), dp(12), dp(4));
            }
            c.addView(lineRow(l, false));
        }
        if (lines.size() > 0 && inTrolley.size() == lines.size())
            col.addView(t("✓ " + tr("Everything from the plan is in the trolley."), 15, P.primary, true), topMargin(14));

        if (!covered.isEmpty()) {
            sectionHeader(right, "🧊 " + trf("Already at home (%d)", covered.size()));
            LinearLayout hc = card(right);
            for (Line l : covered) {
                LinearLayout r = row();
                r.setPadding(dp(8), dp(4), 0, dp(4));
                r.addView(t(Data.name(l.ing), 14, P.text, false), weight());
                r.addView(t(Data.qty(l.fromFridge, l.ing.unit) + " " + tr("needed"), 12, P.sub, false));
                hc.addView(r);
            }
            hc.addView(t(tr("Covered by what's in your fridge & cupboard (Kitchen tab)."), 11, P.sub, false), topMargin(4));
        }

        // ---- extras
        sectionHeader(right, tr("Other things to buy"));
        LinearLayout ec = card(right);
        LinearLayout addRow = row();
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText et = new EditText(this);
        et.setHint(tr("e.g. coffee, cat food"));
        et.setTextColor(P.text);
        et.setHintTextColor(P.sub);
        et.setSingleLine(true);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        addRow.addView(et, weight());
        final Runnable add = new Runnable() {
            public void run() {
                String v = et.getText().toString().trim();
                if (v.isEmpty()) return;
                extras.add(v);
                prefs.saveExtras(extras);
                show(true);
            }
        };
        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { add.run(); return true; }
        });
        addRow.addView(smallButton(tr("Add"), new View.OnClickListener() { public void onClick(View v) { add.run(); } }));
        ec.addView(addRow);
        for (int i = 0; i < extras.size(); i++) {
            final int idx = i;
            final String key = "x:" + extras.get(i);
            LinearLayout r = row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            final CheckBox cb = new CheckBox(this);
            cb.setButtonTintList(ColorStateList.valueOf(P.primary));
            cb.setChecked(checked.contains(key));
            final TextView name = t(extras.get(i), 15, P.text, false);
            styleChecked(name, r, cb.isChecked());
            cb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Set<String> ck = prefs.checked();
                    if (cb.isChecked()) ck.add(key); else ck.remove(key);
                    prefs.saveChecked(ck);
                    styleChecked(name, (View) cb.getParent(), cb.isChecked());
                }
            });
            r.addView(cb);
            r.addView(name, weight());
            TextView x = t("✕", 16, P.sub, false);
            x.setPadding(dp(12), dp(8), dp(8), dp(8));
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { extras.remove(idx); prefs.saveExtras(extras); show(true); }
            });
            r.addView(x);
            ec.addView(r);
        }

        if (!inTrolley.isEmpty()) {
            sectionHeader(right, "✓ " + trf("In the trolley (%d)", inTrolley.size()));
            final List<Line> toMove = new ArrayList<Line>();
            for (Line l : inTrolley) if (!checked.contains("moved:" + l.ing.id) && !l.ing.cat.equals("Oils, Spices & Condiments")) toMove.add(l);
            if (!toMove.isEmpty()) {
                TextView mv = button("🧊  " + trf("Put %d items in the Kitchen", toMove.size()), true, new View.OnClickListener() {
                    public void onClick(View v) { moveSheet(toMove); }
                });
                right.addView(mv, topMargin(4));
            }
            LinearLayout tc = card(right);
            tc.setPadding(dp(4), dp(4), dp(12), dp(4));
            for (Line l : inTrolley) tc.addView(lineRow(l, true));
        }

        col.addView(t(tr("Prices are rough estimates: typical Italian shelf prices adjusted by each chain's general price level. They are not live prices or current offers."), 12, P.sub, false), topMargin(16));
    }

    /** Ingredients thrown away twice or more in the last 60 days (cached for one screen build). */
    java.util.Set<String> wastedCache;
    long wastedAt;
    java.util.Set<String> oftenWasted() {
        long now = System.currentTimeMillis();
        if (wastedCache == null || now - wastedAt > 2000) {
            List<String> wi = new ArrayList<String>();
            prefs.waste(now - 60L * 86400000L, wi);
            wastedCache = new java.util.HashSet<String>(Kitchen.oftenWasted(wi, 2));
            wastedAt = now;
        }
        return wastedCache;
    }

    View lineRow(final Line l, boolean on) {
        final LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));
        final CheckBox cb = new CheckBox(this);
        cb.setButtonTintList(ColorStateList.valueOf(P.primary));
        cb.setChecked(on);
        cb.setClickable(false);
        cb.setFocusable(false);
        r.addView(cb);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        final TextView name = t(Data.name(l.ing), 15, P.text, true);
        txt.addView(name);
        if (!on) {
            txt.addView(t(Shopping.packText(l), 12, P.sub, false));
            if (oftenWasted().contains(l.ing.id))
                txt.addView(t("🗑 " + tr("You often throw this away: buy a smaller pack or freeze some"), 11, P.warn, false));
            TextView u = t(tr("for") + " " + join(l.usedIn, ", "), 11, P.sub, false);
            u.setMaxLines(2);
            txt.addView(u);
        }
        r.addView(txt, weight());
        final Store st = Shopping.storeFor(S, l, activeStore());
        boolean own = st != null && S.ownPrices.containsKey(st.id + ":" + l.ing.id);
        TextView price = t((own ? "" : "≈") + Data.eur(Shopping.cost(S, l, st)) + (st != null ? " ✎" : ""), 13, own ? P.primary : P.text, own);
        price.setPadding(dp(10), dp(8), dp(4), dp(8));
        // tap the price to type what it really costs here (builds up your own prices while you shop)
        if (st != null) price.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { ex.askPrice(l, st); } });
        r.addView(price);
        styleChecked(name, r, on);
        r.setBackground(ripple(0x00000000, 8));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Set<String> ck = prefs.checked();
                if (ck.contains(l.ing.id)) ck.remove(l.ing.id); else ck.add(l.ing.id);
                prefs.saveChecked(ck);
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                show(true);
            }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                ex.lineMenu(l);
                return true;
            }
        });
        return r;
    }

    /** Choose a shop per aisle, e.g. dry staples at a discount chain and fresh produce at a supermarket. */
    void splitSheet() {
        final List<Store> stores = new ArrayList<Store>();
        for (String id : S.stores) { Store st = Data.store(id); if (st != null) stores.add(st); }
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.addView(t(tr("Pick where you buy each aisle. Aisles left on “Main shop” follow the shop you tap above."), 13, P.sub, false));
        for (final String cat : Data.CATS) {
            b.addView(t(tr(cat), 14, P.text, true), topMargin(10));
            FlowLayout fl = new FlowLayout(this, dp(6));
            final List<TextView> chips = new ArrayList<TextView>();
            final List<String> ids = new ArrayList<String>();
            ids.add("");
            for (Store st : stores) ids.add(st.id);
            String cur = S.catStore.containsKey(cat) ? S.catStore.get(cat) : "";
            for (int i = 0; i < ids.size(); i++) {
                final String id = ids.get(i);
                TextView ch = chip(i == 0 ? tr("Main shop") : stores.get(i - 1).name, id.equals(cur));
                ch.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (id.isEmpty()) S.catStore.remove(cat); else S.catStore.put(cat, id);
                        for (int j = 0; j < chips.size(); j++) setChip(chips.get(j), ids.get(j).equals(id));
                    }
                });
                chips.add(ch); fl.addView(ch);
            }
            b.addView(fl, topMargin(4));
        }
        sheet(tr("Split by aisle"), b, tr("Done"), new Runnable() { public void run() { prefs.saveSettings(S); show(true); } });
    }

    Store cheapestStore() {
        Store best = null;
        for (String id : S.stores) {
            Store s = Data.store(id);
            if (s != null && (best == null || s.index < best.index)) best = s;
        }
        return best;
    }

    Store cheapestStore(List<Line> lines) {
        Store best = null; double bt = 0;
        for (String id : S.stores) {
            Store s = Data.store(id);
            if (s == null) continue;
            double t = Shopping.total(S, lines, s);
            if (best == null || t < bt) { best = s; bt = t; }
        }
        return best;
    }

    void styleChecked(TextView name, View row, boolean on) {
        if (on) name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        else name.setPaintFlags(name.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        row.setAlpha(on ? 0.5f : 1f);
    }

    void shareList(List<Line> lines, List<String> extras, boolean copy) {
        Set<String> checked = prefs.checked();
        StringBuilder sb = new StringBuilder("🛒 " + tr("Shopping list") + " (Basil)\n");
        String cat = null;
        Locale loc = Data.it ? Locale.ITALIAN : Locale.UK;
        for (Line l : lines) {
            if (checked.contains(l.ing.id)) continue;
            if (!l.ing.cat.equals(cat)) { cat = l.ing.cat; sb.append("\n").append(tr(cat).toUpperCase(loc)).append("\n"); }
            sb.append("☐ ").append(Data.name(l.ing)).append(" — ").append(Data.qty(l.qty, l.ing.unit)).append("\n");
        }
        boolean head = false;
        for (String x : extras) {
            if (checked.contains("x:" + x)) continue;
            if (!head) { sb.append("\n").append(tr("Other").toUpperCase(loc)).append("\n"); head = true; }
            sb.append("☐ ").append(x).append("\n");
        }
        if (copy) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(tr("Shopping list"), sb.toString()));
            toast(tr("List copied"));
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(i, tr("Share shopping list")));
    }


    /** Checkout → kitchen: bought amounts (editable) and optional use-by days go straight into the fridge & cupboard list. */
    void moveSheet(final List<Line> items) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(t(tr("Amounts are what you bought (whole packs). Use-by is optional: leave it empty and Basil estimates it."), 12, P.sub, false));
        final List<android.widget.CheckBox> boxes = new ArrayList<android.widget.CheckBox>();
        final List<EditText> qtys = new ArrayList<EditText>(), days = new ArrayList<EditText>();
        LinearLayout hdr = row();
        hdr.addView(t("", 11, P.sub, false), weight());
        hdr.addView(t(tr("amount"), 11, P.sub, false), new LinearLayout.LayoutParams(fdp(84), -2));
        hdr.addView(t(tr("use within (days)"), 11, P.sub, false), new LinearLayout.LayoutParams(fdp(84), -2));
        body.addView(hdr, topMargin(8));
        for (Line l : items) {
            LinearLayout r = row();
            r.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(true);
            cb.setText(Data.name(l.ing));
            cb.setTextColor(P.text);
            r.addView(cb, weight());
            double bought = Math.max(l.packs, 1) * l.ing.pack;
            EditText q = numField(bought, l.ing.unit.equals("pc") ? tr("pieces") : l.ing.unit);
            r.addView(q, new LinearLayout.LayoutParams(fdp(84), -2));
            EditText dd = numField(0, String.valueOf(Kitchen.shelfDays(l.ing)));
            dd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            r.addView(dd, new LinearLayout.LayoutParams(fdp(84), -2));
            boxes.add(cb); qtys.add(q); days.add(dd);
            body.addView(r);
        }
        sheet(tr("Put shopping in the Kitchen"), body, tr("Add to Kitchen"), new Runnable() {
            public void run() {
                snap();
                Map<String, FridgeItem> f = prefs.fridge();
                Set<String> ck = prefs.checked();
                long now = System.currentTimeMillis();
                int n = 0;
                for (int i = 0; i < items.size(); i++) {
                    if (!boxes.get(i).isChecked()) continue;
                    Line l = items.get(i);
                    double q = parseNum(qtys.get(i), 0);
                    if (q <= 0) continue;
                    double d = parseNum(days.get(i), 0);
                    FridgeItem ex = f.get(l.ing.id);
                    if (ex != null) { ex.qty += q; ex.added = now; if (d > 0) ex.expires = now + Math.round(d * 86400000L); }
                    else { FridgeItem nf = new FridgeItem(l.ing.id, q, now); if (d > 0) nf.expires = now + Math.round(d * 86400000L); f.put(l.ing.id, nf); }
                    ck.add("moved:" + l.ing.id);
                    n++;
                }
                prefs.saveFridge(f);
                prefs.saveChecked(ck);
                prefs.applyKitchen(S);
                show(true);
                showUndo(Tr.pl("items_moved", n, "%d item added to the Kitchen", "%d items added to the Kitchen"));
            }
        });
    }
}
