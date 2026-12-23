package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * v1.9 → SQLite, as pure Java so the JVM tests can run it on frozen fixtures. Input: the old SharedPreferences values
 * (String, Long, Set&lt;String&gt;). Output: rows per table in exactly the shape of a format-2 backup's "tables", which
 * Prefs loads with the same code it uses to restore a backup. Nothing is filtered by the ingredient list (it may not be
 * loaded yet): user recipes are copied as stored.
 */
final class Migration {
    private Migration() { }

    /** Every SQLite table, in backup order. Db uses this list too. */
    static final String[] TABLES = {"plan", "past_plans", "checked", "extras", "notes", "custom_recipes", "fridge", "freezer",
            "history", "food_log", "water", "weights", "own_prices", "aisle_order", "products", "cache",
            "meta", "custom_ingredients", "ingredient_aliases", "receipts", "waste"};

    static String str(Map<String, ?> sp, String k) { Object v = sp.get(k); return v instanceof String ? (String) v : null; }
    static long lng(Map<String, ?> sp, String k) { Object v = sp.get(k); return v instanceof Number ? ((Number) v).longValue() : 0; }

    static JSONObject row(Object... kv) throws Exception {
        JSONObject o = new JSONObject();
        for (int i = 0; i + 1 < kv.length; i += 2) if (kv[i + 1] != null) o.put((String) kv[i], kv[i + 1]);
        return o;
    }

    static JSONObject tables(Map<String, ?> sp, long now) throws Exception {
        JSONObject t = new JSONObject();
        for (String name : TABLES) t.put(name, new JSONArray());

        String plan = str(sp, "plan");
        if (plan != null && Legacy.plan(plan) != null) t.getJSONArray("plan").put(row("slot", "current", "json", plan));

        for (String j : Legacy.strings(str(sp, "pastPlans"))) {
            Plan p = Legacy.plan(j);
            if (p != null) t.getJSONArray("past_plans").put(row("start", p.start, "json", j, "saved", now));
        }
        Object checked = sp.get("checked");
        if (checked instanceof Set) {
            List<String> ks = new ArrayList<String>();
            for (Object o : (Set<?>) checked) ks.add(String.valueOf(o));
            Collections.sort(ks);
            for (String k : ks) t.getJSONArray("checked").put(row("key", k));
        }
        List<String> extras = Legacy.strings(str(sp, "extras"));
        for (int i = 0; i < extras.size(); i++) t.getJSONArray("extras").put(row("pos", i, "text", extras.get(i)));
        for (Map.Entry<String, String> e : Legacy.strMap(str(sp, "notes")).entrySet())
            if (e.getValue() != null) t.getJSONArray("notes").put(row("rid", e.getKey(), "text", e.getValue()));

        try {
            JSONArray custom = new JSONArray(str(sp, "custom") == null ? "[]" : str(sp, "custom"));
            for (int i = 0; i < custom.length(); i++) {
                JSONObject o = custom.optJSONObject(i);
                if (o != null && o.has("id")) t.getJSONArray("custom_recipes").put(row("id", o.getString("id"), "pos", i, "json", o.toString()));
            }
        } catch (Exception ignored) { }

        for (FridgeItem f : Legacy.fridge(str(sp, "fridge")).values())
            t.getJSONArray("fridge").put(row("id", f.id, "qty", f.qty, "added", f.added, "expires", f.expires));
        for (FrozenPortion f : Legacy.freezer(str(sp, "freezer")))
            t.getJSONArray("freezer").put(row("rid", f.rid, "portions", f.portions, "added", f.added));
        for (Cooked h : Legacy.history(str(sp, "history")))
            t.getJSONArray("history").put(row("rid", h.rid, "time", h.time, "stars", h.stars));
        for (Nutrition.Entry x : Legacy.uniqueTimes(Legacy.foodLog(str(sp, "foodlog"))))
            t.getJSONArray("food_log").put(row("day", x.day, "meal", x.meal, "name", x.name, "ref", x.ref == null ? "" : x.ref, "time", x.time,
                    "kcal", x.n.kcal, "prot", x.n.prot, "carb", x.n.carb, "fat", x.n.fat, "fibre", x.n.fibre, "sugar", x.n.sugar, "salt", x.n.salt, "fv", x.n.fv));
        for (Map.Entry<String, Integer> e : Legacy.water(str(sp, "water")).entrySet())
            t.getJSONArray("water").put(row("day", e.getKey(), "glasses", e.getValue()));
        Set<Long> wt = new TreeSet<Long>();
        for (double[] w : Legacy.weights(str(sp, "weights")))
            if (wt.add((long) w[0])) t.getJSONArray("weights").put(row("time", (long) w[0], "kg", w[1]));
        for (Map.Entry<String, Double> e : Legacy.doubles(str(sp, "ownPrices")).entrySet()) {
            String[] k = e.getKey().split(":", 2);
            if (k.length == 2) t.getJSONArray("own_prices").put(row("store", k[0], "ing", k[1], "price", e.getValue()));
        }
        List<String> aisles = Legacy.strings(str(sp, "aisleOrder"));
        for (int i = 0; i < aisles.size(); i++) t.getJSONArray("aisle_order").put(row("store", "", "pos", i, "cat", aisles.get(i)));

        if (str(sp, "shopsJson") != null) {
            t.getJSONArray("cache").put(row("key", "shops", "value", str(sp, "shopsJson"), "time", now));
            t.getJSONArray("cache").put(row("key", "shopsLoc", "value",
                    Double.longBitsToDouble(lng(sp, "shopsLat")) + "," + Double.longBitsToDouble(lng(sp, "shopsLon")), "time", now));
        }
        try {
            JSONObject hc = new JSONObject(str(sp, "hc_days") == null ? "{}" : str(sp, "hc_days"));
            Iterator<String> k = hc.keys();
            while (k.hasNext()) { String d = k.next(); t.getJSONArray("cache").put(row("key", "hc:" + d, "value", hc.getJSONObject(d).toString(), "time", now)); }
        } catch (Exception ignored) { }
        return t;
    }

    /** SharedPreferences keys that held user data up to v1.9 (moved into SQLite). */
    static final String[] LEGACY_KEYS = {"plan", "pastPlans", "checked", "extras", "notes", "custom", "fridge", "freezer", "history",
            "foodlog", "water", "weights", "ownPrices", "aisleOrder", "shopsJson", "shopsTime", "shopsLat", "shopsLon", "hc_days"};

    static final int FORMAT = 3, SCHEMA = 3;

    /** A typed value from a backup's prefs/data ({"t": "str"|"set"|"bool"|"int"|"long"|"float", "v": …}). */
    static Object unwrap(JSONObject w) throws Exception {
        String t = w.getString("t");
        if (t.equals("set")) { Set<String> st = new TreeSet<String>(); JSONArray a = w.getJSONArray("v"); for (int i = 0; i < a.length(); i++) st.add(a.getString(i)); return st; }
        if (t.equals("bool")) return w.getBoolean("v");
        if (t.equals("int")) return w.getInt("v");
        if (t.equals("long")) return w.getLong("v");
        if (t.equals("float")) return (float) w.getDouble("v");
        return w.getString("v");
    }

    static boolean legacy(String k) { for (String x : LEGACY_KEYS) if (x.equals(k)) return true; return false; }

    /**
     * Any backup (format 1 = v1.9 prefs dump, 2 = v2.0, 3 = v2.1) as a format-3 backup: all user data in "tables"
     * (settings in meta), "prefs" only small flags. Pure, so restore and migration share one tested path.
     */
    static JSONObject upgradeBackup(JSONObject root, long now) throws Exception {
        if (!"Basil".equals(root.optString("app"))) throw new IllegalArgumentException("not a Basil backup");
        int format = root.optInt("format", 1);
        if (format > FORMAT) throw new IllegalArgumentException("backup is from a newer Basil (format " + format + ")");
        if (format == FORMAT) return root;
        JSONObject out = new JSONObject();
        out.put("app", "Basil");
        out.put("format", FORMAT);
        out.put("schema", SCHEMA);
        out.put("upgradedFrom", format);
        out.put("created", root.optLong("created", now));
        if (root.has("appVersion")) out.put("appVersion", root.getString("appVersion"));
        JSONObject prefs = new JSONObject(), tables;
        String settings = null;
        if (format == 1) {
            JSONObject data = root.getJSONObject("data");
            Map<String, Object> m = new java.util.HashMap<String, Object>();
            Iterator<String> k = data.keys();
            while (k.hasNext()) { String key = k.next(); m.put(key, unwrap(data.getJSONObject(key))); }
            tables = tables(m, now);
            Iterator<String> k2 = data.keys();
            while (k2.hasNext()) {
                String key = k2.next();
                if (key.equals("settings")) settings = (String) m.get(key);
                else if (!legacy(key)) prefs.put(key, data.getJSONObject(key));
            }
        } else {
            tables = root.getJSONObject("tables");
            JSONObject old = root.optJSONObject("prefs");
            if (old != null) {
                Iterator<String> k = old.keys();
                while (k.hasNext()) {
                    String key = k.next();
                    if (key.equals("settings")) settings = (String) unwrap(old.getJSONObject(key));
                    else prefs.put(key, old.getJSONObject(key));
                }
            }
        }
        for (String n : TABLES) if (!tables.has(n)) tables.put(n, new JSONArray());
        if (settings != null) {
            JSONArray meta = new JSONArray();
            meta.put(row("key", "settings", "value", settings));
            tables.put("meta", meta);
            String lang = "auto";
            try { lang = new JSONObject(settings).optString("lang", "auto"); } catch (Exception ignored) { }
            JSONObject w = new JSONObject(); w.put("t", "str"); w.put("v", lang);
            prefs.put("lang", w);
        }
        prefs.remove("storage");
        out.put("prefs", prefs);
        out.put("tables", tables);
        return out;
    }

    /** Row counts per table, for logging and tests. */
    static String summary(JSONObject tables) {
        StringBuilder sb = new StringBuilder();
        for (String n : TABLES) {
            JSONArray a = tables.optJSONArray(n);
            if (a != null && a.length() > 0) sb.append(sb.length() > 0 ? ", " : "").append(n).append(' ').append(a.length());
        }
        return sb.toString();
    }
}
