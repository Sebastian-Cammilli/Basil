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

/** Recipe editor for your own recipes. */
abstract class EditorScreen extends SettingsScreen {

    /* ================= RECIPE EDITOR ================= */

    void editRecipe(Recipe r) {
        Draft d = new Draft();
        d.id = r.id; d.name = r.name; d.meals = r.meals; d.time = r.time; d.servings = 2;
        d.cold = r.pack.contains("C"); d.reheat = r.pack.contains("W");
        for (Item it : r.items) d.items.add(new Item(it.id, it.qty));
        d.steps = join(r.steps, "\n");
        d.source = r.source == null ? "" : r.source;
        d.forkOf = r.forkOf;
        d.cuisine = r.cuisine;
        d.skipped.addAll(r.unverified);
        draft = d;
        show(false);
    }

    /** "Make my version": a custom copy of any recipe, in the current language. The original stays as it is. */
    void forkRecipe(Recipe r) {
        Draft d = new Draft();
        d.name = Data.name(r) + " · " + tr("my version");
        d.meals = r.meals; d.time = r.time; d.servings = 2;
        d.cold = r.pack.contains("C"); d.reheat = r.pack.contains("W");
        for (Item it : r.items) d.items.add(new Item(it.id, it.qty));
        d.steps = join(Data.steps(r), "\n");
        d.source = trf("Based on %s", Data.name(r));
        d.forkOf = r.custom ? r.forkOf : r.id;
        d.cuisine = r.custom ? r.cuisine : r.cuisine;
        draft = d;
        show(false);
    }

    void deleteRecipe(Recipe r) {
        List<Recipe> mine = prefs.loadCustom();
        Iterator<Recipe> itr = mine.iterator();
        while (itr.hasNext()) if (itr.next().id.equals(r.id)) itr.remove();
        prefs.saveCustom(mine);
        Data.setCustom(mine);
        S.favs.remove(r.id); S.hidden.remove(r.id); if (r.forkOf != null) S.hidden.remove(r.forkOf); save(); // deleting your version restores the original
        if (plan != null) {
            for (int d = 0; d < 7; d++) for (Slot sl : plan.days.get(d))
                if (r.id.equals(sl.rid)) { sl.rid = null; sl.leftover = false; sl.locked = false; sl.rid = Planner.pick(S, plan, d, sl.meal, null, rnd); }
            prefs.savePlan(plan);
        }
        detail = null;
        show(false);
        toast(tr("Recipe deleted"));
    }

    void buildEditor(LinearLayout col) {
        final Draft d = draft;
        TextView back = t("←  " + tr("Cancel"), 15, P.primary, true);
        back.setPadding(dp(4), dp(8), dp(12), dp(8));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onBackPressed(); } });
        col.addView(back);
        header(col, d.id == null ? tr("New recipe") : tr("Edit recipe"), tr("Pick ingredients from Basil's list so prices, diets and the shopping list work."));

        section(col, tr("Name"));
        EditText name = field(d.name, tr("e.g. Grandma's minestrone"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { d.name = e.toString(); }
        });
        col.addView(name);

        if (!d.unmatched.isEmpty() || !d.guessed.isEmpty()) {
            LinearLayout wc = card(col);
            wc.setBackground(round(P.warnBg, 16, 0));
            wc.addView(t("🔗 " + tr("Imported — please check"), 15, P.warn, true));
            if (!d.unmatched.isEmpty()) {
                wc.addView(t(tr("Not matched to Basil's ingredients. Link each to one you know, create it as your own ingredient, or skip it if it's optional:"), 13, P.text, false), topMargin(4));
                for (final String line : new ArrayList<String>(d.unmatched)) unmatchedRow(wc, d, line);
            }
            if (!d.guessed.isEmpty()) {
                wc.addView(t(tr("Matched, but the amount was a guess:"), 13, P.text, false), topMargin(6));
                wc.addView(t("• " + join(d.guessed, "\n• "), 13, P.sub, false), topMargin(2));
            }
        }

        section(col, tr("Source (optional)"));
        EditText src = field(d.source, tr("e.g. a book, a website, Grandma"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        src.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { d.source = e.toString(); }
        });
        col.addView(src);

        section(col, tr("Good for"));
        FlowLayout mf = new FlowLayout(this, dp(8));
        for (final String m : new String[]{"B", "A", "L", "E", "D"}) {
            final TextView c = chip(Data.mealName(m), d.meals.contains(m));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (d.meals.contains(m)) d.meals = d.meals.replace(m, ""); else d.meals = d.meals + m;
                    setChip(c, d.meals.contains(m));
                }
            });
            mf.addView(c);
        }
        final TextView cold = chip("🥡 " + tr("Good cold"), d.cold);
        cold.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.cold = !d.cold; setChip(cold, d.cold); }
        });
        final TextView reheat = chip("🥡 " + tr("Reheats well"), d.reheat);
        reheat.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.reheat = !d.reheat; setChip(reheat, d.reheat); }
        });
        mf.addView(cold);
        mf.addView(reheat);
        col.addView(mf);

        LinearLayout tc = card(col);
        LinearLayout tr1 = row();
        tr1.setGravity(Gravity.CENTER_VERTICAL);
        tr1.addView(t(tr("Total time"), 15, P.text, false), weight());
        tr1.addView(stepper(d.time, 5, 300, "min", "min", new Stepper() {
            public void set(int v) { d.time = Math.max(5, d.time + (v > d.time ? 5 : -5)); show(true); }
        }));
        tc.addView(tr1);
        LinearLayout tr2 = row();
        tr2.setGravity(Gravity.CENTER_VERTICAL);
        tr2.setPadding(0, dp(8), 0, 0);
        tr2.addView(t(tr("Makes"), 15, P.text, false), weight());
        tr2.addView(stepper(d.servings, 1, 12, tr("serving"), tr("servings"), new Stepper() {
            public void set(int v) { d.servings = v; show(true); }
        }));
        tc.addView(tr2);

        section(col, tr("Ingredients") + " · " + trf("for %d servings", d.servings));
        LinearLayout ic = card(col);
        if (d.items.isEmpty()) ic.addView(t(tr("No ingredients yet."), 14, P.sub, false));
        for (int i = 0; i < d.items.size(); i++) {
            final int idx = i;
            final Item it = d.items.get(i);
            Ing g = Data.ING.get(it.id);
            LinearLayout line = row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(4), 0, dp(4));
            TextView q = t(Data.qty(it.qty, g.unit), 15, P.primary, true);
            q.setMinWidth(dp(72));
            line.addView(q);
            line.addView(t(Data.name(g), 15, P.text, false), weight());
            TextView x = t("✕", 16, P.sub, false);
            x.setPadding(dp(12), dp(6), dp(6), dp(6));
            x.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { d.items.remove(idx); show(true); }
            });
            line.addView(x);
            line.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askQty(Data.ING.get(it.id), it); }
            });
            ic.addView(line);
        }
        ic.addView(smallButton("＋  " + tr("Add ingredient"), new View.OnClickListener() {
            public void onClick(View v) { pickIngredientForDraft(); }
        }), wrapTop(8));
        // live per-serving nutrition for the draft
        if (!d.items.isEmpty()) {
            Nutrition.Nut n = new Nutrition.Nut();
            for (Item it : d.items) { Ing g = Data.ING.get(it.id); if (g != null) n.add(Nutrition.of(g, it.qty), 1.0 / Math.max(1, d.servings)); }
            LinearLayout nc = card(col);
            nc.addView(t(tr("Per serving"), 13, P.primary, true));
            nc.addView(t(Math.round(n.kcal) + " kcal · " + tr("protein") + " " + Math.round(n.prot) + " g · " + tr("carbs") + " " + Math.round(n.carb) + " g · " + tr("fat") + " " + Math.round(n.fat) + " g · "
                    + tr("fibre") + " " + Math.round(n.fibre) + " g · " + trf("%s portions fruit & veg", Nutrition.portions(n.fv)), 13, P.text, false), topMargin(2));
            nc.addView(t(tr("Updates as you change ingredients and amounts."), 11, P.sub, false), topMargin(2));
        }

        section(col, tr("Method"));
        col.addView(t(tr("One step per line. Times like “10 minutes” get a timer button."), 12, P.sub, false));
        EditText steps = field(d.steps, tr("e.g. Boil the pasta for 10 minutes"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        steps.setMinLines(5);
        steps.setGravity(Gravity.TOP);
        steps.setSingleLine(false);
        steps.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { d.steps = e.toString(); }
        });
        col.addView(steps, topMargin(6));

        col.addView(button(tr("Save recipe"), true, new View.OnClickListener() {
            public void onClick(View v) { saveDraft(); }
        }), topMargin(20));
    }

    EditText field(String value, String hint, int type) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextColor(P.text);
        e.setHintTextColor(P.sub);
        e.setInputType(type);
        e.setBackground(round(P.card, 12, P.line));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    /** One unmatched import line with "Link…" and "New…": both remember the phrase, so next time it matches by itself. */
    void unmatchedRow(LinearLayout parent, final Draft d, final String line) {
        parent.addView(t("• " + line, 13, P.text, false), topMargin(6));
        LinearLayout r = row();
        r.addView(smallButton("🔗 " + tr("Link to…"), new View.OnClickListener() {
            public void onClick(View v) {
                ex.pickIngredient(tr("Which ingredient is this?"), new Extras.IngPick() {
                    public void picked(Ing g) { prefs.saveAlias(line, g.id, 0); resolveLine(d, line); }
                });
            }
        }));
        r.addView(space(6));
        r.addView(smallButton("＋ " + tr("New ingredient"), new View.OnClickListener() {
            public void onClick(View v) {
                ingredientSheet(null, Character.toUpperCase(Aliases.key(line).isEmpty() ? ' ' : Aliases.key(line).charAt(0)) + (Aliases.key(line).length() > 1 ? Aliases.key(line).substring(1) : ""),
                        new IngSaved() { public void saved(Ing g) { prefs.saveAlias(line, g.id, 0); resolveLine(d, line); } });
            }
        }));
        r.addView(space(6));
        r.addView(smallButton(tr("Skip"), new View.OnClickListener() {
            public void onClick(View v) { d.unmatched.remove(line); if (!d.skipped.contains(line)) d.skipped.add(line); show(true); }
        }));
        parent.addView(r, topMargin(2));
    }

    /** Re-reads an import line now that it has a link, and adds it to the draft. */
    void resolveLine(Draft d, String line) {
        Importer.Match m = Importer.match(line);
        if (m.id != null) {
            d.items.add(new Item(m.id, m.qty));
            if (m.guessed) d.guessed.add(line);
            toast(trf("Added %s", Data.name(Data.ING.get(m.id))));
        }
        d.unmatched.remove(line);
        show(true);
    }

    void pickIngredientForDraft() {
        final List<Ing> all = new ArrayList<Ing>(Data.ING.values());
        Collections.sort(all, new Comparator<Ing>() {
            public int compare(Ing a, Ing b) { return Data.name(a).compareToIgnoreCase(Data.name(b)); }
        });
        final List<Ing> shown = new ArrayList<Ing>(all);
        final List<String> names = new ArrayList<String>();
        for (Ing g : shown) names.add(Data.name(g));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);
        final EditText search = field("", tr("Search ingredients"), InputType.TYPE_CLASS_TEXT);
        box.addView(search);
        final ListView lv = new ListView(this);
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names);
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(360)));
        final AlertDialog dlg = dialog().setTitle(tr("Add ingredient")).setView(box).setNegativeButton(tr("Cancel"), null).create();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) {
                String q = e.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear(); names.clear();
                for (Ing g : all)
                    if (q.isEmpty() || g.name.toLowerCase(Locale.ROOT).contains(q) || g.nameIt.toLowerCase(Locale.ROOT).contains(q)) {
                        shown.add(g); names.add(Data.name(g));
                    }
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                dlg.dismiss();
                Ing g = shown.get(pos);
                askQty(g, null);
            }
        });
        dlg.show();
    }

    void askQty(final Ing g, final Item existing) {
        final EditText e = field(existing == null ? "" : Data.trim(existing.qty), "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        String unit = g.unit.equals("pc") ? tr("pieces") : g.unit;
        e.setHint(unit);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e);
        dialog().setTitle(Data.name(g) + " (" + unit + ")")
                .setView(box)
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int w) {
                        double q;
                        try { q = Double.parseDouble(e.getText().toString().replace(',', '.')); } catch (Exception ex) { toast(tr("Enter a number")); return; }
                        if (q <= 0) return;
                        if (existing != null) existing.qty = q;
                        else draft.items.add(new Item(g.id, q));
                        show(true);
                    }
                })
                .setNegativeButton(tr("Cancel"), null).show();
        e.requestFocus();
    }

    void saveDraft() {
        Draft d = draft;
        if (d.name.trim().isEmpty()) { toast(tr("Give the recipe a name")); return; }
        if (d.meals.isEmpty()) { toast(tr("Pick at least one meal")); return; }
        if (d.items.isEmpty()) { toast(tr("Add at least one ingredient")); return; }
        Recipe r = new Recipe();
        r.id = d.id != null ? d.id : "c_" + System.currentTimeMillis() + String.format(java.util.Locale.ROOT, "%04x", new java.security.SecureRandom().nextInt(0x10000)); // random tail: two phones never pick the same id offline
        r.name = d.name.trim();
        r.meals = d.meals;
        r.time = d.time;
        r.cuisine = d.cuisine != null && !d.cuisine.isEmpty() ? d.cuisine : "My recipe";
        r.forkOf = d.forkOf;
        String src = d.source == null ? "" : d.source.trim().replace("|", "/");
        r.source = src.isEmpty() ? null : src;
        r.pack = (d.cold ? "C" : "") + (d.reheat ? "W" : "");
        double norm = 2.0 / d.servings;
        for (Item it : d.items) r.items.add(new Item(it.id, it.qty * norm));
        for (String line : d.steps.split("\n")) if (!line.trim().isEmpty()) r.steps.add(line.trim().replace("|", "/"));
        for (String line : d.unmatched) if (!r.unverified.contains(line)) r.unverified.add(line);
        for (String line : d.skipped) if (!r.unverified.contains(line)) r.unverified.add(line);
        List<Recipe> mine = prefs.loadCustom();
        boolean replaced = false;
        for (int i = 0; i < mine.size(); i++) if (mine.get(i).id.equals(r.id)) { mine.set(i, r); replaced = true; }
        if (!replaced) mine.add(r);
        prefs.saveCustom(mine);
        Data.setCustom(mine);
        draft = null;
        detail = Data.BY_ID.get(r.id);
        detailServings = S.people;
        doneSteps.clear(); doneIngs.clear();
        show(false);
        toast(tr("Recipe saved"));
        final Recipe orig = r.forkOf == null ? null : Data.BY_ID.get(r.forkOf);
        if (!replaced && orig != null && !S.hidden.contains(orig.id))
            confirm(tr("Use your version in plans?"), trf("Basil will plan your version instead of the original %s. You can switch back any time from either recipe.", Data.name(orig)),
                    tr("Use mine"), new Runnable() {
                        public void run() { S.hidden.add(orig.id); prefs.saveSettings(S); toast(tr("Your version will be planned")); }
                    });
    }

}
