package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Basil 2.5 checks. tests/fixtures/merge-deltas.json is shared with web/tests/core_test.js. */
final class TestsV25 {
    private TestsV25() { }

    static void check(boolean ok, String what) { Tests.check(ok, what); }

    static void all() throws Exception {
        Tests.suite = "2.5 receipt calibration"; receipts();
        Tests.suite = "2.5 sync merge: water, kitchen, same-millisecond rows"; merges();
        Tests.suite = "2.5 schema 4 migration"; migration();
    }

    static double[] rc(long t, double est, double act, double known) { return new double[]{t, est, act, known}; }

    static void receipts() throws Exception {
        // own prices kept out: known 20, model 10, paid 32 -> (32-20)/10 = 1.2
        List<double[]> l = new ArrayList<double[]>();
        List<String> s = new ArrayList<String>();
        l.add(rc(4000, 30, 27, 0)); s.add("coop");   // newest first, as Db returns them
        l.add(rc(3000, 30, 27, 0)); s.add("coop");
        l.add(rc(2000, 30, 32, 20)); s.add("lidl");
        l.add(rc(1000, 30, 32, 20)); s.add("lidl");
        double lidl = Kitchen.receiptFactor(l, s, "lidl"), coop = Kitchen.receiptFactor(l, s, "coop");
        check(Math.abs(lidl - 1.2) < 1e-9, "Lidl factor leaves own prices out " + lidl);
        check(Math.abs(coop - 0.9) < 1e-9, "2.4 receipts (no own-price part) compare whole " + coop);
        double total = Kitchen.calibratedTotal(15, 10, lidl) + Kitchen.calibratedTotal(10, 20, coop);
        check(Math.abs(total - 55) < 1e-9, "split total = each shop's calibrated basket " + total);
        // tiny modelled part: no divide-by-almost-zero, whole receipt compared instead
        check(Math.abs(Kitchen.receiptRatio(rc(1, 20.5, 21, 20)) - 21 / 20.5) < 1e-9, "model part under €1 compares whole");
        // a shop with 1 receipt uses everyone's; the 2nd switches to its own
        List<double[]> g = new ArrayList<double[]>(); List<String> gs = new ArrayList<String>();
        g.add(rc(5, 10, 15, 0)); gs.add("esselunga");
        g.add(rc(4, 10, 10, 0)); gs.add("coop");
        g.add(rc(3, 10, 10, 0)); gs.add("coop");
        check(Math.abs(Kitchen.receiptFactor(g, gs, "esselunga") - 1.0) < 1e-9, "1 receipt: all shops' median");
        g.add(0, rc(6, 10, 15, 0)); gs.add(0, "esselunga");
        check(Math.abs(Kitchen.receiptFactor(g, gs, "esselunga") - 1.5) < 1e-9, "2 receipts: its own");
        List<double[]> x = new ArrayList<double[]>();
        x.add(rc(2, 10, 50, 0)); x.add(rc(1, 10, 50, 0));
        check(Kitchen.receiptFactor(x) == 2.0, "clamped at 2");
        x.clear(); x.add(rc(2, 10, 1, 0)); x.add(rc(1, 10, 1, 0));
        check(Kitchen.receiptFactor(x) == 0.5, "clamped at 0.5");
        // basket: split list, own prices counted as known
        Settings st = new Settings();
        st.stores.clear(); st.stores.add("coop"); st.stores.add("lidl");
        Plan p = Planner.generate(st, null, new java.util.Random(4), 1000);
        List<Line> lines = Shopping.build(st, p);
        Store coopS = Data.store("coop"), lidlS = Data.store("lidl");
        String cat = lines.get(0).ing.cat;
        st.catStore.put(cat, "lidl");
        st.ownPrices.put("lidl:" + lines.get(0).ing.id, 3.0);
        double[] bl = Shopping.basket(st, lines, coopS, lidlS), bc = Shopping.basket(st, lines, coopS, coopS);
        check(Math.abs(bl[0] - lines.get(0).packs * 3.0) < 1e-9, "own price is the known part");
        double all = 0;
        for (double v : Shopping.splitTotals(st, lines, coopS).values()) all += v;
        check(Math.abs(bl[0] + bl[1] + bc[0] + bc[1] - all) < 1e-6, "shop baskets add up to the split total");
    }

    static List<String> times(JSONArray a) throws Exception {
        List<String> t = new ArrayList<String>();
        for (int i = 0; a != null && i < a.length(); i++) t.add(String.valueOf(a.getJSONObject(i).getLong("time")));
        java.util.Collections.sort(t);
        return t;
    }

    static void merges() throws Exception {
        JSONArray cases = new JSONArray(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/fixtures/merge-deltas.json")), "UTF-8"));
        for (int i = 0; i < cases.length(); i++) {
            JSONObject c = cases.getJSONObject(i), ex = c.getJSONObject("expect");
            JSONObject base = c.isNull("base") ? null : c.getJSONObject("base");
            SyncMerge.Result r = SyncMerge.merge(base, c.getJSONObject("local"), c.getJSONObject("remote"));
            SyncMerge.Result sw = SyncMerge.merge(base, c.getJSONObject("remote"), c.getJSONObject("local"));
            String name = c.getString("name");
            List<String> cl = new ArrayList<String>();
            JSONArray ec = ex.getJSONArray("clashes");
            for (int k = 0; k < ec.length(); k++) cl.add(ec.getString(k));
            check(r.clashes.equals(cl), name + ": clashes " + r.clashes);
            if (ex.has("water")) {
                JSONObject w = ex.getJSONObject("water");
                JSONArray got = r.tables.getJSONArray("water");
                boolean ok = got.length() == w.length();
                for (int k = 0; k < got.length(); k++) ok &= w.optInt(got.getJSONObject(k).getString("day"), -1) == got.getJSONObject(k).getInt("glasses");
                check(ok, name + ": " + got);
            }
            if (ex.has("fridge")) {
                JSONObject f = ex.getJSONObject("fridge");
                JSONArray got = r.tables.getJSONArray("fridge");
                boolean ok = got.length() == f.length();
                for (int k = 0; k < got.length(); k++) ok &= Math.abs(f.optDouble(got.getJSONObject(k).getString("id"), -1) - got.getJSONObject(k).getDouble("qty")) < 1e-6;
                if (ex.has("expires")) ok &= got.getJSONObject(0).getLong("expires") == ex.getLong("expires");
                check(ok, name + ": " + got);
            }
            if (ex.has("receiptTimes")) {
                List<String> want = new ArrayList<String>();
                JSONArray et = ex.getJSONArray("receiptTimes");
                for (int k = 0; k < et.length(); k++) want.add(String.valueOf(et.getLong(k)));
                check(times(r.tables.getJSONArray("receipts")).equals(want), name + ": " + times(r.tables.getJSONArray("receipts")));
                // same result whichever phone merges
                check(SyncMerge.index(r.tables.getJSONArray("receipts"), "receipts", SyncMerge.key("receipts")).keySet()
                        .equals(SyncMerge.index(sw.tables.getJSONArray("receipts"), "receipts", SyncMerge.key("receipts")).keySet()), name + ": same on both phones");
            }
            if (ex.has("keepsTime")) {
                String keeper = null;
                JSONArray rr = r.tables.getJSONArray("receipts");
                for (int k = 0; k < rr.length(); k++) if (rr.getJSONObject(k).getLong("time") == 1735550000000L) keeper = rr.getJSONObject(k).getString("store");
                check(ex.getString("keepsTime").equals(keeper), name + ": the same row keeps the time as on iPhone (" + keeper + ")");
            }
            if (ex.optBoolean("unchanged")) check(!r.changedRemote, name + ": nothing to upload");
        }
        // unit rules
        check(SyncMerge.mergeGlasses(2, 3, 4, false) == 5, "glasses delta");
        check(SyncMerge.mergeGlasses(null, 6, 7, true) == 7, "glasses no base: larger");
        check(SyncMerge.mergeGlasses(2, null, 3, false) == null, "glasses cleared vs added: clash");
        check(Math.abs(SyncMerge.mergeQty(500.0, 300.0, 750.0) - 550) < 1e-9, "qty delta");
        check(SyncMerge.mergeQty(200.0, 50.0, null) == 0.0, "qty used up on both");
        check(SyncMerge.mergeQty(200.0, null, 450.0) == null, "qty used up vs restocked: clash");
    }

    static void migration() throws Exception {
        JSONObject f = TestsV21.load("v24-backup.json");
        check(Migration.SCHEMA == 4 && Migration.FORMAT == 3, "schema 4, backups stay format 3");
        JSONObject up = Migration.upgradeBackup(new JSONObject(f.toString()), 0);
        JSONArray rec = up.getJSONObject("tables").getJSONArray("receipts");
        check(rec.length() == 2 && rec.getJSONObject(0).optDouble("known_est", 0) == 0, "2.4 receipts import with known_est 0");
        check(up.getJSONObject("tables").getJSONArray("waste").length() == 1 && up.getJSONObject("tables").getJSONArray("water").length() == 1, "row for row");
        List<double[]> l = new ArrayList<double[]>();
        for (int i = 0; i < rec.length(); i++) { JSONObject o = rec.getJSONObject(i); l.add(new double[]{o.getLong("time"), o.getDouble("estimate"), o.getDouble("actual"), o.optDouble("known_est", 0)}); }
        check(Math.abs(Kitchen.receiptRatio(l.get(0)) - 51.0 / 48.2) < 1e-9, "old receipt still calibrates as before");
    }
}
