package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;

/**
 * JSON formats used up to v1.9 (when everything lived in SharedPreferences), plus the matching writers.
 * Used for the one-time migration to SQLite, for undo snapshots and for importing old backups.
 * No Android dependencies, so it is unit-tested on a desktop JVM.
 */
final class Legacy {
    private Legacy() { }

    static Map<String, FridgeItem> fridge(String json) {
        Map<String, FridgeItem> m = new LinkedHashMap<String, FridgeItem>();
        if (json == null) return m;
        try {
            JSONObject o = new JSONObject(json);
            Iterator<String> k = o.keys();
            while (k.hasNext()) {
                String id = k.next();
                JSONArray a = o.getJSONArray(id);
                FridgeItem f = new FridgeItem(id, a.getDouble(0), a.getLong(1));
                if (a.length() > 2) f.expires = a.optLong(2, 0);
                m.put(id, f);
            }
        } catch (Exception ignored) { }
        return m;
    }

    static String fridgeJson(Map<String, FridgeItem> m) {
        try {
            JSONObject o = new JSONObject();
            for (FridgeItem f : m.values()) { JSONArray a = new JSONArray(); a.put(f.qty); a.put(f.added); a.put(f.expires); o.put(f.id, a); }
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    static List<Cooked> history(String json) {
        List<Cooked> l = new ArrayList<Cooked>();
        if (json == null) return l;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) { JSONArray e = a.getJSONArray(i); l.add(new Cooked(e.getString(0), e.getLong(1), e.optInt(2))); }
        } catch (Exception ignored) { }
        return l;
    }

    static List<FrozenPortion> freezer(String json) {
        List<FrozenPortion> l = new ArrayList<FrozenPortion>();
        if (json == null) return l;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) { JSONArray e = a.getJSONArray(i); l.add(new FrozenPortion(e.getString(0), e.getInt(1), e.getLong(2))); }
        } catch (Exception ignored) { }
        return l;
    }

    static String freezerJson(List<FrozenPortion> l) {
        JSONArray a = new JSONArray();
        try { for (FrozenPortion f : l) if (f.portions > 0) { JSONArray e = new JSONArray(); e.put(f.rid); e.put(f.portions); e.put(f.added); a.put(e); } } catch (Exception ignored) { }
        return a.toString();
    }

    static List<Nutrition.Entry> foodLog(String json) {
        List<Nutrition.Entry> l = new ArrayList<Nutrition.Entry>();
        if (json == null) return l;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONArray e = a.getJSONArray(i);
                Nutrition.Entry x = new Nutrition.Entry();
                x.day = e.getString(0); x.meal = e.getString(1); x.name = e.getString(2); x.ref = e.getString(3); x.time = e.getLong(4);
                x.n.kcal = e.getDouble(5); x.n.prot = e.getDouble(6); x.n.carb = e.getDouble(7); x.n.fat = e.getDouble(8);
                x.n.fibre = e.getDouble(9); x.n.sugar = e.getDouble(10); x.n.salt = e.getDouble(11); x.n.fv = e.getDouble(12);
                l.add(x);
            }
        } catch (Exception ignored) { }
        return l;
    }

    /** Food-log times are the row key; older versions could log several entries in the same millisecond. */
    static List<Nutrition.Entry> uniqueTimes(List<Nutrition.Entry> l) {
        List<Nutrition.Entry> s = new ArrayList<Nutrition.Entry>(l);
        Collections.sort(s, new Comparator<Nutrition.Entry>() {
            public int compare(Nutrition.Entry a, Nutrition.Entry b) { return Long.compare(a.time, b.time); }
        });
        long last = Long.MIN_VALUE;
        for (Nutrition.Entry e : s) { if (e.time <= last) e.time = last + 1; last = e.time; }
        return s;
    }

    static Map<String, Integer> water(String json) {
        Map<String, Integer> m = new TreeMap<String, Integer>();
        if (json == null) return m;
        try {
            JSONObject o = new JSONObject(json);
            Iterator<String> k = o.keys();
            while (k.hasNext()) { String d = k.next(); m.put(d, o.getInt(d)); }
        } catch (Exception ignored) { }
        return m;
    }

    static List<double[]> weights(String json) {
        List<double[]> l = new ArrayList<double[]>();
        if (json == null) return l;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) { JSONArray e = a.getJSONArray(i); l.add(new double[]{e.getLong(0), e.getDouble(1)}); }
        } catch (Exception ignored) { }
        return l;
    }

    static List<String> strings(String json) {
        List<String> l = new ArrayList<String>();
        if (json == null) return l;
        try { JSONArray a = new JSONArray(json); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } catch (Exception ignored) { }
        return l;
    }

    static String stringsJson(Collection<String> l) {
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        return a.toString();
    }

    static Map<String, Double> doubles(String json) {
        Map<String, Double> m = new HashMap<String, Double>();
        if (json == null) return m;
        try {
            JSONObject o = new JSONObject(json);
            Iterator<String> k = o.keys();
            while (k.hasNext()) { String key = k.next(); m.put(key, o.getDouble(key)); }
        } catch (Exception ignored) { }
        return m;
    }

    static Map<String, String> strMap(String json) {
        Map<String, String> m = new HashMap<String, String>();
        if (json == null) return m;
        try {
            JSONObject o = new JSONObject(json);
            Iterator<String> k = o.keys();
            while (k.hasNext()) { String key = k.next(); m.put(key, o.getString(key)); }
        } catch (Exception ignored) { }
        return m;
    }

    /* ---------- user recipes ---------- */

    static Recipe recipe(JSONObject o) throws Exception {
        Recipe r = new Recipe();
        r.id = o.getString("id"); r.name = o.getString("name"); r.meals = o.optString("meals", "LD");
        r.time = o.optInt("time", 30); r.cuisine = o.optString("cuisine", "My recipe"); r.pack = o.optString("pack", "");
        if (o.has("source")) r.source = o.optString("source");
        if (o.has("forkOf")) r.forkOf = o.optString("forkOf");
        JSONArray it = o.getJSONArray("items");
        List<String> lost = new ArrayList<String>();
        for (int j = 0; j < it.length(); j++) {
            JSONArray x = it.getJSONArray(j);
            if (!Data.ING.containsKey(x.getString(0))) { lost.add(lostLine(x.getString(0), x.getDouble(1))); continue; }
            r.items.add(new Item(x.getString(0), x.getDouble(1)));
        }
        JSONArray st = o.optJSONArray("steps");
        if (st != null) for (int j = 0; j < st.length(); j++) r.steps.add(st.getString(j));
        JSONArray uv = o.optJSONArray("unverified");
        if (uv != null) for (int j = 0; j < uv.length(); j++) r.unverified.add(uv.getString(j));
        for (String l : lost) if (!r.unverified.contains(l)) r.unverified.add(l);
        return r.items.isEmpty() && r.unverified.isEmpty() && r.steps.isEmpty() ? null : r;
    }

    /**
     * An ingredient Basil no longer knows (deleted, or from another phone) can't be checked for allergens, so the
     * line becomes a "not checked" note instead of vanishing. Same text as B.lostLine on iPhone.
     */
    static String lostLine(String id, double qty) {
        return Data.trim(qty) + " × " + id.replaceFirst("^c_", "").replace('_', ' ');
    }

    static JSONObject recipeJson(Recipe r) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", r.id); o.put("name", r.name); o.put("meals", r.meals); o.put("time", r.time); o.put("pack", r.pack);
        if (r.source != null) o.put("source", r.source);
        if (r.forkOf != null) o.put("forkOf", r.forkOf);
        if (r.cuisine != null && !r.cuisine.equals("My recipe")) o.put("cuisine", r.cuisine);
        JSONArray it = new JSONArray();
        for (Item x : r.items) { JSONArray e = new JSONArray(); e.put(x.id); e.put(x.qty); it.put(e); }
        o.put("items", it);
        JSONArray st = new JSONArray();
        for (String x : r.steps) st.put(x);
        o.put("steps", st);
        if (!r.unverified.isEmpty()) o.put("unverified", new JSONArray(r.unverified));
        return o;
    }

    static List<Recipe> recipes(String json) {
        List<Recipe> l = new ArrayList<Recipe>();
        if (json == null) return l;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) { Recipe r = recipe(a.getJSONObject(i)); if (r != null) l.add(r); }
        } catch (Exception ignored) { }
        return l;
    }

    /* ---------- plan ---------- */

    static Plan plan(String j) {
        if (j == null) return null;
        try {
            JSONObject o = new JSONObject(j);
            Plan p = new Plan();
            p.created = o.optLong("created");
            p.start = o.optLong("start", Planner.weekStart(p.created));
            JSONArray days = o.getJSONArray("days");
            for (int d = 0; d < 7 && d < days.length(); d++) {
                JSONArray a = days.getJSONArray(d);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject s = a.getJSONObject(i);
                    String rid = s.isNull("rid") ? null : s.optString("rid", null);
                    Slot sl = new Slot(s.getString("meal"), rid, s.optBoolean("locked"));
                    sl.skip = s.optBoolean("skip");
                    sl.leftover = s.optBoolean("leftover");
                    sl.batch = s.optBoolean("batch");
                    sl.freezer = s.optBoolean("freezer");
                    sl.cooked = s.optBoolean("cooked");
                    sl.srcDay = s.optInt("srcDay", -1);
                    sl.extra = s.optInt("extra", 0);
                    sl.serv = s.optInt("serv", 0);
                    p.days.get(d).add(sl);
                }
            }
            return p;
        } catch (Exception e) { return null; }
    }

    static String planJson(Plan p) {
        try {
            JSONObject o = new JSONObject();
            o.put("created", p.created);
            o.put("start", p.start);
            JSONArray days = new JSONArray();
            for (List<Slot> day : p.days) {
                JSONArray a = new JSONArray();
                for (Slot s : day) {
                    JSONObject so = new JSONObject();
                    so.put("meal", s.meal);
                    so.put("rid", s.rid == null ? JSONObject.NULL : s.rid);
                    so.put("locked", s.locked);
                    so.put("skip", s.skip);
                    so.put("leftover", s.leftover);
                    so.put("batch", s.batch);
                    so.put("freezer", s.freezer);
                    if (s.cooked) so.put("cooked", true);
                    if (s.srcDay >= 0) so.put("srcDay", s.srcDay);
                    if (s.extra > 0) so.put("extra", s.extra);
                    if (s.serv > 0) so.put("serv", s.serv);
                    a.put(so);
                }
                days.put(a);
            }
            o.put("days", days);
            return o.toString();
        } catch (Exception e) { return null; }
    }
}
