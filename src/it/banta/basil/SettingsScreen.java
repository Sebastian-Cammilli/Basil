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

/** Settings tab. */
abstract class SettingsScreen extends RecipeScreen {

    /* ================= SETTINGS ================= */


    /** A short list of topics, each on its own page (side by side when unfolded). */
    static final String[] TOPICS = {"diet", "week", "taste", "goals", "shops", "foods", "remind", "data", "look", "about"};
    static final int[] TOPIC_ICONS = {R.drawable.ic_leaf, R.drawable.ic_people, R.drawable.ic_heart, R.drawable.ic_goal, R.drawable.ic_shop, R.drawable.ic_box, R.drawable.ic_bell, R.drawable.ic_sync, R.drawable.ic_palette, R.drawable.ic_info};

    String topicName(int i) {
        switch (i) {
            case 0: return tr("Diet & allergies");
            case 1: return tr("Household & meals");
            case 2: return tr("Taste & planning");
            case 3: return tr("You & your goals");
            case 4: return tr("Shops, aisles & staples");
            case 5: return tr("My ingredients");
            case 6: return tr("Reminders");
            case 7: return tr("Sync & backup");
            case 8: return tr("Language & look");
            default: return tr("About");
        }
    }

    /** What's set now, so most questions are answered without opening the page. */
    String topicNow(int i) {
        List<String> l = new ArrayList<String>();
        switch (i) {
            case 0:
                for (String[] d : DIETS) if (d[0].equals(S.diet)) l.add(tr(d[1]));
                for (String[][] g : new String[][][]{ALLERGY, DONTEAT}) for (String[] x : g) if (S.excl.contains(x[0])) l.add(tr("no") + " " + tr(x[1]).toLowerCase(loc()));
                for (String[] x : RELIGION) if (S.religion.contains(x[0])) l.add(tr(x[1]));
                return join(l, " · ");
            case 1:
                List<String> wd = new ArrayList<String>();
                for (int d = 0; d < 7; d++) if (S.workDays.contains(d)) wd.add(day3(d));
                return people(S.people) + (wd.isEmpty() ? "" : " · " + tr("Work lunches") + ": " + join(wd, ", "));
            case 2:
                if (S.budget) l.add(tr("Prefer cheaper meals"));
                if (S.seasonal) l.add(tr("Prefer seasonal produce"));
                return l.isEmpty() ? tr("Cuisines, dislikes, how weeks are planned") : join(l, " · ");
            case 3: return trf("%d kcal a day", Nutrition.targets(S).kcal);
            case 4:
                for (String id : S.stores) if (Data.store(id) != null) l.add(Data.store(id).name);
                return l.isEmpty() ? tr("No shops yet") : join(l, ", ");
            case 5: return prefs.ownIngredients().isEmpty() ? tr("Foods Basil doesn't know yet") : String.valueOf(prefs.ownIngredients().size());
            case 6: return S.remindPrep || S.remindDinner || S.remindLead ? tr("On") : tr("Off");
            case 7:
                if (Sync.conflictPending(this)) return tr("Waiting for your choice");
                return Sync.last(this) > 0 ? trf("Last synced: %s", new SimpleDateFormat("d MMM HH:mm", loc()).format(new Date(Sync.last(this)))) : tr("No copy outside this phone yet");
            case 8: return (S.lang.equals("it") ? "Italiano" : S.lang.equals("en") ? "English" : tr("Automatic")) + " · " + tr(Pal.ACCENT_NAMES[Math.max(0, Math.min(Pal.ACCENT_NAMES.length - 1, S.accent))]);
            default: return "Basil " + BuildInfo.VERSION;
        }
    }

    void buildSettings(LinearLayout col) {
        if (!S.onboarded) { buildSetup(col); return; }
        final boolean two = side != null;
        int cur = Arrays.asList(TOPICS).indexOf(setTopic == null && two ? "diet" : setTopic);
        title(!two && cur >= 0 ? topicName(cur) : tr("Settings"), new View.OnClickListener() { public void onClick(View v) { goBack(); } });
        if (two || cur < 0) {
            LinearLayout c = card(col);
            c.setPadding(dp(6), dp(6), dp(6), dp(6));
            for (int i = 0; i < TOPICS.length; i++) {
                final int k = i;
                LinearLayout r = item(c, new View.OnClickListener() { public void onClick(View v) { setTopic = TOPICS[k]; show(false); } });
                r.setPadding(dp(8), dp(8), dp(8), dp(8));
                if (two && i == cur) r.setBackground(ripple(P.tint, 12));
                FrameLayout ic = new FrameLayout(this);
                ic.setBackground(round(P.tint, 12, 0));
                ic.addView(icon(TOPIC_ICONS[i], P.onTint, 20), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
                r.addView(ic, new LinearLayout.LayoutParams(dp(38), dp(38)));
                r.addView(space(12));
                LinearLayout tx = texts(topicName(i), true, topicNow(i), P.sub);
                if (tx.getChildCount() > 1) { ((TextView) tx.getChildAt(1)).setSingleLine(true); ((TextView) tx.getChildAt(1)).setEllipsize(android.text.TextUtils.TruncateAt.END); }
                r.addView(tx, weight());
                r.addView(icon(R.drawable.ic_next, P.sub, 16));
            }
        }
        if (cur < 0) return;
        LinearLayout w = two ? side : col;
        if (two) { TextView h = t(topicName(cur), 20, P.text, true); h.setPadding(dp(4), dp(4), 0, dp(2)); w.addView(h); }
        switch (cur) {
            case 0: setDiet(w); setAvoid(w); break;
            case 1: setWeek(w); break;
            case 2: setTaste(w); break;
            case 3: setGoals(w); break;
            case 4: setShops(w); setAisles(w); break;
            case 5: ownIngredientsCard(w); break;
            case 6: setRemind(w); break;
            case 7: setData(w); break;
            case 8: setLanguage(w); setLook(w); break;
            default: setAbout(w);
        }
        if (cur <= 4) {
            w.addView(ib(R.drawable.ic_sync, tr("Plan a new week"), BIG, new View.OnClickListener() { public void onClick(View v) { chooseWeek(); } }), topMargin(22));
            TextView n = t(tr("Changes apply the next time you plan a week.") + " " + tr("Locked meals are kept when you plan a new week."), 12, P.sub, false);
            n.setPadding(dp(4), dp(6), dp(4), 0);
            w.addView(n);
        }
    }

    /** First start: four short steps, with sensible answers already filled in. */
    void buildSetup(LinearLayout col) {
        setupStep = Math.max(0, Math.min(3, setupStep));
        String[] titles = {tr("Welcome to Basil"), tr("What do you eat?"), tr("Your week"), tr("Where do you shop?")};
        title(titles[setupStep], setupStep == 0 ? null : new View.OnClickListener() { public void onClick(View v) { goBack(); } });
        LinearLayout pr = row();
        for (int i = 0; i < 4; i++) {
            View v = new View(this);
            v.setBackground(round(i <= setupStep ? P.primary : P.line, 3, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(5), 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            pr.addView(v, lp);
        }
        pr.setContentDescription((setupStep + 1) + " / 4");
        col.addView(pr, topMargin(4));
        if (setupStep == 0) {
            col.addView(t(tr("Tell me how you eat and where you shop. I'll plan your week and build the shopping list."), 16, P.text, false), topMargin(18));
            setLanguage(col);
            section(col, tr("Already use Basil?"));
            col.addView(t(tr("Bring your plans, recipes and settings from a backup."), 13, P.sub, false));
            col.addView(ib(R.drawable.ic_box, tr("Import backup"), SMALL, new View.OnClickListener() { public void onClick(View v) { pickImportFile(); } }), wrapTop(8));
        } else if (setupStep == 1) setDiet(col);
        else if (setupStep == 2) setWeek(col);
        else setShops(col);
        col.addView(button(setupStep < 3 ? tr("Continue") : tr("Plan my week"), true, new View.OnClickListener() {
            public void onClick(View v) {
                if (setupStep < 3) { setupStep++; show(false); return; }
                S.onboarded = true;
                save();
                plan = Planner.generate(S, plan, rnd);
                prefs.savePlan(plan);
                prefs.saveChecked(new HashSet<String>());
                tab = 0; planDay = -1; setupStep = 0;
                show(false);
                toast(tr("Your week is planned"));
            }
        }), topMargin(26));
        if (setupStep > 0) {
            TextView n = t(tr("You can change all of this later in Settings."), 13, P.sub, false);
            n.setGravity(Gravity.CENTER);
            col.addView(n, topMargin(10));
        }
    }

    void pickImportFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_IMPORT); } catch (Exception e) { toast(tr("No app can open this")); }
    }

    void setLanguage(LinearLayout col) {
        section(col, tr("Language"));
        final String[][] langs = {{"auto", tr("Automatic")}, {"en", "English"}, {"it", "Italiano"}};
        FlowLayout lf = new FlowLayout(this, dp(8));
        for (final String[] l : langs) {
            TextView c = chip(l[1], S.lang.equals(l[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (S.lang.equals(l[0])) return;
                    S.lang = l[0]; save(); Strings.reset(); Strings.applyAppLocale(SettingsScreen.this, S.lang); keepAndRecreate();
                }
            });
            lf.addView(c);
        }
        col.addView(lf);
    }

    void setDiet(LinearLayout col) {
        section(col, tr("Diet"));
        final FlowLayout df = new FlowLayout(this, dp(8));
        for (final String[] d : DIETS) {
            TextView c = chip(tr(d[1]), S.diet.equals(d[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    S.diet = d[0]; save();
                    for (int i = 0; i < df.getChildCount(); i++) setChip((TextView) df.getChildAt(i), DIETS[i][0].equals(S.diet));
                }
            });
            df.addView(c);
        }
        col.addView(df);
        section(col, tr("Allergies & intolerances"));
        col.addView(toggleChips(ALLERGY, S.excl));
        col.addView(t(tr("Allergen filtering uses Basil's ingredient list only. Always check product labels for traces."), 12, P.sub, false), topMargin(6));
        section(col, tr("Don't eat"));
        col.addView(toggleChips(DONTEAT, S.excl));
        col.addView(t(tr("Nightshades = tomatoes, potatoes, peppers, aubergine and chilli."), 12, P.sub, false), topMargin(6));
        section(col, tr("Religious & cultural"));
        col.addView(toggleChips(RELIGION, S.religion));
        col.addView(t(tr("Halal-friendly leaves out pork (buy halal-certified meat). Kosher-style leaves out pork and shellfish and never mixes meat with dairy; it doesn't replace kashrut supervision."), 12, P.sub, false), topMargin(6));
        section(col, tr("Eating style"));
        col.addView(toggleChips(STYLES, S.style));
        col.addView(t(tr("Low-carb: little pasta, rice, bread or potato. Lighter: main meals up to 550 kcal. High-protein: 25 g+ protein per main meal."), 12, P.sub, false), topMargin(6));
    }

    void setAvoid(LinearLayout col) {
        section(col, tr("Ingredients you don't eat"));
        LinearLayout dc = card(col);
        dc.addView(t(namesOf(S.dislikes, tr("None")), 14, P.text, false));
        dc.addView(smallButton(tr("Choose…"), new View.OnClickListener() {
            public void onClick(View v) { pickIngredients(tr("Ingredients you don't eat"), S.dislikes); }
        }), wrapTop(8));
    }

    void setWeek(LinearLayout col) {
        section(col, tr("Household"));
        LinearLayout hc = card(col);
        LinearLayout hr = row();
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.addView(t(tr("People eating"), 15, P.text, false), weight());
        hr.addView(stepper(S.people, 1, 8, tr("person"), tr("people"), new Stepper() {
            public void set(int v) { S.people = v; save(); show(true); }
        }));
        hc.addView(hr);
        section(col, tr("Meals to plan"));
        FlowLayout mf = new FlowLayout(this, dp(8));
        final String[] mealIds = {"B", "A", "L", "E", "D"};
        for (final String m : mealIds) {
            final TextView c = chip(Data.mealName(m), mealOn(m));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    boolean on = !mealOn(m);
                    if (!on && S.meals().size() == 1) { toast(tr("Keep at least one meal")); return; }
                    setMeal(m, on);
                    setChip(c, on); save();
                }
            });
            mf.addView(c);
        }
        col.addView(mf);
        section(col, tr("Lunch at work"));
        col.addView(t(tr("On these days lunch is something you can pack and take with you."), 12, P.sub, false));
        final FlowLayout wf = new FlowLayout(this, dp(8));
        for (int d = 0; d < 7; d++) {
            final int dd = d;
            final TextView c = chip(Data.day(d).substring(0, 3), S.workDays.contains(d));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (S.workDays.contains(dd)) S.workDays.remove(dd); else S.workDays.add(dd);
                    setChip(c, S.workDays.contains(dd)); save();
                }
            });
            wf.addView(c);
        }
        col.addView(wf, topMargin(8));
        final FlowLayout mw = new FlowLayout(this, dp(8));
        final TextView micro = chip(tr("Microwave available"), !S.workCold);
        final TextView cold = chip(tr("Cold food only"), S.workCold);
        micro.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.workCold = false; setChip(micro, true); setChip(cold, false); save(); }
        });
        cold.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.workCold = true; setChip(micro, false); setChip(cold, true); save(); }
        });
        mw.addView(micro);
        mw.addView(cold);
        col.addView(mw, topMargin(8));
        LinearLayout wc = card(col);
        LinearLayout wr = row();
        wr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout wl = new LinearLayout(this);
        wl.setOrientation(LinearLayout.VERTICAL);
        wl.addView(t(tr("Packed lunches per day"), 15, P.text, false));
        wl.addView(t(tr("0 = I buy lunch at work"), 12, P.sub, false));
        wr.addView(wl, weight());
        wr.addView(stepper(S.workLunches, 0, 8, tr("lunch"), tr("lunches"), new Stepper() {
            public void set(int v) { S.workLunches = v; save(); show(true); }
        }));
        wc.addView(wr);
        FlowLayout lof = new FlowLayout(this, dp(8));
        final TextView lo = chip(tr("Cook extra at dinner for tomorrow's lunch"), S.leftovers && !S.batch);
        final TextView bt = chip(tr("Batch-cook: one dish for 2–3 work days"), S.batch);
        lo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.leftovers = !(S.leftovers && !S.batch); if (S.leftovers) S.batch = false; setChip(lo, S.leftovers && !S.batch); setChip(bt, S.batch); save(); }
        });
        bt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.batch = !S.batch; setChip(bt, S.batch); setChip(lo, S.leftovers && !S.batch); save(); }
        });
        final TextView kw = chip(tr("Prefer ingredients that keep (tins, grains, frozen)"), S.keepsWell);
        kw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.keepsWell = !S.keepsWell; setChip(kw, S.keepsWell); save(); }
        });
        lof.addView(lo);
        lof.addView(bt);
        lof.addView(kw);
        col.addView(lof, topMargin(8));
        section(col, tr("Max cooking time on weekdays"));
        final FlowLayout tf = new FlowLayout(this, dp(8));
        final int[] times = {20, 30, 45, 60, 0};
        for (final int tm : times) {
            TextView c = chip(tm == 0 ? tr("No limit") : tm + " min", S.weekdayMax == tm);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    S.weekdayMax = tm; save();
                    for (int i = 0; i < tf.getChildCount(); i++) setChip((TextView) tf.getChildAt(i), times[i] == S.weekdayMax);
                }
            });
            tf.addView(c);
        }
        col.addView(tf);
        col.addView(t(tr("Weekends can use longer recipes."), 12, P.sub, false), topMargin(6));
    }

    void setTaste(LinearLayout col) {
        section(col, tr("How weeks are planned"));
        FlowLayout bf = new FlowLayout(this, dp(8));
        final TextView bc = chip(tr("Prefer cheaper meals"), S.budget);
        bc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.budget = !S.budget; setChip(bc, S.budget); save(); }
        });
        bf.addView(bc);
        final TextView sc2 = chip(tr("Prefer seasonal produce"), S.seasonal);
        sc2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.seasonal = !S.seasonal; setChip(sc2, S.seasonal); save(); }
        });
        bf.addView(sc2);
        final TextView pf = chip(tr("Plan meals around what's at home"), S.planFromFridge);
        pf.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { S.planFromFridge = !S.planFromFridge; setChip(pf, S.planFromFridge); save(); } });
        bf.addView(pf);
        col.addView(bf);
        col.addView(t(tr("Seasonal means what's in season in Italy, e.g. no tomato salads in December."), 12, P.sub, false), topMargin(6));
        section(col, tr("Preferences"));
        LinearLayout pc2 = card(col);
        LinearLayout vr = row();
        vr.setGravity(Gravity.CENTER_VERTICAL);
        vr.addView(t(tr("Vegetarian days per week"), 15, P.text, false), weight());
        vr.addView(stepper(S.veggieDays, 0, 7, "", "", new Stepper() {
            public void set(int v) { S.veggieDays = v; save(); show(true); }
        }));
        pc2.addView(vr);
        LinearLayout fr = row();
        fr.setGravity(Gravity.CENTER_VERTICAL);
        fr.setPadding(0, dp(8), 0, 0);
        fr.addView(t(tr("Fish meals per week"), 15, P.text, false), weight());
        fr.addView(stepper(S.fishPerWeek, 0, 7, "", "", new Stepper() {
            public void set(int v) { S.fishPerWeek = v; save(); show(true); }
        }));
        pc2.addView(fr);
        FlowLayout spf = new FlowLayout(this, dp(8));
        final TextView sp = chip(tr("I love spicy food"), S.loveSpicy);
        sp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.loveSpicy = !S.loveSpicy; setChip(sp, S.loveSpicy); save(); }
        });
        spf.addView(sp);
        col.addView(spf, topMargin(8));
        List<String> cuisines = new ArrayList<String>();
        for (Recipe r : Data.RECIPES)
            if (!r.custom && !cuisines.contains(r.cuisine) && !r.cuisine.equals("Snack") && !r.cuisine.equals("Breakfast")) cuisines.add(r.cuisine);
        Collections.sort(cuisines);
        String[][] cz = new String[cuisines.size()][];
        for (int i = 0; i < cuisines.size(); i++) cz[i] = new String[]{cuisines.get(i), cuisines.get(i)};
        col.addView(t(tr("Cuisines I love"), 13, P.sub, false), topMargin(10));
        col.addView(toggleChips(cz, S.cuisinesLove), topMargin(4));
        col.addView(t(tr("Cuisines to avoid"), 13, P.sub, false), topMargin(10));
        col.addView(toggleChips(cz, S.cuisinesAvoid), topMargin(4));
        section(col, tr("Hidden recipes"));
        LinearLayout hcard = card(col);
        List<String> hn = new ArrayList<String>();
        for (String id : S.hidden) { Recipe hr2 = Data.BY_ID.get(id); if (hr2 != null) hn.add(Data.name(hr2)); }
        hcard.addView(t(hn.isEmpty() ? tr("None — use “Don't suggest” on a recipe to hide it") : join(hn, ", "), 14, P.text, false));
        if (!hn.isEmpty()) hcard.addView(smallButton(tr("Choose…"), new View.OnClickListener() {
            public void onClick(View v) { pickHidden(); }
        }), wrapTop(8));
    }

    void setGoals(LinearLayout col) {
        section(col, tr("Nutrition goals"));
        col.addView(t(tr("Used for your daily calorie target, the balance score and the Nutrition tab. All values are per person."), 12, P.sub, false));
        LinearLayout ng = card(col);
        FlowLayout sexf = new FlowLayout(this, dp(8));
        final String[][] sexes = {{"f", tr("Female")}, {"m", tr("Male")}, {"x", tr("Prefer not to say")}};
        for (final String[] sx : sexes) {
            TextView c = chip(sx[1], S.sex.equals(sx[0]));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { S.sex = sx[0]; save(); show(true); } });
            sexf.addView(c);
        }
        ng.addView(t(tr("Energy formula"), 13, P.sub, false));
        ng.addView(sexf, topMargin(4));
        ng.addView(numRow(tr("Age"), S.age, 14, 99, tr("years"), new Stepper() { public void set(int v) { S.age = v; save(); show(true); } }), topMargin(8));
        ng.addView(numRow(tr("Height"), S.heightCm, 120, 220, "cm", new Stepper() { public void set(int v) { S.heightCm = v; save(); show(true); } }));
        ng.addView(numRow(tr("Body weight"), S.weightKg, 35, 250, "kg", new Stepper() { public void set(int v) { S.weightKg = v; save(); show(true); } }));
        ng.addView(t(tr("Activity"), 13, P.sub, false), topMargin(8));
        FlowLayout actf = new FlowLayout(this, dp(8));
        final String[] acts = {tr("Mostly sitting"), tr("Lightly active"), tr("Active"), tr("Very active")};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            TextView c = chip(acts[i], S.activity == i);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { S.activity = k; save(); show(true); } });
            actf.addView(c);
        }
        ng.addView(actf, topMargin(4));
        if (S.fitness.equals("none")) {
            ng.addView(t(tr("Goal"), 13, P.sub, false), topMargin(8));
            FlowLayout gof = new FlowLayout(this, dp(8));
            final String[][] wg = {{"keep", tr("Keep my weight")}, {"lose", tr("Lose a little")}, {"gain", tr("Gain a little")}};
            for (final String[] g : wg) {
                TextView c = chip(g[1], S.weightGoal.equals(g[0]));
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { S.weightGoal = g[0]; save(); show(true); } });
                gof.addView(c);
            }
            ng.addView(gof, topMargin(4));
        }
        Nutrition.Targets nt = Nutrition.targets(S);
        String calc = trf("Estimated need ≈ %d kcal a day", Nutrition.estimateKcal(S));
        ng.addView(t(calc, 14, nt.custom ? P.sub : P.primary, true), topMargin(10));
        LinearLayout cr = row();
        cr.setGravity(Gravity.CENTER_VERTICAL);
        cr.addView(t(nt.custom ? trf("Using your own target: %d kcal", S.kcalCustom) : tr("Have a target from a doctor or dietitian?"), 13, P.text, false), weight());
        cr.addView(smallButton(nt.custom ? tr("Use estimate") : tr("Set my own"), new View.OnClickListener() {
            public void onClick(View v) {
                if (S.kcalCustom > 0) { S.kcalCustom = 0; save(); show(true); return; }
                final EditText e = field(String.valueOf(Nutrition.estimateKcal(S)), "kcal", InputType.TYPE_CLASS_NUMBER);
                FrameLayout box = new FrameLayout(SettingsScreen.this);
                box.setPadding(dp(20), dp(8), dp(20), 0);
                box.addView(e);
                dialog().setTitle(tr("Daily calorie target")).setView(box)
                        .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                try {
                                    int k = Integer.parseInt(e.getText().toString().trim());
                                    if (k < 1000 || k > 6000) { toast(tr("Enter a value between 1000 and 6000")); return; }
                                    S.kcalCustom = k; save(); show(true);
                                } catch (Exception ex) { toast(tr("Enter a number")); }
                            }
                        }).setNegativeButton(tr("Cancel"), null).show();
            }
        }));
        ng.addView(cr, topMargin(6));
        ng.addView(t(trf("Protein ≥ %d g · carbs %d–%d g · fat %d–%d g · fibre ≥ %d g · sugars ≤ %d g · salt ≤ 5 g · 5 portions of fruit & veg",
                Math.round(nt.protMin), Math.round(nt.carbLo), Math.round(nt.carbHi), Math.round(nt.fatLo), Math.round(nt.fatHi), Math.round(nt.fibreMin), Math.round(nt.sugarMax)), 12, P.sub, false), topMargin(6));
        final TextView balc = chip(tr("Balance each day when planning"), S.balanced);
        balc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.balanced = !S.balanced; setChip(balc, S.balanced); save(); }
        });
        ng.addView(balc, wrapTop(10));
        final TextView gapChip = chip(tr("Point out recurring gaps"), S.gapFlags);
        gapChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.gapFlags = !S.gapFlags; setChip(gapChip, S.gapFlags); save(); }
        });
        ng.addView(gapChip, wrapTop(8));
        if (Health.available()) {
            final TextView hm = chip(tr("Send logged meals & water to Samsung Health"), S.hcMeals);
            hm.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.hcMeals = !S.hcMeals; setChip(hm, S.hcMeals); save(); if (S.hcMeals && !Health.connected(SettingsScreen.this)) Health.request(SettingsScreen.this); }
            });
            ng.addView(hm, wrapTop(8));
            final TextView ha = chip(tr("Daily target follows my watch activity"), S.hcActivity);
            ha.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.hcActivity = !S.hcActivity; setChip(ha, S.hcActivity); save(); if (S.hcActivity && !Health.connected(SettingsScreen.this)) Health.request(SettingsScreen.this); }
            });
            ng.addView(ha, wrapTop(8));
            ng.addView(t(tr("With activity on, your target is your resting needs plus about 80% of the active calories your watch records, instead of the activity level above. Your plan still uses the activity level."), 11, P.sub, false), topMargin(4));
            final TextView td = chip(tr("Training and rest day targets"), S.trainingDays);
            td.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.trainingDays = !S.trainingDays; setChip(td, S.trainingDays); save(); if (S.trainingDays && !Health.connected(SettingsScreen.this)) Health.request(SettingsScreen.this); }
            });
            ng.addView(td, wrapTop(8));
            ng.addView(t(tr("On days your watch records a workout (20+ minutes, strength training or 350+ active kcal) Basil raises energy about 10% and protein to at least 1.6 g/kg (2 g/kg with a gym goal). On rest days, energy about 8% lower and protein at least 1.2 g/kg."), 11, P.sub, false), topMargin(4));
        }
        ng.addView(t(tr("Basil picks meals that together hit your targets for each day: enough protein, fruit & veg and fibre, not too much fat, sugar or salt."), 11, P.sub, false), topMargin(4));
        section(col, tr("Gym & fitness"));
        final String[][] goals = {{"none", tr("No goal")}, {"muscle", tr("Build muscle")}, {"cut", tr("Cutting (lean)")}};
        final FlowLayout gf = new FlowLayout(this, dp(8));
        for (final String[] g : goals) {
            TextView c = chip(g[1], S.fitness.equals(g[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { S.fitness = g[0]; save(); show(true); }
            });
            gf.addView(c);
        }
        col.addView(gf);
        if (!S.fitness.equals("none")) {
            LinearLayout wc2 = card(col);
            wc2.addView(t(trf("Daily protein target ≈ %d g (%s g per kg)", Math.round(S.proteinTarget()), S.fitness.equals("cut") ? "2.0" : "1.8"), 13, P.primary, true), topMargin(6));
            col.addView(t(tr("Meals are chosen for more protein; cutting also favours lighter dinners. 1.6–2.2 g of protein per kg is a common sports-nutrition range — not medical advice."), 12, P.sub, false), topMargin(6));
            if (!S.snackMorning && !S.snackEvening)
                col.addView(t(tr("Turn on snacks for an easy extra 15–30 g of protein a day."), 12, P.primary, false), topMargin(4));
        }
    }

    void setShops(LinearLayout col) {
        section(col, tr("Your supermarkets"));
        FlowLayout sf = new FlowLayout(this, dp(8));
        for (final Store st : Data.STORES) {
            final TextView c = chip(st.id.equals("naturasi") ? tr("NaturaSì (organic)") : st.name, S.stores.contains(st.id));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (S.stores.contains(st.id)) S.stores.remove(st.id); else S.stores.add(st.id);
                    setChip(c, S.stores.contains(st.id)); save();
                }
            });
            sf.addView(c);
        }
        col.addView(sf);
    }

    void setAisles(LinearLayout col) {
        section(col, tr("Always at home (left off the list)"));
        LinearLayout pc = card(col);
        pc.addView(t(namesOf(S.pantry, tr("Nothing")), 14, P.text, false));
        pc.addView(smallButton(tr("Choose…"), new View.OnClickListener() {
            public void onClick(View v) { pickIngredients(tr("Always at home"), S.pantry); }
        }), wrapTop(8));
        final TextView bk = chip(tr("Bulk-buy staples for 4 weeks"), S.bulkStaples);
        bk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { S.bulkStaples = !S.bulkStaples; setChip(bk, S.bulkStaples); save(); }
        });
        col.addView(bk, wrapTop(10));
        LinearLayout fb = fold(col, "aisles", tr("Shop aisle order"), tr("The shopping list follows this order."));
        if (fb == null) return;
        fb.addView(t(tr("Put the shopping list in the order you walk round your supermarket. Each shop can have its own order."), 12, P.sub, false));
        FlowLayout aisleChips = new FlowLayout(this, dp(8));
        List<String[]> profiles = new ArrayList<String[]>();
        profiles.add(new String[]{"", tr("All shops")});
        for (String id : S.stores) { Store st = Data.store(id); if (st != null) profiles.add(new String[]{id, st.name + (prefs.hasStoreAisles(id) ? " ✓" : "")}); }
        for (final String[] pr : profiles) {
            TextView c = chip(pr[1], aisleStore.equals(pr[0]));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { aisleStore = pr[0]; show(true); } });
            aisleChips.addView(c);
        }
        if (profiles.size() > 1) fb.addView(aisleChips, topMargin(4));
        Settings view = new Settings();
        view.aisleOrder = aisleStore.isEmpty() ? prefs.aisleOrder() : prefs.aisleOrder(aisleStore);
        final List<String> order = Shopping.categoryOrder(view);
        LinearLayout ac = box();
        fb.addView(ac, topMargin(4));
        for (int i = 0; i < order.size(); i++) {
            final int k = i;
            LinearLayout r = item(ac, null);
            r.addView(t((i + 1) + ".  " + tr(order.get(i)), 14, P.text, false), weight());
            View up = iconBtn(R.drawable.ic_down, tr("Move up") + " " + tr(order.get(i)), i > 0 ? P.primary : P.line, new View.OnClickListener() { public void onClick(View v) { moveAisle(order, k, -1); } });
            up.setRotation(180);
            r.addView(up);
            r.addView(iconBtn(R.drawable.ic_down, tr("Move down") + " " + tr(order.get(i)), i < order.size() - 1 ? P.primary : P.line, new View.OnClickListener() { public void onClick(View v) { moveAisle(order, k, 1); } }));
        }
        boolean custom = aisleStore.isEmpty() ? !prefs.aisleOrder().isEmpty() : prefs.hasStoreAisles(aisleStore);
        if (custom) ac.addView(smallButton(aisleStore.isEmpty() ? tr("Reset order") : tr("Use the order for all shops"), new View.OnClickListener() {
            public void onClick(View v) { prefs.saveAisleOrder(aisleStore, new ArrayList<String>()); prefs.applyKitchen(S); show(true); }
        }), wrapTop(8));
    }

    void setRemind(LinearLayout col) {
        section(col, tr("Reminders"));
        FlowLayout rf = new FlowLayout(this, dp(8));
        final TextView rp = chip(trf("Evening prep · %s", hhmm(S.prepTime)), S.remindPrep);
        rp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (S.remindPrep) { S.remindPrep = false; save(); Reminders.schedule(SettingsScreen.this); show(true); }
                else pickTime(S.prepTime, true);
            }
        });
        final TextView rdn = chip(trf("What's for dinner · %s", hhmm(S.dinnerTime)), S.remindDinner);
        rdn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (S.remindDinner) { S.remindDinner = false; save(); Reminders.schedule(SettingsScreen.this); show(true); }
                else pickTime(S.dinnerTime, false);
            }
        });
        rf.addView(rp);
        rf.addView(rdn);
        final TextView rl = chip(tr("Advance prep (soaking, marinating, thawing)"), S.remindLead);
        rl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                S.remindLead = !S.remindLead; setChip(rl, S.remindLead); save();
                if (S.remindLead && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
                Reminders.schedule(SettingsScreen.this);
            }
        });
        rf.addView(rl);
        col.addView(rf);
        col.addView(t(tr("Evening prep: what to pack or batch-cook for tomorrow and what to take out of the freezer. Dinner: tonight's meal and anything in the fridge to use up. Add the Basil widget to your home screen to see today's meals."), 12, P.sub, false), topMargin(6));
        if (S.remindPrep || S.remindDinner || S.remindLead || Sync.configured(this)) diagnosticsCard(col);
    }

    void setData(LinearLayout col) {
        // optional WebDAV sync
        LinearLayout wd = card(col);
        wd.addView(t(tr("WebDAV sync (optional)"), 15, P.text, true));
        wd.addView(t(tr("Keep a copy on your own cloud (Nextcloud, ownCloud, a NAS…). Nothing is sent anywhere unless you set this up."), 12, P.sub, false), topMargin(2));
        wd.addView(t(tr("To sync with Basil on iPhone, use the address the Basil server on your computer prints (…:8000/dav/), with user and password empty."), 12, P.sub, false), topMargin(2));
        final EditText wu = field(Sync.url(this), "https://cloud.example.com/remote.php/dav/files/you/Basil/", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText wn = field(Sync.user(this), tr("Username"), InputType.TYPE_CLASS_TEXT);
        final EditText wp = field("", Sync.configured(this) ? tr("Password (saved)") : tr("Password or app password"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        wd.addView(wu, topMargin(6)); wd.addView(wn); wd.addView(wp);
        final TextView wa = chip(tr("Sync automatically when Basil opens and closes"), Sync.auto(this));
        wa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { boolean on = !Sync.auto(SettingsScreen.this); Sync.setAuto(SettingsScreen.this, on); setChip(wa, on); }
        });
        wd.addView(wa, wrapTop(6));
        if (Sync.conflictPending(this)) {
            TextView cw = t("⚠ " + tr("The online backup changed on another device. Automatic upload is paused until you choose what to keep."), 12, P.warn, true);
            cw.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { syncUpload(false); } });
            wd.addView(cw, topMargin(6));
        }
        if (Sync.last(this) > 0) wd.addView(t(trf("Last synced: %s", new SimpleDateFormat("d MMM HH:mm", Data.it ? Locale.ITALIAN : Locale.UK).format(new Date(Sync.last(this)))), 11, P.sub, false), topMargin(4));
        FlowLayout wb = new FlowLayout(this, dp(8));
        // one button that decides: send this phone's changes, get the other phone's, or ask if both changed
        wb.addView(smallButton(tr("Sync now"), new View.OnClickListener() {
            public void onClick(View v) { syncNow(wu, wn, wp, 0); }
        }));
        wb.addView(smallButton(tr("Upload now"), new View.OnClickListener() {
            public void onClick(View v) { syncNow(wu, wn, wp, 1); }
        }));
        wb.addView(smallButton(tr("Restore from WebDAV"), new View.OnClickListener() {
            public void onClick(View v) { syncNow(wu, wn, wp, 2); }
        }));
        wd.addView(wb, topMargin(8));
        section(col, tr("Backup"));
        col.addView(t(tr("Save your settings, plans, notes and recipes to a file, e.g. before changing phone."), 12, P.sub, false));
        FlowLayout bkf = new FlowLayout(this, dp(8));
        bkf.addView(smallButton(tr("Export backup"), new View.OnClickListener() {
            public void onClick(View v) { askExportPassphrase(); }
        }));
        bkf.addView(smallButton(tr("Import backup"), new View.OnClickListener() {
            public void onClick(View v) { pickImportFile(); }
        }));
        col.addView(bkf, topMargin(8));
        col.addView(t(tr("Backups include your plans, food log, kitchen, prices, recipes, your own ingredients and settings (format 3). Older Basil backups can still be imported."), 11, P.sub, false), topMargin(4));
    }

    void setLook(LinearLayout col) {
        section(col, tr("Appearance"));
        final String[][] themes = {{"system", tr("System")}, {"light", tr("Light")}, {"dark", tr("Dark")}};
        FlowLayout thf = new FlowLayout(this, dp(8));
        for (final String[] th : themes) {
            TextView c = chip(th[1], S.theme.equals(th[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (S.theme.equals(th[0])) return;
                    S.theme = th[0]; save(); keepAndRecreate();
                }
            });
            thf.addView(c);
        }
        col.addView(thf);
        FlowLayout af = new FlowLayout(this, dp(8));
        for (int i = 0; i < Pal.ACCENTS.length; i++) {
            final int k = i;
            TextView c = chip(tr(Pal.ACCENT_NAMES[i]), S.accent == i);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(P.dark ? Pal.blend(Pal.ACCENTS[i], 0xFFFFFFFF, 0.45f) : Pal.ACCENTS[i]);
            dot.setStroke(dp(2), 0xFFFFFFFF);
            dot.setSize(dp(16), dp(16));
            c.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
            c.setCompoundDrawablePadding(dp(8));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (S.accent == k) return;
                    S.accent = k; save(); keepAndRecreate();
                }
            });
            af.addView(c);
        }
        col.addView(af, topMargin(10));
    }

    void setAbout(LinearLayout col) {
        LinearLayout c = card(col);
        c.addView(t("Basil " + BuildInfo.VERSION, 16, P.text, true));
        c.addView(t(trf("%d recipes · works offline", Data.RECIPES.size()), 14, P.sub, false), topMargin(2));
        c.addView(t(tr("Everything stays on this phone unless you set up sync."), 14, P.sub, false), topMargin(6));
        c.addView(t(tr("Basil is not a medical device and does not diagnose, treat, cure or prevent any medical condition. Ask a doctor or dietitian for medical or dietary advice."), 13, P.sub, false), topMargin(6));
        c.addView(smallButton(tr("Privacy policy"), new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(SettingsScreen.this, HealthRationale.class)); } }), wrapTop(8));
    }

    static String hhmm(int minutes) { return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60); }

    void moveAisle(List<String> order, int i, int dir) {
        int j = i + dir;
        if (j < 0 || j >= order.size()) return;
        Collections.swap(order, i, j);
        prefs.saveAisleOrder(aisleStore, new ArrayList<String>(order));
        prefs.applyKitchen(S);
        show(true);
    }

    void pickTime(int current, final boolean prep) {
        new android.app.TimePickerDialog(this, new android.app.TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(android.widget.TimePicker tp, int h, int m) {
                if (prep) { S.prepTime = h * 60 + m; S.remindPrep = true; }
                else { S.dinnerTime = h * 60 + m; S.remindDinner = true; }
                save();
                if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
                Reminders.schedule(SettingsScreen.this);
                toast(trf("Reminder set for %s", hhmm(h * 60 + m)));
                show(true);
            }
        }, current / 60, current % 60, true).show();
    }

    /** Theme and language need a fresh Activity; the saved state brings you back to the same place. */
    void keepAndRecreate() { recreate(); }

    boolean mealOn(String m) {
        return m.equals("B") ? S.breakfast : m.equals("A") ? S.snackMorning : m.equals("E") ? S.snackEvening : m.equals("L") ? S.lunch : S.dinner;
    }

    void setMeal(String m, boolean on) {
        if (m.equals("B")) S.breakfast = on; else if (m.equals("A")) S.snackMorning = on; else if (m.equals("E")) S.snackEvening = on;
        else if (m.equals("L")) S.lunch = on; else S.dinner = on;
    }

    /** Multi-select chips bound to a set of keys; labels are translated. */
    FlowLayout toggleChips(final String[][] items, final Set<String> target) {
        FlowLayout f = new FlowLayout(this, dp(8));
        for (final String[] e : items) {
            final TextView c = chip(tr(e[1]), target.contains(e[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (target.contains(e[0])) target.remove(e[0]); else target.add(e[0]);
                    setChip(c, target.contains(e[0])); save();
                }
            });
            f.addView(c);
        }
        return f;
    }

    void save() { prefs.saveSettings(S); }

    String namesOf(Set<String> ids, String none) {
        List<String> l = new ArrayList<String>();
        for (String id : ids) { Ing g = Data.ING.get(id); if (g != null) l.add(Data.name(g)); }
        return l.isEmpty() ? none : join(l, ", ");
    }

    void pickIngredients(String title, final Set<String> target) {
        final List<Ing> all = new ArrayList<Ing>(Data.ING.values());
        Collections.sort(all, new Comparator<Ing>() {
            public int compare(Ing a, Ing b) { return Data.name(a).compareToIgnoreCase(Data.name(b)); }
        });
        String[] names = new String[all.size()];
        final boolean[] on = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) { names[i] = Data.name(all.get(i)); on[i] = target.contains(all.get(i).id); }
        dialog().setTitle(title)
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int w, boolean c) { on[w] = c; }
                })
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        target.clear();
                        for (int i = 0; i < all.size(); i++) if (on[i]) target.add(all.get(i).id);
                        save();
                        show(true);
                    }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    void pickHidden() {
        final List<Recipe> all = new ArrayList<Recipe>();
        for (String id : S.hidden) { Recipe r = Data.BY_ID.get(id); if (r != null) all.add(r); }
        String[] names = new String[all.size()];
        final boolean[] on = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) { names[i] = Data.name(all.get(i)); on[i] = true; }
        dialog().setTitle(tr("Untick to suggest again"))
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int w, boolean c) { on[w] = c; }
                })
                .setPositiveButton(tr("Done"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        for (int i = 0; i < all.size(); i++) if (!on[i]) S.hidden.remove(all.get(i).id);
                        save();
                        show(true);
                    }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }


    /* ---------------- own ingredients ---------------- */

    interface IngSaved { void saved(Ing g); }

    void ownIngredientsCard(LinearLayout col) {
        LinearLayout c = card(col);
        c.addView(t(tr("Things Basil doesn't know yet. They work everywhere: recipes, the shopping list, prices, allergens and nutrition."), 12, P.sub, false), topMargin(2));
        for (final Ing g : prefs.ownIngredients()) {
            TextView r = t("• " + Data.name(g) + "  ·  " + Data.trim(g.pack) + " " + g.unit + "  ·  €" + String.format(Locale.ROOT, "%.2f", g.price), 14, P.text, false);
            r.setPadding(0, dp(6), 0, dp(6));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { ingredientSheet(g, null, null); } });
            r.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    confirm(tr("Delete this ingredient?"), tr("Recipes that use it will lose that line."), tr("Delete"), new Runnable() {
                        public void run() { prefs.deleteIngredient(g.id); Data.ING.remove(g.id); Data.setCustom(prefs.loadCustom()); show(true); }
                    });
                    return true;
                }
            });
            c.addView(r);
        }
        c.addView(smallButton(tr("Add an ingredient"), new View.OnClickListener() {
            public void onClick(View v) { ingredientSheet(null, "", new IngSaved() { public void saved(Ing g) { show(true); } }); }
        }), wrapTop(6));
        if (!Aliases.USER.isEmpty()) {
            c.addView(t(tr("Your links (tap to remove)"), 13, P.text, true), topMargin(10));
            for (final java.util.Map.Entry<String, String[]> e : new java.util.ArrayList<java.util.Map.Entry<String, String[]>>(Aliases.USER.entrySet())) {
                Ing g = Data.ING.get(e.getValue()[0]);
                TextView r = t("“" + e.getKey() + "” → " + (g == null ? e.getValue()[0] : Data.name(g)), 13, P.sub, false);
                r.setPadding(0, dp(4), 0, dp(4));
                r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { prefs.deleteAlias(e.getKey()); show(true); } });
                c.addView(r);
            }
        }
    }

    /** Create (g == null, name prefilled) or edit one of the user's ingredients. */
    void ingredientSheet(final Ing edit, String name, final IngSaved done) {
        final Ing g = edit != null ? edit : new Ing();
        if (edit == null) { g.name = name == null ? "" : name; g.unit = "g"; g.pack = 500; g.cat = "Other"; g.flags = ""; }
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        final EditText nm = field(g.name, tr("Name"), android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        b.addView(nm);
        final EditText nmIt = field(g.nameIt != null && !g.nameIt.equals(g.name) ? g.nameIt : "", tr("Italian name (optional)"), android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        b.addView(nmIt, topMargin(4));

        b.addView(t(tr("Aisle"), 13, P.sub, true), topMargin(10));
        final String[] cat = {g.cat};
        final FlowLayout cats = new FlowLayout(this, dp(6));
        final java.util.List<TextView> catChips = new java.util.ArrayList<TextView>();
        for (final String cn : Data.CATS) {
            final TextView ch = chip(tr(cn), cn.equals(cat[0]));
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { cat[0] = cn; for (int i = 0; i < catChips.size(); i++) setChip(catChips.get(i), Data.CATS[i].equals(cn)); }
            });
            catChips.add(ch); cats.addView(ch);
        }
        b.addView(cats, topMargin(4));

        b.addView(t(tr("Sold by"), 13, P.sub, true), topMargin(10));
        final String[] unit = {g.unit};
        final String[] units = {"g", "ml", "pc"};
        final String[] unitNames = {tr("weight (g)"), tr("volume (ml)"), tr("pieces")};
        LinearLayout ur = row();
        final TextView[] uc = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int k = i;
            uc[i] = chip(unitNames[i], units[i].equals(unit[0]));
            uc[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { unit[0] = units[k]; for (int j = 0; j < 3; j++) setChip(uc[j], j == k); } });
            ur.addView(uc[i]); ur.addView(space(6));
        }
        b.addView(ur, topMargin(4));

        final EditText pack = numField(g.pack, tr("pack size"));
        final EditText price = numField(g.price, "€");
        b.addView(labelled(tr("Pack size (in g, ml or pieces)"), pack), topMargin(8));
        b.addView(labelled(tr("Pack price (€)"), price), topMargin(4));

        b.addView(t(tr("Nutrition per 100 g/ml, or per piece (optional)"), 13, P.sub, true), topMargin(10));
        final EditText kc = numField(g.kcal, "kcal"), pr = numField(g.prot, "g"), ca = numField(g.carb, "g"), fa = numField(g.fat, "g"),
                fi = numField(g.fibre, "g"), su = numField(g.sugar, "g"), sa = numField(g.salt, "g");
        b.addView(labelled(tr("Energy (kcal)"), kc));
        b.addView(labelled(tr("Protein"), pr));
        b.addView(labelled(tr("Carbs"), ca));
        b.addView(labelled(tr("Fat"), fa));
        b.addView(labelled(tr("Fibre"), fi));
        b.addView(labelled(tr("Sugars"), su));
        b.addView(labelled(tr("Salt"), sa));

        b.addView(t(tr("Contains / is"), 13, P.sub, true), topMargin(10));
        final StringBuilder flags = new StringBuilder(g.flags == null ? "" : g.flags);
        String[][] fl = concat(new String[][]{{"M", "Meat"}, {"H", "Honey"}}, EXCL);
        FlowLayout ff = new FlowLayout(this, dp(6));
        for (final String[] f : fl) {
            final TextView ch = chip(tr(f[1]), flags.indexOf(f[0]) >= 0);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    int i = flags.indexOf(f[0]);
                    if (i >= 0) flags.deleteCharAt(i); else flags.append(f[0]);
                    setChip(ch, flags.indexOf(f[0]) >= 0);
                }
            });
            ff.addView(ch);
        }
        b.addView(ff, topMargin(4));
        b.addView(t(tr("Allergens matter: Basil uses these to keep the ingredient out of plans that exclude them."), 11, P.sub, false), topMargin(4));

        sheet(edit == null ? tr("New ingredient") : tr("Edit ingredient"), b, tr("Save"), new Runnable() {
            public void run() {
                String n = nm.getText().toString().trim();
                if (n.isEmpty()) { toast(tr("Give it a name")); return; }
                if (edit == null) g.id = Aliases.newId(n, Data.ING);
                g.name = n;
                String it = nmIt.getText().toString().trim();
                g.nameIt = it.isEmpty() ? n : it;
                g.cat = cat[0]; g.unit = unit[0];
                g.pack = Math.max(0.01, parseNum(pack, unit[0].equals("pc") ? 1 : 500));
                g.price = Math.max(0, parseNum(price, 0));
                g.kcal = parseNum(kc, 0); g.prot = parseNum(pr, 0); g.carb = parseNum(ca, 0); g.fat = parseNum(fa, 0);
                g.fibre = parseNum(fi, 0); g.sugar = parseNum(su, 0); g.salt = parseNum(sa, 0);
                g.fv = g.cat.equals("Produce") ? (g.unit.equals("pc") ? 80 : 100) : 0;
                // keep diet flags consistent: meat/fish imply not vegetarian
                g.flags = flags.toString();
                try {
                    prefs.saveIngredient(g);
                    if (done != null) done.saved(g);
                    else show(true);
                } catch (Exception e) { toast(tr("Couldn't save")); }
            }
        });
    }

    View labelled(String label, EditText e) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(t(label, 14, P.text, false), weight());
        r.addView(e);
        return r;
    }

    /** mode: 0 = smart sync, 1 = upload, 2 = restore. */
    void syncNow(final EditText u, final EditText n, final EditText p, final int mode) {
        final String url = u.getText().toString().trim();
        int check = SyncLogic.addressCheck(url, Sync.httpOkHost(this));
        if (check == SyncLogic.REFUSE) {
            toast(url.toLowerCase(Locale.ROOT).startsWith("http://") ? tr("Plain http:// is only allowed on your home network. Use https://") : tr("Enter the WebDAV folder address (https://…)"));
            return;
        }
        if (check == SyncLogic.NEED_CONFIRM) {
            final String host = SyncLogic.host(url);
            confirm(tr("Use plain http?"), trf("%s looks like a device on your own network. Without https your password travels unencrypted, so only do this at home or over a VPN.", host), tr("Allow on this network"), new Runnable() {
                public void run() { Sync.confirmHttp(SettingsScreen.this, host); syncNow(u, n, p, mode); }
            });
            return;
        }
        String pass = p.getText().toString();
        Sync.save(this, url, n.getText().toString(), pass.isEmpty() ? null : pass, Sync.auto(this));
        if (mode == 1) syncUpload(false); else if (mode == 2) syncRestore(); else syncSmart(false);
    }

    /** Why a reminder might not arrive: the phone settings that stop it, each with a way to fix it. */
    void diagnosticsCard(LinearLayout col) {
        LinearLayout c = card(col);
        c.addView(t(tr("Reminder check"), 15, P.text, true));
        boolean notif = android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && !nm.areNotificationsEnabled()) notif = false;
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean battery = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        long next = Reminders.nextAt(S, System.currentTimeMillis());
        SimpleDateFormat df = new SimpleDateFormat("EEE d MMM HH:mm", Data.it ? Locale.ITALIAN : Locale.UK);
        c.addView(t((notif ? "✓ " : "⚠ ") + (notif ? tr("Notifications allowed") : tr("Notifications are off for Basil")), 13, notif ? P.text : P.warn, false), topMargin(6));
        if (!notif) c.addView(smallButton(tr("Open notification settings"), new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())); }
                catch (Exception e) { toast(tr("No app can open this")); }
            }
        }), wrapTop(4));
        c.addView(t((battery ? "✓ " : "• ") + (battery ? tr("Battery saving won't delay reminders") : tr("Battery saving may delay reminders by a few minutes on some phones")), 13, P.text, false), topMargin(6));
        if (!battery) c.addView(smallButton(tr("Battery settings"), new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                catch (Exception e) { toast(tr("No app can open this")); }
            }
        }), wrapTop(4));
        if (!Timers.precise(this)) {
            c.addView(t("• " + tr("Kitchen timers may ring a few minutes late when Basil is closed"), 13, P.text, false), topMargin(6));
            c.addView(smallButton(tr("Allow exact timers"), new View.OnClickListener() { public void onClick(View v) { openPreciseTimers(); } }), wrapTop(4));
        }
        c.addView(t((next > 0 ? trf("Next reminder: %s", df.format(new Date(next))) : tr("No daily reminders on")), 13, P.text, false), topMargin(6));
        if (Sync.configured(this)) {
            long last = Sync.last(this);
            c.addView(t((last > 0 ? trf("Last sync: %s", df.format(new Date(last))) : tr("Not synced yet")) + (Sync.conflictPending(this) ? "  ·  ⚠️ " + tr("waiting for you to choose") : ""), 13, P.text, false), topMargin(6));
        }
        c.addView(t(trf("Basil %s · database v%d", BuildInfo.VERSION, Db.VERSION), 11, P.sub, false), topMargin(6));
    }

    /** Optional passphrase for the backup file (BackupCrypto: works on Basil for iPhone too). */
    void askExportPassphrase() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(4), dp(20), 0);
        box.addView(t(tr("A passphrase encrypts the file, so it's safe to keep in the cloud or send to yourself. Without it the file can't be opened: Basil can't recover it."), 13, P.sub, false));
        final EditText p1 = field("", tr("Passphrase"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText p2 = field("", tr("Repeat passphrase"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(p1, topMargin(8));
        box.addView(p2, topMargin(6));
        final AlertDialog d = dialog().setTitle(tr("Export backup")).setView(box)
                .setPositiveButton(tr("Encrypt and export"), null)
                .setNeutralButton(tr("Without passphrase"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) { exportPass = null; pickExportFile(); }
                })
                .setNegativeButton(tr("Cancel"), null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface di) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        String a = p1.getText().toString(), b2 = p2.getText().toString();
                        if (a.length() < 6) { p1.setError(tr("At least 6 characters")); return; }
                        if (!a.equals(b2)) { p2.setError(tr("The two passphrases differ")); return; }
                        exportPass = a;
                        d.dismiss();
                        pickExportFile();
                    }
                });
            }
        });
        d.show();
    }

    void pickExportFile() {
        getSharedPreferences("basil", MODE_PRIVATE).edit().putBoolean("exportEncrypt", exportPass != null).apply();
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "basil-backup-" + new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()) + (exportPass != null ? "-locked" : "") + ".json");
        try { startActivityForResult(i, REQ_EXPORT); } catch (Exception e) { toast(tr("No app can open this")); }
    }

    /** Asks for the passphrase of an encrypted backup, then calls back with the plain backup text. */
    void askImportPassphrase(final String enc, final OnText then) {
        final EditText p = field("", tr("Passphrase"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(4), dp(20), 0);
        box.addView(p, new LinearLayout.LayoutParams(-1, -2));
        dialog().setTitle(tr("This backup is locked")).setView(box)
                .setPositiveButton(tr("Open"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) {
                        final String pass = p.getText().toString();
                        syncJob(tr("Unlocking…"), new SyncStep() { public Object run() throws Exception { return BackupCrypto.decrypt(enc, pass); } },
                                new SyncDone() { public void done(Object r) { then.text((String) r); } });
                    }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    interface OnText { void text(String s); }

    /** Runs a sync step off the main thread; the result comes back on it. */
    interface SyncStep { Object run() throws Exception; }
    interface SyncDone { void done(Object result); }

    void syncJob(String busy, final SyncStep step, final SyncDone done) {
        toast(busy);
        new Thread(new Runnable() {
            public void run() {
                Object r = null; Exception err = null;
                try { r = step.run(); } catch (Exception e) { err = e; }
                final Object fr = r; final Exception fe = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (fe instanceof Sync.Conflict) { syncConflict((Sync.Conflict) fe); return; }
                        if (fe instanceof BackupCrypto.WrongPassphrase) { toast(tr("Wrong passphrase")); return; }
                        if (fe != null) {
                            String m = fe.getMessage() == null ? fe.getClass().getSimpleName() : fe.getMessage();
                            if (fe instanceof java.net.ConnectException || fe instanceof java.net.SocketTimeoutException || fe instanceof java.net.NoRouteToHostException
                                    || fe instanceof java.net.UnknownHostException)
                                m = tr("Couldn't reach the sync server. Check that the computer or NAS is on, that Basil's server is running, and that this phone is on the same Wi-Fi or hotspot.") + "\n\n" + m;
                            dialog().setTitle(tr("WebDAV sync failed")).setMessage(m).setPositiveButton("OK", null).show();
                            return;
                        }
                        done.done(fr);
                    }
                });
            }
        }).start();
    }

    void syncUpload(final boolean force) {
        syncJob(tr("Uploading…"), new SyncStep() { public Object run() throws Exception { Sync.upload(SettingsScreen.this, force); return null; } },
                new SyncDone() { public void done(Object r) { toast(tr("Backup uploaded")); show(true); } });
    }

    /** Same rules as Basil for iPhone (SyncLogic.decide). quiet = automatic: only asks when there's something to get. */
    void syncSmart(final boolean quiet) {
        final String[] remote = new String[1];
        SyncStep step = new SyncStep() { public Object run() throws Exception { return Sync.decide(SettingsScreen.this, remote); } };
        SyncDone done = new SyncDone() {
            public void done(Object r) {
                int d = (Integer) r;
                if (d == SyncLogic.UPLOAD) syncUpload(false);
                else if (d == SyncLogic.NOTHING) { if (!quiet) toast(tr("Already in sync")); }
                else if (d == SyncLogic.DOWNLOAD) {
                    if (!quiet) applyRemote(false);
                    else confirm(tr("Newer Basil data"), tr("The other phone changed things since this one last synced. Get them now?"), tr("Get them"), new Runnable() {
                        public void run() { applyRemote(false); }
                    });
                } else syncMerge();
            }
        };
        if (quiet) {
            new Thread(new Runnable() {
                public void run() {
                    try {
                        final Object r = Sync.decide(SettingsScreen.this, remote);
                        if ((Integer) r == SyncLogic.CONFLICT) {
                            // both phones changed: merge quietly when nothing clashes, otherwise leave it for "Sync now"
                            final Sync.Merged m = Sync.prepareMerge(SettingsScreen.this);
                            if (!m.result.clashes.isEmpty()) return;
                            runOnUiThread(new Runnable() { public void run() { commitMerge(m, tr("Merged the changes from both phones")); } });
                            return;
                        }
                        runOnUiThread(new Runnable() { public void run() { if ((Integer) r == SyncLogic.DOWNLOAD || (Integer) r == SyncLogic.NOTHING) done(r); } });
                    } catch (Exception ignored) { }
                }
                void done(Object r) { if ((Integer) r == SyncLogic.DOWNLOAD) confirm(tr("Newer Basil data"), tr("The other phone changed things since this one last synced. Get them now?"), tr("Get them"), new Runnable() { public void run() { applyRemote(false); } }); }
            }).start();
            return;
        }
        syncJob(tr("Checking…"), step, done);
    }

    /** Both phones changed: merge by table and record; ask only when the same thing changed on both. */
    void syncMerge() {
        syncJob(tr("Merging…"), new SyncStep() { public Object run() throws Exception { return Sync.prepareMerge(SettingsScreen.this); } },
                new SyncDone() {
                    public void done(Object o) {
                        final Sync.Merged m = (Sync.Merged) o;
                        if (m.result.clashes.isEmpty()) { commitMerge(m, tr("Merged the changes from both phones")); return; }
                        String from = m.device.isEmpty() ? tr("another device") : m.device;
                        java.util.Set<String> tabs = new java.util.LinkedHashSet<String>();
                        for (String c : m.result.clashes) tabs.add(clashName(c.substring(0, c.indexOf(':'))));
                        final String[] opts = {tr("Merge: this phone wins where both changed"), tr("Merge: the other phone wins where both changed"),
                                tr("Keep this phone's data (replace the online backup)"), tr("Keep the online backup (replace this phone's data)")};
                        dialog().setTitle(trf("%d changes clash with %s", m.result.clashes.size(), from))
                                .setItems(opts, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int which) {
                                        if (which == 0) commitMerge(m, tr("Merged the changes from both phones"));
                                        else if (which == 1) {
                                            try {
                                                // re-merge with the roles swapped: the other phone's version wins the clashes
                                                org.json.JSONObject remote = Migration.upgradeBackup(new org.json.JSONObject(m.remoteText), System.currentTimeMillis());
                                                SyncMerge.Result r = SyncMerge.merge(Sync.base(SettingsScreen.this), remote.getJSONObject("tables"), Sync.localTables(SettingsScreen.this));
                                                m.result = r; m.result.changedLocal = true;
                                                commitMerge(m, tr("Merged the changes from both phones"));
                                            } catch (Exception e) { toast(tr("Couldn't merge")); }
                                        }
                                        else if (which == 2) syncUpload(true);
                                        else applyRemote(false);
                                    }
                                })
                                .setNegativeButton(tr("Cancel"), null).show();
                        toast(trf("Both changed: %s", android.text.TextUtils.join(", ", tabs)));
                    }
                });
    }

    String clashName(String table) {
        if (table.equals("plan") || table.equals("past_plans")) return tr("Plan");
        if (table.equals("checked") || table.equals("extras") || table.equals("own_prices") || table.equals("aisle_order") || table.equals("receipts")) return tr("Shopping list");
        if (table.equals("fridge") || table.equals("freezer") || table.equals("waste")) return tr("Kitchen");
        if (table.equals("food_log") || table.equals("water") || table.equals("weights")) return tr("Nutrition");
        if (table.equals("meta")) return tr("Settings");
        return tr("Recipes");
    }

    void commitMerge(final Sync.Merged m, final String msg) {
        syncJob(tr("Uploading…"), new SyncStep() { public Object run() throws Exception { Sync.commitMerge(SettingsScreen.this, m); return null; } },
                new SyncDone() {
                    public void done(Object r) {
                        toast(msg);
                        if (m.result.changedLocal) {
                            S = prefs.loadSettings();
                            prefs.applyIngredients();
                            Data.setCustom(prefs.loadCustom());
                            Strings.reset();
                            recreate();
                        } else show(true);
                    }
                });
    }

    /** Downloads the server copy and replaces this phone's data with it (the server keeps the previous version). */
    void applyRemote(final boolean ask) {
        final String[] etag = new String[1];
        syncJob(tr("Downloading…"), new SyncStep() { public Object run() throws Exception { return Sync.download(SettingsScreen.this, etag); } },
                new SyncDone() {
                    public void done(Object text) {
                        try {
                            String from = new org.json.JSONObject((String) text).optString("device", "");
                            prefs.importAll((String) text);
                            Sync.markRestored(SettingsScreen.this, etag[0]);
                            S = prefs.loadSettings();
                            prefs.applyIngredients();
                            Data.setCustom(prefs.loadCustom());
                            Strings.reset();
                            toast(trf("Synced: got the newer data from %s", from.isEmpty() ? tr("another device") : from));
                            recreate();
                        } catch (Exception e) { toast(tr("This isn't a Basil backup file")); }
                    }
                });
    }

    /** On opening Basil with automatic sync on: offer the other phone's newer data (never overwrites silently). */
    void autoSyncOnOpen() {
        if (Sync.auto(this) && Sync.configured(this) && !Sync.conflictPending(this)) syncSmart(true);
    }

    void syncRestore() {
        final String[] etag = new String[1];
        syncJob(tr("Downloading…"), new SyncStep() { public Object run() throws Exception { return Sync.download(SettingsScreen.this, etag); } },
                new SyncDone() {
                    public void done(final Object text) {
                        confirm(tr("Restore this backup?"), tr("It replaces everything currently in Basil: settings, plan, list, notes and your recipes."), tr("Restore"), new Runnable() {
                            public void run() {
                                try {
                                    prefs.importAll((String) text);
                                    Sync.markRestored(SettingsScreen.this, etag[0]);
                                    S = prefs.loadSettings();
                                    prefs.applyIngredients();
            Data.setCustom(prefs.loadCustom());
                                    Strings.reset();
                                    toast(tr("Backup restored"));
                                    recreate();
                                } catch (Exception e) { toast(tr("This isn't a Basil backup file")); }
                            }
                        });
                    }
                });
    }

    /** The remote backup changed since this phone last synced: let the user choose instead of overwriting. */
    void syncConflict(Sync.Conflict c) {
        String from = c.remoteDevice.isEmpty() ? tr("another device") : c.remoteDevice;
        String when = c.remoteCreated > 0 ? new SimpleDateFormat("d MMM HH:mm", Data.it ? Locale.ITALIAN : Locale.UK).format(new Date(c.remoteCreated)) : "?";
        final String[] opts = {tr("Merge both phones' changes"), tr("Keep this phone's data (replace the online backup)"), tr("Keep the online backup (replace this phone's data)"), tr("Save this phone's data as a separate copy")};
        dialog().setTitle(tr("The online backup changed"))
                .setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) syncMerge();
                        else if (which == 1) syncUpload(true);
                        else if (which == 2) syncRestore();
                        else syncJob(tr("Uploading…"), new SyncStep() { public Object run() throws Exception { return Sync.uploadCopy(SettingsScreen.this); } },
                                new SyncDone() { public void done(Object name) { toast(trf("Saved as %s", name)); } });
                    }
                })
                .setNegativeButton(tr("Cancel"), null)
                .show();
        toast(trf("Changed by %s on %s", from, when));
    }
}
