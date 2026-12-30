package it.banta.basil;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;

/**
 * SQLite store for everything that grows or has history: plans, food log, kitchen, prices, recipes, caches.
 * Settings live in the meta table (schema 2). Schema changes bump VERSION and add a step to onUpgrade.
 */
final class Db extends SQLiteOpenHelper {
    static final int VERSION = 4;
    static final String NAME = "basil.db";

    /** Every user table, in the order backups are written and restored. */
    static final String[] TABLES = Migration.TABLES;

    private static Db instance;

    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) { super(c, NAME, null, VERSION); }

    @Override
    public void onConfigure(SQLiteDatabase db) { db.enableWriteAheadLogging(); }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        try { db.execSQL("PRAGMA optimize"); } catch (Exception ignored) { } // cheap; keeps query plans good as tables grow
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String[] ddl = {
                "CREATE TABLE plan (slot TEXT PRIMARY KEY, json TEXT NOT NULL)",
                "CREATE TABLE past_plans (start INTEGER PRIMARY KEY, json TEXT NOT NULL, saved INTEGER NOT NULL)",
                "CREATE TABLE checked (key TEXT PRIMARY KEY)",
                "CREATE TABLE extras (pos INTEGER PRIMARY KEY, text TEXT NOT NULL)",
                "CREATE TABLE notes (rid TEXT PRIMARY KEY, text TEXT NOT NULL)",
                "CREATE TABLE custom_recipes (id TEXT PRIMARY KEY, pos INTEGER NOT NULL, json TEXT NOT NULL)",
                "CREATE TABLE fridge (id TEXT PRIMARY KEY, qty REAL NOT NULL, added INTEGER NOT NULL, expires INTEGER NOT NULL DEFAULT 0)",
                "CREATE TABLE freezer (id INTEGER PRIMARY KEY AUTOINCREMENT, rid TEXT NOT NULL, portions INTEGER NOT NULL, added INTEGER NOT NULL)",
                "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, rid TEXT NOT NULL, time INTEGER NOT NULL, stars INTEGER NOT NULL DEFAULT 0)",
                "CREATE TABLE food_log (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, meal TEXT NOT NULL, name TEXT NOT NULL, ref TEXT NOT NULL DEFAULT '',"
                        + " time INTEGER NOT NULL UNIQUE, kcal REAL, prot REAL, carb REAL, fat REAL, fibre REAL, sugar REAL, salt REAL, fv REAL)",
                "CREATE INDEX food_log_day ON food_log(day)",
                "CREATE TABLE water (day TEXT PRIMARY KEY, glasses INTEGER NOT NULL)",
                "CREATE TABLE weights (time INTEGER PRIMARY KEY, kg REAL NOT NULL)",
                "CREATE TABLE own_prices (store TEXT NOT NULL, ing TEXT NOT NULL, price REAL NOT NULL, PRIMARY KEY (store, ing))",
                "CREATE TABLE aisle_order (store TEXT NOT NULL, pos INTEGER NOT NULL, cat TEXT NOT NULL, PRIMARY KEY (store, pos))",
                "CREATE TABLE products (code TEXT PRIMARY KEY, name TEXT, brand TEXT, json TEXT NOT NULL, ing TEXT, fetched INTEGER NOT NULL)",
                "CREATE TABLE cache (key TEXT PRIMARY KEY, value TEXT, time INTEGER NOT NULL)"};
        for (String s : ddl) db.execSQL(s);
        createV2(db);
        createV3(db);
        createV4(db);
    }

    /**
     * Schema 4 (Basil 2.5): receipts remember how much of the estimate came from your own typed prices, so only
     * Basil's modelled part is calibrated. Adding a column with a default is atomic in SQLite and runs inside
     * onUpgrade's transaction; old rows read 0, which means "compare the whole receipt", exactly as before.
     */
    static void createV4(SQLiteDatabase db) {
        Cursor c = db.rawQuery("PRAGMA table_info(receipts)", null);
        boolean has = false;
        try { while (c.moveToNext()) if ("known_est".equals(c.getString(1))) has = true; } finally { c.close(); }
        if (!has) db.execSQL("ALTER TABLE receipts ADD COLUMN known_est REAL NOT NULL DEFAULT 0");
    }

    /** Schema 3 (Basil 2.3): receipts (real spend per shop) and waste (thrown-away food), plus indexes for lookups. */
    static void createV3(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS receipts (time INTEGER PRIMARY KEY, store TEXT NOT NULL, estimate REAL NOT NULL, actual REAL NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS waste (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, ing TEXT NOT NULL, qty REAL NOT NULL, reason TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX IF NOT EXISTS history_rid ON history(rid, time)");
        db.execSQL("CREATE INDEX IF NOT EXISTS waste_ing ON waste(ing)");
        db.execSQL("CREATE INDEX IF NOT EXISTS freezer_rid ON freezer(rid)");
        db.execSQL("CREATE INDEX IF NOT EXISTS fridge_expires ON fridge(expires)");
        db.execSQL("CREATE INDEX IF NOT EXISTS food_log_ref ON food_log(ref)");
    }

    /** Schema 2 (Basil 2.1): settings, the user's own ingredients and ingredient aliases. */
    static void createV2(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_ingredients (id TEXT PRIMARY KEY, json TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS ingredient_aliases (alias TEXT PRIMARY KEY, ing TEXT NOT NULL, grams REAL NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (from < 2) createV2(db);
        if (from < 3) createV3(db);
        if (from < 4) createV4(db);
        // later steps: if (from < 3) { ... }
    }

    SQLiteDatabase w() { return getWritableDatabase(); }

    /* ---------------- generic helpers ---------------- */

    String one(String sql, String... args) {
        Cursor c = w().rawQuery(sql, args);
        try { return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : null; } finally { c.close(); }
    }

    void clear(String table) { w().delete(table, null, null); }

    /** All rows of a table as JSON objects (for backups). */
    JSONArray dump(String table) throws Exception {
        JSONArray a = new JSONArray();
        Cursor c = w().rawQuery("SELECT * FROM " + table, null);
        try {
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    String n = c.getColumnName(i);
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_NULL: break;
                        case Cursor.FIELD_TYPE_INTEGER: o.put(n, c.getLong(i)); break;
                        case Cursor.FIELD_TYPE_FLOAT: o.put(n, c.getDouble(i)); break;
                        default: o.put(n, c.getString(i));
                    }
                }
                a.put(o);
            }
        } finally { c.close(); }
        return a;
    }

    /** Replace a table's rows from a backup dump. Unknown columns are ignored. */
    void load(SQLiteDatabase db, String table, JSONArray rows) throws Exception {
        db.delete(table, null, null);
        Set<String> cols = new HashSet<String>();
        Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
        try { while (c.moveToNext()) cols.add(c.getString(1)); } finally { c.close(); }
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.getJSONObject(i);
            ContentValues v = new ContentValues();
            Iterator<String> k = o.keys();
            while (k.hasNext()) {
                String n = k.next();
                if (!cols.contains(n)) continue;
                Object x = o.get(n);
                if (x instanceof Integer || x instanceof Long) v.put(n, ((Number) x).longValue());
                else if (x instanceof Number) v.put(n, ((Number) x).doubleValue());
                else if (x instanceof Boolean) v.put(n, ((Boolean) x) ? 1 : 0);
                else if (x != JSONObject.NULL) v.put(n, String.valueOf(x));
            }
            db.insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    /* ---------------- plan ---------------- */

    String planJson() { return one("SELECT json FROM plan WHERE slot='current'"); }

    void savePlanJson(String j) {
        if (j == null) { w().delete("plan", "slot='current'", null); return; }
        ContentValues v = new ContentValues();
        v.put("slot", "current"); v.put("json", j);
        w().insertWithOnConflict("plan", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    List<String> pastPlans() {
        List<String> l = new ArrayList<String>();
        Cursor c = w().rawQuery("SELECT json FROM past_plans ORDER BY start DESC", null);
        try { while (c.moveToNext()) l.add(c.getString(0)); } finally { c.close(); }
        return l;
    }

    void addPastPlan(long start, String json, int keep) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("start", start); v.put("json", json); v.put("saved", System.currentTimeMillis());
            db.insertWithOnConflict("past_plans", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            db.execSQL("DELETE FROM past_plans WHERE start NOT IN (SELECT start FROM past_plans ORDER BY start DESC LIMIT " + keep + ")");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void setPastPlans(List<String> jsons) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("past_plans", null, null);
            for (String j : jsons) {
                Plan p = Legacy.plan(j);
                if (p == null) continue;
                ContentValues v = new ContentValues();
                v.put("start", p.start); v.put("json", j); v.put("saved", System.currentTimeMillis());
                db.insertWithOnConflict("past_plans", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /* ---------------- shopping ticks & extras ---------------- */

    Set<String> checked() {
        Set<String> s = new HashSet<String>();
        Cursor c = w().rawQuery("SELECT key FROM checked", null);
        try { while (c.moveToNext()) s.add(c.getString(0)); } finally { c.close(); }
        return s;
    }

    void setChecked(Set<String> s) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("checked", null, null);
            for (String k : s) { ContentValues v = new ContentValues(); v.put("key", k); db.insert("checked", null, v); }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<String> extras() {
        List<String> l = new ArrayList<String>();
        Cursor c = w().rawQuery("SELECT text FROM extras ORDER BY pos", null);
        try { while (c.moveToNext()) l.add(c.getString(0)); } finally { c.close(); }
        return l;
    }

    void setExtras(List<String> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("extras", null, null);
            for (int i = 0; i < l.size(); i++) { ContentValues v = new ContentValues(); v.put("pos", i); v.put("text", l.get(i)); db.insert("extras", null, v); }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /* ---------------- notes & user recipes ---------------- */

    String note(String rid) { String s = one("SELECT text FROM notes WHERE rid=?", rid); return s == null ? "" : s; }

    void setNote(String rid, String text) {
        if (text == null || text.trim().isEmpty()) { w().delete("notes", "rid=?", new String[]{rid}); return; }
        ContentValues v = new ContentValues();
        v.put("rid", rid); v.put("text", text);
        w().insertWithOnConflict("notes", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    List<Recipe> customRecipes() {
        List<Recipe> l = new ArrayList<Recipe>();
        Cursor c = w().rawQuery("SELECT json FROM custom_recipes ORDER BY pos", null);
        try {
            while (c.moveToNext()) {
                try { Recipe r = Legacy.recipe(new JSONObject(c.getString(0))); if (r != null) l.add(r); } catch (Exception ignored) { }
            }
        } finally { c.close(); }
        return l;
    }

    void setCustomRecipes(List<Recipe> list) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("custom_recipes", null, null);
            for (int i = 0; i < list.size(); i++) {
                try {
                    ContentValues v = new ContentValues();
                    v.put("id", list.get(i).id); v.put("pos", i); v.put("json", Legacy.recipeJson(list.get(i)).toString());
                    db.insertWithOnConflict("custom_recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE);
                } catch (Exception ignored) { }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /** Insert v1.9 user recipes exactly as stored (no ingredient check: recipe data may not be loaded yet). */
    void setCustomRecipesRaw(JSONArray a) throws Exception {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("custom_recipes", null, null);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null || !o.has("id")) continue;
                ContentValues v = new ContentValues();
                v.put("id", o.getString("id")); v.put("pos", i); v.put("json", o.toString());
                db.insertWithOnConflict("custom_recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    int count(String table) { String s = one("SELECT COUNT(*) FROM " + table); return s == null ? 0 : Integer.parseInt(s); }

    /* ---------------- meta (settings) ---------------- */

    String meta(String key) {
        Cursor c = w().rawQuery("SELECT value FROM meta WHERE key=?", new String[]{key});
        try { return c.moveToFirst() ? c.getString(0) : null; } finally { c.close(); }
    }

    void putMeta(String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key); v.put("value", value);
        w().insertWithOnConflict("meta", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /* ---------------- own ingredients & aliases ---------------- */

    List<String> customIngredients() {
        List<String> l = new ArrayList<String>();
        Cursor c = w().rawQuery("SELECT json FROM custom_ingredients ORDER BY id", null);
        try { while (c.moveToNext()) l.add(c.getString(0)); } finally { c.close(); }
        return l;
    }

    void putCustomIngredient(String id, String json) {
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("json", json);
        w().insertWithOnConflict("custom_ingredients", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void deleteCustomIngredient(String id) { w().delete("custom_ingredients", "id=?", new String[]{id}); }

    /** alias → {ingredient id, grams per piece or 0} */
    Map<String, String[]> aliases() {
        Map<String, String[]> m = new LinkedHashMap<String, String[]>();
        Cursor c = w().rawQuery("SELECT alias, ing, grams FROM ingredient_aliases", null);
        try { while (c.moveToNext()) m.put(c.getString(0), new String[]{c.getString(1), String.valueOf(c.getDouble(2))}); } finally { c.close(); }
        return m;
    }

    void putAlias(String alias, String ing, double grams) {
        ContentValues v = new ContentValues();
        v.put("alias", alias); v.put("ing", ing); v.put("grams", grams);
        w().insertWithOnConflict("ingredient_aliases", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /* ---------------- kitchen ---------------- */

    Map<String, FridgeItem> fridge() {
        Map<String, FridgeItem> m = new LinkedHashMap<String, FridgeItem>();
        Cursor c = w().rawQuery("SELECT id, qty, added, expires FROM fridge ORDER BY added", null);
        try {
            while (c.moveToNext()) { FridgeItem f = new FridgeItem(c.getString(0), c.getDouble(1), c.getLong(2)); f.expires = c.getLong(3); m.put(f.id, f); }
        } finally { c.close(); }
        return m;
    }

    void setFridge(Map<String, FridgeItem> m) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("fridge", null, null);
            for (FridgeItem f : m.values()) {
                ContentValues v = new ContentValues();
                v.put("id", f.id); v.put("qty", f.qty); v.put("added", f.added); v.put("expires", f.expires);
                db.insertWithOnConflict("fridge", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<FrozenPortion> freezer() {
        List<FrozenPortion> l = new ArrayList<FrozenPortion>();
        Cursor c = w().rawQuery("SELECT rid, portions, added FROM freezer ORDER BY id", null);
        try { while (c.moveToNext()) l.add(new FrozenPortion(c.getString(0), c.getInt(1), c.getLong(2))); } finally { c.close(); }
        return l;
    }

    void setFreezer(List<FrozenPortion> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("freezer", null, null);
            for (FrozenPortion f : l) {
                if (f.portions <= 0) continue;
                ContentValues v = new ContentValues();
                v.put("rid", f.rid); v.put("portions", f.portions); v.put("added", f.added);
                db.insert("freezer", null, v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<Cooked> history() {
        List<Cooked> l = new ArrayList<Cooked>();
        Cursor c = w().rawQuery("SELECT rid, time, stars FROM history ORDER BY time, id", null);
        try { while (c.moveToNext()) l.add(new Cooked(c.getString(0), c.getLong(1), c.getInt(2))); } finally { c.close(); }
        return l;
    }

    void setHistory(List<Cooked> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("history", null, null);
            for (int i = Math.max(0, l.size() - 1000); i < l.size(); i++) {
                Cooked h = l.get(i);
                ContentValues v = new ContentValues();
                v.put("rid", h.rid); v.put("time", h.time); v.put("stars", h.stars);
                db.insert("history", null, v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /* ---------------- food log, water, weight ---------------- */

    static final String FOOD_COLS = "day, meal, name, ref, time, kcal, prot, carb, fat, fibre, sugar, salt, fv";

    static Nutrition.Entry entry(Cursor c) {
        Nutrition.Entry x = new Nutrition.Entry();
        x.day = c.getString(0); x.meal = c.getString(1); x.name = c.getString(2); x.ref = c.getString(3); x.time = c.getLong(4);
        x.n.kcal = c.getDouble(5); x.n.prot = c.getDouble(6); x.n.carb = c.getDouble(7); x.n.fat = c.getDouble(8);
        x.n.fibre = c.getDouble(9); x.n.sugar = c.getDouble(10); x.n.salt = c.getDouble(11); x.n.fv = c.getDouble(12);
        return x;
    }

    static ContentValues values(Nutrition.Entry x) {
        ContentValues v = new ContentValues();
        v.put("day", x.day); v.put("meal", x.meal); v.put("name", x.name); v.put("ref", x.ref == null ? "" : x.ref); v.put("time", x.time);
        v.put("kcal", x.n.kcal); v.put("prot", x.n.prot); v.put("carb", x.n.carb); v.put("fat", x.n.fat);
        v.put("fibre", x.n.fibre); v.put("sugar", x.n.sugar); v.put("salt", x.n.salt); v.put("fv", x.n.fv);
        return v;
    }

    /** Entries on or after a day key (yyyyMMdd); pass "" for everything. */
    List<Nutrition.Entry> foodLog(String fromDay) {
        List<Nutrition.Entry> l = new ArrayList<Nutrition.Entry>();
        Cursor c = w().rawQuery("SELECT " + FOOD_COLS + " FROM food_log WHERE day >= ? ORDER BY time", new String[]{fromDay});
        try { while (c.moveToNext()) l.add(entry(c)); } finally { c.close(); }
        return l;
    }

    /**
     * Adds a food log entry. time is the entry's key, so two entries logged in the same millisecond (a double tap, the
     * widget and the app at once, a quick-log of several items) used to replace each other: the time is moved on to the
     * next free millisecond instead, and the caller's entry gets the time it was stored under.
     */
    void addFood(Nutrition.Entry x) {
        SQLiteDatabase db = w();
        for (int i = 0; i < 1000; i++) {
            android.database.Cursor c = db.rawQuery("SELECT 1 FROM food_log WHERE time=?", new String[]{String.valueOf(x.time)});
            boolean taken = c.moveToFirst();
            c.close();
            if (!taken) break;
            x.time++;
        }
        db.insertWithOnConflict("food_log", null, values(x), SQLiteDatabase.CONFLICT_ABORT);
    }

    void deleteFood(long time) { w().delete("food_log", "time=?", new String[]{String.valueOf(time)}); }

    void setFoodLog(List<Nutrition.Entry> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("food_log", null, null);
            for (Nutrition.Entry x : l) db.insertWithOnConflict("food_log", null, values(x), SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void pruneFood(String beforeDay) { w().delete("food_log", "day < ?", new String[]{beforeDay}); }

    int water(String day) { String s = one("SELECT glasses FROM water WHERE day=?", day); return s == null ? 0 : Integer.parseInt(s); }

    Map<String, Integer> waterFrom(String fromDay) {
        Map<String, Integer> m = new TreeMap<String, Integer>();
        Cursor c = w().rawQuery("SELECT day, glasses FROM water WHERE day >= ?", new String[]{fromDay});
        try { while (c.moveToNext()) m.put(c.getString(0), c.getInt(1)); } finally { c.close(); }
        return m;
    }

    void setWater(String day, int glasses) {
        ContentValues v = new ContentValues();
        v.put("day", day); v.put("glasses", glasses);
        w().insertWithOnConflict("water", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    List<double[]> weights() {
        List<double[]> l = new ArrayList<double[]>();
        Cursor c = w().rawQuery("SELECT time, kg FROM weights ORDER BY time", null);
        try { while (c.moveToNext()) l.add(new double[]{c.getLong(0), c.getDouble(1)}); } finally { c.close(); }
        return l;
    }

    void setWeights(List<double[]> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("weights", null, null);
            for (double[] e : l) { ContentValues v = new ContentValues(); v.put("time", (long) e[0]); v.put("kg", e[1]); db.insertWithOnConflict("weights", null, v, SQLiteDatabase.CONFLICT_REPLACE); }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /* ---------------- receipts & waste (schema 3) ---------------- */

    /** {time, estimate, actual} newest first, plus the store in a parallel list. */
    List<double[]> receipts(List<String> stores) {
        List<double[]> l = new ArrayList<double[]>();
        Cursor c = w().rawQuery("SELECT time, estimate, actual, store, known_est FROM receipts ORDER BY time DESC LIMIT 50", null);
        try { while (c.moveToNext()) { l.add(new double[]{c.getLong(0), c.getDouble(1), c.getDouble(2), c.getDouble(4)}); if (stores != null) stores.add(c.getString(3)); } } finally { c.close(); }
        return l;
    }

    /** Stores a receipt; time moves on to the next free millisecond so it never replaces another one. Returns the time used. */
    long addReceipt(long time, String store, double estimate, double actual, double known) {
        SQLiteDatabase db = w();
        for (int i = 0; i < 1000; i++) {
            Cursor c = db.rawQuery("SELECT 1 FROM receipts WHERE time=?", new String[]{String.valueOf(time)});
            boolean taken = c.moveToFirst();
            c.close();
            if (!taken) break;
            time++;
        }
        ContentValues v = new ContentValues();
        v.put("time", time); v.put("store", store == null ? "" : store); v.put("estimate", estimate); v.put("actual", actual); v.put("known_est", known);
        db.insertWithOnConflict("receipts", null, v, SQLiteDatabase.CONFLICT_ABORT);
        return time;
    }

    /**
     * Notes thrown-away food and takes it out of the kitchen in one transaction, so a crash or a sync in between can't
     * leave a waste row without the stock change (or the reverse). after = the item as it should be now, or null to
     * remove it. Returns the waste row's time (moved on past any row with the same time).
     */
    long wasteAndFridge(long time, String ing, double qty, String reason, FridgeItem after) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            for (int i = 0; i < 1000; i++) {
                Cursor c = db.rawQuery("SELECT 1 FROM waste WHERE time=? AND ing=?", new String[]{String.valueOf(time), ing});
                boolean taken = c.moveToFirst();
                c.close();
                if (!taken) break;
                time++;
            }
            ContentValues v = new ContentValues();
            v.put("time", time); v.put("ing", ing); v.put("qty", qty); v.put("reason", reason == null ? "" : reason);
            db.insert("waste", null, v);
            if (after == null) db.delete("fridge", "id=?", new String[]{ing});
            else putFridgeRow(db, after);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return time;
    }

    /** Undoes wasteAndFridge for that one item only: removes the waste row and puts the item back as it was. */
    void undoWaste(long time, String ing, FridgeItem before) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("waste", "time=? AND ing=?", new String[]{String.valueOf(time), ing});
            putFridgeRow(db, before);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    static void putFridgeRow(SQLiteDatabase db, FridgeItem f) {
        ContentValues v = new ContentValues();
        v.put("id", f.id); v.put("qty", f.qty); v.put("added", f.added); v.put("expires", f.expires);
        db.insertWithOnConflict("fridge", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Puts a deleted receipt back exactly as it was (same time key, so sync sees no change). */
    void restoreReceipt(double[] x, String store) {
        ContentValues v = new ContentValues();
        v.put("time", (long) x[0]); v.put("store", store == null ? "" : store); v.put("estimate", x[1]); v.put("actual", x[2]); v.put("known_est", x.length > 3 ? x[3] : 0);
        w().insertWithOnConflict("receipts", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void deleteReceipt(long time) { w().delete("receipts", "time=?", new String[]{String.valueOf(time)}); }

    /** {time, qty} and the ingredient ids in a parallel list, since a given time. */
    List<double[]> waste(long since, List<String> ings) {
        List<double[]> l = new ArrayList<double[]>();
        Cursor c = w().rawQuery("SELECT time, qty, ing FROM waste WHERE time >= ? ORDER BY time DESC", new String[]{String.valueOf(since)});
        try { while (c.moveToNext()) { l.add(new double[]{c.getLong(0), c.getDouble(1)}); ings.add(c.getString(2)); } } finally { c.close(); }
        return l;
    }

    void addWaste(long time, String ing, double qty, String reason) {
        ContentValues v = new ContentValues();
        v.put("time", time); v.put("ing", ing); v.put("qty", qty); v.put("reason", reason == null ? "" : reason);
        w().insert("waste", null, v);
    }

    /* ---------------- prices & aisles ---------------- */

    /** Keys are "store:ingredient", as the rest of the app uses them. */
    Map<String, Double> ownPrices() {
        Map<String, Double> m = new HashMap<String, Double>();
        Cursor c = w().rawQuery("SELECT store, ing, price FROM own_prices", null);
        try { while (c.moveToNext()) m.put(c.getString(0) + ":" + c.getString(1), c.getDouble(2)); } finally { c.close(); }
        return m;
    }

    void setOwnPrices(Map<String, Double> m) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("own_prices", null, null);
            for (Map.Entry<String, Double> e : m.entrySet()) {
                String[] k = e.getKey().split(":", 2);
                if (k.length < 2) continue;
                ContentValues v = new ContentValues();
                v.put("store", k[0]); v.put("ing", k[1]); v.put("price", e.getValue());
                db.insertWithOnConflict("own_prices", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /** Aisle order for a store ("" = default for all stores). */
    List<String> aisleOrder(String store) {
        List<String> l = new ArrayList<String>();
        Cursor c = w().rawQuery("SELECT cat FROM aisle_order WHERE store=? ORDER BY pos", new String[]{store});
        try { while (c.moveToNext()) l.add(c.getString(0)); } finally { c.close(); }
        return l;
    }

    void setAisleOrder(String store, List<String> l) {
        SQLiteDatabase db = w();
        db.beginTransaction();
        try {
            db.delete("aisle_order", "store=?", new String[]{store});
            for (int i = 0; i < l.size(); i++) { ContentValues v = new ContentValues(); v.put("store", store); v.put("pos", i); v.put("cat", l.get(i)); db.insert("aisle_order", null, v); }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /* ---------------- barcode products ---------------- */

    String product(String code) { return one("SELECT json FROM products WHERE code=?", code); }

    String productIng(String code) { return one("SELECT ing FROM products WHERE code=?", code); }

    void saveProduct(String code, String name, String brand, String json, String ing) {
        ContentValues v = new ContentValues();
        v.put("code", code); v.put("name", name); v.put("brand", brand); v.put("json", json); v.put("ing", ing); v.put("fetched", System.currentTimeMillis());
        w().insertWithOnConflict("products", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void setProductIng(String code, String ing) {
        ContentValues v = new ContentValues();
        v.put("ing", ing);
        w().update("products", v, "code=?", new String[]{code});
    }

    /* ---------------- small caches ---------------- */

    String cache(String key) { return one("SELECT value FROM cache WHERE key=?", key); }

    long cacheTime(String key) { String s = one("SELECT time FROM cache WHERE key=?", key); return s == null ? 0 : Long.parseLong(s); }

    void putCache(String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key); v.put("value", value); v.put("time", System.currentTimeMillis());
        w().insertWithOnConflict("cache", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void pruneCache(String prefix, String beforeKey) {
        w().delete("cache", "key LIKE ? AND key < ?", new String[]{prefix + "%", beforeKey});
    }
}
