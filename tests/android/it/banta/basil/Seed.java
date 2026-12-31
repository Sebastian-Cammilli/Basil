package it.banta.basil;
import android.content.Context; import android.database.Cursor; import android.database.sqlite.SQLiteDatabase; import java.io.*; import java.util.*;
/** The same everyday data for every version, written through the app's own classes. */
class Seed {
    static void fill(Context c, Prefs p, Settings s, String lang) throws Exception {
        long now = System.currentTimeMillis(), D = 86400000L;
        s.onboarded = true; s.lang = lang; s.people = 2; s.workDays.clear(); s.workDays.add(0); s.workDays.add(1); s.workDays.add(3); s.workLunches = 1;
        s.stores.clear(); s.stores.add("lidl"); s.stores.add("esselunga"); s.stores.add("coop"); s.activeStore = "lidl";
        s.useUp.add("milk"); 
        for (Iterator<String> i = s.useUp.iterator(); i.hasNext();) if (!Data.ING.containsKey(i.next())) i.remove();
        Random rnd = new Random(7);
        Plan plan = Planner.generate(s, null, rnd);
        p.saveSettings(s); p.savePlan(plan);
        Plan past = Planner.generate(s, null, rnd); past.start = plan.start - 7 * D; p.addPastPlan(past);
        Map<String, FridgeItem> f = new HashMap<String, FridgeItem>();
        String[] ids = {"carrot", "milk", "eggs", "egg", "olive_oil", "parmesan", "chicken_breast", "rice", "yogurt"}; int[] q = {400, 500, 4, 4, 600, 120, 300, 800, 250}, age = {3, 6, 2, 2, 20, 5, 1, 10, 9};
        for (int i = 0; i < ids.length; i++) if (Data.ING.containsKey(ids[i])) f.put(ids[i], new FridgeItem(ids[i], q[i], now - age[i] * D));
        p.saveFridge(f);
        List<FrozenPortion> fz = new ArrayList<FrozenPortion>(); String din = null;
        for (Slot x : plan.days.get(1)) if (x.meal.equals("D")) din = x.rid;
        fz.add(new FrozenPortion(din, 2, now - 100 * D)); p.saveFreezer(fz);
        List<Cooked> h = new ArrayList<Cooked>(); Cooked ck = new Cooked(din, now - 3 * D, 4); h.add(ck); p.saveHistory(h);
        List<Nutrition.Entry> log = new ArrayList<Nutrition.Entry>(); int ti = Nutrition.planDay(plan, now);
        for (int d = 6; d >= 0; d--) { int k = 0; for (Slot x : plan.days.get(((ti - d) % 7 + 7) % 7)) { Recipe r = Nutrition.recipe(x); if (r == null || (d == 0 && !x.meal.equals("B"))) continue;
            Nutrition.Entry e = Nutrition.fromRecipe(r, 1, x.meal, Nutrition.dayKey(now - d * D), d <= ti ? Nutrition.planRef(plan, ti - d, x.meal) : ""); e.time = now - d * D + k++; log.add(e); } }
        p.saveFoodLog(log); p.saveWater(Nutrition.dayKey(now), 3);
        List<double[]> w = new ArrayList<double[]>(); for (int i = 4; i >= 0; i--) w.add(new double[]{now - i * 7 * D, 72 - (4 - i) * 0.3}); p.saveWeights(w);
        p.saveExtras(new ArrayList<String>(Arrays.asList("Coffee", "Dish soap")));
        Set<String> ck2 = new HashSet<String>(); int n = 0; for (Line l : Shopping.build(s, plan)) if (!l.covered && n++ < 3) ck2.add(l.ing.id); p.saveChecked(ck2);
        Map<String, Double> own = new HashMap<String, Double>(); own.put("lidl:rice", 1.99); if (Data.ING.containsKey("rice")) p.saveOwnPrices(own);
        p.db().setNote(din, "Less salt next time");
        p.addWaste("carrot", 100, "forgot");
        Recipe base = Data.BY_ID.get(din);
        org.json.JSONObject o = Legacy.recipeJson(base); o.put("id", "u_test"); List<Recipe> mine = new ArrayList<Recipe>(); Recipe r = Legacy.recipe(o); r.custom = true; mine.add(r); p.saveCustom(mine);
    }
    static String dump(SQLiteDatabase db) {
        StringBuilder sb = new StringBuilder(); List<String> t = new ArrayList<String>();
        Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' ORDER BY name", null); while (c.moveToNext()) t.add(c.getString(0)); c.close();
        for (String n : t) { if (n.equals("cache")) continue; c = db.rawQuery("SELECT * FROM " + n, null); List<String> rows = new ArrayList<String>();
            while (c.moveToNext()) { StringBuilder r = new StringBuilder(n); for (int i = 0; i < c.getColumnCount(); i++) { if (c.getColumnName(i).equals("known_est")) continue; r.append('|').append(c.getColumnName(i)).append('=').append(c.isNull(i) ? "null" : c.getType(i) == 2 ? String.valueOf(Math.round(c.getDouble(i) * 1000) / 1000.0) : c.getString(i)); } rows.add(r.toString()); }
            c.close(); Collections.sort(rows); for (String r : rows) sb.append(r).append('\n'); }
        return sb.toString();
    }
    static void copy(File a, File b) throws IOException {
        if (a.isDirectory()) { b.mkdirs(); for (File x : a.listFiles()) copy(x, new File(b, x.getName())); return; }
        b.getParentFile().mkdirs(); java.nio.file.Files.copy(a.toPath(), b.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    static String read(File f) throws IOException { return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"); }
}
