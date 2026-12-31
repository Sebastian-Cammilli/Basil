package it.banta.basil;

import java.util.*;

/** Basil 3.0 checks; the same cases run on the web version in web/tests/core_test.js. */
final class TestsV30 {
    private TestsV30() { }

    static void check(boolean ok, String what) { Tests.check(ok, what); }

    static Slot at(Plan p, int d, String meal) { return Planner.find(p, d, meal); }

    static void all() throws Exception {
        Tests.suite = "3.0 swap suggestions and extra portions"; links();
        Tests.suite = "3.0 use it up"; ideas();
        Tests.suite = "3.0 unknown ingredients"; lostIngredient();
    }

    static Settings settings() {
        Settings s = new Settings();
        s.people = 2; s.leftovers = false; s.workDays.clear(); s.lunch = true;
        return s;
    }

    static void links() {
        Settings s = settings();
        Plan p = Planner.generate(s, null, new Random(7), Planner.weekStart(System.currentTimeMillis()));
        Slot a = at(p, 1, "D"), b = at(p, 3, "D");
        String was = a.rid;
        List<String> o = Planner.options(s, p, 1, "D", was, 4, new Random(7));
        check(o.size() == 4 && new HashSet<String>(o).size() == 4 && !o.contains(was), "four different suggestions, never the meal already there");
        for (String id : o) check(Data.fits(Data.BY_ID.get(id), s) && Data.BY_ID.get(id).meals.contains("D"), "suggestion fits: " + id);
        b.rid = was; b.srcDay = 1; b.locked = true; a.extra = 2;
        check(Kitchen.cookPortions(s, p, 1, a) == 4 && Planner.frozen(s, p, 1, a) == 0, "extra portions eaten later are cooked once");
        a.extra = 5;
        check(Planner.frozen(s, p, 1, a) == 3 && Kitchen.cookPortions(s, p, 1, a) == 7, "the rest goes to the freezer and is cooked too");
        Item it = null;
        for (Item x : Data.BY_ID.get(was).items) if (it == null && !s.pantry.contains(x.id)) it = x;
        double with3 = Shopping.needs(s, p, null).get(it.id);
        a.extra = 2;
        Tests.near(with3 - Shopping.needs(s, p, null).get(it.id), it.qty * 1.5, 1e-6, "and is on the shopping list");
        Planner.replace(s, p, 3, b, o.get(0));
        check(a.extra == 0 && b.srcDay == -1 && !b.locked, "swapping a linked meal: no extra cooked for it");
        b.rid = was; b.srcDay = 1; a.extra = 2;
        Planner.replace(s, p, 1, a, o.get(0));
        check(b.srcDay == -1 && was.equals(b.rid) && a.extra == 0 && o.get(0).equals(a.rid), "swapping the cooked meal: the later one is cooked by itself");
    }

    static void ideas() {
        Settings s = settings();
        long now = System.currentTimeMillis();
        Map<String, FridgeItem> f = new LinkedHashMap<String, FridgeItem>();
        FridgeItem x = new FridgeItem("spinach", 1000, now);
        x.expires = now + 86400000L + 3600000L;
        f.put(x.id, x);
        List<Kitchen.Idea> l = Kitchen.ideas(s, f, now, 3);
        check(!l.isEmpty(), "something to cook with spinach");
        for (Kitchen.Idea i : l) { boolean has = false; for (Item it : i.r.items) if (it.id.equals("spinach")) has = true; check(has, "uses the spinach: " + i.r.id); }
        x.expires = now - 3 * 86400000L;
        check(Kitchen.ideas(s, f, now, 3).isEmpty(), "nothing past its use-by is suggested");
    }

    /** An ingredient Basil no longer knows is shown as "not checked", so its allergens can't disappear quietly. */
    static void lostIngredient() throws Exception {
        org.json.JSONObject o = new org.json.JSONObject("{\"id\":\"c1\",\"name\":\"Nutty\",\"items\":[[\"onion\",100],[\"c_nut_mix\",50]],\"steps\":[\"Cook\"]}");
        Recipe r = Legacy.recipe(o);
        check(r.items.size() == 1 && r.unverified.toString().equals("[50 \u00d7 nut mix]"), "lost line is kept as unchecked: " + r.unverified);
        Settings s = new Settings(); s.excl.add("N");
        check(Data.unverifiedBlocked(r, s), "not planned while an allergy is set");
        Recipe again = Legacy.recipe(Legacy.recipeJson(r));
        check(again.unverified.size() == 1, "still there once after saving");
    }
}
