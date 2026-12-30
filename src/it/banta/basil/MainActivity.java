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

/** The single Activity: lifecycle, navigation shell, undo, intents and backup results. Screens live in the *Screen classes. */
public class MainActivity extends CookScreen {

    /* ================= lifecycle ================= */

    @Override
    protected void onCreate(Bundle b) {
        // A crash in the last few minutes (including while drawing, after onCreate) is shown instead of crashing again.
        final String recent = recentCrash();
        if (recent != null) {
            super.onCreate(b);
            showCrashReport(recent);
            return;
        }
        Throwable early = null;
        try {
            prefs = new Prefs(this);
            S = prefs.loadSettings();
            try {
                String sysLang = Strings.systemAppLanguage(this);
                if (sysLang != null && !sysLang.equals(S.lang)) { S.lang = sysLang; prefs.saveSettings(S); }
                Strings.init(this, S.lang);
            } catch (Throwable t) { early = t; }
            Data.it = resolveItalian();
            P = new Pal(S.accent, resolveDark());
            int style = getResources().getIdentifier("T" + S.accent + (P.dark ? "Dark" : "Light"), "style", getPackageName());
            if (style != 0) setTheme(style);
        } catch (Throwable t) {
            early = t;
            if (S == null) S = new Settings();
            if (P == null) P = new Pal(S.accent, false);
        }
        super.onCreate(b);
        if (prefs == null) { showFatal(early); return; }
        try { applyWindowColors(); } catch (Throwable t) { if (early == null) early = t; }
        if (early != null) writeCrash(early);
        try {
            if (!Data.loaded()) {
                Data.parse(new InputStreamReader(getAssets().open("ingredients.txt"), "UTF-8"),
                        new InputStreamReader(getAssets().open("recipes.txt"), "UTF-8"));
                Data.parseItalian(new InputStreamReader(getAssets().open("recipes_it.txt"), "UTF-8"));
                try { Data.parseSwaps(new InputStreamReader(getAssets().open("substitutions.txt"), "UTF-8")); } catch (Exception ignored) { }
            }
            prefs.applyIngredients();
            Data.setCustom(prefs.loadCustom());
            prefs.applyKitchen(S);
            plan = prefs.loadPlan();
            ex = new Extras(this);
            nu = new NutriScreen(this);
            buildShell();
            tab = S.onboarded ? 0 : 5;
            if (b != null) {
                tab = b.getInt("tab", tab);
                String d = b.getString("detail");
                if (d != null) { detail = Data.BY_ID.get(d); detailServings = b.getInt("servings", S.people); }
                restoreScroll = b.getInt("scroll", -1);
                query = b.getString("query", "");
                onlyMine = b.getBoolean("onlyMine"); onlyReady = b.getBoolean("onlyReady"); onlyBalanced = b.getBoolean("onlyBalanced");
                onlyMatching = b.getBoolean("onlyMatching", true); onlyFavs = b.getBoolean("onlyFavs"); sortMode = b.getInt("sortMode", 0);
                nu.day = b.getLong("nuDay", nu.day);
                ex.scanPurpose = b.getInt("scanPurpose", 0);
                ArrayList<Integer> ds = b.getIntegerArrayList("doneSteps"); if (ds != null) doneSteps.addAll(ds);
                ArrayList<String> di = b.getStringArrayList("doneIngs"); if (di != null) doneIngs.addAll(di);
                String dj = b.getString("draft"); if (dj != null) draft = Draft.fromJson(dj);
            }
            show(false);
            if (restoreScroll > 0) {
                final int y = restoreScroll;
                scroll.post(new Runnable() { public void run() { scroll.scrollTo(0, y); } });
            }
            showCrashIfAny();
            try { Reminders.schedule(this); } catch (Throwable ignored) { }
            if (b == null) handleIntent(getIntent());
            if (b == null) { try { autoSyncOnOpen(); } catch (Throwable ignored) { } }
        } catch (Throwable t) {
            showFatal(t);
        }
    }

    @Override
    protected void attachBaseContext(android.content.Context base) {
        String lang = "auto";
        try {
            android.content.SharedPreferences bp = base.getSharedPreferences("basil", MODE_PRIVATE);
            lang = bp.contains("lang") ? bp.getString("lang", "auto") : new org.json.JSONObject(bp.getString("settings", "{}")).optString("lang", "auto");
        } catch (Exception ignored) { }
        super.attachBaseContext(Strings.wrap(base, lang));
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        o.putInt("tab", tab);
        if (detail != null) { o.putString("detail", detail.id); o.putInt("servings", detailServings); }
        if (scroll != null) o.putInt("scroll", scroll.getScrollY());
        o.putString("query", query);
        o.putBoolean("onlyMine", onlyMine); o.putBoolean("onlyReady", onlyReady); o.putBoolean("onlyBalanced", onlyBalanced);
        o.putBoolean("onlyMatching", onlyMatching); o.putBoolean("onlyFavs", onlyFavs); o.putInt("sortMode", sortMode);
        if (nu != null) o.putLong("nuDay", nu.day);
        if (ex != null) o.putInt("scanPurpose", ex.scanPurpose);
        o.putIntegerArrayList("doneSteps", new ArrayList<Integer>(doneSteps));
        o.putStringArrayList("doneIngs", new ArrayList<String>(doneIngs));
        if (draft != null) { String dj = draft.toJson(); if (dj != null) o.putString("draft", dj); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        Sync.maybeAuto(this);
        PlanWidget.updateAll(this);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIntent(i);
    }

    /** Recipe links shared from a browser ("Share → Basil"). */
    void handleIntent(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        String url = Extras.firstUrl(i.getStringExtra(Intent.EXTRA_TEXT));
        i.setAction(Intent.ACTION_MAIN);
        if (url == null) { toast(tr("That doesn't look like a link")); return; }
        if (!S.onboarded) { toast(tr("Finish setup first, then tap “Build my week”")); return; }
        ex.importUrl(url);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        boolean ok = res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (code == Extras.REQ_LOCATION) {
            if (ok) ex.locate(); else toast(tr("Location permission is needed to find shops near you"));
        } else if (code == Health.REQ) {
            if (Health.connected(this)) { toast(tr("Connected to Health Connect")); nu.sync(Nutrition.dayKey(System.currentTimeMillis()), false); }
            else dialog().setTitle(tr("Health Connect"))
                    .setMessage(tr("Access wasn't granted. You can allow it any time from Health Connect → App permissions → Basil."))
                    .setPositiveButton(tr("Open Health Connect"), new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { Health.openSettings(MainActivity.this); }
                    }).setNegativeButton(tr("Cancel"), null).show();
            show(true);
        } else if (code == REQ_NOTIFY) {
            Reminders.schedule(this);
            if (!ok) toast(tr("Notifications are off for Basil — reminders won't show"));
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (resolveDark() != P.dark) { recreate(); return; }
        if (content != null && railShown != (widthDp() >= RAIL_DP)) { buildShell(); show(false); return; } // bottom bar ↔ side rail
        if (content != null) show(true); // fold / unfold / rotate: re-layout for the new width
    }

    boolean resolveDark() {
        if (S.theme.equals("dark")) return true;
        if (S.theme.equals("light")) return false;
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    boolean resolveItalian() {
        if (S.lang.equals("it")) return true;
        if (S.lang.equals("en")) return false;
        return Locale.getDefault().getLanguage().equals("it");
    }

    void applyWindowColors() {
        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(P.bg));
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            // Edge-to-edge (enforced from Android 15 when targeting 35+): draw behind the bars, pad with insets in buildShell.
            // From Android 15 (API 35) with targetSdk 35+ these are enforced/no-ops and deprecated: only call them below 35.
            if (android.os.Build.VERSION.SDK_INT < 35) {
                w.setDecorFitsSystemWindows(false);
                w.setStatusBarColor(0x00000000);
                w.setNavigationBarColor(0x00000000);
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
            android.view.WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(P.dark ? 0 : light, light);
            }
        } else {
            w.setStatusBarColor(P.dark ? P.bg : P.primaryDark);
            w.setNavigationBarColor(P.card);
            int flags = 0;
            if (!P.dark) flags |= 0x10; // SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR (API 26)
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    /** Applies system-bar, cutout and keyboard insets once, centrally, so no screen has to. */
    void applyInsets(final View root, final View nav) {
        if (android.os.Build.VERSION.SDK_INT < 30) return;
        final int navPadTop = nav.getPaddingTop(), navPadBottom = nav.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                android.graphics.Insets bars = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = in.getInsets(android.view.WindowInsets.Type.ime());
                boolean typing = ime.bottom > bars.bottom;
                root.setPadding(bars.left, bars.top, bars.right, typing ? ime.bottom : 0);
                if (railShown) {
                    root.setPadding(bars.left, bars.top, bars.right, typing ? ime.bottom : bars.bottom);
                } else {
                    nav.setVisibility(typing ? View.GONE : View.VISIBLE);
                    nav.setPadding(nav.getPaddingLeft(), navPadTop, nav.getPaddingRight(), navPadBottom + (typing ? 0 : bars.bottom));
                }
                return android.view.WindowInsets.CONSUMED;
            }
        });
        root.requestApplyInsets();
    }

    /* ---------- back: predictive back (Android 13+) and the legacy callback ---------- */

    Object backCallback;
    boolean backRegistered;

    /** True when Back should stay inside Basil (close the editor/recipe page, or return to the Plan tab). */
    boolean canGoBack() { return cookRid != null || draft != null || detail != null || (tab != 0 && S != null && S.onboarded); }

    void goBack() {
        if (cookRid != null) {
            cookRid = null;
            show(false);
        } else if (draft != null) {
            draft = null;
            show(false);
        } else if (detail != null) {
            detail = null;
            show(false);
            final int y = detailReturnScroll;
            scroll.post(new Runnable() { public void run() { scroll.scrollTo(0, y); } });
        } else if (tab != 0 && S.onboarded) {
            tab = 0;
            show(false);
        }
    }

    /** Only intercept Back when there is somewhere to go back to, so the system's predictive back-to-home works at the root. */
    void updateBackHandling() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        if (backCallback == null) backCallback = new android.window.OnBackInvokedCallback() {
            public void onBackInvoked() { goBack(); updateBackHandling(); }
        };
        boolean want = canGoBack();
        if (want == backRegistered) return;
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (want) d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, (android.window.OnBackInvokedCallback) backCallback);
        else d.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCallback);
        backRegistered = want;
    }

    @Override
    public void onBackPressed() {
        // Android 12 and older; newer versions use updateBackHandling().
        if (canGoBack()) goBack(); else super.onBackPressed();
    }

    /** crash.txt written in the last 10 minutes, or null. */
    String recentCrash() {
        try {
            File f = new File(getFilesDir(), "crash.txt");
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 10 * 60 * 1000L) return null;
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new FileReader(f));
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append('\n');
            br.close();
            return sb.toString();
        } catch (Throwable t) { return null; }
    }

    void writeCrash(Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            java.io.FileWriter fw = new java.io.FileWriter(new File(getFilesDir(), "crash-handled.txt"));
            fw.write("Basil " + BuildInfo.VERSION + " · Android " + android.os.Build.VERSION.RELEASE + " · " + android.os.Build.MODEL + "\n\n" + sw);
            fw.close();
        } catch (Throwable ignored) { }
    }

    /** Plain screen (no app styling, no data access) that shows the last crash with copy / share / continue. */
    void showCrashReport(final String text) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad * 3, pad, pad * 2);
        box.setFitsSystemWindows(true);
        TextView title = new TextView(this);
        title.setText("Basil stopped unexpectedly");
        title.setTextSize(20);
        box.addView(title);
        TextView hint = new TextView(this);
        hint.setText("Please copy this report and send it to whoever builds Basil for you. Then tap Continue to try again.");
        hint.setPadding(0, pad / 2, 0, pad / 2);
        box.addView(hint);
        LinearLayout row = new LinearLayout(this);
        String[] labels = {"Copy", "Share", "Continue"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            android.widget.Button bt = new android.widget.Button(this);
            bt.setText(labels[i]);
            bt.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (k == 0) {
                        ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Basil crash", text));
                        Toast.makeText(MainActivity.this, "Copied", Toast.LENGTH_SHORT).show();
                    } else if (k == 1) {
                        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(i, "Basil crash report"));
                    } else {
                        new File(getFilesDir(), "crash.txt").renameTo(new File(getFilesDir(), "crash-last.txt"));
                        recreate();
                    }
                }
            });
            row.addView(bt);
        }
        box.addView(row);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextIsSelectable(true);
        tv.setTextSize(12);
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        box.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(box);
    }

    void showFatal(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        TextView tv = new TextView(this);
        tv.setText("Basil couldn't start:\n\n" + sw);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(16), dp(32), dp(16), dp(16));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        setContentView(sv);
    }

    void showCrashIfAny() {
        File f = new File(getFilesDir(), "crash.txt");
        if (!f.exists()) return;
        final StringBuilder sb = new StringBuilder();
        try {
            BufferedReader br = new BufferedReader(new FileReader(f));
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append('\n');
            br.close();
        } catch (Exception ignored) { }
        f.delete();
        TextView tv = new TextView(this);
        tv.setText(sb);
        tv.setTextSize(11);
        tv.setTextColor(P.text);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        dialog().setTitle(tr("Basil crashed last time"))
                .setView(sv)
                .setPositiveButton(tr("Copy report"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("Basil crash", sb.toString()));
                        toast(tr("Copied"));
                    }
                })
                .setNegativeButton(tr("Close"), null).show();
    }

    AlertDialog.Builder dialog() {
        int st = getResources().getIdentifier("D" + S.accent + (P.dark ? "Dark" : "Light"), "style", getPackageName());
        return st != 0 ? new AlertDialog.Builder(this, st) : new AlertDialog.Builder(this);
    }

    /* ================= shell ================= */

    /** Width from which the tabs move to a side rail (Fold unfolded, tablets, landscape on big phones). */
    static final int RAIL_DP = 720;
    boolean railShown;

    void buildShell() {
        final boolean rail = widthDp() >= RAIL_DP;
        railShown = rail;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(rail ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setBackgroundColor(P.bg);
        FrameLayout old = content;
        if (old != null && old.getParent() != null) ((android.view.ViewGroup) old.getParent()).removeView(old);
        content = new FrameLayout(this);

        View div = new View(this);
        div.setBackgroundColor(P.line);

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(P.card);
        nav.setElevation(dp(8));
        if (rail) {
            nav.setOrientation(LinearLayout.VERTICAL);
            nav.setPadding(dp(6), dp(12), dp(6), dp(12));
            nav.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            root.addView(nav, new LinearLayout.LayoutParams(dp(84), -1));
            root.addView(div, new LinearLayout.LayoutParams(dp(1), -1));
            root.addView(content, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            nav.setPadding(dp(4), dp(6), dp(4), dp(6));
            nav.setGravity(Gravity.CENTER_HORIZONTAL);
            root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
            root.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        String[] labels = {"📅\n" + tr("Plan"), "🛒\n" + tr("Shop"), "📖\n" + tr("Recipes"), "📊\n" + tr("Nutrition"), "🧊\n" + tr("Kitchen"), "⚙️\n" + tr("Settings")};
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(11);
            t.setMaxLines(2);
            t.setPadding(0, dp(4), 0, dp(4));
            t.setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (!S.onboarded && idx != 5) { toast(tr("Finish setup first, then tap “Build my week”")); return; }
                    detail = null;
                    dropUndoAction(); // a late Undo must not overwrite edits made elsewhere
                    tab = idx;
                    show(false);
                }
            });
            navItems[i] = t;
            t.setMinHeight(dp(rail ? 64 : 52));
            LinearLayout.LayoutParams lp = rail ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f);
            if (rail) lp.setMargins(0, dp(4), 0, dp(4)); else lp.setMargins(dp(1), 0, dp(1), 0);
            nav.addView(t, lp);
        }
        if (!rail) root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        applyInsets(root, nav);
    }

    int lastTab = -1, rightY;
    ScrollView scrollR;

    void show(boolean keepScroll) {
        final boolean wide = wide() && draft == null && cookRid == null;
        // on wide windows the left pane keeps its place while the right pane changes
        final int y = (keepScroll || (wide && tab == lastTab && side != null)) && scroll != null ? scroll.getScrollY() : 0;
        final int yr = keepScroll && scrollR != null ? scrollR.getScrollY() : 0;
        content.removeAllViews();
        todayView = null;
        loggedRefsCache = null;
        content.setBackgroundColor(P.bg);
        side = null;
        if (detail != null || tab == 1 || cookRid != null) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout col = pane();
        scroll.addView(col);
        scrollR = null;
        if (wide) {
            LinearLayout two = new LinearLayout(this);
            two.setOrientation(LinearLayout.HORIZONTAL);
            scrollR = new ScrollView(this);
            scrollR.setFillViewport(true);
            side = pane();
            scrollR.addView(side);
            boolean listDetail = detail != null || tab == 2;
            two.addView(scroll, new LinearLayout.LayoutParams(0, -1, listDetail ? 0.44f : 0.5f));
            View div = new View(this);
            div.setBackgroundColor(P.line);
            two.addView(div, new LinearLayout.LayoutParams(dp(1), -1));
            two.addView(scrollR, new LinearLayout.LayoutParams(0, -1, listDetail ? 0.56f : 0.5f));
            content.addView(two);
        } else {
            // single column: keep a comfortable reading width
            int w = widthDp();
            int pad = w > 680 ? (w - 620) / 2 : 16;
            col.setPadding(dp(pad), dp(12), dp(pad), dp(24));
            content.addView(scroll);
        }
        if (cookRid != null) buildCook(col);
        else if (draft != null) buildEditor(col);
        else if (detail != null && !wide) buildDetail(col);
        else {
            if (tab == 0) buildPlan(col);
            else if (tab == 1) buildShop(col);
            else if (tab == 2) buildRecipes(col);
            else if (tab == 3) nu.build(col);
            else if (tab == 4) ex.buildKitchen(col);
            else buildSettings(col);
            if (wide) {
                if (detail != null) buildDetail(side);
                else if (tab == 2) {
                    TextView hint = t(tr("Pick a recipe to see it here."), 15, P.sub, false);
                    hint.setGravity(Gravity.CENTER);
                    hint.setPadding(0, dp(120), 0, 0);
                    side.addView(hint);
                }
                if (side.getChildCount() == 0) {
                    // nothing for the second pane: one centred column instead
                    ((View) scrollR).setVisibility(View.GONE);
                    ((LinearLayout) scroll.getParent()).getChildAt(1).setVisibility(View.GONE);
                    int w = widthDp(), pad = w > 760 ? (w - 720) / 2 : 16;
                    col.setPadding(dp(pad), dp(12), dp(pad), dp(24));
                    ((LinearLayout.LayoutParams) scroll.getLayoutParams()).weight = 1f;
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            boolean on = i == tab;
            navItems[i].setTextColor(on ? P.onTint : P.sub);
            navItems[i].setTypeface(on ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
            navItems[i].setBackground(on ? ripple(P.tint, 18) : ripple(0x00000000, 18));
        }
        if (y > 0) scroll.post(new Runnable() { public void run() { scroll.scrollTo(0, y); } });
        else if (tab == 0 && detail == null && todayView != null && !keepScroll) {
            final View tv = todayView;
            scroll.post(new Runnable() { public void run() { scroll.scrollTo(0, Math.max(0, tv.getTop() - dp(8))); } });
        }
        if (yr > 0 && scrollR != null) { final ScrollView sr = scrollR; sr.post(new Runnable() { public void run() { sr.scrollTo(0, yr); } }); }
        lastTab = tab;
        if (undoBar != null) content.addView(undoBar, undoParams());
        updateBackHandling();
    }

    LinearLayout pane() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(24));
        return c;
    }

    /* ---------- undo ---------- */

    void snap() { undoSnap = prefs.snapshot(); }

    FrameLayout.LayoutParams undoParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(12), 0, dp(12), dp(12));
        return lp;
    }

    void showUndo(String msg) {
        if (undoSnap == null) return;
        if (undoBar != null) content.removeView(undoBar);
        final TextView bar = t(msg + "     " + tr("UNDO"), 14, P.dark ? 0xFF111311 : 0xFFFFFFFF, true);
        bar.setBackground(round(P.dark ? 0xFFE6E8E3 : 0xFF2B2F2A, 12, 0));
        bar.setPadding(dp(16), dp(14), dp(16), dp(14));
        bar.setElevation(dp(6));
        bar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (undoSnap == null) return;
                prefs.restore(undoSnap);
                plan = prefs.loadPlan();
                prefs.applyKitchen(S);
                undoSnap = null;
                hideUndo();
                show(true);
            }
        });
        undoBar = bar;
        content.addView(bar, undoParams());
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(new Runnable() { public void run() { if (undoBar == bar) hideUndo(); } }, 6000);
    }

    Runnable undoAction;

    void showUndoAction(String msg, final Runnable undo) {
        if (undoBar != null) content.removeView(undoBar);
        undoSnap = null;
        undoAction = undo;
        final TextView bar = t(msg + "     " + tr("UNDO"), 14, P.dark ? 0xFF111311 : 0xFFFFFFFF, true);
        bar.setBackground(round(P.dark ? 0xFFE6E8E3 : 0xFF2B2F2A, 12, 0));
        bar.setPadding(dp(16), dp(14), dp(16), dp(14));
        bar.setElevation(dp(6));
        bar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Runnable r = undoAction;
                undoAction = null;
                hideUndo();
                if (r != null) { r.run(); show(true); }
            }
        });
        undoBar = bar;
        content.addView(bar, undoParams());
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(new Runnable() { public void run() { if (undoBar == bar) { undoAction = null; hideUndo(); } } }, 6000);
    }

    void dropUndoAction() { if (undoAction != null) { undoAction = null; hideUndo(); } }

    void hideUndo() {
        if (undoBar != null) content.removeView(undoBar);
        undoBar = null;
    }

    /* ================= BACKUP ================= */

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == Extras.REQ_SCAN) {
            if (res == RESULT_OK && data != null && data.getStringExtra("code") != null) ex.handleScan(data.getStringExtra("code"));
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            final String pass = exportPass;
            exportPass = null;
            if (pass == null && getSharedPreferences("basil", MODE_PRIVATE).getBoolean("exportEncrypt", false)) {
                // Android closed Basil while the file picker was open and the passphrase went with it: never fall back to a plain file
                toast(tr("Basil was restarted while choosing the file. Export again to set the passphrase."));
                return;
            }
            final String plain;
            try { plain = prefs.exportAll(); } catch (Exception e) { toast(tr("Couldn't save the backup") + ": " + e.getMessage()); return; }
            syncJob(pass != null ? tr("Encrypting…") : tr("Saving…"), new SyncStep() {
                public Object run() throws Exception {
                    String body = pass != null ? BackupCrypto.encrypt(plain, pass) : plain;
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri, "wt");
                    os.write(body.getBytes("UTF-8"));
                    os.close();
                    return null;
                }
            }, new SyncDone() { public void done(Object r) { toast(pass != null ? tr("Encrypted backup saved") : tr("Backup saved")); } });
        } else if (req == REQ_IMPORT) {
            final StringBuilder sb = new StringBuilder();
            try {
                BufferedReader br = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(uri), "UTF-8"));
                String l;
                while ((l = br.readLine()) != null) sb.append(l).append('\n');
                br.close();
            } catch (Exception e) { toast(tr("Couldn't read the file")); return; }
            if (BackupCrypto.isEncrypted(sb.toString())) {
                askImportPassphrase(sb.toString(), new OnText() { public void text(String plain) { confirmRestore(plain); } });
                return;
            }
            confirmRestore(sb.toString());
        }
    }

    void confirmRestore(final String text) {
        final StringBuilder sb = new StringBuilder(text);
        {
            confirm(tr("Restore this backup?"), tr("It replaces everything currently in Basil: settings, plan, list, notes and your recipes."), tr("Restore"),
                    new Runnable() {
                        public void run() {
                            try {
                                prefs.importAll(sb.toString());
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
    }

}
