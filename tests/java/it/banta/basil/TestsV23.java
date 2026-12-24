package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Basil 2.3 checks. tests/fixtures/merge-case.json is shared with web/tests/core_test.js, so both phones merge alike. */
final class TestsV23 {
    private TestsV23() { }

    static void check(boolean ok, String what) { Tests.check(ok, what); }

    static void all() throws Exception {
        Tests.suite = "2.3 three-way sync merge"; merge();
        Tests.suite = "2.3 passphrase backups"; crypto();
        Tests.suite = "2.3 planning & nutrition"; v23();
        Tests.suite = "2.4 receipts per shop, waste, week text"; v24();
    }

    static String rid(JSONArray plan, int slot) throws Exception {
        for (int i = 0; i < plan.length(); i++) if (plan.getJSONObject(i).getInt("slot") == slot) return plan.getJSONObject(i).getString("rid");
        return null;
    }

    static String meta(JSONArray m, String k) throws Exception {
        for (int i = 0; i < m.length(); i++) if (m.getJSONObject(i).getString("key").equals(k)) return m.getJSONObject(i).getString("value");
        return null;
    }

    static void merge() throws Exception {
        JSONObject f = TestsV21.load("merge-case.json"), ex = f.getJSONObject("expect");
        SyncMerge.Result r = SyncMerge.merge(f.getJSONObject("base"), f.getJSONObject("local"), f.getJSONObject("remote"));
        JSONObject t = r.tables;
        check(rid(t.getJSONArray("plan"), 0).equals("r7") && rid(t.getJSONArray("plan"), 1).equals("r5"), "plan: each phone's slot kept");
        JSONArray ck = t.getJSONArray("checked");
        check(ck.length() == 1 && ck.getJSONObject(0).getString("key").equals("rice"), "ticks: one added, one removed");
        JSONArray xs = t.getJSONArray("extras");
        List<String> xt = new ArrayList<String>();
        for (int i = 0; i < xs.length(); i++) xt.add(xs.getJSONObject(i).getString("text"));
        check(xt.toString().equals("[Bin bags, Foil, Candles]"), "extras from both phones " + xt);
        check(xs.getJSONObject(2).getInt("pos") == 2, "extras renumbered");
        JSONArray fl = t.getJSONArray("food_log");
        check(fl.length() == 3, "food log: both phones' meals, the shared one once (ids differ)");
        check(t.getJSONArray("fridge").length() == 0, "deletion on one phone wins over no change");
        check(r.clashes.size() == 1 && r.clashes.get(0).equals("notes:r1"), "only the real clash is reported " + r.clashes);
        JSONArray notes = t.getJSONArray("notes");
        check(notes.length() == 1 && notes.getJSONObject(0).getString("text").equals("less salt, more lemon"), "clash keeps this phone's");
        JSONObject st = new JSONObject(meta(t.getJSONArray("meta"), "settings"));
        check(st.getString("theme").equals("dark") && st.getInt("people") == 3, "settings merged field by field");
        check("local-etag".equals(meta(t.getJSONArray("meta"), "syncEtag")), "device bookkeeping stays this phone's");
        check(r.changedLocal && r.changedRemote, "both sides change");

        // swapped roles: the other phone wins the clash
        SyncMerge.Result s = SyncMerge.merge(f.getJSONObject("base"), f.getJSONObject("remote"), f.getJSONObject("local"));
        check(s.tables.getJSONArray("notes").getJSONObject(0).getString("text").equals("no salt"), "other phone wins when preferred");

        // identical sides: nothing to do
        SyncMerge.Result n = SyncMerge.merge(f.getJSONObject("base"), f.getJSONObject("local"), f.getJSONObject("local"));
        check(!n.changedLocal && !n.changedRemote && n.clashes.isEmpty(), "same data: no change");
        // only the other phone changed: fast-forward, no clash
        SyncMerge.Result ff = SyncMerge.merge(f.getJSONObject("base"), f.getJSONObject("base"), f.getJSONObject("remote"));
        check(ff.clashes.isEmpty() && ff.changedLocal && !ff.changedRemote, "fast-forward");
        // no base (first sync between two phones): differences are clashes, identical records are not
        SyncMerge.Result nb = SyncMerge.merge(null, f.getJSONObject("local"), f.getJSONObject("remote"));
        check(!nb.clashes.isEmpty() && !nb.clashes.contains("food_log:1000"), "no base: only differing records clash");
        // cache never syncs
        JSONObject l2 = new JSONObject(f.getJSONObject("local").toString());
        l2.put("cache", new JSONArray().put(new JSONObject().put("key", "k").put("value", "v")));
        check(!SyncMerge.merge(f.getJSONObject("base"), l2, f.getJSONObject("remote")).tables.has("cache"), "cache left out");
    }

    static void crypto() throws Exception {
        String enc = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/fixtures/encrypted-v20-backup.json")), "UTF-8");
        String plain = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/fixtures/v20-backup.json")), "UTF-8");
        check(BackupCrypto.isEncrypted(enc) && !BackupCrypto.isEncrypted(plain), "encrypted backup detected");
        check(BackupCrypto.decrypt(enc, "basil test passphrase").equals(plain), "frozen encrypted backup opens");
        boolean refused = false;
        try { BackupCrypto.decrypt(enc, "nope"); } catch (BackupCrypto.WrongPassphrase e) { refused = true; }
        check(refused, "wrong passphrase refused");
        String rt = BackupCrypto.encrypt("{\"x\":\"\u00e8\"}", "p");
        check(BackupCrypto.decrypt(rt, "p").equals("{\"x\":\"\u00e8\"}"), "round trip");
        check(!BackupCrypto.encrypt("a", "p").equals(BackupCrypto.encrypt("a", "p")), "fresh salt and IV each time");
        JSONObject up = Migration.upgradeBackup(new JSONObject(BackupCrypto.decrypt(enc, "basil test passphrase")), 0);
        check(up.getJSONObject("tables").has("meta"), "decrypted backup upgrades like any other");
    }

    static void v23() throws Exception {
        JSONObject f = TestsV21.load("v23-cases.json");
        // adaptive energy estimate
        java.util.Map<String, Double> dk = new java.util.HashMap<String, Double>();
        JSONObject d = f.getJSONObject("dayKcal");
        for (java.util.Iterator<String> it = d.keys(); it.hasNext();) { String k = it.next(); dk.put(k, d.getDouble(k)); }
        List<double[]> ws = new ArrayList<double[]>();
        JSONArray wa = f.getJSONArray("weights");
        for (int i = 0; i < wa.length(); i++) ws.add(new double[]{wa.getJSONArray(i).getDouble(0), wa.getJSONArray(i).getDouble(1)});
        int[] ad = Nutrition.adaptiveTdee(dk, ws);
        // 0.5 kg lost over 21 days = 0.0238 kg/day × 7700 ≈ 183 kcal/day on top of the 2200 eaten
        check(ad != null && ad[0] == 2380 && ad[1] == 20 && ad[2] == 21, "adaptive TDEE " + (ad == null ? "null" : ad[0] + "/" + ad[1] + "/" + ad[2]));
        check(Nutrition.adaptiveTdee(dk, ws.subList(0, 2)) == null, "needs 3 weigh-ins");
        Settings s = new Settings();
        s.weightGoal = "lose";
        check(Nutrition.adaptiveTarget(s, 2380) == 2020, "adaptive target for losing");
        // receipts: ratios 1.1, 1.04, 1.2, 0.5 → median 1.07
        List<double[]> rc = new ArrayList<double[]>();
        JSONArray ra = f.getJSONArray("receipts");
        for (int i = 0; i < ra.length(); i++) rc.add(new double[]{ra.getJSONArray(i).getDouble(0), ra.getJSONArray(i).getDouble(1), ra.getJSONArray(i).getDouble(2)});
        check(Math.abs(Kitchen.receiptFactor(rc) - 1.07) < 1e-9, "receipt factor " + Kitchen.receiptFactor(rc));
        check(Kitchen.receiptFactor(rc.subList(0, 1)) == 1, "one receipt is not enough");
        List<double[]> wr = new ArrayList<double[]>(); List<String> wi = new ArrayList<String>();
        JSONArray wsa = f.getJSONArray("waste");
        for (int i = 0; i < wsa.length(); i++) { wi.add(wsa.getJSONArray(i).getString(0)); wr.add(new double[]{0, wsa.getJSONArray(i).getDouble(1)}); }
        Ing milk = Data.ING.get("milk"), sp = Data.ING.get("spinach");
        check(Math.abs(Kitchen.wasteValue(wr, wi) - (500 / milk.pack * milk.price + 250 / sp.pack * sp.price)) < 1e-9, "waste value");
        // per-meal servings and the shopping window
        Plan p = Planner.generate(new Settings(), null, new java.util.Random(7), 1000);
        Settings t = new Settings();
        Slot sl = null;
        for (Slot x : p.days.get(0)) if (x.rid != null && x.meal.equals("D")) sl = x;
        check(sl != null, "plan has a dinner");
        double before = Shopping.needs(t, p, null).values().iterator().next();
        sl.serv = 6;
        check(t.servings(0, sl) == 6, "servings override");
        check(Legacy.plan(Legacy.planJson(p)).days.get(0).get(p.days.get(0).indexOf(sl)).serv == 6, "override saved with the plan");
        sl.serv = 0;
        t.shopFrom = 3; t.shopTo = 6; t.shopStart = 1000;
        int all = Shopping.needs(new Settings(), p, null).size(), part = Shopping.needs(t, p, null).size();
        check(part > 0 && part < all, "partial-week list is smaller " + part + "/" + all);
        t.shopStart = 999;
        check(Shopping.needs(t, p, null).size() == all, "a new week shops for every day");
        check(before > 0, "needs computed");
        // swaps respect the household
        Settings dairy = new Settings();
        dairy.excl.add("D");
        boolean dairyOk = true;
        for (Swap w : Data.swaps("butter", dairy)) if (Data.ING.get(w.to).flags.indexOf('D') >= 0) dairyOk = false;
        check(!Data.swaps("butter", dairy).isEmpty() && dairyOk, "swaps for butter, none with dairy");
        Settings vegan = new Settings(); vegan.diet = "vegan";
        for (Swap w : Data.swaps("chicken_breast", vegan)) check(!w.to.equals("turkey"), "vegan: no turkey swap");
        // imported recipe with unread lines isn't auto-planned with allergies set
        JSONObject ro = new JSONObject("{\"id\":\"c_x\",\"name\":\"Imported\",\"meals\":\"LD\",\"time\":20,\"items\":[[\"rice\",150]],\"steps\":[],\"unverified\":[\"2 tbsp mystery sauce\"]}");
        Recipe ir = Legacy.recipe(ro);
        check(ir.unverified.size() == 1 && Legacy.recipeJson(ir).getJSONArray("unverified").length() == 1, "unverified lines kept");
        Settings plain = new Settings(); plain.diet = "omnivore"; plain.excl.clear(); plain.religion.clear();
        check(!Data.unverifiedBlocked(ir, plain), "no rules: still planned");
        check(Data.unverifiedBlocked(ir, dairy), "with an allergy: not auto-planned");
    }

    static void v24() throws Exception {
        List<double[]> rc = new ArrayList<double[]>();
        List<String> st = new ArrayList<String>();
        double[][] rows = {{6, 40, 48}, {5, 50, 60}, {4, 30, 30}, {3, 20, 20}, {2, 10, 10}};
        String[] shops = {"coop", "coop", "lidl", "lidl", "lidl"};
        for (int i = 0; i < rows.length; i++) { rc.add(rows[i]); st.add(shops[i]); }
        check(Math.abs(Kitchen.receiptFactor(rc, st, "coop") - 1.2) < 1e-9, "Coop uses its own receipts");
        check(Math.abs(Kitchen.receiptFactor(rc, st, "lidl") - 1.0) < 1e-9, "Lidl uses its own receipts");
        check(Math.abs(Kitchen.receiptFactor(rc, st, "conad") - Kitchen.receiptFactor(rc)) < 1e-9, "a shop without receipts uses all of them");
        List<String> w = java.util.Arrays.asList("milk", "spinach", "milk", "bread", "spinach", "milk");
        check(Kitchen.oftenWasted(w, 2).toString().equals("[milk, spinach]"), "often wasted, most first " + Kitchen.oftenWasted(w, 2));
        check(Kitchen.oftenWasted(w, 4).isEmpty(), "threshold");
        Settings s = new Settings();
        Plan p = Planner.generate(s, null, new java.util.Random(3), 1000);
        p.days.get(1).get(0).skip = true;
        p.days.get(2).get(0).serv = 4;
        String txt = Data.weekText(p, s);
        check(txt.startsWith("🌿 Basil · Week plan") && txt.contains("\n" + Data.day(0) + "\n") && txt.contains("eating out") && txt.contains("· 4 👤"), "week text");
    }
}
