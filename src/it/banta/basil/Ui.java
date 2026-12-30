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

/** Shared state and the small view toolkit every screen uses. */
abstract class Ui extends Activity {

    static final String[][] DIETS = {{"omnivore", "Everything"}, {"pescatarian", "Pescatarian"}, {"vegetarian", "Vegetarian"}, {"vegan", "Vegan"}};
    static final String[][] ALLERGY = {{"G", "Gluten"}, {"D", "Dairy / lactose"}, {"E", "Eggs"}, {"K", "Peanuts"}, {"N", "Tree nuts"}, {"Z", "Sesame"}, {"Y", "Soy"}, {"F", "Fish & seafood"}, {"S", "Shellfish & molluscs"}, {"C", "Celery"}};
    static final String[][] DONTEAT = {{"P", "Pork"}, {"B", "Beef"}, {"O", "Onion & garlic"}, {"U", "Mushrooms"}, {"T", "Nightshades"}, {"X", "Spicy food"}};
    static final String[][] EXCL = concat(ALLERGY, DONTEAT);
    static final String[][] RELIGION = {{"halal", "Halal-friendly"}, {"kosher", "Kosher-style"}};
    static final String[][] STYLES = {{"lowcarb", "Low-carb"}, {"light", "Lighter meals"}, {"protein", "High-protein"}};

    static String[][] concat(String[][] a, String[][] b) {
        String[][] o = new String[a.length + b.length][];
        System.arraycopy(a, 0, o, 0, a.length);
        System.arraycopy(b, 0, o, a.length, b.length);
        return o;
    }

    static String dietName(String id) { for (String[] d : DIETS) if (d[0].equals(id)) return tr(d[1]); return id; }
    static String exclName(String id) { for (String[] d : EXCL) if (d[0].equals(id)) return tr(d[1]); return id; }

    Prefs prefs;
    Settings S;
    Plan plan;
    Pal P;
    final Random rnd = new Random();

    FrameLayout content;
    ScrollView scroll;
    TextView[] navItems = new TextView[6];
    NutriScreen nu;
    Extras ex;
    int tab = 0;
    Recipe detail;
    int detailServings;
    int detailReturnScroll;
    int restoreScroll = -1;
    final Set<Integer> doneSteps = new HashSet<Integer>();
    final Set<String> doneIngs = new HashSet<String>();
    String[] undoSnap;
    TextView undoBar;
    final Handler handler = new Handler();
    View todayView;
    Draft draft;
    /** Second pane on wide windows (null on phones). Screens put secondary content here via side(col). */
    LinearLayout side;
    LinearLayout side(LinearLayout col) { return side != null && detail == null ? side : col; }
    /** Food-log refs, loaded once per render (cleared by show()). */
    Set<String> loggedRefsCache;
    Set<String> loggedRefs() {
        if (loggedRefsCache == null) {
            loggedRefsCache = new HashSet<String>();
            for (Nutrition.Entry e : prefs.foodLog()) if (e.ref != null) loggedRefsCache.add(e.ref);
        }
        return loggedRefsCache;
    }
    String aisleStore = ""; // aisle-order profile being edited in Settings
    double scaleOverride;      // recipe scaled from an ingredient amount (0 = use servings)
    String cookRid;      // recipe open in Cook mode
    int cookStep;
    boolean onlyMine = false, onlyReady = false, onlyBalanced = false;
    static final int REQ_EXPORT = 41, REQ_IMPORT = 42, REQ_NOTIFY = 52;
    /** Passphrase chosen for the backup being exported (only until the file is written). */
    String exportPass;

    /** Recipe being created or edited. Quantities are for draft.servings. */
    static class Draft {
        String id, name = "", meals = "LD", steps = "";
        int time = 30, servings = 2;
        boolean cold, reheat;
        String source = "";
        String forkOf, cuisine;   // duplicated from a built-in recipe
        final List<Item> items = new ArrayList<Item>();
        final List<String> unmatched = new ArrayList<String>(), guessed = new ArrayList<String>();
        /** Lines skipped or still unread when saved: kept on the recipe as "allergens not checked". */
        final List<String> skipped = new ArrayList<String>();

        /** Survives process death through the saved-instance Bundle. */
        String toJson() {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("id", id == null ? "" : id); o.put("name", name); o.put("meals", meals); o.put("steps", steps);
                o.put("time", time); o.put("servings", servings); o.put("cold", cold); o.put("reheat", reheat); o.put("source", source);
                if (forkOf != null) o.put("forkOf", forkOf);
                if (cuisine != null) o.put("cuisine", cuisine);
                org.json.JSONArray it = new org.json.JSONArray();
                for (Item x : items) { org.json.JSONArray e = new org.json.JSONArray(); e.put(x.id); e.put(x.qty); it.put(e); }
                o.put("items", it);
                o.put("unmatched", new org.json.JSONArray(unmatched)); o.put("guessed", new org.json.JSONArray(guessed)); o.put("skipped", new org.json.JSONArray(skipped));
                return o.toString();
            } catch (Exception e) { return null; }
        }

        static Draft fromJson(String s) {
            try {
                org.json.JSONObject o = new org.json.JSONObject(s);
                Draft d = new Draft();
                d.id = o.optString("id", ""); if (d.id.isEmpty()) d.id = null;
                d.name = o.optString("name", ""); d.meals = o.optString("meals", "LD"); d.steps = o.optString("steps", "");
                d.time = o.optInt("time", 30); d.servings = o.optInt("servings", 2); d.cold = o.optBoolean("cold"); d.reheat = o.optBoolean("reheat");
                d.source = o.optString("source", "");
                if (o.has("forkOf")) d.forkOf = o.optString("forkOf");
                if (o.has("cuisine")) d.cuisine = o.optString("cuisine");
                org.json.JSONArray it = o.optJSONArray("items");
                if (it != null) for (int i = 0; i < it.length(); i++) {
                    org.json.JSONArray e = it.getJSONArray(i);
                    if (Data.ING.containsKey(e.getString(0))) d.items.add(new Item(e.getString(0), e.getDouble(1)));
                }
                org.json.JSONArray u = o.optJSONArray("unmatched"); if (u != null) for (int i = 0; i < u.length(); i++) d.unmatched.add(u.getString(i));
                org.json.JSONArray g = o.optJSONArray("guessed"); if (g != null) for (int i = 0; i < g.length(); i++) d.guessed.add(g.getString(i));
                org.json.JSONArray k = o.optJSONArray("skipped"); if (k != null) for (int i = 0; i < k.length(); i++) d.skipped.add(k.getString(i));
                return d;
            } catch (Exception e) { return null; }
        }
    }

    // recipes tab state
    String query = "";
    boolean onlyMatching = true, onlyFavs = false;
    int sortMode = 0; // 0 A–Z, 1 quickest, 2 cheapest
    LinearLayout recipeList;

    static String tr(String s) { return Tr.t(s); }
    static String trf(String s, Object... a) { return String.format(Locale.ROOT, Tr.t(s), a); }

    /* ================= UI helpers ================= */

    interface Stepper { void set(int v); }

    View stepper(final int value, final int min, final int max, String one, String many, final Stepper cb) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = t("−", 20, value > min ? P.primary : P.line, true);
        TextView plus = t("+", 20, value < max ? P.primary : P.line, true);
        for (TextView b : new TextView[]{minus, plus}) {
            b.setGravity(Gravity.CENTER);
            b.setBackground(ripple(P.tint, 18));
        }
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (value > min) cb.set(value - 1); } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (value < max) cb.set(value + 1); } });
        TextView val = t(value + " " + (value == 1 ? one : many), 15, P.text, true);
        val.setGravity(Gravity.CENTER);
        val.setMinWidth(dp(96));
        r.addView(minus, new LinearLayout.LayoutParams(fdp(36), fdp(36)));
        r.addView(val);
        r.addView(plus, new LinearLayout.LayoutParams(fdp(36), fdp(36)));
        return r;
    }

    void header(LinearLayout col, String title, String sub) {
        TextView h = t(title, 30, P.text, true);
        h.setLetterSpacing(-0.01f);
        h.setPadding(dp(2), dp(6), 0, 0);
        col.addView(h);
        if (sub != null) {
            TextView st = t(sub, 14, P.sub, false);
            st.setPadding(dp(2), 0, 0, dp(6));
            st.setLineSpacing(0, 1.1f);
            col.addView(st, topMargin(2));
        }
    }

    void section(LinearLayout col, String title) { accentTitle(col, title, 17, 24); }

    void sectionHeader(LinearLayout col, String title) { accentTitle(col, title, 16, 18); }

    void accentTitle(LinearLayout col, String title, int sp, int top) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(2), dp(top), 0, dp(8));
        View bar = new View(this);
        bar.setBackground(round(P.primary, 2, 0));
        r.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(18)));
        r.addView(space(10));
        r.addView(t(title, sp, P.text, true), weight());
        col.addView(r);
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(ripple(P.card, 20, P.dark ? P.line : 0));
        if (!P.dark) {
            c.setElevation(1.5f * getResources().getDisplayMetrics().density);
            if (android.os.Build.VERSION.SDK_INT >= 28) { c.setOutlineSpotShadowColor(0x55000000); c.setOutlineAmbientShadowColor(0x22000000); }
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(2), dp(5), dp(2), dp(5));
        parent.addView(c, lp);
        return c;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    TextView t(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    TextView button(String label, boolean primary, View.OnClickListener l) {
        TextView b = t(label, 15, primary ? P.onPrimary : P.onTint, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setBackground(primary ? ripple(P.primary, 24) : ripple(P.tint, 24));
        b.setOnClickListener(l);
        return b;
    }

    TextView smallButton(String label, View.OnClickListener l) {
        TextView b = t(label, 13, P.onTint, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(7), dp(12), dp(7));
        b.setBackground(ripple(P.tint, 18));
        b.setOnClickListener(l);
        return b;
    }

    TextView chip(String label, boolean on) {
        TextView c = t(label, 14, P.text, false);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        setChip(c, on);
        return c;
    }

    void setChip(TextView c, boolean on) {
        c.setTextColor(on ? P.onPrimary : P.text);
        c.setBackground(on ? ripple(P.primary, 22) : ripple(P.dark ? P.card : Pal.blend(P.tint, 0xFFFFFFFF, 0.55f), 22, P.dark ? P.line : 0));
    }

    Drawable round(int color, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    Drawable ripple(int color, int radiusDp) { return ripple(color, radiusDp, 0); }

    Drawable ripple(int color, int radiusDp, int stroke) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(P.dark ? 0x33FFFFFF : 0x22000000), round(color, radiusDp, stroke), mask);
    }

    View space(int w) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1));
        return v;
    }

    LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); }

    LinearLayout.LayoutParams topMargin(int dpv) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(dpv), 0, 0);
        return lp;
    }

    LinearLayout.LayoutParams wrapTop(int dpv) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, dp(dpv), 0, 0);
        return lp;
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** dp that also grows with the user's font size, for fixed boxes that contain text. */
    int fdp(int v) {
        float fs = Math.max(1f, Math.min(2f, getResources().getConfiguration().fontScale));
        return Math.round(v * fs * getResources().getDisplayMetrics().density);
    }

    /** Screen width in dp (current window, so split-screen and the unfolded Fold report correctly). */
    int widthDp() { return getResources().getConfiguration().screenWidthDp; }

    /** Two panes side by side on wide windows (unfolded Fold, tablets, landscape). */
    boolean wide() { return widthDp() >= 600; }

    String meta(Recipe r) {
        Store st = activeStore();
        double idx = st == null ? 1.0 : st.index;
        return r.time + " min · " + Math.round(r.kcal) + " kcal · ≈" + Data.eur(r.cost * idx) + tr("/serving") + " · " + tr(r.cuisine);
    }

    static List<String> trList(List<String> l) {
        List<String> o = new ArrayList<String>();
        for (String s : l) o.add(tr(s));
        return o;
    }

    static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) { if (sb.length() > 0) sb.append(sep); sb.append(s); }
        return sb.toString();
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { toast(tr("No app can open this")); }
    }

    void confirm(String title, String msg, String ok, final Runnable action) {
        dialog().setTitle(title).setMessage(msg)
                .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { action.run(); }
                })
                .setNegativeButton(tr("Cancel"), null).show();
    }

    /** Bottom sheet: scrollable body with a primary action. Returns the dialog (already shown). */
    android.app.Dialog sheet(String title, View body, String okLabel, final Runnable ok) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(P.card);
        float r = dp(24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        View grip = new View(this);
        grip.setBackground(round(P.line, 3, 0));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(40), dp(5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(10);
        box.addView(grip, glp);
        box.addView(t(title, 19, P.text, true));
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        box.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout br = row();
        br.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        br.addView(smallButton(tr("Cancel"), new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }));
        br.addView(space(8));
        br.addView(button(okLabel, true, new View.OnClickListener() { public void onClick(View v) { d.dismiss(); ok.run(); } }));
        box.addView(br, topMargin(10));
        d.setContentView(box);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM);
            int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.85f);
            w.setLayout(wide() ? dp(560) : -1, -2);
            box.setMinimumHeight(0);
            sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            body.measure(View.MeasureSpec.makeMeasureSpec(getResources().getDisplayMetrics().widthPixels, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
            if (body.getMeasuredHeight() > maxH - dp(150)) { sv.setLayoutParams(new LinearLayout.LayoutParams(-1, maxH - dp(150))); }
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.show();
        return d;
    }

    /** Small numeric input used in sheets. */
    EditText numField(double value, String unit) {
        EditText e = new EditText(this);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setText(value > 0 ? Data.trim(value) : "");
        e.setTextSize(15);
        e.setTextColor(P.text);
        e.setGravity(Gravity.END);
        e.setMinWidth(fdp(64));
        e.setSelectAllOnFocus(true);
        e.setHint(unit);
        return e;
    }

    static double parseNum(EditText e, double def) {
        try { return Double.parseDouble(e.getText().toString().replace(',', '.').trim()); } catch (Exception x) { return def; }
    }

    /* implemented further down the screen chain */
    abstract void buildCook(LinearLayout col);
    abstract Store activeStore();
    abstract void deleteRecipe(Recipe r);
    abstract AlertDialog.Builder dialog();
    abstract void editRecipe(Recipe r);
    abstract void forkRecipe(Recipe r);
    abstract EditText field(String value, String hint, int type);
    abstract String namesOf(Set<String> ids, String none);
    abstract void openDetail(Recipe r);
    abstract void openDetail(Recipe r, int servings);
    abstract void save();
    abstract void show(boolean keepScroll);
    abstract void showUndo(String msg);
    /** An undo bar that runs its own action (for changes outside the plan snapshot: receipts, thrown-away food). */
    abstract void showUndoAction(String msg, Runnable undo);
    /** Drops a pending undo action so a late tap can't overwrite newer edits. */
    abstract void dropUndoAction();
    abstract void snap();

    /* implemented further down the screen chain */


    /* implemented further down the screen chain */

}
