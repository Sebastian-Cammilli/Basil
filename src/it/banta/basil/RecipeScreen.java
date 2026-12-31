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

/** Recipes tab: list, filters and the recipe page. */
abstract class RecipeScreen extends ShopScreen {

    /* ================= RECIPES ================= */

    void buildRecipes(LinearLayout col) {
        title(tr("Recipes"), null, iconBtn(R.drawable.ic_plus, tr("Add a recipe"), new View.OnClickListener() {
            public void onClick(View v) {
                List<Act> l = new ArrayList<Act>();
                l.add(new Act(R.drawable.ic_edit, tr("New recipe"), null, new Runnable() { public void run() { draft = new Draft(); show(false); } }));
                l.add(new Act(R.drawable.ic_share, tr("Import from link"), null, new Runnable() { public void run() { ex.askImportUrl(null); } }));
                menu(tr("Add a recipe"), null, l);
            }
        }));
        EditText et = new EditText(this);
        et.setHint(tr("Search recipes or ingredients"));
        et.setTextColor(P.text);
        et.setHintTextColor(P.sub);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setText(query);
        et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        et.setBackground(round(P.card, 14, P.line));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { query = e.toString(); fillRecipeList(); }
        });
        col.addView(et, topMargin(2));
        filterRow = chipRow(col, 8);
        fillFilters();
        recipeList = new LinearLayout(this);
        recipeList.setOrientation(LinearLayout.VERTICAL);
        col.addView(recipeList, topMargin(4));
        fillRecipeList();
    }

    LinearLayout filterRow;

    void fillFilters() {
        filterRow.removeAllViews();
        final String[] meals = {"B", "L", "D", "A"}, mealNames = {tr("Breakfast"), tr("Lunch"), tr("Dinner"), tr("Snacks")};
        for (int i = 0; i < meals.length; i++) {
            final String m = meals[i];
            TextView c = chip(mealNames[i], mealFilter.equals(m));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { mealFilter = mealFilter.equals(m) ? "" : m; fillFilters(); fillRecipeList(); } });
            addChip(filterRow, c);
        }
        View dv = new View(this);
        dv.setBackgroundColor(P.line);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(1), dp(28));
        dl.setMargins(0, dp(6), dp(8), 0);
        filterRow.addView(dv, dl);
        String[] names = {tr("Matches my diet"), tr("Favourites"), tr("≤ 30 min"), tr("Balanced plate"), tr("My recipes"), tr("Ready meals")};
        boolean[] on = {onlyMatching, onlyFavs, onlyQuick, onlyBalanced, onlyMine, onlyReady};
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView c = chip(names[i], on[i]);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (k == 0) onlyMatching = !onlyMatching; else if (k == 1) onlyFavs = !onlyFavs; else if (k == 2) onlyQuick = !onlyQuick;
                    else if (k == 3) onlyBalanced = !onlyBalanced; else if (k == 4) onlyMine = !onlyMine; else onlyReady = !onlyReady;
                    fillFilters(); fillRecipeList();
                }
            });
            addChip(filterRow, c);
        }
    }

    void fillRecipeList() {
        if (recipeList == null) return;
        recipeList.removeAllViews();
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Recipe> list = new ArrayList<Recipe>();
        for (Recipe r : Data.RECIPES) {
            if (onlyMatching && !Data.fits(r, S)) continue;
            if (onlyFavs && !S.favs.contains(r.id)) continue;
            if (onlyMine && !r.custom) continue;
            if (onlyReady ? !r.ready : r.ready && !onlyMine) continue;
            if (onlyBalanced && !Nutrition.balancedPlate(r)) continue;
            if (onlyQuick && r.time > 30) continue;
            if (mealFilter.equals("A") ? r.meals.indexOf('A') < 0 && r.meals.indexOf('E') < 0 : !r.meals.contains(mealFilter)) continue;
            if (!q.isEmpty() && !matches(r, q)) continue;
            list.add(r);
        }
        // Use it up: rank by share of ingredients already at home, boosted for things that need eating soon
        final Map<String, Kitchen.Stock> stock = new HashMap<String, Kitchen.Stock>();
        if (sortMode == 3) {
            Map<String, FridgeItem> fr = prefs.fridge();
            long now = System.currentTimeMillis();
            for (Recipe r : list) stock.put(r.id, Kitchen.stock(r, S, fr, now));
        }
        Collections.sort(list, new Comparator<Recipe>() {
            public int compare(Recipe a, Recipe b) {
                if (sortMode == 3) { int c = Double.compare(stock.get(b.id).score, stock.get(a.id).score); if (c != 0) return c; }
                if (sortMode == 4) { int c = Double.compare(rating(b), rating(a)); if (c != 0) return c; }
                if (sortMode == 1 && a.time != b.time) return a.time - b.time;
                if (sortMode == 2 && a.cost != b.cost) return Double.compare(a.cost, b.cost);
                return Data.name(a).compareToIgnoreCase(Data.name(b));
            }
        });
        final String[] sorts = {tr("A–Z"), tr("Quickest"), tr("Cheapest"), tr("Use it up"), tr("Top rated")};
        LinearLayout cr = row();
        cr.setGravity(Gravity.CENTER_VERTICAL);
        cr.setPadding(dp(4), 0, 0, 0);
        cr.addView(t(trf("%d recipes", list.size()), 13, P.sub, false), weight());
        cr.addView(ib(R.drawable.ic_sort, sorts[Math.max(0, Math.min(4, sortMode))], LINK, new View.OnClickListener() {
            public void onClick(View v) {
                List<Act> l = new ArrayList<Act>();
                for (int i = 0; i < sorts.length; i++) {
                    final int k = i;
                    Act a = new Act(0, sorts[i], null, new Runnable() { public void run() { sortMode = k; fillRecipeList(); } });
                    a.on = k == sortMode;
                    l.add(a);
                }
                menu(tr("Sort by"), null, l);
            }
        }));
        recipeList.addView(cr);
        if (sortMode == 3 && prefs.fridge().isEmpty()) recipeList.addView(t(tr("Your Kitchen list is empty. Add what's in the fridge (Kitchen tab) or move shopping there, and this ranks recipes by what you already have."), 13, P.sub, false));
        if (list.isEmpty()) {
            LinearLayout e = card(recipeList);
            e.addView(t(tr("No recipes found."), 16, P.text, true));
            e.addView(t(tr("Try fewer filters or another word."), 13, P.sub, false));
            e.addView(smallButton(tr("Clear filters"), new View.OnClickListener() {
                public void onClick(View v) { query = ""; mealFilter = ""; onlyMatching = onlyFavs = onlyQuick = onlyBalanced = onlyMine = onlyReady = false; show(false); }
            }), wrapTop(10));
            return;
        }
        Store st = activeStore();
        double idx = st == null ? 1.0 : st.index;
        LinearLayout c = card(recipeList);
        c.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (final Recipe r : list) {
            LinearLayout hr = item(c, new View.OnClickListener() { public void onClick(View v) { openDetail(r); } });
            hr.setPadding(dp(8), dp(8), dp(8), dp(8));
            if (detail == r) hr.setBackground(ripple(P.tint, 12));
            hr.addView(Look.thumb(this, r, 46));
            hr.addView(space(12));
            double rt = rating(r);
            String sub = r.time + " min · " + Math.round(r.kcal) + " kcal · " + (sortMode == 2 ? "≈" + Data.eur(r.cost * idx) : tr(r.cuisine)) + (rt > 0 ? " · ★ " + Data.trim(Math.round(rt * 10) / 10.0) : "");
            LinearLayout tx = texts((S.favs.contains(r.id) ? "♥ " : "") + Data.name(r), true, sub, P.sub);
            Kitchen.Stock ks = stock.get(r.id);
            if (ks != null && ks.total > 0) tx.addView(t(trf("%d of %d ingredients at home", ks.have, ks.total), 13, ks.have > 0 ? P.primary : P.sub, ks.missing.isEmpty()));
            if (ks != null && ks.have > 0 && !ks.missing.isEmpty()) {
                List<String> miss = new ArrayList<String>();
                for (String id : ks.missing) { Ing g = Data.ING.get(id); if (g != null && miss.size() < 4) miss.add(Data.name(g).toLowerCase(loc())); }
                tx.addView(t(tr("missing") + ": " + join(miss, ", ") + (ks.missing.size() > 4 ? "…" : ""), 13, P.sub, false));
            }
            hr.addView(tx, weight());
        }
    }

    double rating(Recipe r) { Double d = S.ratings.get(r.id); return d == null ? 0 : d; }

    boolean matches(Recipe r, String q) {
        if (Data.name(r).toLowerCase(Locale.ROOT).contains(q) || r.name.toLowerCase(Locale.ROOT).contains(q)
                || tr(r.cuisine).toLowerCase(Locale.ROOT).contains(q)) return true;
        for (Item it : r.items) {
            Ing g = Data.ING.get(it.id);
            if (g.name.toLowerCase(Locale.ROOT).contains(q) || g.nameIt.toLowerCase(Locale.ROOT).contains(q)) return true;
        }
        return false;
    }

    /* ================= DETAIL ================= */

    void openDetail(Recipe r) { openDetail(r, S.people); }

    void openDetail(Recipe r, int servings) {
        detailReturnScroll = scroll == null ? 0 : scroll.getScrollY();
        if (detail == null || !detail.id.equals(r.id)) { doneSteps.clear(); doneIngs.clear(); scaleOverride = 0; }
        detail = r;
        detailServings = Math.max(1, servings);
        show(false);
    }

    void buildDetail(LinearLayout col) {
        final Recipe r = detail;
        final boolean fav = S.favs.contains(r.id);
        View.OnClickListener back = new View.OnClickListener() { public void onClick(View v) { goBack(); } };
        View heart = iconBtn(R.drawable.ic_heart, tr("Favourite"), fav ? P.warn : P.text, new View.OnClickListener() {
            public void onClick(View v) {
                if (fav) S.favs.remove(r.id); else S.favs.add(r.id);
                prefs.saveSettings(S);
                show(true);
            }
        });
        heart.setSelected(fav);
        if (fav) heart.setBackground(ripple(P.warnBg, 22));
        View more = iconBtn(R.drawable.ic_more, tr("More"), new View.OnClickListener() { public void onClick(View v) { recipeMenu(r); } });
        LinearLayout hr = row();
        hr.setGravity(Gravity.CENTER_VERTICAL);
        if (wide()) { // beside the list: its own small title row
            hr.addView(iconBtn(R.drawable.ic_close, tr("Close"), back));
            hr.addView(space(1), weight());
            hr.addView(heart);
            hr.addView(more);
            col.addView(hr);
        } else {
            title("", back, heart, more);
        }
        LinearLayout tr0 = row();
        tr0.setGravity(Gravity.CENTER_VERTICAL);
        tr0.addView(Look.thumb(this, r, 64));
        tr0.addView(space(14));
        Store st = activeStore();
        double idx = st == null ? 1.0 : st.index;
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(t(Data.name(r), 22, P.text, true));
        ht.addView(t(r.time + " min · " + tr(r.cuisine) + " · ≈" + Data.eur(r.cost * idx) + tr("/serving"), 13, P.sub, false), topMargin(2));
        tr0.addView(ht, weight());
        col.addView(tr0, topMargin(2));
        FlowLayout fl = new FlowLayout(this, dp(6));
        for (String l : trList(Data.labels(r))) {
            TextView c = t(l, 12, P.onTint, false);
            c.setBackground(round(P.tint, 20, 0));
            c.setPadding(dp(10), dp(4), dp(10), dp(4));
            fl.addView(c);
        }
        if (fl.getChildCount() > 0) col.addView(fl, topMargin(10));
        LinearLayout acts = row();
        acts.addView(ib(R.drawable.ic_pot, tr("Cook mode"), BIG_MAIN, new View.OnClickListener() {
            public void onClick(View v) { cookRid = r.id; cookStep = 0; show(false); }
        }), weight());
        acts.addView(space(8));
        acts.addView(ib(R.drawable.ic_cal, tr("Add to plan"), BIG, new View.OnClickListener() { public void onClick(View v) { addToPlan(r); } }), weight());
        col.addView(acts, topMargin(12));

        int month = Data.month(plan != null && plan.start > 0 ? plan.start + 3L * 86400000L : System.currentTimeMillis());
        List<String> oos = Data.outOfSeason(r, month);
        if (!oos.isEmpty()) {
            col.addView(t(trf("Out of season now: %s", namesOf(new LinkedHashSet<String>(oos), "").toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK)), 13, P.sub, false), topMargin(8));
        } else if (Data.inSeasonCount(r, month) > 0) {
            col.addView(t(tr("Made with produce that's in season now"), 13, P.primary, false), topMargin(8));
        }
        if (r.custom) col.addView(t(tr("Your recipe"), 13, P.primary, true), topMargin(6));
        if (r.custom && !r.unverified.isEmpty()) {
            final LinearLayout uc = card(col);
            uc.addView(t(tr("Allergens not checked"), 14, P.text, true));
            uc.addView(t(tr("Basil couldn't read these lines, so it can't tell what's in them. With allergies or a diet set, this recipe isn't planned automatically until you check them:"), 12, P.sub, false), topMargin(2));
            for (String line : r.unverified) uc.addView(t("• " + line, 13, P.text, false), topMargin(2));
            FlowLayout ub = new FlowLayout(this, dp(8));
            ub.addView(smallButton("✓ " + tr("I've checked them"), new View.OnClickListener() {
                public void onClick(View v) {
                    List<Recipe> mine = prefs.loadCustom();
                    for (Recipe m : mine) if (m.id.equals(r.id)) m.unverified.clear();
                    prefs.saveCustom(mine);
                    Data.setCustom(mine);
                    detail = Data.BY_ID.get(r.id);
                    toast(tr("Marked as checked"));
                    show(true);
                }
            }));
            ub.addView(smallButton(tr("Edit recipe"), new View.OnClickListener() { public void onClick(View v) { editRecipe(r); } }));
            uc.addView(ub, topMargin(8));
        }
        if (r.source != null && !r.source.isEmpty()) col.addView(t(trf("Adapted from %s", r.source), 13, P.sub, false), topMargin(6));
        final List<Cooked> hist = prefs.history();
        int times = Kitchen.timesCooked(hist, r.id);
        if (times > 0) {
            double avg = Kitchen.avgStars(hist, r.id);
            SimpleDateFormat hdf = new SimpleDateFormat("d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
            String hl = "⭐ " + (avg > 0 ? Extras.stars((int) Math.round(avg)) + "  ·  " : "")
                    + Tr.pl("cooked_times", times, "cooked once", "cooked %d times")
                    + "  ·  " + trf("last %s", hdf.format(new Date(Kitchen.lastCooked(hist, r.id))));
            col.addView(t(hl, 13, P.gold, false), topMargin(6));
        }

        String why = Data.whyNot(r, S);
        if (!why.isEmpty()) {
            TextView w = t(trf("Doesn't fit your settings: %s.", why), 14, P.warn, false);
            w.setBackground(round(P.warnBg, 12, 0));
            w.setPadding(dp(12), dp(10), dp(12), dp(10));
            col.addView(w, topMargin(12));
        }

        LinearLayout sv = row();
        sv.setGravity(Gravity.CENTER_VERTICAL);
        sv.addView(t(tr("Ingredients"), 18, P.text, true), weight());
        sv.addView(stepper(detailServings, 1, 12, tr("serving"), tr("servings"), new Stepper() {
            public void set(int v) { detailServings = v; scaleOverride = 0; show(true); }
        }));
        col.addView(sv, topMargin(18));
        final double scale = scaleOverride > 0 ? scaleOverride : detailServings / 2.0;
        if (scaleOverride > 0) {
            LinearLayout sb = row();
            sb.setGravity(Gravity.CENTER_VERTICAL);
            sb.addView(t(trf("Scaled to what you have: %s servings", Data.trim(scale * 2)), 13, P.primary, true), weight());
            sb.addView(smallButton(tr("Reset"), new View.OnClickListener() { public void onClick(View v) { scaleOverride = 0; show(true); } }));
            col.addView(sb, topMargin(6));
        }
        col.addView(t(trf("≈%d kcal per serving · %d kcal in total", Math.round(r.kcal), Math.round(r.kcal * scale * 2)), 12, P.sub, false), topMargin(4));
        LinearLayout ic = card(col);
        for (Item it : r.items) {
            Ing g = Data.ING.get(it.id);
            final LinearLayout line = row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            final TextView q = t(Data.qty(it.qty * scale, g.unit), 15, P.primary, true);
            q.setGravity(Gravity.CENTER_VERTICAL);
            q.setMinHeight(dp(40));
            q.setMinWidth(fdp(72));
            q.setPaintFlags(q.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            final Item fit = it;
            final Ing fg = g;
            q.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scaleFrom(fit, fg, scale); }
            });
            line.addView(q);
            boolean inPantry = S.pantry.contains(it.id);
            final TextView nm = t(Data.name(g) + (inPantry ? "  (" + tr("at home") + ")" : ""), 15, inPantry ? P.sub : P.text, false);
            line.addView(nm, weight());
            final String key = it.id;
            styleChecked(nm, line, doneIngs.contains(key));
            line.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (doneIngs.contains(key)) doneIngs.remove(key); else doneIngs.add(key);
                    styleChecked(nm, line, doneIngs.contains(key));
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
            });
            ic.addView(line);
        }
        col.addView(t(tr("Tap ingredients and steps to tick them off as you go. Tap an amount to scale the recipe to what you have."), 12, P.sub, false), topMargin(6));
        swapsCard(col, r, scale);
        col.addView(t(tr("Method"), 18, P.text, true), topMargin(18));
        LinearLayout mc = card(col);
        List<String> steps = Data.steps(r);
        for (int si = 0; si < steps.size(); si++) {
            final int stepIdx = si;
            final String text = Data.step(steps.get(si), scale * 2);
            final LinearLayout line = row();
            line.setPadding(0, dp(8), 0, dp(8));
            TextView n = t(String.valueOf(si + 1), 14, P.onPrimary, true);
            n.setGravity(Gravity.CENTER);
            n.setBackground(round(P.primary, 14, 0));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(fdp(26), fdp(26));
            nlp.setMargins(0, 0, dp(12), 0);
            line.addView(n, nlp);
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            final TextView stepTv = t(text, 15, P.text, false);
            stepTv.setLineSpacing(dp(2), 1f);
            body.addView(stepTv);
            List<Integer> stepTimes = Data.stepTimes(text);
            if (!stepTimes.isEmpty()) {
                FlowLayout tf = new FlowLayout(this, dp(6));
                for (final int mins : stepTimes) {
                    tf.addView(ib(R.drawable.ic_clock, timeLabel(mins), SMALL, new View.OnClickListener() {
                        public void onClick(View v) { startTimer(mins, Data.name(r) + " · " + tr("step") + " " + (stepIdx + 1)); }
                    }));
                }
                body.addView(tf, topMargin(6));
            }
            line.addView(body, weight());
            styleChecked(stepTv, line, doneSteps.contains(stepIdx));
            line.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (doneSteps.contains(stepIdx)) doneSteps.remove(stepIdx); else doneSteps.add(stepIdx);
                    styleChecked(stepTv, line, doneSteps.contains(stepIdx));
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
            });
            mc.addView(line);
            if (si < steps.size() - 1) {
                View dv = new View(this);
                dv.setBackgroundColor(P.line);
                mc.addView(dv, new LinearLayout.LayoutParams(-1, dp(1)));
            }
        }
        if (!doneSteps.isEmpty() && doneSteps.size() == steps.size())
            col.addView(t("✓ " + tr("All done — enjoy!"), 15, P.primary, true), topMargin(10));

        nutritionCard(col, r);
        col.addView(t(tr("My notes"), 18, P.text, true), topMargin(18));
        final EditText notes = new EditText(this);
        notes.setHint(tr("e.g. less salt, add chilli, kids loved it"));
        notes.setText(prefs.note(r.id));
        notes.setTextColor(P.text);
        notes.setHintTextColor(P.sub);
        notes.setMinLines(2);
        notes.setGravity(Gravity.TOP);
        notes.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        notes.setBackground(round(P.card, 12, P.line));
        notes.setPadding(dp(14), dp(10), dp(14), dp(10));
        notes.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { prefs.saveNote(r.id, e.toString()); }
        });
        col.addView(notes, topMargin(6));
        col.addView(t(trf("Quantities are for %d servings. Salt to taste unless listed.", detailServings), 12, P.sub, false), topMargin(10));
    }

    void recipeMenu(final Recipe r) {
        List<Act> l = new ArrayList<Act>();
        if (r.custom) l.add(new Act(R.drawable.ic_edit, tr("Edit"), null, new Runnable() { public void run() { editRecipe(r); } }));
        l.add(new Act(R.drawable.ic_check, tr("I ate this"), tr("Only logs it: nothing leaves the kitchen."), new Runnable() {
            public void run() { nu.eatenDialog(prefs.foodLog(), r, null, Nutrition.dayKey(System.currentTimeMillis()), r.id); }
        }));
        l.add(new Act(R.drawable.ic_star, tr("Cooked & rate"), null, new Runnable() { public void run() { ex.markCooked(r, System.currentTimeMillis()); } }));
        if (!r.ready) l.add(new Act(R.drawable.ic_snow, tr("Freeze portions"), null, new Runnable() { public void run() { freezePortions(r); } }));
        l.add(new Act(R.drawable.ic_recipes, tr("Make my version"), null, new Runnable() { public void run() { forkRecipe(r); } }));
        final Recipe orig = r.forkOf == null ? null : Data.BY_ID.get(r.forkOf);
        if (orig != null) l.add(new Act(R.drawable.ic_book, S.hidden.contains(orig.id) ? tr("Plan the original again") : tr("Open the original"), null, new Runnable() {
            public void run() {
                if (S.hidden.remove(orig.id)) { prefs.saveSettings(S); toast(trf("%s is back in your plans", Data.name(orig))); }
                openDetail(orig);
            }
        }));
        if (!r.custom) for (final Recipe f : Data.RECIPES) if (f.custom && r.id.equals(f.forkOf)) {
            l.add(new Act(R.drawable.ic_book, tr("Open my version"), null, new Runnable() { public void run() { openDetail(f); } }));
            break;
        }
        final boolean hid = S.hidden.contains(r.id);
        l.add(new Act(R.drawable.ic_skip, hid ? tr("Suggest again") : tr("Don't suggest"), null, new Runnable() {
            public void run() {
                if (hid) S.hidden.remove(r.id); else S.hidden.add(r.id);
                save();
                toast(hid ? tr("It can be suggested again") : tr("Won't be suggested in new plans"));
                show(true);
            }
        }));
        l.add(new Act(R.drawable.ic_share, tr("Share recipe"), null, new Runnable() { public void run() { shareRecipe(r); } }));
        if (r.custom) {
            Act d = new Act(R.drawable.ic_trash, tr("Delete"), null, new Runnable() {
                public void run() {
                    confirm(trf("Delete %s?", Data.name(r)), tr("This can't be undone. Meals using it will be replaced."), tr("Delete"), new Runnable() { public void run() { deleteRecipe(r); } });
                }
            });
            d.danger = true;
            l.add(d);
        }
        menu(Data.name(r), null, l);
    }

    void nutritionCard(LinearLayout parent, Recipe r) {
        Nutrition.Targets T = Nutrition.targets(S);
        LinearLayout c = fold(parent, "nutri", tr("Nutrition per serving"), Math.round(r.kcal) + " kcal · " + trf("%d g protein", Math.round(r.prot)) + " · " + trf("%d%% of your day", Math.round(r.kcal * 100 / T.kcal)));
        if (c == null) return;
        String[][] rows = {
                {tr("Energy"), Math.round(r.kcal) + " kcal", ""},
                {tr("Protein"), Math.round(r.prot) + " g", Math.round(r.prot * 100 / T.protMin) + "%"},
                {tr("Carbs"), Math.round(r.carb) + " g", Math.round(r.carb * 400 / Math.max(1, r.kcal)) + "% " + tr("of energy")},
                {"   " + tr("of which sugars"), Math.round(r.sugar) + " g", ""},
                {tr("Fat"), Math.round(r.fat) + " g", Math.round(r.fat * 900 / Math.max(1, r.kcal)) + "% " + tr("of energy")},
                {tr("Fibre"), Nutrition.one(r.fibre) + " g", Math.round(r.fibre * 100 / T.fibreMin) + "%"},
                {tr("Salt"), Nutrition.one(r.salt) + " g", Math.round(r.salt * 100 / T.saltMax) + "% " + tr("of max")},
                {tr("Fruit & veg"), trf("%s portions", Nutrition.portions(r.fv)), ""}};
        for (String[] rw : rows) {
            LinearLayout l = row();
            l.setPadding(0, dp(3), 0, dp(3));
            l.addView(t(rw[0], 14, P.text, false), weight());
            l.addView(t(rw[1], 14, P.text, true));
            TextView pc = t(rw[2], 12, P.sub, false);
            pc.setGravity(Gravity.END);
            l.addView(pc, new LinearLayout.LayoutParams(dp(96), -2));
            c.addView(l);
        }
        List<String> good = new ArrayList<String>(), watch = new ArrayList<String>();
        if (Nutrition.balancedPlate(r)) good.add(tr("balanced plate: protein, veg and energy in proportion"));
        if (r.fv >= 160) good.add(trf("%s portions of fruit & veg", Nutrition.portions(r.fv)));
        if (r.fibre >= 8) good.add(tr("high in fibre"));
        if (r.prot >= 25) good.add(tr("high in protein"));
        if (r.fat * 9 / Math.max(1, r.kcal) > 0.45) watch.add(tr("rich in fat"));
        if (r.salt > 2.5) watch.add(tr("salty"));
        if (r.sugar > 25) watch.add(tr("high in sugars"));
        if ((r.meals.indexOf('L') >= 0 || r.meals.indexOf('D') >= 0) && r.fv < 80) watch.add(tr("little veg — add a side salad"));
        if (!good.isEmpty()) c.addView(t(join(good, " · "), 12, P.primary, false), topMargin(6));
        if (!watch.isEmpty()) c.addView(t("⚠ " + join(watch, " · "), 12, P.gold, false), topMargin(2));
        c.addView(t(tr("Estimate from standard food tables; salt excludes what you add while cooking or at the table."), 11, P.sub, false), topMargin(4));
    }

    View numRow(String label, int value, int min, int max, String unit, Stepper cb) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(2), 0, dp(2));
        r.addView(t(label, 15, P.text, false), weight());
        r.addView(stepper(value, min, max, unit, unit, cb));
        return r;
    }

    /** Swaps that suit this household, from assets/substitutions.txt; tapping one makes "my version" with it. */
    void swapsCard(LinearLayout col, final Recipe r, double scale) {
        int shown = 0;
        LinearLayout c = null;
        for (final Item it : r.items) {
            if (S.pantry.contains(it.id)) continue;
            swap:
            for (final Swap w : Data.swaps(it.id, S)) {
                if (shown >= 6) break;
                for (Item o : r.items) if (o.id.equals(w.to)) continue swap; // already in it
                Ing from = Data.ING.get(it.id), to = Data.ING.get(w.to);
                if (c == null) {
                    col.addView(t(tr("Swaps that suit you"), 15, P.text, true), topMargin(14));
                    c = card(col);
                }
                LinearLayout line = new LinearLayout(this);
                line.setOrientation(LinearLayout.VERTICAL);
                line.setPadding(0, dp(5), 0, dp(5));
                line.addView(t(Data.name(from) + " → " + Data.qty(it.qty * scale * w.ratio, to.unit) + " " + Data.name(to).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK), 14, P.text, true));
                line.addView(t((Data.it ? w.noteIt : w.note) + " · " + tr("tap to make your version"), 12, P.sub, false));
                line.setBackground(ripple(P.card, 8));
                line.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { forkWithSwap(r, it.id, w); }
                });
                c.addView(line);
                shown++;
            }
        }
    }

    void forkWithSwap(Recipe r, String from, Swap w) {
        forkRecipe(r);
        if (draft == null) return;
        for (int i = 0; i < draft.items.size(); i++) {
            Item x = draft.items.get(i);
            if (x.id.equals(from)) draft.items.set(i, new Item(w.to, Kitchen.round(x.qty * w.ratio, Data.ING.get(w.to).unit)));
        }
        Ing to = Data.ING.get(w.to);
        draft.name = Data.name(r) + " · " + trf("with %s", Data.name(to).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK));
        toast(tr("Check the steps: they may still name the old ingredient"));
        show(false);
    }

    void freezePortions(final Recipe r) {
        final int[] n = {2};
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(12), dp(20), 0);
        box.setGravity(Gravity.CENTER);
        final TextView val = t("2 " + tr("portions"), 17, P.text, true);
        val.setGravity(Gravity.CENTER);
        val.setMinWidth(dp(120));
        TextView minus = t("−", 22, P.primary, true), plus = t("+", 22, P.primary, true);
        for (TextView bt : new TextView[]{minus, plus}) { bt.setGravity(Gravity.CENTER); bt.setBackground(ripple(P.tint, 20)); }
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (n[0] > 1) n[0]--; val.setText(n[0] + " " + (n[0] == 1 ? tr("portion") : tr("portions"))); } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (n[0] < 20) n[0]++; val.setText(n[0] + " " + tr("portions")); } });
        box.addView(minus, new LinearLayout.LayoutParams(fdp(40), fdp(40)));
        box.addView(val);
        box.addView(plus, new LinearLayout.LayoutParams(fdp(40), fdp(40)));
        dialog().setTitle(trf("Freeze %s", Data.name(r)))
                .setMessage(tr("Cool quickly, freeze in labelled boxes and eat within about 3 months. Thaw overnight in the fridge and reheat until piping hot."))
                .setView(box)
                .setPositiveButton(tr("Freeze"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        List<FrozenPortion> fz = prefs.freezer();
                        FrozenPortion same = null;
                        for (FrozenPortion f : fz) if (f.rid.equals(r.id) && System.currentTimeMillis() - f.added < 3 * 86400000L) same = f;
                        if (same != null) same.portions += n[0];
                        else fz.add(new FrozenPortion(r.id, n[0], System.currentTimeMillis()));
                        prefs.saveFreezer(fz);
                        toast(trf("%d in the freezer — use them from any meal in your plan", n[0]));
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

    static String timeLabel(int mins) {
        if (mins < 60) return mins + " min";
        return mins % 60 == 0 ? (mins / 60) + " h" : (mins / 60) + " h " + (mins % 60) + " min";
    }

    /** Basil's own timer (countdown notification + alarm sound); the Clock app if notifications are blocked. */
    void startTimer(int minutes, String label) {
        if (Timers.canNotify(this)) {
            Timers.start(this, minutes, label);
            toast(trf("Timer set: %s", timeLabel(minutes)));
            askPreciseTimers();
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
        try {
            Intent i = new Intent(AlarmClock.ACTION_SET_TIMER);
            i.putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60);
            i.putExtra(AlarmClock.EXTRA_MESSAGE, label);
            i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
            startActivity(i);
            toast(trf("Timer set: %s", timeLabel(minutes)));
        } catch (Exception e) {
            toast(tr("No clock app can set timers"));
        }
    }

    /** Google Play version only: the system switch for exact timers starts off. Asked once, after the timer has started. */
    void askPreciseTimers() {
        if (Timers.precise(this) || Timers.running(this).getBoolean("asked", false)) return;
        Timers.running(this).edit().putBoolean("asked", true).apply();
        confirm(tr("Ring on time even when Basil is closed?"), tr("Allow \"Alarms & reminders\" for Basil. Without it, a timer may ring a few minutes late if you close the app."), tr("Open settings"),
                new Runnable() { public void run() { openPreciseTimers(); } });
    }

    void openPreciseTimers() {
        try { startActivity(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", android.net.Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { toast(tr("No app can open this")); }
    }

    /** Scale the whole recipe from the amount of one ingredient you actually have. */
    void scaleFrom(final Item it, final Ing g, double scale) {
        final EditText e = numField(it.qty * scale, g.unit.equals("pc") ? tr("pieces") : g.unit);
        e.setGravity(Gravity.START);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e);
        dialog().setTitle(trf("How much %s do you have?", Data.name(g).toLowerCase(Data.it ? Locale.ITALIAN : Locale.UK)))
                .setMessage(tr("Every other amount, the servings and the calories follow."))
                .setView(box)
                .setPositiveButton(tr("Scale"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        double have = parseNum(e, 0);
                        if (have <= 0 || it.qty <= 0) { toast(tr("Enter a number")); return; }
                        scaleOverride = Math.max(0.1, Math.min(20, have / it.qty));
                        show(true);
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }


    void shareRecipe(Recipe r) {
        StringBuilder sb = new StringBuilder();
        sb.append(Data.name(r)).append("\n").append(trf("%d servings", detailServings)).append(" · ").append(r.time).append(" min\n\n");
        sb.append(tr("Ingredients").toUpperCase(Data.it ? Locale.ITALIAN : Locale.UK)).append("\n");
        double scale = detailServings / 2.0;
        for (Item it : r.items) {
            Ing g = Data.ING.get(it.id);
            sb.append("• ").append(Data.qty(it.qty * scale, g.unit)).append(" ").append(Data.name(g)).append("\n");
        }
        sb.append("\n").append(tr("Method").toUpperCase(Data.it ? Locale.ITALIAN : Locale.UK)).append("\n");
        int n = 1;
        for (String st : Data.steps(r)) sb.append(n++).append(". ").append(Data.step(st, detailServings)).append("\n");
        String note = prefs.note(r.id);
        if (!note.trim().isEmpty()) sb.append("\n").append(tr("My notes")).append(": ").append(note).append("\n");
        shareText(tr("Share recipe"), sb.toString());
    }

    void addToPlan(final Recipe r) {
        if (plan == null || isEmpty(plan)) { toast(tr("Build a weekly plan first")); return; }
        final List<int[]> targets = new ArrayList<int[]>();
        List<String> names = new ArrayList<String>();
        Locale loc = Data.it ? Locale.ITALIAN : Locale.UK;
        for (int d = 0; d < 7; d++) {
            List<Slot> day = plan.days.get(d);
            for (int k = 0; k < day.size(); k++) {
                Slot s = day.get(k);
                Recipe cur = s.rid == null || s.skip ? null : Data.BY_ID.get(s.rid);
                targets.add(new int[]{d, k});
                names.add(Data.day(d) + " · " + Data.mealName(s.meal).toLowerCase(loc)
                        + (cur != null ? " — " + trf("replaces %s", Data.name(cur)) : ""));
            }
        }
        dialog().setTitle(trf("Add %s to…", Data.name(r)))
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        int[] t = targets.get(w);
                        snap();
                        Slot s = plan.days.get(t[0]).get(t[1]);
                        Planner.replace(S, plan, t[0], s, r.id);
                        s.locked = true;
                        if (s.meal.equals("D")) Planner.relink(S, plan, t[0], rnd);
                        if (S.workLunch(t[0], s.meal) && !S.packable(r)) toast(tr("Heads-up: this one doesn't pack well for work"));
                        prefs.savePlan(plan);
                        show(true);
                        showUndo(tr("Added and locked"));
                    }
                }).setNegativeButton(tr("Cancel"), null).show();
    }

}
