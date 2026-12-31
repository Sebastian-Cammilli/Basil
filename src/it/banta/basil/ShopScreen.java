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

    /** Which days this list is for: the whole week, from today (a mid-week top-up), or either half. */
    void shopWindow(LinearLayout col) {
        int today = plan.start > 0 ? (int) Math.floor((System.currentTimeMillis() - plan.start) / 86400000.0) : 0;
        final int[][] w = {{0, 6}, {today, 6}, {0, 2}, {3, 6}};
        String[] names = {tr("Whole week"), tr("From today"), day3(0) + "–" + day3(2), day3(3) + "–" + day3(6)};
        LinearLayout f = chipRow(col, 8);
        boolean hit = false;
        for (int i = 0; i < w.length; i++) {
            if (i == 1 && (today <= 0 || today > 6)) continue;
            final int[] x = w[i];
            boolean on = !hit && (S.shopStart == plan.start ? S.shopFrom == x[0] && S.shopTo == x[1] : i == 0);
            hit |= on;
            TextView c = chip(names[i], on);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.shopFrom = x[0]; S.shopTo = x[1]; S.shopStart = plan.start; save(); show(false); }
            });
            addChip(f, c);
        }
    }

    /**
     * What the shop really cost. Each receipt belongs to one shop and is compared with that shop's own part of the
     * list (with a split list, only the lines bought there), and prices you typed yourself are kept out of the
     * correction, since they're already exact.
     */
    void receiptCard(LinearLayout c, final List<Line> lines, final Store act) {
        final List<String> rs = new ArrayList<String>();
        final List<double[]> rec = prefs.receipts(rs);
        // the shops this list is bought at: the split's shops, or just the main one
        final List<Store> shops = receiptShops(lines, act);
        double likely = 0, plain = 0;
        boolean calibrated = false;
        for (Store st : shops) {
            double[] b = Shopping.basket(S, lines, act, st);
            double f = Kitchen.receiptFactor(rec, rs, st.id);
            if (f != 1) calibrated = true;
            likely += Kitchen.calibratedTotal(b[0], b[1], f);
            plain += b[0] + b[1];
        }
        c.addView(t(tr("Receipts"), 15, P.text, true), topMargin(16));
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
            View del = iconBtn(R.drawable.ic_trash, tr("Delete this receipt?"), P.sub, new View.OnClickListener() {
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
        c.addView(ib(R.drawable.ic_receipt, tr("What did I pay?"), SMALL, new View.OnClickListener() { public void onClick(View v) { paid(lines, act); } }), wrapTop(8));
    }

    List<Store> receiptShops(List<Line> lines, Store act) {
        List<Store> shops = new ArrayList<Store>();
        if (Shopping.split(S, act)) { for (Store st : Shopping.splitTotals(S, lines, act).keySet()) if (st != null) shops.add(st); }
        else if (act != null) shops.add(act);
        return shops;
    }

    void paid(final List<Line> lines, final Store act) {
        final List<Store> shops = receiptShops(lines, act);
        if (shops.size() <= 1) { askPaid(lines, act, shops.isEmpty() ? null : shops.get(0)); return; }
        // a split list: one receipt per shop, so ask which shop this receipt is from
        List<Act> l = new ArrayList<Act>();
        for (final Store st : shops) {
            double[] b = Shopping.basket(S, lines, act, st);
            l.add(new Act(0, st.name, trf("estimate %s", Data.eur(b[0] + b[1])), new Runnable() { public void run() { askPaid(lines, act, st); } }));
        }
        menu(tr("Which shop is this receipt from?"), null, l);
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
        final boolean has = plan != null && !isEmpty(plan);
        final List<Line> lines = new ArrayList<Line>(), covered = new ArrayList<Line>(), stapleLines = new ArrayList<Line>();
        final List<String> extras = prefs.extras();
        if (has) for (Line l : Shopping.build(S, plan)) {
            if (l.covered) covered.add(l);
            else if (S.bulkStaples && Shopping.staple(l)) stapleLines.add(Shopping.weeks(l, 4));
            else lines.add(l);
        }
        final Set<String> bulkIds = new HashSet<String>();
        for (Line l : stapleLines) bulkIds.add(l.ing.id);
        lines.addAll(stapleLines);
        title(tr("Shopping list"), null,
                has ? iconBtn(R.drawable.ic_scan, tr("Scan to tick off"), new View.OnClickListener() { public void onClick(View v) { ex.startScan(2); } }) : null,
                has ? iconBtn(R.drawable.ic_more, tr("More"), new View.OnClickListener() { public void onClick(View v) { shopMenu(lines, extras); } }) : null);
        if (!has) {
            LinearLayout c = card(col);
            c.addView(t(tr("No plan yet"), 18, P.text, true));
            c.addView(t(tr("The list is made from the meals in your plan."), 14, P.sub, false));
            c.addView(button(tr("Plan my week"), true, new View.OnClickListener() { public void onClick(View v) { regenerate(); } }), topMargin(12));
            return;
        }
        final LinearLayout right = side(col);
        quickAdd(col, extras);
        shopWindow(col);
        final Set<String> checked = prefs.checked();
        final Store act = S.stores.isEmpty() ? null : activeStore();
        List<String> xGot = new ArrayList<String>(), xBuy = new ArrayList<String>();
        for (String x : extras) (checked.contains("x:" + x) ? xGot : xBuy).add(x);
        List<Line> inTrolley = new ArrayList<Line>(), toBuy = new ArrayList<Line>();
        for (Line l : lines) (checked.contains(l.ing.id) ? inTrolley : toBuy).add(l);
        int all = lines.size() + extras.size(), got = inTrolley.size() + xGot.size();
        summary(right, lines, act, got, all);

        // your own additions first, then the list by aisle
        if (!xBuy.isEmpty()) {
            sectionHeader(col, tr("Your additions"));
            LinearLayout xc = card(col);
            xc.setPadding(dp(14), dp(2), dp(4), dp(2));
            for (String x : xBuy) extraRow(xc, x, false);
        }
        String cat = null;
        LinearLayout c = null;
        boolean bulkHeader = false, split = Shopping.split(S, act);
        for (Line l : toBuy) {
            if (bulkIds.contains(l.ing.id) && !bulkHeader) {
                bulkHeader = true;
                head(col, tr("Staples: stock up for 4 weeks"), null);
                cat = null;
            }
            if (!l.ing.cat.equals(cat)) {
                cat = l.ing.cat;
                Store at = split ? Shopping.storeFor(S, l, act) : null;
                sectionHeader(col, tr(cat) + (at != null ? " · " + at.name : ""));
                c = card(col);
                c.setPadding(dp(14), dp(2), dp(4), dp(2));
            }
            lineRow(c, l, false);
        }
        if (toBuy.isEmpty() && xBuy.isEmpty()) {
            LinearLayout dc = card(col);
            dc.setBackground(round(P.tint, 18, 0));
            dc.addView(t(all > 0 ? tr("Everything is in the trolley.") : tr("Nothing to buy for these days."), 15, P.onTint, true));
        }

        if (got > 0) {
            head(right, trf("In the trolley (%d)", got), null);
            final List<Line> toMove = new ArrayList<Line>();
            for (Line l : inTrolley) if (!checked.contains("moved:" + l.ing.id) && !l.ing.cat.equals("Oils, Spices & Condiments")) toMove.add(l);
            LinearLayout bc = card(right);
            if (!toMove.isEmpty()) bc.addView(ib(R.drawable.ic_kitchen, trf("Put %d items in the Kitchen", toMove.size()), BIG_MAIN, new View.OnClickListener() {
                public void onClick(View v) { moveSheet(toMove); }
            }), topMargin(2));
            if (act != null) bc.addView(ib(R.drawable.ic_receipt, tr("What did I pay?"), BIG, new View.OnClickListener() { public void onClick(View v) { paid(lines, act); } }), topMargin(toMove.isEmpty() ? 2 : 8));
            if (bc.getChildCount() == 0) right.removeView(bc);
            LinearLayout tc = card(right);
            tc.setPadding(dp(14), dp(2), dp(4), dp(2));
            for (Line l : inTrolley) lineRow(tc, l, true);
            for (String x : xGot) extraRow(tc, x, true);
        }
        if (!covered.isEmpty()) {
            LinearLayout hc = fold(right, "covered", trf("Already at home (%d)", covered.size()), null);
            if (hc != null) for (final Line l : covered) {
                LinearLayout r = item(hc, null);
                r.addView(t(Data.name(l.ing), 15, P.text, false), weight());
                r.addView(t(Data.qty(l.fromFridge, l.ing.unit) + " " + tr("needed"), 13, P.sub, false));
            }
        }
        LinearLayout tools = fold(right, "shops", tr("Shops, prices and receipts"), null);
        if (tools != null) {
            FlowLayout links = new FlowLayout(this, dp(8));
            if (S.stores.size() > 1) links.addView(ib(R.drawable.ic_shop, tr("Split by aisle…"), SMALL, new View.OnClickListener() { public void onClick(View v) { splitSheet(); } }));
            if (act != null) links.addView(ib(R.drawable.ic_info, trf("%s offers this week", act.name), SMALL, new View.OnClickListener() {
                public void onClick(View v) { open("https://www.google.com/search?q=" + Uri.encode("volantino offerte " + act.name + " questa settimana")); }
            }));
            TextView bk = chip(tr("Bulk-buy staples for 4 weeks"), S.bulkStaples);
            bk.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { S.bulkStaples = !S.bulkStaples; save(); show(true); } });
            links.addView(bk);
            tools.addView(links);
            ex.shopFinderCard(tools, lines);
            receiptCard(tools, lines, act);
        }
        TextView pn = t(tr("Prices are rough estimates: typical Italian shelf prices adjusted by each chain's general price level. They are not live prices or current offers."), 12, P.sub, false);
        pn.setPadding(dp(4), dp(8), dp(4), 0);
        right.addView(pn);
    }

    void shopMenu(final List<Line> lines, final List<String> extras) {
        List<Act> l = new ArrayList<Act>();
        l.add(new Act(R.drawable.ic_share, tr("Share list"), null, new Runnable() { public void run() { shareList(lines, extras, false); } }));
        l.add(new Act(R.drawable.ic_book, tr("Copy"), null, new Runnable() { public void run() { shareList(lines, extras, true); } }));
        l.add(new Act(R.drawable.ic_sync, tr("Untick all"), null, new Runnable() {
            public void run() { snap(); prefs.saveChecked(new HashSet<String>()); show(false); showUndo(tr("List unticked")); }
        }));
        menu(tr("Shopping list"), null, l);
    }

    boolean focusAdd;
    /** Add anything to the list; the field stays ready for the next thing. */
    void quickAdd(LinearLayout col, final List<String> extras) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        final EditText et = new EditText(this);
        et.setHint(tr("Add something: coffee, cat food…"));
        et.setTextColor(P.text);
        et.setHintTextColor(P.sub);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setBackground(round(P.card, 14, P.line));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.addView(et, weight());
        final Runnable add = new Runnable() {
            public void run() {
                String v = et.getText().toString().trim();
                if (v.isEmpty()) return;
                dropUndoAction();
                if (!extras.contains(v)) { extras.add(v); prefs.saveExtras(extras); }
                Set<String> ck = prefs.checked();
                if (ck.remove("x:" + v)) prefs.saveChecked(ck);
                focusAdd = true;
                show(true);
            }
        };
        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { if (e == null || e.getAction() == android.view.KeyEvent.ACTION_DOWN) add.run(); return true; }
        });
        View b = iconBtn(R.drawable.ic_plus, tr("Add"), P.onPrimary, new View.OnClickListener() { public void onClick(View v) { add.run(); } });
        b.setBackground(ripple(P.primary, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(46), dp(46));
        lp.leftMargin = dp(8);
        r.addView(b, lp);
        col.addView(r, topMargin(2));
        if (focusAdd) { focusAdd = false; et.requestFocus(); }
    }

    /** What it costs, how far along you are, and the same list at your other shops. */
    void summary(LinearLayout col, List<Line> lines, final Store act, int got, int all) {
        LinearLayout sc = card(col);
        sc.addView(t(act != null ? "≈ " + Data.eur(Shopping.total(S, lines, act)) : trf("%d things", all), 24, P.text, true));
        sc.addView(t(trf("%d of %d in the trolley", got, all), 13, P.sub, false));
        sc.addView(nu.bar(all == 0 ? 0 : got / (double) all, P.primary), topMargin(8));
        if (act == null) {
            sc.addView(t(tr("Pick your shops to see prices and compare them."), 13, P.sub, false), topMargin(8));
            sc.addView(smallButton(tr("Choose shops"), new View.OnClickListener() { public void onClick(View v) { goTab(5); setTopic = "shops"; show(false); } }), wrapTop(8));
            return;
        }
        Store cheapest = cheapestStore(lines);
        LinearLayout f = chipRow(sc, 10);
        for (String id : S.stores) {
            final Store st = Data.store(id);
            if (st == null) continue;
            TextView ch = chip(st.name + " " + Data.eur(Shopping.total(S, lines, st)) + (st == cheapest && S.stores.size() > 1 ? " ✓" : ""), st == act);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.activeStore = st.id; prefs.saveSettings(S); prefs.applyKitchen(S); show(true); }
            });
            addChip(f, ch);
        }
        if (cheapest != null && S.stores.size() > 1) sc.addView(t("✓ " + trf("Cheapest: %s", cheapest.name), 13, P.sub, false), topMargin(8));
        if (Shopping.split(S, act)) {
            StringBuilder sb = new StringBuilder();
            double tot = 0;
            for (Map.Entry<Store, Double> e : Shopping.splitTotals(S, lines, act).entrySet()) {
                sb.append(sb.length() > 0 ? " + " : "").append(e.getKey() == null ? "?" : e.getKey().name).append(' ').append(Data.eur(e.getValue()));
                tot += e.getValue();
            }
            sc.addView(t(trf("Split shop: %s", Data.eur(tot)), 15, P.primary, true), topMargin(8));
            sc.addView(t(sb.toString(), 13, P.sub, false));
        }
    }

    /** Tapping anywhere on the line ticks it: easier with one hand in a shop. */
    LinearLayout tickRow(LinearLayout card, String name, String below, boolean on, final Runnable tick) {
        LinearLayout r = item(card, new View.OnClickListener() {
            public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); dropUndoAction(); tick.run(); show(true); }
        });
        FrameLayout box = new FrameLayout(this);
        box.setBackground(round(on ? P.primary : 0x00000000, 8, on ? 0 : P.sub));
        if (on) box.addView(icon(R.drawable.ic_check, P.onPrimary, 16), new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        r.addView(box, new LinearLayout.LayoutParams(dp(24), dp(24)));
        r.addView(space(12));
        LinearLayout tx = texts(name, !on, below, P.sub);
        if (on) { TextView n = (TextView) tx.getChildAt(0); n.setPaintFlags(n.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG); n.setTextColor(P.sub); }
        r.addView(tx, weight());
        if (android.os.Build.VERSION.SDK_INT >= 30) r.setStateDescription(on ? tr("In the trolley") : tr("To buy"));
        return r;
    }

    void extraRow(LinearLayout card, final String x, final boolean on) {
        LinearLayout r = tickRow(card, x, null, on, new Runnable() {
            public void run() { Set<String> ck = prefs.checked(); if (on) ck.remove("x:" + x); else ck.add("x:" + x); prefs.saveChecked(ck); }
        });
        r.addView(iconBtn(R.drawable.ic_close, tr("Remove"), P.sub, new View.OnClickListener() {
            public void onClick(View v) {
                final List<String> was = prefs.extras(), now = prefs.extras();
                now.remove(x);
                prefs.saveExtras(now);
                show(true);
                showUndoAction(tr("Removed"), new Runnable() { public void run() { prefs.saveExtras(was); } });
            }
        }));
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

    void lineRow(LinearLayout card, final Line l, final boolean on) {
        LinearLayout r = tickRow(card, Data.name(l.ing), Shopping.buyText(l), on, new Runnable() {
            public void run() { Set<String> ck = prefs.checked(); if (on) ck.remove(l.ing.id); else ck.add(l.ing.id); prefs.saveChecked(ck); }
        });
        if (!on && oftenWasted().contains(l.ing.id))
            ((LinearLayout) r.getChildAt(2)).addView(t(tr("You often throw this away: buy a smaller pack or freeze some"), 12, P.warn, false));
        final Store st = Shopping.storeFor(S, l, S.stores.isEmpty() ? null : activeStore());
        if (st != null) {
            boolean own = S.ownPrices.containsKey(st.id + ":" + l.ing.id);
            TextView price = t((own ? "" : "≈") + Data.eur(Shopping.cost(S, l, st)), 13, own ? P.primary : P.sub, own);
            price.setGravity(Gravity.CENTER_VERTICAL);
            price.setMinHeight(dp(44));
            price.setPadding(dp(8), 0, dp(2), 0);
            price.setContentDescription(tr("Price") + " " + price.getText());
            // tap the price to type what it really costs here (builds up your own prices while you shop)
            price.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { ex.askPrice(l, st); } });
            r.addView(price);
        }
        r.addView(iconBtn(R.drawable.ic_more, tr("More") + ": " + Data.name(l.ing), P.sub, new View.OnClickListener() { public void onClick(View v) { ex.lineMenu(l); } }));
        r.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { ex.lineMenu(l); return true; } });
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
        StringBuilder sb = new StringBuilder(tr("Shopping list") + " (Basil)\n");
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
        shareText(tr("Share shopping list"), sb.toString());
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
