package it.banta.basil;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;

/** Everything lives in SQLite (see Db); settings in its meta table. Migrates v1.9 and v2.0 data on first run. */
final class Prefs {
    private final SharedPreferences sp;

    private final Context ctx;

    private final Db db;

    static final String[] LEGACY_KEYS = Migration.LEGACY_KEYS;
    /** 1 = v1.9 (SharedPreferences), 2 = v2.0 (SQLite + settings in prefs), 3 = v2.1 (settings in SQLite too). */
    static final int STORAGE = 3;

    Prefs(Context c) {
        ctx = c.getApplicationContext();
        sp = ctx.getSharedPreferences("basil", Context.MODE_PRIVATE);
        db = Db.get(ctx);
        migrate();
        repairCustom();
    }

    /**
     * 2.0.0 migrated user recipes before the ingredient list was loaded and dropped them. The originals were kept in
     * basil_v19_backup; put them back once if the table is still empty.
     */
    void repairCustom() {
        if (sp.getBoolean("customRepaired", false)) return;
        try {
            String raw = ctx.getSharedPreferences("basil_v19_backup", Context.MODE_PRIVATE).getString("custom", null);
            if (raw != null && db.count("custom_recipes") == 0) db.setCustomRecipesRaw(new JSONArray(raw));
        } catch (Exception ignored) { }
        sp.edit().putBoolean("customRepaired", true).apply();
    }

    Db db() { return db; }

    /**
     * One-time move of v1.9 data from SharedPreferences into SQLite. Runs in a single transaction;
     * the old values are copied to "basil_v19_backup" before they are removed, so nothing can be lost.
     */
    void migrate() {
        synchronized (Prefs.class) { migrateLocked(); }
    }

    private void migrateLocked() {
        int storage = sp.getInt("storage", 1);
        if (storage >= STORAGE) return;
        if (storage < 2) migrateV19();
        if (storage < 3) migrateSettings();
    }

    /** v1.9 → SQLite: rows come from the pure Migration class and load with the same code as a backup restore. */
    private void migrateV19() {
        boolean any = false;
        for (String k : LEGACY_KEYS) if (sp.contains(k)) any = true;
        if (any) {
            try {
                JSONObject tables = Migration.tables(sp.getAll(), System.currentTimeMillis());
                android.database.sqlite.SQLiteDatabase w = db.w();
                w.beginTransaction();
                try {
                    for (String t : Db.TABLES) if (tables.optJSONArray(t) != null && tables.getJSONArray(t).length() > 0) db.load(w, t, tables.getJSONArray(t));
                    w.setTransactionSuccessful();
                } finally { w.endTransaction(); }
            } catch (RuntimeException e) { throw e; } catch (Exception e) { throw new RuntimeException(e); }
            // keep a copy of the old values, then drop them from the settings file
            SharedPreferences bak = ctx.getSharedPreferences("basil_v19_backup", Context.MODE_PRIVATE);
            SharedPreferences.Editor be = bak.edit(), e = sp.edit();
            for (String k : LEGACY_KEYS) {
                if (!sp.contains(k)) continue;
                Object v = sp.getAll().get(k);
                if (v instanceof String) be.putString(k, (String) v);
                else if (v instanceof Long) be.putLong(k, (Long) v);
                else if (v instanceof Set) { Set<String> ss = new HashSet<String>(); for (Object o : (Set<?>) v) ss.add(String.valueOf(o)); be.putStringSet(k, ss); }
                e.remove(k);
            }
            be.putLong("migratedAt", System.currentTimeMillis()).commit();
            e.putBoolean("customRepaired", true).commit(); // recipes were copied raw: nothing to repair
        }
        sp.edit().putInt("storage", 2).commit();
    }

    /** v2.0 → v2.1: settings move from SharedPreferences into the SQLite meta table (backups become one atomic unit). */
    private void migrateSettings() {
        String j = sp.getString("settings", null);
        if (j != null) {
            db.putMeta("settings", j);
            ctx.getSharedPreferences("basil_v20_backup", Context.MODE_PRIVATE).edit().putString("settings", j).putLong("migratedAt", System.currentTimeMillis()).commit();
            String lang = "auto";
            try { lang = new JSONObject(j).optString("lang", "auto"); } catch (Exception ignored) { }
            sp.edit().remove("settings").putString("lang", lang).commit();
        }
        sp.edit().putInt("storage", 3).commit();
    }

    Settings loadSettings() {
        Settings s = new Settings();
        String j = db.meta("settings");
        if (j == null) j = sp.getString("settings", null);
        if (j == null) return s;
        try {
            JSONObject o = new JSONObject(j);
            s.diet = o.optString("diet", s.diet);
            s.excl = set(o.optJSONArray("excl"), s.excl);
            s.dislikes = set(o.optJSONArray("dislikes"), s.dislikes);
            s.stores = set(o.optJSONArray("stores"), s.stores);
            s.pantry = set(o.optJSONArray("pantry"), s.pantry);
            s.favs = set(o.optJSONArray("favs"), s.favs);
            s.people = o.optInt("people", s.people);
            s.breakfast = o.optBoolean("breakfast", s.breakfast);
            s.lunch = o.optBoolean("lunch", s.lunch);
            s.dinner = o.optBoolean("dinner", s.dinner);
            s.weekdayMax = o.optInt("weekdayMax", s.weekdayMax);
            s.shopFrom = o.optInt("shopFrom", 0); s.shopTo = o.optInt("shopTo", 6); s.shopStart = o.optLong("shopStart", 0);
            s.activeStore = o.optString("activeStore", "");
            s.onboarded = o.optBoolean("onboarded", false);
            s.budget = o.optBoolean("budget", false);
            s.theme = o.optString("theme", s.theme);
            s.accent = o.optInt("accent", 0);
            s.lang = o.optString("lang", s.lang);
            JSONArray wd = o.optJSONArray("workDays");
            if (wd != null) { s.workDays.clear(); for (int i = 0; i < wd.length(); i++) s.workDays.add(wd.optInt(i)); }
            s.workCold = o.optBoolean("workCold", false);
            s.workLunches = o.optInt("workLunches", 1);
            s.leftovers = o.optBoolean("leftovers", true);
            s.hidden = set(o.optJSONArray("hidden"), s.hidden);
            s.useUp = set(o.optJSONArray("useUp"), s.useUp);
            s.seasonal = o.optBoolean("seasonal", true);
            s.snackMorning = o.optBoolean("snackMorning", false);
            s.snackEvening = o.optBoolean("snackEvening", false);
            s.religion = set(o.optJSONArray("religion"), s.religion);
            s.style = set(o.optJSONArray("style"), s.style);
            s.veggieDays = o.optInt("veggieDays", 0);
            s.fishPerWeek = o.optInt("fishPerWeek", 0);
            s.loveSpicy = o.optBoolean("loveSpicy", false);
            s.batch = o.optBoolean("batch", false);
            s.keepsWell = o.optBoolean("keepsWell", false);
            s.bulkStaples = o.optBoolean("bulkStaples", false);
            s.fitness = o.optString("fitness", "none");
            s.weightKg = o.optInt("weightKg", 70);
            s.sex = o.optString("sex", "x");
            s.age = o.optInt("age", 30);
            s.heightCm = o.optInt("heightCm", 170);
            s.activity = o.optInt("activity", 1);
            s.weightGoal = o.optString("weightGoal", "keep");
            s.kcalCustom = o.optInt("kcalCustom", 0);
            s.balanced = o.optBoolean("balanced", true);
            s.hcMeals = o.optBoolean("hcMeals", true);
            s.remindLead = o.optBoolean("remindLead", true);
            s.trainingDays = o.optBoolean("trainingDays", false);
            s.gapFlags = o.optBoolean("gapFlags", true);
            s.hcActivity = o.optBoolean("hcActivity", false);
            s.planFromFridge = o.optBoolean("planFromFridge", true);
            s.remindPrep = o.optBoolean("remindPrep", false);
            s.remindDinner = o.optBoolean("remindDinner", false);
            s.prepTime = o.optInt("prepTime", s.prepTime);
            s.dinnerTime = o.optInt("dinnerTime", s.dinnerTime);
            s.cuisinesLove = set(o.optJSONArray("cuisinesLove"), s.cuisinesLove);
            s.cuisinesAvoid = set(o.optJSONArray("cuisinesAvoid"), s.cuisinesAvoid);
            JSONObject cs = o.optJSONObject("catStore");
            if (cs != null) { Iterator<String> ck = cs.keys(); while (ck.hasNext()) { String k = ck.next(); s.catStore.put(k, cs.optString(k, "")); } }
            // v1 "nuts" covered peanuts too; keep that meaning after peanuts got their own option
            if (o.optInt("ver", 1) < 2 && s.excl.contains("N")) s.excl.add("K");
        } catch (Exception e) { /* fall back to defaults */ }
        return s;
    }

    void saveSettings(Settings s) {
        try {
            JSONObject o = new JSONObject();
            o.put("diet", s.diet);
            o.put("excl", arr(s.excl));
            o.put("dislikes", arr(s.dislikes));
            o.put("stores", arr(s.stores));
            o.put("pantry", arr(s.pantry));
            o.put("favs", arr(s.favs));
            o.put("people", s.people);
            o.put("breakfast", s.breakfast);
            o.put("lunch", s.lunch);
            o.put("dinner", s.dinner);
            o.put("weekdayMax", s.weekdayMax);
            o.put("shopFrom", s.shopFrom); o.put("shopTo", s.shopTo); o.put("shopStart", s.shopStart);
            o.put("activeStore", s.activeStore);
            o.put("onboarded", s.onboarded);
            o.put("budget", s.budget);
            o.put("theme", s.theme);
            o.put("accent", s.accent);
            o.put("lang", s.lang);
            JSONArray wd = new JSONArray();
            for (Integer d : s.workDays) wd.put(d.intValue());
            o.put("workDays", wd);
            o.put("workCold", s.workCold);
            o.put("workLunches", s.workLunches);
            o.put("leftovers", s.leftovers);
            o.put("hidden", arr(s.hidden));
            o.put("useUp", arr(s.useUp));
            o.put("seasonal", s.seasonal);
            o.put("snackMorning", s.snackMorning);
            o.put("snackEvening", s.snackEvening);
            o.put("religion", arr(s.religion));
            o.put("style", arr(s.style));
            o.put("veggieDays", s.veggieDays);
            o.put("fishPerWeek", s.fishPerWeek);
            o.put("loveSpicy", s.loveSpicy);
            o.put("batch", s.batch);
            o.put("keepsWell", s.keepsWell);
            o.put("bulkStaples", s.bulkStaples);
            o.put("fitness", s.fitness);
            o.put("weightKg", s.weightKg);
            o.put("sex", s.sex);
            o.put("age", s.age);
            o.put("heightCm", s.heightCm);
            o.put("activity", s.activity);
            o.put("weightGoal", s.weightGoal);
            o.put("kcalCustom", s.kcalCustom);
            o.put("balanced", s.balanced);
            o.put("hcMeals", s.hcMeals);
            o.put("remindLead", s.remindLead);
            o.put("trainingDays", s.trainingDays);
            o.put("gapFlags", s.gapFlags);
            o.put("hcActivity", s.hcActivity);
            o.put("planFromFridge", s.planFromFridge);
            o.put("remindPrep", s.remindPrep);
            o.put("remindDinner", s.remindDinner);
            o.put("prepTime", s.prepTime);
            o.put("dinnerTime", s.dinnerTime);
            o.put("cuisinesLove", arr(s.cuisinesLove));
            o.put("cuisinesAvoid", arr(s.cuisinesAvoid));
            JSONObject cs = new JSONObject();
            for (Map.Entry<String, String> e : s.catStore.entrySet()) if (!e.getValue().isEmpty()) cs.put(e.getKey(), e.getValue());
            o.put("catStore", cs);
            o.put("ver", 2);
            db.putMeta("settings", o.toString());
            sp.edit().putString("lang", s.lang).apply(); // read before the database opens (attachBaseContext)
        } catch (Exception e) { /* ignore */ }
    }

    Plan loadPlan() { return Legacy.plan(db.planJson()); }

    static Plan planFrom(String j) { return Legacy.plan(j); }

    static String planJson(Plan p) { return Legacy.planJson(p); }

    void savePlan(Plan p) {
        String j = planJson(p);
        if (j != null) db.savePlanJson(j);
        PlanWidget.updateAll(ctx);
        try { Reminders.schedule(ctx); } catch (Throwable ignored) { } // lead-time reminders follow the plan
    }

    /** Snapshot of plan, ticks, fridge, freezer and past weeks, for undo. */
    String[] snapshot() {
        return new String[]{db.planJson(), Legacy.stringsJson(checked()), Legacy.fridgeJson(db.fridge()),
                Legacy.freezerJson(db.freezer()), Legacy.stringsJson(db.pastPlans())};
    }

    void restore(String[] snap, List<Nutrition.Entry> log, List<Cooked> hist) {
        android.database.sqlite.SQLiteDatabase w = db.w();
        w.beginTransaction();
        try {
            db.savePlanJson(snap[0]);
            db.setChecked(new HashSet<String>(Legacy.strings(snap[1])));
            db.setFridge(Legacy.fridge(snap[2]));
            db.setFreezer(Legacy.freezer(snap[3]));
            db.setPastPlans(Legacy.strings(snap[4]));
            if (log != null) db.setFoodLog(log);
            if (hist != null) db.setHistory(hist);
            w.setTransactionSuccessful();
        } finally { w.endTransaction(); }
        PlanWidget.updateAll(ctx);
    }

    String note(String rid) { return db.note(rid); }

    void saveNote(String rid, String text) { db.setNote(rid, text); }

    /* ----- user recipes ----- */

    List<Recipe> loadCustom() { return db.customRecipes(); }

    long metaLong(String key) { try { String v = db.meta(key); return v == null ? 0 : Long.parseLong(v); } catch (Exception e) { return 0; } }
    void putMetaLong(String key, long v) { db.putMeta(key, String.valueOf(v)); }

    /* ----- own ingredients & aliases ----- */

    /** Registers the user's ingredients in the catalogue and loads their aliases. Call before loadCustom(). */
    void applyIngredients() {
        try {
            Aliases.register(db.customIngredients());
            Aliases.USER.clear();
            Aliases.USER.putAll(db.aliases());
        } catch (Exception ignored) { }
    }

    List<Ing> ownIngredients() {
        List<Ing> l = new ArrayList<Ing>();
        for (String j : db.customIngredients()) { Ing g = Aliases.fromJson(j); if (g != null) l.add(g); }
        return l;
    }

    void saveIngredient(Ing g) throws Exception {
        db.putCustomIngredient(g.id, Aliases.toJson(g).toString());
        Data.ING.put(g.id, g);
    }

    void deleteIngredient(String id) { db.deleteCustomIngredient(id); }

    void saveAlias(String phrase, String ing, double grams) {
        String k = Aliases.key(phrase);
        if (k.isEmpty()) return;
        db.putAlias(k, ing, grams);
        Aliases.USER.put(k, new String[]{ing, String.valueOf(grams)});
    }

    void deleteAlias(String key) {
        db.w().delete("ingredient_aliases", "alias=?", new String[]{key});
        Aliases.USER.remove(key);
    }

    void saveCustom(List<Recipe> list) { db.setCustomRecipes(list); }

    /* ----- kitchen ----- */

    Map<String, FridgeItem> fridge() { return db.fridge(); }

    void saveFridge(Map<String, FridgeItem> m) { db.setFridge(m); }

    List<Cooked> history() { return db.history(); }

    void saveHistory(List<Cooked> l) { db.setHistory(l); }

    /* ----- nutrition log, water, weight ----- */

    /** About six months of food log, oldest first. */
    List<Nutrition.Entry> foodLog() { return db.foodLog(Nutrition.dayKey(System.currentTimeMillis() - 186L * 86400000L)); }

    void saveFoodLog(List<Nutrition.Entry> l) {
        Nutrition.prune(l, System.currentTimeMillis());
        db.setFoodLog(Legacy.uniqueTimes(l));
        PlanWidget.updateAll(ctx);
    }

    void addFood(Nutrition.Entry e) { db.addFood(e); PlanWidget.updateAll(ctx); }

    void deleteFood(Nutrition.Entry e) { db.deleteFood(e.time); PlanWidget.updateAll(ctx); }

    int water(String day) { return db.water(day); }

    Map<String, Integer> waterFrom(String fromDay) { return db.waterFrom(fromDay); }

    void saveWater(String day, int glasses) { db.setWater(day, glasses); }

    /** Weight entries as {time, kg}, oldest first. */
    List<double[]> weights() { return db.weights(); }
    List<double[]> receipts(List<String> stores) { return db.receipts(stores); }
    long addReceipt(String store, double estimate, double actual, double known) { return db.addReceipt(System.currentTimeMillis(), store, estimate, actual, known); }
    void restoreReceipt(double[] x, String store) { db.restoreReceipt(x, store); }
    long wasteAndFridge(String ing, double qty, String reason, FridgeItem after) { return db.wasteAndFridge(System.currentTimeMillis(), ing, qty, reason, after); }
    void undoWaste(long time, String ing, FridgeItem before) { db.undoWaste(time, ing, before); }
    void deleteReceipt(long time) { db.deleteReceipt(time); }
    List<double[]> waste(long since, List<String> ings) { return db.waste(since, ings); }
    void addWaste(String ing, double qty, String reason) { db.addWaste(System.currentTimeMillis(), ing, qty, reason); }

    void saveWeights(List<double[]> l) {
        List<double[]> keep = l.size() > 400 ? new ArrayList<double[]>(l.subList(l.size() - 400, l.size())) : l;
        db.setWeights(keep);
    }

    List<FrozenPortion> freezer() { return db.freezer(); }

    void saveFreezer(List<FrozenPortion> l) { db.setFreezer(l); }

    List<String> pastPlans() { return db.pastPlans(); }

    void addPastPlan(Plan p) {
        String j = planJson(p);
        if (j != null) db.addPastPlan(p.start, j, 10);
    }

    Map<String, Double> ownPrices() { return db.ownPrices(); }

    void saveOwnPrices(Map<String, Double> m) { db.setOwnPrices(m); }

    /** Aisle order: the active store's own order if it has one, otherwise the default. */
    List<String> aisleOrder(String store) {
        if (store != null) { List<String> l = db.aisleOrder(store); if (!l.isEmpty()) return l; }
        return db.aisleOrder("");
    }

    List<String> aisleOrder() { return db.aisleOrder(""); }

    void saveAisleOrder(List<String> l) { db.setAisleOrder("", l); }

    void saveAisleOrder(String store, List<String> l) { db.setAisleOrder(store == null ? "" : store, l); }

    boolean hasStoreAisles(String store) { return store != null && !db.aisleOrder(store).isEmpty(); }

    /** Make sure recipe data is loaded (receivers and widgets can run without the activity). */
    static synchronized void ensureData(Context c) throws java.io.IOException {
        Settings s = new Prefs(c).loadSettings();
        Data.it = s.lang.equals("it") || (s.lang.equals("auto") && Locale.getDefault().getLanguage().equals("it"));
        Tr.init(c, s.lang);
        if (Data.loaded()) return;
        Data.parse(new java.io.InputStreamReader(c.getAssets().open("ingredients.txt"), "UTF-8"),
                new java.io.InputStreamReader(c.getAssets().open("recipes.txt"), "UTF-8"));
        Data.parseItalian(new java.io.InputStreamReader(c.getAssets().open("recipes_it.txt"), "UTF-8"));
        try { Data.parseSwaps(new java.io.InputStreamReader(c.getAssets().open("substitutions.txt"), "UTF-8")); } catch (Exception ignored) { }
        Prefs p = new Prefs(c);
        p.applyIngredients();
        Data.setCustom(p.loadCustom());
    }

    /** Load fridge/history/prices/aisles into the settings object the planner and list read. */
    void applyKitchen(Settings s) {
        Map<String, FridgeItem> f = fridge();
        Kitchen.prune(f, System.currentTimeMillis());
        Kitchen.apply(s, f, history(), System.currentTimeMillis());
        s.ownPrices = ownPrices();
        s.aisleOrder = aisleOrder(s.activeStore);
    }

    String cachedShops() { return db.cache("shops"); }
    long cachedShopsTime() { return db.cacheTime("shops"); }
    double[] cachedShopsLoc() {
        String s = db.cache("shopsLoc");
        try { String[] p = s.split(","); return new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])}; } catch (Exception e) { return new double[]{0, 0}; }
    }
    void cacheShops(String json, double lat, double lon) {
        db.putCache("shops", json);
        db.putCache("shopsLoc", lat + "," + lon);
    }

    /* ----- backup ----- */

    static final int BACKUP_FORMAT = Migration.FORMAT;

    /** Full state: settings plus every table. Format 2; format 1 (v1.9 SharedPreferences dump) is still importable. */
    String exportAll() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "Basil");
        root.put("format", BACKUP_FORMAT);
        root.put("schema", Db.VERSION);
        root.put("device", android.os.Build.MODEL);
        root.put("appVersion", BuildInfo.VERSION);
        root.put("created", System.currentTimeMillis());
        JSONObject prefs = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) prefs.put(e.getKey(), wrap(e.getValue()));
        root.put("prefs", prefs);
        JSONObject tables = new JSONObject();
        for (String t : Db.TABLES) if (!t.equals("cache")) tables.put(t, db.dump(t));
        root.put("tables", tables);
        return root.toString(1);
    }

    static JSONObject wrap(Object v) throws Exception {
        JSONObject w = new JSONObject();
        if (v instanceof Set) { JSONArray a = new JSONArray(); for (Object x : (Set<?>) v) a.put(String.valueOf(x)); w.put("t", "set"); w.put("v", a); }
        else if (v instanceof Boolean) { w.put("t", "bool"); w.put("v", v); }
        else if (v instanceof Integer) { w.put("t", "int"); w.put("v", v); }
        else if (v instanceof Long) { w.put("t", "long"); w.put("v", v); }
        else if (v instanceof Float) { w.put("t", "float"); w.put("v", ((Float) v).doubleValue()); }
        else { w.put("t", "str"); w.put("v", String.valueOf(v)); }
        return w;
    }

    static void unwrap(SharedPreferences.Editor ed, String k, JSONObject w) throws Exception {
        String t = w.getString("t");
        if (t.equals("set")) { Set<String> st = new HashSet<String>(); JSONArray a = w.getJSONArray("v"); for (int i = 0; i < a.length(); i++) st.add(a.getString(i)); ed.putStringSet(k, st); }
        else if (t.equals("bool")) ed.putBoolean(k, w.getBoolean("v"));
        else if (t.equals("int")) ed.putInt(k, w.getInt("v"));
        else if (t.equals("long")) ed.putLong(k, w.getLong("v"));
        else if (t.equals("float")) ed.putFloat(k, (float) w.getDouble("v"));
        else ed.putString(k, w.getString("v"));
    }

    /** Replaces all data with a backup. Validates before touching anything. */
    void importAll(String json) throws Exception {
        // every format is first turned into a format-3 backup by pure, tested code (Migration.upgradeBackup)
        JSONObject root = Migration.upgradeBackup(new JSONObject(json), System.currentTimeMillis());
        JSONObject prefs = root.getJSONObject("prefs");
        JSONObject tables = root.getJSONObject("tables");
        android.database.sqlite.SQLiteDatabase w = db.w();
        w.beginTransaction();
        try {
            for (String t : Db.TABLES) {
                JSONArray rows = tables.optJSONArray(t);
                if (t.equals("cache") && (rows == null || rows.length() == 0)) continue; // keep the cache unless the backup has one
                db.load(w, t, rows == null ? new JSONArray() : rows);
            }
            w.setTransactionSuccessful();
        } finally { w.endTransaction(); }
        SharedPreferences.Editor ed = sp.edit().clear();
        Iterator<String> keys = prefs.keys();
        while (keys.hasNext()) { String k = keys.next(); unwrap(ed, k, prefs.getJSONObject(k)); }
        ed.putInt("storage", STORAGE).putBoolean("customRepaired", true).commit();
        try { saveSettings(loadSettings()); } catch (Exception ignored) { } // refresh the language mirror
    }

    Set<String> checked() { return db.checked(); }
    void saveChecked(Set<String> s) { db.setChecked(s); }

    List<String> extras() { return db.extras(); }
    void saveExtras(List<String> l) { db.setExtras(l); }

    private static Set<String> set(JSONArray a, Set<String> def) {
        if (a == null) return def;
        Set<String> s = new LinkedHashSet<String>();
        for (int i = 0; i < a.length(); i++) s.add(a.optString(i));
        return s;
    }
    private static JSONArray arr(Set<String> s) {
        JSONArray a = new JSONArray();
        for (String x : s) a.put(x);
        return a;
    }
}
