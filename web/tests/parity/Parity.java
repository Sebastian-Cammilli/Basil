package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

/** Prints the Android planner's and shopping list's output for each scenario, for the web version to compare against. */
public class Parity {
    public static void main(String[] a) throws Exception {
        String root = a[0];
        Data.parse(new InputStreamReader(new FileInputStream(root + "/assets/ingredients.txt"), "UTF-8"),
                new InputStreamReader(new FileInputStream(root + "/assets/recipes.txt"), "UTF-8"));
        JSONArray sc = new JSONArray(new String(Files.readAllBytes(Paths.get(a[1])), "UTF-8"));
        long start = 1766314800000L; // Mon 21 Dec 2026 12:00 CET
        JSONArray out = new JSONArray();
        for (int i = 0; i < sc.length(); i++) {
            JSONObject o = sc.getJSONObject(i), js = o.getJSONObject("s");
            for (int seed = 1; seed <= 3; seed++) {
                Settings s = new Settings();
                apply(s, js);
                Plan p = Planner.generate(s, null, new Random(seed), start);
                JSONObject r = new JSONObject();
                r.put("name", o.getString("name")); r.put("seed", seed);
                JSONArray days = new JSONArray();
                for (List<Slot> d : p.days) { JSONArray dd = new JSONArray(); for (Slot sl : d) dd.put(sl.meal + ":" + sl.rid + (sl.leftover ? ":L" : "") + (sl.batch ? ":B" : "")); days.put(dd); }
                r.put("plan", days);
                if (seed == 2) { p.days.get(0).get(0).serv = 5; s.shopFrom = 3; s.shopTo = 6; s.shopStart = start; } // 2.3: per-meal servings + partial week
                r.put("text", Data.weekText(p, s));
                List<Line> lines = Shopping.build(s, p);
                JSONArray ls = new JSONArray();
                for (Line l : lines) ls.put(l.ing.id + ":" + l.packs + ":" + Math.round(l.qty));
                r.put("list", ls);
                // 3.0: swap suggestions, use-soon ideas and cooking a meal that feeds later ones
                r.put("options", new JSONArray(Planner.options(s, p, 3, "D", p.days.get(3).isEmpty() ? null : p.days.get(3).get(p.days.get(3).size() - 1).rid, 4, new Random(seed))));
                Map<String, FridgeItem> fr = new LinkedHashMap<String, FridgeItem>();
                String[] ids = {"carrot", "spinach", "eggs", "ricotta", "chicken_breast", "courgette", "tofu", "mushrooms", "yogurt", "zucchini", "cherry_tomatoes"};
                for (int k = 0; k < ids.length; k++) if (Data.ING.containsKey(ids[k])) { FridgeItem f = new FridgeItem(ids[k], 600, start); f.expires = start + (k % 4 - 1) * 86400000L + 1000; fr.put(f.id, f); }
                JSONArray idj = new JSONArray();
                for (Kitchen.Idea x : Kitchen.ideas(s, fr, start, 3)) idj.put(x.r.id + ":" + x.st.have + "/" + x.st.total);
                r.put("ideas", idj);
                JSONArray cp = new JSONArray();
                for (int d = 0; d < 7; d++) for (Slot sl : p.days.get(d)) cp.put(Kitchen.cookPortions(s, p, d, sl) + (Kitchen.fromEarlier(p, d, sl) ? "e" : ""));
                r.put("portions", cp);
                r.put("coop", Math.round(Shopping.total(s, lines, Data.store("coop")) * 100));
                if (seed == 3 && !lines.isEmpty()) { // 2.5: split shop + own price baskets, calibrated per shop
                    if (!s.stores.contains("coop")) s.stores.add("coop");
                    if (!s.stores.contains("lidl")) s.stores.add("lidl");
                    s.catStore.put(lines.get(0).ing.cat, "lidl");
                    s.ownPrices.put("lidl:" + lines.get(0).ing.id, 2.5);
                    List<double[]> rec = new ArrayList<double[]>(); List<String> rst = new ArrayList<String>();
                    rec.add(new double[]{4, 30, 33, 5}); rst.add("lidl"); rec.add(new double[]{3, 20, 21, 0}); rst.add("lidl");
                    rec.add(new double[]{2, 40, 38, 0}); rst.add("coop"); rec.add(new double[]{1, 50, 49, 10}); rst.add("coop");
                    long tot = 0;
                    for (String id : new String[]{"coop", "lidl"}) {
                        double[] b = Shopping.basket(s, lines, Data.store("coop"), Data.store(id));
                        tot += Math.round(Kitchen.calibratedTotal(b[0], b[1], Kitchen.receiptFactor(rec, rst, id)) * 100);
                    }
                    r.put("calibrated", tot);
                }
                out.put(r);
            }
        }
        System.out.println(out.toString());
    }

    @SuppressWarnings("unchecked")
    static void apply(Settings s, JSONObject js) throws Exception {
        Iterator<String> k = js.keys();
        while (k.hasNext()) {
            String key = k.next();
            Object v = js.get(key);
            if (key.equals("_fridge")) { JSONObject f = (JSONObject) v; Iterator<String> fk = f.keys(); while (fk.hasNext()) { String id = fk.next(); s.fridge.put(id, f.getDouble(id)); } continue; }
            if (key.equals("_urgent")) { JSONArray u = (JSONArray) v; for (int i = 0; i < u.length(); i++) s.fridgeUrgent.add(u.getString(i)); continue; }
            Field f = Settings.class.getDeclaredField(key);
            f.setAccessible(true);
            Class<?> t = f.getType();
            if (t == int.class) f.setInt(s, ((Number) v).intValue());
            else if (t == double.class) f.setDouble(s, ((Number) v).doubleValue());
            else if (t == boolean.class) f.setBoolean(s, (Boolean) v);
            else if (t == String.class) f.set(s, v);
            else if (Collection.class.isAssignableFrom(t)) {
                Collection<Object> c = (Collection<Object>) f.get(s); c.clear();
                JSONArray arr = (JSONArray) v;
                for (int i = 0; i < arr.length(); i++) c.add(arr.get(i) instanceof Number ? (Object) Integer.valueOf(((Number) arr.get(i)).intValue()) : arr.get(i));
            } else throw new IllegalArgumentException(key);
        }
    }
}
