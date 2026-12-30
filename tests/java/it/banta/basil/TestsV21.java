package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.Arrays;
import java.util.List;

/** Suites added in 2.1. Each phase adds a method here. */
final class TestsV21 {
    private TestsV21() { }

    static void check(boolean ok, String what) { Tests.check(ok, what); }

    static void all() throws Exception {
        Tests.suite = "sync safety"; sync();
        Tests.suite = "calorie breakdown"; breakdown();
        Tests.suite = "frozen migrations"; fixtures();
        Tests.suite = "own ingredients & aliases"; aliases();
        Tests.suite = "kitchen levels & check"; kitchenLevels();
        Tests.suite = "pack reuse"; packReuse();
        Tests.suite = "shop split & spare"; shopSplit();
        Tests.suite = "quick log"; quickLog();
        Tests.suite = "2.2 sync & paste import"; v22();
        TestsV23.all();
        TestsV25.all();
    }

    static void sync() {
        check(SyncLogic.host("https://user@Cloud.Example.com:8443/remote.php/dav/").equals("cloud.example.com"), "host parse");
        check(SyncLogic.host("http://[fd12::1]:80/x").equals("fd12::1"), "ipv6 host");
        check(SyncLogic.privateHost("192.168.1.20") && SyncLogic.privateHost("10.0.0.5") && SyncLogic.privateHost("172.20.1.1"), "LAN ranges");
        check(SyncLogic.privateHost("100.101.2.3") && SyncLogic.privateHost("nas.local") && SyncLogic.privateHost("pi.tail1234.ts.net"), "tailscale / mDNS");
        check(!SyncLogic.privateHost("172.32.0.1") && !SyncLogic.privateHost("8.8.8.8") && !SyncLogic.privateHost("example.com"), "public hosts");
        check(!SyncLogic.privateHost("192.168.1"), "partial IP is not private");
        check(SyncLogic.addressCheck("https://cloud.example.com/dav/", "") == SyncLogic.OK, "https ok");
        check(SyncLogic.addressCheck("http://cloud.example.com/dav/", "") == SyncLogic.REFUSE, "public http refused");
        check(SyncLogic.addressCheck("http://192.168.1.20/dav/", "") == SyncLogic.NEED_CONFIRM, "LAN http needs confirm");
        check(SyncLogic.addressCheck("http://192.168.1.20/dav/", "192.168.1.20") == SyncLogic.OK, "confirmed LAN http ok");
        check(SyncLogic.addressCheck("http://192.168.1.21/dav/", "192.168.1.20") == SyncLogic.NEED_CONFIRM, "confirmation is per host");
        check(SyncLogic.addressCheck("ftp://x", "") == SyncLogic.REFUSE, "other schemes refused");

        check(SyncLogic.beforeUpload("", "") == SyncLogic.UPLOAD, "no remote file: upload");
        check(SyncLogic.beforeUpload("\"abc\"", "\"abc\"") == SyncLogic.UPLOAD, "unchanged remote: upload");
        check(SyncLogic.beforeUpload("W/\"abc\"", "\"abc\"") == SyncLogic.UPLOAD, "weak etag equal");
        check(SyncLogic.beforeUpload("\"def\"", "\"abc\"") == SyncLogic.CONFLICT, "changed remote: conflict");
        check(SyncLogic.beforeUpload("\"def\"", "") == SyncLogic.CONFLICT, "fresh install over existing backup: conflict");
        check(SyncLogic.beforeUpload("?", "\"abc\"") == SyncLogic.CONFLICT, "server without etags over existing file: conflict");

        List<String> snaps = new ArrayList<String>();
        for (int d = 1; d <= 10; d++) snaps.add(SyncLogic.snapshotName(String.format("2026-12-%02d", d)));
        List<String> del = SyncLogic.toDelete(snaps);
        check(del.equals(Arrays.asList("basil-2026-12-01.json", "basil-2026-12-02.json", "basil-2026-12-03.json")), "keeps newest 7 " + del);
        check(SyncLogic.toDelete(snaps.subList(0, 5)).isEmpty(), "nothing deleted under 7");
        check(SyncLogic.folder("https://h/dav/Basil/basil-backup.json").equals("https://h/dav/Basil/"), "folder of file");
    }

    static void breakdown() {
        Settings s = new Settings();
        s.weightKg = 70; s.heightCm = 170; s.age = 30; s.sex = "f"; s.activity = 2;
        String[] goals = {"keep", "lose", "gain"};
        double[] actives = {-1, 0, 250, 640};
        boolean[] watch = {false, true};
        boolean[] training = {false, true};
        int combos = 0, bad = 0;
        for (String g : goals) for (double a : actives) for (boolean w : watch) for (boolean tr : training) for (int act = 0; act < 4; act++) {
            s.weightGoal = g; s.hcActivity = w; s.trainingDays = tr; s.activity = act;
            Nutrition.Breakdown b = Nutrition.breakdown(s, a, a > 300 ? 45 : 0, false);
            int t = Nutrition.targets(s, a, a > 300 ? 45 : 0, false).kcal;
            combos++;
            if (b.total != t || b.base + b.goal + b.watch + b.day != b.total) bad++;
        }
        check(bad == 0, "breakdown adds up to the target in all " + combos + " cases (" + bad + " off)");
        s.hcActivity = true; s.activity = 3; s.weightGoal = "keep"; s.trainingDays = false;
        Nutrition.Breakdown b = Nutrition.breakdown(s, 500, 0, false);
        check(b.watchUsed && b.watch == 400, "watch adds 80% of active kcal");
        int sedentary = Nutrition.breakdown(sedentary(s), -1, 0, false).base;
        check(b.base == sedentary, "with the watch the base is sedentary, not the activity level (no double counting)");
        s.kcalCustom = 2100;
        check(Nutrition.breakdown(s, 500, 0, false).custom && Nutrition.breakdown(s, 500, 0, false).total == 2100, "custom target shown as is");
    }

    static Settings sedentary(Settings s) {
        Settings c = new Settings();
        c.weightKg = s.weightKg; c.heightCm = s.heightCm; c.age = s.age; c.sex = s.sex; c.activity = 0; c.weightGoal = "keep";
        return c;
    }

    static JSONObject load(String f) throws Exception { return new JSONObject(new String(Files.readAllBytes(Paths.get("tests/fixtures/" + f)), "UTF-8")); }

    /** Order-independent text of a table: each row with sorted keys, rows sorted. */
    static String canon(JSONArray rows) throws Exception {
        List<String> out = new ArrayList<String>();
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject o = rows.getJSONObject(i);
            List<String> ks = new ArrayList<String>();
            for (Iterator<String> k = o.keys(); k.hasNext();) ks.add(k.next());
            Collections.sort(ks);
            StringBuilder sb = new StringBuilder();
            for (String k : ks) {
                Object v = o.get(k);
                String vs = v instanceof Number ? String.valueOf(((Number) v).doubleValue()) : String.valueOf(v);
                sb.append(k).append('=').append(vs).append(';');
            }
            out.add(sb.toString());
        }
        Collections.sort(out);
        return out.toString();
    }

    static int n(JSONObject b, String t) throws Exception { return b.getJSONObject("tables").getJSONArray(t).length(); }

    static void fixtures() throws Exception {
        long now = 1765900000000L;
        JSONObject v19 = Migration.upgradeBackup(load("v19-backup.json"), now);
        String[] t = {"plan", "past_plans", "checked", "extras", "notes", "custom_recipes", "fridge", "freezer", "history", "food_log", "water", "weights", "own_prices", "aisle_order", "cache", "meta"};
        int[] want = {1, 1, 3, 2, 2, 2, 2, 1, 2, 3, 2, 2, 2, 3, 3, 1};
        for (int i = 0; i < t.length; i++) check(n(v19, t[i]) == want[i], "v1.9 → " + t[i] + " rows " + n(v19, t[i]) + " (want " + want[i] + ")");
        check(v19.getInt("format") == 3 && v19.getInt("upgradedFrom") == 1, "v1.9 backup upgraded to format 3");
        String custom = v19.getJSONObject("tables").getJSONArray("custom_recipes").toString();
        check(custom.contains("exotic_thing_not_in_list") && custom.contains("u_ready_lasagne"), "user recipes copied whole, unknown ingredients kept");
        JSONArray log = v19.getJSONObject("tables").getJSONArray("food_log");
        check(log.getJSONObject(0).getLong("time") != log.getJSONObject(1).getLong("time"), "same-millisecond log entries made unique");
        JSONObject prefs = v19.getJSONObject("prefs");
        check(!prefs.has("settings") && !prefs.has("plan") && !prefs.has("foodlog") && prefs.has("theme_seen"), "prefs keep only flags");
        check(prefs.getJSONObject("lang").getString("v").equals("it"), "language mirror from settings");
        String settings = v19.getJSONObject("tables").getJSONArray("meta").getJSONObject(0).getString("value");
        check(new JSONObject(settings).getString("diet").equals("vegetarian"), "settings moved into meta");
        Plan p = Legacy.plan(v19.getJSONObject("tables").getJSONArray("plan").getJSONObject(0).getString("json"));
        check(p != null && p.days.size() == 7, "plan readable after migration");

        // export → import round trip of the upgraded backup, row by row
        JSONObject again = Migration.upgradeBackup(new JSONObject(v19.toString(1)), now + 999);
        boolean same = true;
        for (String name : Migration.TABLES)
            if (!canon(v19.getJSONObject("tables").optJSONArray(name)).equals(canon(again.getJSONObject("tables").optJSONArray(name)))) { same = false; check(false, "round trip differs in " + name); }
        check(same, "format-3 round trip is row-for-row identical");
        check(Migration.upgradeBackup(again, now) == again, "upgrading a format-3 backup is a no-op");

        // v2.0.1 backup: same data, plus settings still in prefs
        JSONObject v20 = Migration.upgradeBackup(load("v20-backup.json"), now);
        for (String name : Migration.TABLES) {
            if (name.equals("cache")) continue;
            check(canon(v19.getJSONObject("tables").optJSONArray(name)).equals(canon(v20.getJSONObject("tables").optJSONArray(name))), "v2.0 and v1.9 paths agree on " + name);
        }
        check(!v20.getJSONObject("prefs").has("storage") && !v20.getJSONObject("prefs").has("settings"), "v2.0 prefs cleaned");
        check(v20.getJSONObject("prefs").getJSONObject("lang").getString("v").equals("it"), "v2.0 language mirror");

        boolean refused = false;
        try { JSONObject f = new JSONObject("{\"app\":\"Basil\",\"format\":9}"); Migration.upgradeBackup(f, now); } catch (IllegalArgumentException e) { refused = true; }
        check(refused, "backup from a newer Basil refused");
        refused = false;
        try { Migration.upgradeBackup(new JSONObject("{\"app\":\"Other\"}"), now); } catch (IllegalArgumentException e) { refused = true; }
        check(refused, "non-Basil file refused");
    }

    static void aliases() throws Exception {
        check(Aliases.prepare("un barattolo di ceci").startsWith("1 tin"), "container → tin: " + Aliases.prepare("un barattolo di ceci"));
        check(Aliases.prepare("una noce di burro").startsWith("10 g"), "noce di burro → 10 g: " + Aliases.prepare("una noce di burro"));
        check(Aliases.prepare("mezza cipolla").startsWith("0.5"), "mezza → 0.5");
        check(!Aliases.prepare("sale q.b.").contains("q"), "q.b. dropped");
        Importer.Match m = Importer.match("un barattolo di ceci");
        check("chickpeas".equals(m.id) && m.qty == Data.ING.get("chickpeas").pack, "one jar of chickpeas = one pack (" + m.id + " " + m.qty + ")");
        m = Importer.match("uno spicchio d'aglio");
        check("garlic".equals(m.id) && m.qty == 1, "uno spicchio d'aglio → 1 garlic (" + m.id + " " + m.qty + ")");
        m = Importer.match("una noce di burro");
        check("butter".equals(m.id) && m.qty == 10, "knob of butter 10 g (" + m.qty + ")");
        m = Importer.match("Sale q.b.");
        check("salt".equals(m.id) && m.guessed, "salt to taste is a guess");
        m = Importer.match("2 cucchiai di salsa di soia");
        check("soy_sauce".equals(m.id) && m.qty == 30, "multi-word synonyms with 'di' still match (" + m.id + " " + m.qty + ")");
        m = Importer.match("1 can (400 g) chopped tomatoes");
        check("chopped_tom".equals(m.id), "english tin");

        // own ingredient + alias
        Ing g = new Ing();
        g.id = Aliases.newId("’Nduja di Spilinga", Data.ING); g.name = "'Nduja"; g.nameIt = "'Nduja"; g.cat = "Meat & Fish"; g.unit = "g";
        g.pack = 180; g.price = 4.5; g.kcal = 450; g.prot = 12; g.fat = 44; g.flags = "MPX";
        check(g.id.startsWith("c_nduja"), "id from name " + g.id);
        String json = Aliases.toJson(g).toString();
        check(Aliases.fromJson(json) != null && Aliases.fromJson(json).pack == 180, "own ingredient JSON round trip");
        check(Aliases.fromJson(json.replace("\"c_", "\"onion_")) == null, "built-in ids can't be overwritten");
        check(Aliases.fromJson("{\"id\":\"c_x\",\"name\":\"X\",\"unit\":\"kg\"}") == null, "bad unit rejected");
        List<String> js = new ArrayList<String>(); js.add(json);
        check(Aliases.register(js) == 1 && Data.ING.containsKey(g.id), "registered in the catalogue");
        check(!Aliases.newId("'Nduja di Spilinga", Data.ING).equals(g.id), "new ids don't clash");
        String rj = "{\"id\":\"u_x\",\"name\":\"Pasta nduja\",\"items\":[[\"penne\",160],[\"" + g.id + "\",40],[\"zzz\",5]],\"steps\":[\"Cook\"]}";
        Recipe r = Legacy.recipe(new JSONObject(rj));
        check(r != null && r.items.size() == 2, "recipe keeps the user's ingredient (" + (r == null ? 0 : r.items.size()) + " items)");
        check(Aliases.unknownIn(rj).equals(Arrays.asList("zzz")), "unknown ids reported");
        Aliases.USER.put(Aliases.key("100 g di nduja calabrese"), new String[]{g.id, "0"});
        check(Aliases.key("100 g di nduja calabrese").equals("nduja calabrese"), "alias key strips the amount: " + Aliases.key("100 g di nduja calabrese"));
        m = Importer.match("150 g nduja calabrese piccante");
        check(g.id.equals(m.id) && m.qty == 150, "user alias wins (" + m.id + " " + m.qty + ")");
        m = Importer.match("1 'Nduja");
        check(g.id.equals(m.id), "own ingredient found by name");
        Aliases.USER.clear();
        Data.ING.remove(g.id);
    }

    static void kitchenLevels() {
        Ing oil = Data.ING.get("olive_oil");
        check(Kitchen.coarse(oil) && !Kitchen.coarse(Data.ING.get("ricotta")), "oils are coarse, ricotta exact");
        java.util.Map<String, FridgeItem> f = new java.util.HashMap<String, FridgeItem>();
        FridgeItem o = new FridgeItem("olive_oil", oil.pack, 0);
        f.put("olive_oil", o);
        check(Kitchen.level(o, oil) == 3, "full bottle = Full");
        check(Kitchen.stepDown(f, o, oil) == 2 && Kitchen.level(o, oil) == 2, "step to Half");
        check(Kitchen.stepDown(f, o, oil) == 1 && Kitchen.level(o, oil) == 1, "step to Low");
        check(Kitchen.stepDown(f, o, oil) == 0 && !f.containsKey("olive_oil"), "Out removes it");
        f.put("ricotta", new FridgeItem("ricotta", 250, 0));
        f.put("egg", new FridgeItem("egg", 6, 0));
        f.put("carrot", new FridgeItem("carrot", 300, 0));
        Kitchen.audit(f, "ricotta", Kitchen.HALF);
        Kitchen.audit(f, "egg", Kitchen.GONE);
        Kitchen.audit(f, "carrot", Kitchen.KEEP);
        check(f.get("ricotta").qty == 125 && !f.containsKey("egg") && f.get("carrot").qty == 300, "audit keep/half/gone");
        check(!Kitchen.auditDue(f, 0, 10 * Kitchen.DAY), "under 3 items: no check");
        f.put("egg", new FridgeItem("egg", 6, 0));
        check(Kitchen.auditDue(f, 0, 10 * Kitchen.DAY) && !Kitchen.auditDue(f, 8 * Kitchen.DAY, 10 * Kitchen.DAY), "check due after 5 days");
    }

    static Recipe find(String ing) {
        for (Recipe r : Data.RECIPES) for (Item it : r.items) if (it.id.equals(ing) && r.meals.indexOf('D') >= 0) return r;
        return null;
    }

    static void packReuse() {
        Settings s = new Settings();
        s.people = 2; s.pantry.clear();
        Plan p = Planner.generate(s, null, new java.util.Random(3), 1765756800000L);
        for (java.util.List<Slot> day : p.days) for (Slot sl : day) sl.rid = null;
        Recipe a = find("ricotta");
        check(a != null, "a ricotta recipe exists");
        if (a == null) return;
        p.days.get(0).get(0).rid = a.id;
        java.util.Map<String, Double> left = Planner.leftoverPacks(s, p);
        double used = 0; for (Item it : a.items) if (it.id.equals("ricotta")) used = it.qty;
        Ing ric = Data.ING.get("ricotta");
        boolean expectLeft = (Math.ceil(used / ric.pack) * ric.pack - used) > ric.pack * 0.1;
        check(left.containsKey("ricotta") == expectLeft, "open ricotta pack detected (" + used + " of " + ric.pack + ")");
        Recipe b = null;
        for (Recipe r : Data.RECIPES) if (r != a) for (Item it : r.items) if (it.id.equals("ricotta")) b = r;
        Recipe none = null;
        for (Recipe r : Data.RECIPES) { boolean hit = false; for (Item it : r.items) if (left.containsKey(it.id)) hit = true; if (!hit) { none = r; break; } }
        if (expectLeft && b != null) check(Planner.packReuse(b, left, 1) > 0, "a second ricotta dish gets a bonus");
        check(none == null || Planner.packReuse(none, left, 1) == 0, "unrelated dish gets none");
        check(Planner.packReuse(b == null ? a : b, left, 100) <= 1.5, "bonus capped");
    }

    static void shopSplit() {
        Settings s = new Settings();
        s.stores.add("coop"); s.stores.add("lidl");
        Line l = new Line(); l.ing = Data.ING.get("rice"); l.qty = 300; l.packs = 1; l.cost = l.ing.price;
        Line v = new Line(); v.ing = Data.ING.get("carrot"); v.qty = 200; v.packs = 1; v.cost = v.ing.price;
        Store coop = Data.store("coop"), lidl = Data.store("lidl");
        check(!Shopping.split(s, coop) && Shopping.storeFor(s, l, coop) == coop, "no split by default");
        s.catStore.put(l.ing.cat, "lidl");
        check(Shopping.split(s, coop) && Shopping.storeFor(s, l, coop) == lidl && Shopping.storeFor(s, v, coop) == coop, "dry goods at Lidl, produce at Coop");
        java.util.List<Line> lines = new ArrayList<Line>(); lines.add(l); lines.add(v);
        java.util.Map<Store, Double> t = Shopping.splitTotals(s, lines, coop);
        check(t.size() == 2 && Math.abs(t.get(lidl) - l.ing.price * lidl.index) < 1e-9, "split totals per shop");
        s.stores.remove("lidl");
        check(Shopping.storeFor(s, l, coop) == coop, "a shop you removed falls back to the main one");
        Line r = new Line(); r.ing = Data.ING.get("ricotta"); r.qty = 180; r.packs = 1;
        check(Shopping.spare(r) == Kitchen.round(r.ing.pack - 180, "g"), "spare ricotta " + Shopping.spare(r));
        r.qty = r.ing.pack - 2;
        check(Shopping.spare(r) == 0, "tiny remainder isn't shown");
    }

    static Nutrition.Entry entry(String day, String name, long t, double kcal, String ref) {
        Nutrition.Entry e = new Nutrition.Entry(); e.day = day; e.name = name; e.time = t; e.meal = "A"; e.ref = ref; e.n.kcal = kcal; return e;
    }

    static void quickLog() {
        java.util.List<Nutrition.Entry> log = new ArrayList<Nutrition.Entry>();
        log.add(entry("20261210", "Espresso", 1, 2, ""));
        log.add(entry("20261211", "Espresso", 2, 2, ""));
        log.add(entry("20261212", "espresso ", 3, 3, ""));
        log.add(entry("20261212", "Apple", 4, 52, ""));
        log.add(entry("20261213", "Apple", 5, 55, ""));
        log.add(entry("20261213", "Dal", 6, 500, "plan:1:2:D"));
        log.add(entry("20261213", "Dal", 7, 500, "plan:1:3:D"));
        log.add(entry("20261101", "Biscotti", 8, 150, ""));
        log.add(entry("20261102", "Biscotti", 9, 150, ""));
        java.util.List<Nutrition.Entry> f = Nutrition.frequent(log, "20261201", 6);
        check(f.size() == 2 && f.get(0).name.trim().equalsIgnoreCase("espresso") && f.get(1).name.equals("Apple"), "frequent: espresso then apple, no planned meals, nothing old");
        check(f.get(0).n.kcal == 3, "latest version copied");
        check(Nutrition.onDay(log, "20261213").size() == 1, "yesterday excludes planned meals");
        Nutrition.Entry c = Nutrition.copy(f.get(1), "20261214", 99);
        check(c.day.equals("20261214") && c.time == 99 && c.n.kcal == 55 && c != f.get(1), "copy for today");
    }

    static void v22() throws Exception {
        check(SyncLogic.decide("", "", true) == SyncLogic.UPLOAD, "nothing on the server: upload");
        check(SyncLogic.decide("\"a\"", "\"a\"", true) == SyncLogic.UPLOAD, "only this phone changed: upload");
        check(SyncLogic.decide("\"a\"", "\"a\"", false) == SyncLogic.NOTHING, "nothing changed");
        check(SyncLogic.decide("\"b\"", "\"a\"", false) == SyncLogic.DOWNLOAD, "only the other phone changed: download");
        check(SyncLogic.decide("\"b\"", "\"a\"", true) == SyncLogic.CONFLICT, "both changed: ask");
        check(SyncLogic.decide("\"b\"", "", false) == SyncLogic.CONFLICT, "never synced, server has data: ask");
        check(SyncLogic.fingerprint("abc").equals(SyncLogic.fingerprint("abc")) && !SyncLogic.fingerprint("abc").equals(SyncLogic.fingerprint("abd")), "fingerprint");

        Importer.Parsed p = Importer.parseText("Pasta e ceci\n320 g di pasta corta\nun barattolo di ceci\n2 cucchiai di olio\nProcedimento\nScalda l'olio.\nAggiungi i ceci e cuoci 10 minuti.");
        check(p != null && p.name.equals("Pasta e ceci") && p.ingredients.size() == 3 && p.steps.size() == 2, "plain text recipe " + (p == null ? null : p.ingredients + " / " + p.steps));
        Importer.Parsed j = Importer.parseText("{\"@type\":\"Recipe\",\"name\":\"Dal\",\"recipeIngredient\":[\"200 g red lentils\",\"1 onion\"],\"recipeInstructions\":\"Cook.\"}");
        check(j != null && j.name.equals("Dal") && j.ingredients.size() == 2, "JSON-LD from the iPhone Shortcut");
        check(Importer.parseText("   ") == null, "empty text");

        // a backup exported by Basil for iPhone 2.2 (frozen) loads on Android
        JSONObject ip = load("iphone22-backup.json");
        JSONObject up = Migration.upgradeBackup(ip, 1L);
        check(up == ip && up.getString("device").equals("iPhone"), "iPhone backup is format 3 as is");
        JSONObject t = up.getJSONObject("tables");
        check(Legacy.plan(t.getJSONArray("plan").getJSONObject(0).getString("json")) != null, "iPhone plan readable");
        Recipe r = Legacy.recipe(new JSONObject(t.getJSONArray("custom_recipes").getJSONObject(0).getString("json")));
        check(r != null && r.items.size() >= 3, "iPhone recipe readable");
        String[][] cols = {{"fridge", "id qty added expires"}, {"food_log", "day meal name ref time kcal prot carb fat fibre sugar salt fv"}, {"checked", "key"}, {"meta", "key value"}, {"plan", "slot json"}, {"custom_recipes", "id pos json"}};
        for (String[] c : cols) {
            JSONArray rows = t.getJSONArray(c[0]);
            boolean ok = rows.length() > 0;
            for (int i = 0; i < rows.length(); i++) for (Iterator<String> k = rows.getJSONObject(i).keys(); k.hasNext();) if ((" " + c[1] + " ").indexOf(" " + k.next() + " ") < 0) ok = false;
            check(ok, "iPhone " + c[0] + " rows fit the Android table");
        }
        String settings = null;
        for (int i = 0; i < t.getJSONArray("meta").length(); i++) if (t.getJSONArray("meta").getJSONObject(i).getString("key").equals("settings")) settings = t.getJSONArray("meta").getJSONObject(i).getString("value");
        check(settings != null && new JSONObject(settings).getString("diet").equals("vegetarian"), "iPhone settings readable");
    }
}
