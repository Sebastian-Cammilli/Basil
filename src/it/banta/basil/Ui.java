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
    LinearLayout[] navItems = new LinearLayout[6];
    /** Title row and the strip under it (the days of the week): both stay put while the panes scroll. */
    LinearLayout topBar, under;
    /** Sections opened by hand, by key. */
    final Set<String> openFolds = new HashSet<String>();
    /** Day shown in the plan (-1 = today), settings page (null = the list), setup step, tab to return to from Settings. */
    int planDay = -1, setupStep, prevTab;
    String setTopic;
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
    View undoBar;
    final Handler handler = new Handler();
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
    boolean onlyMatching = true, onlyFavs = false, onlyQuick = false;
    String mealFilter = "";
    int sortMode = 0; // 0 A–Z, 1 quickest, 2 cheapest, 3 use it up, 4 top rated
    LinearLayout recipeList;

    static String tr(String s) { return Tr.t(s); }
    static String trf(String s, Object... a) { return String.format(Locale.ROOT, Tr.t(s), a); }

    /* ================= UI helpers ================= */

    interface Stepper { void set(int v); }

    View stepper(final int value, final int min, final int max, String one, String many, final Stepper cb) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = t("−", 20, value > min ? P.onTint : P.line, true);
        TextView plus = t("+", 20, value < max ? P.onTint : P.line, true);
        minus.setContentDescription(tr("Less"));
        plus.setContentDescription(tr("More"));
        for (TextView b : new TextView[]{minus, plus}) {
            b.setGravity(Gravity.CENTER);
            b.setBackground(ripple(P.tint, 20));
        }
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (value > min) cb.set(value - 1); } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (value < max) cb.set(value + 1); } });
        String unit = value == 1 ? one : many;
        TextView val = t(unit.isEmpty() ? String.valueOf(value) : value + " " + unit, 15, P.text, true);
        val.setGravity(Gravity.CENTER);
        val.setMinWidth(dp(unit.isEmpty() ? 38 : 84));
        r.addView(minus, new LinearLayout.LayoutParams(fdp(40), fdp(40)));
        r.addView(val);
        r.addView(plus, new LinearLayout.LayoutParams(fdp(40), fdp(40)));
        return r;
    }

    /* ---------- title row ---------- */

    /** The title row of a tab: optional Back, the title, up to two actions, and Settings. */
    void title(String s, View.OnClickListener back, View... actions) {
        topBar.removeAllViews();
        topBar.setVisibility(View.VISIBLE);
        if (back != null) topBar.addView(iconBtn(R.drawable.ic_back, tr("Back"), back));
        TextView h = t(s, 24, P.text, true);
        h.setSingleLine(true);
        h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.setPadding(dp(back == null ? 14 : 2), 0, dp(4), 0);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        topBar.addView(h, weight());
        for (View v : actions) if (v != null) topBar.addView(v);
        if (tab != 5 && draft == null && (detail == null || side != null)) topBar.addView(iconBtn(R.drawable.ic_gear, tr("Settings"), new View.OnClickListener() {
            public void onClick(View v) { goTab(5); }
        }));
    }

    /** Opens a tab from its start: today in the plan, the topic list in Settings. */
    void goTab(int t) {
        dropUndoAction();
        if (t == 5 && tab != 5) prevTab = tab;
        detail = null; planDay = -1; setTopic = null;
        tab = t;
        show(false);
    }

    /* ---------- icons ---------- */

    android.widget.ImageView icon(int res, int color, int size) {
        android.widget.ImageView v = new android.widget.ImageView(this);
        Drawable d = getDrawable(res).mutate();
        d.setTint(color);
        v.setImageDrawable(d);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    /** A bare icon with a 44dp touch area and a name for TalkBack. */
    View iconBtn(int res, String desc, View.OnClickListener l) { return iconBtn(res, desc, P.text, l); }

    View iconBtn(int res, String desc, int color, View.OnClickListener l) {
        android.widget.ImageView v = icon(res, color, 44);
        v.setPadding(dp(11), dp(11), dp(11), dp(11));
        v.setBackground(ripple(0x00000000, 22));
        v.setContentDescription(desc);
        v.setOnClickListener(l);
        return v;
    }

    static final int SMALL = 0, SMALL_MAIN = 1, BIG = 2, BIG_MAIN = 3, SMALL_WARN = 4, LINK = 5;

    /** Button with an icon in front of its label. */
    LinearLayout ib(int res, String label, int kind, View.OnClickListener l) {
        boolean main = kind == SMALL_MAIN || kind == BIG_MAIN, big = kind == BIG || kind == BIG_MAIN;
        int fg = main ? P.onPrimary : kind == SMALL_WARN ? P.warn : kind == LINK ? P.primary : P.onTint;
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(dp(big ? 48 : 40));
        b.setPadding(dp(kind == LINK ? 6 : 14), dp(6), dp(kind == LINK ? 6 : 16), dp(6));
        b.setBackground(ripple(main ? P.primary : kind == SMALL_WARN ? P.warnBg : kind == LINK ? 0x00000000 : P.tint, big ? 24 : 20));
        b.addView(icon(res, fg, big ? 20 : 18));
        b.addView(space(8));
        TextView tv = t(label, big ? 15 : 14, fg, true);
        b.addView(tv, new LinearLayout.LayoutParams(-2, -2));
        b.setOnClickListener(l);
        return b;
    }

    void section(LinearLayout col, String title) { head(col, title, null); }

    void sectionHeader(LinearLayout col, String title) {
        TextView v = t(title, 13, P.sub, true);
        v.setPadding(dp(4), dp(14), 0, dp(2));
        col.addView(v);
    }

    /** Section title, optionally with something at the end of the line. */
    void head(LinearLayout col, String title, View end) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(4), dp(col.getChildCount() == 0 ? 4 : 18), 0, dp(4));
        TextView h = t(title, 16, P.text, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
        r.addView(h, weight());
        if (end != null) {
            // a long link under large text gets its own line instead of squeezing the title
            int room = getResources().getDisplayMetrics().widthPixels / (side != null ? 2 : 1) - dp(36);
            h.measure(0, 0);
            end.measure(0, 0);
            if (h.getMeasuredWidth() + end.getMeasuredWidth() > room) { col.addView(r); col.addView(end, wrapTop(0)); return; }
            r.addView(end);
        }
        col.addView(r);
    }

    /** One line of a list card: divider above it unless it's the first, tall enough to tap. */
    LinearLayout item(LinearLayout card, View.OnClickListener l) {
        if (card.getChildCount() > 0) {
            View dv = new View(this);
            dv.setBackgroundColor(P.line);
            card.addView(dv, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1) / 2)));
        }
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(52));
        r.setPadding(0, dp(7), 0, dp(7));
        if (l != null) { r.setBackground(ripple(0x00000000, 10)); r.setOnClickListener(l); }
        card.addView(r);
        return r;
    }

    /** A name with a quieter line under it. */
    LinearLayout texts(String name, boolean bold, String sub, int subColor) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.addView(t(name, 15, P.text, bold));
        if (sub != null && !sub.isEmpty()) v.addView(t(sub, 13, subColor, false));
        return v;
    }

    /** A row of chips that scrolls sideways instead of taking half the screen. */
    LinearLayout chipRow(LinearLayout parent, int top) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout r = row();
        hs.addView(r);
        parent.addView(hs, topMargin(top));
        return r;
    }

    void addChip(LinearLayout row, View chip) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, dp(8), 0);
        row.addView(chip, lp);
    }

    /** A card that opens on tap. Returns its body, or null while closed (so what's inside isn't built for nothing). */
    LinearLayout fold(LinearLayout col, final String key, String title, String summary) {
        final boolean open = openFolds.contains(key);
        LinearLayout c = card(col);
        c.setPadding(dp(16), dp(4), dp(10), dp(4));
        LinearLayout r = item(c, new View.OnClickListener() {
            public void onClick(View v) { if (!openFolds.remove(key)) openFolds.add(key); show(true); }
        });
        r.addView(texts(title, true, summary, P.sub), weight());
        android.widget.ImageView ar = icon(R.drawable.ic_down, P.sub, 20);
        if (open) ar.setRotation(180);
        r.addView(ar);
        r.addView(space(6));
        if (android.os.Build.VERSION.SDK_INT >= 30) r.setStateDescription(open ? tr("Expanded") : tr("Collapsed"));
        if (!open) return null;
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(0, dp(2), dp(6), dp(10));
        c.addView(b);
        return b;
    }

    /* ---------- menus ---------- */

    static class Act {
        int icon; String label, sub; boolean on, danger; Runnable run;
        Act(int icon, String label, String sub, Runnable run) { this.icon = icon; this.label = label; this.sub = sub; this.run = run; }
    }

    /** A sheet with one line per choice. */
    void menu(String title, String intro, List<Act> acts) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        if (intro != null) b.addView(t(intro, 13, P.sub, false));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (final Act a : acts) {
            LinearLayout r = item(list, new View.OnClickListener() { public void onClick(View v) { d[0].dismiss(); a.run.run(); } });
            if (a.icon != 0) { r.addView(icon(a.icon, a.danger ? P.warn : P.onTint, 22)); r.addView(space(14)); }
            LinearLayout tx = texts(a.label, a.on, a.sub, P.sub);
            if (a.danger) ((TextView) tx.getChildAt(0)).setTextColor(P.warn);
            r.addView(tx, weight());
            if (a.on) r.addView(icon(R.drawable.ic_check, P.primary, 20));
        }
        b.addView(list, topMargin(4));
        d[0] = sheet(title, b, null, null);
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(P.card, 18, P.line));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(4));
        parent.addView(c, lp);
        return c;
    }

    LinearLayout box() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        return r;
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
        b.setMinHeight(dp(48));
        b.setBackground(primary ? ripple(P.primary, 24) : ripple(P.tint, 24));
        b.setOnClickListener(l);
        return b;
    }

    TextView smallButton(String label, View.OnClickListener l) {
        TextView b = t(label, 14, P.onTint, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(7), dp(16), dp(7));
        b.setMinHeight(dp(40));
        b.setBackground(ripple(P.tint, 20));
        b.setOnClickListener(l);
        return b;
    }

    TextView chip(String label, boolean on) {
        TextView c = t(label, 14, P.text, false);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setMinHeight(dp(40));
        setChip(c, on);
        return c;
    }

    void setChip(TextView c, boolean on) {
        c.setTextColor(on ? P.onPrimary : P.text);
        c.setBackground(on ? ripple(P.primary, 20) : ripple(P.card, 20, P.line));
        c.setSelected(on);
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

    /** Bottom sheet: scrollable body, with Cancel and a main action unless okLabel is null. Returns the dialog (already shown). */
    android.app.Dialog sheet(String title, View body, String okLabel, final Runnable ok) {
        dropUndoAction();
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(P.bg);
        float r = dp(24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(bg);
        View grip = new View(this);
        grip.setBackground(round(P.line, 3, 0));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(40), dp(5));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(10);
        box.addView(grip, glp);
        LinearLayout hd = row();
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.addView(t(title, 19, P.text, true), weight());
        hd.addView(iconBtn(R.drawable.ic_close, tr("Close"), P.sub, new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }));
        box.addView(hd);
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        box.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (okLabel != null) {
            LinearLayout br = row();
            br.addView(button(tr("Cancel"), false, new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }), weight());
            br.addView(space(8));
            br.addView(button(okLabel, true, new View.OnClickListener() { public void onClick(View v) { d.dismiss(); ok.run(); } }), weight());
            box.addView(br, topMargin(10));
        }
        d.setContentView(box);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM);
            int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.88f);
            w.setLayout(wide() ? dp(560) : -1, -2);
            box.setMinimumHeight(0);
            sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            body.measure(View.MeasureSpec.makeMeasureSpec((wide() ? dp(560) : getResources().getDisplayMetrics().widthPixels) - dp(36), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
            if (body.getMeasuredHeight() > maxH - dp(okLabel == null ? 90 : 156)) { sv.setLayoutParams(new LinearLayout.LayoutParams(-1, maxH - dp(okLabel == null ? 90 : 156))); }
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
    abstract void goBack();
    abstract void shareText(String title, String text);

        /* implemented further down the screen chain */

}
