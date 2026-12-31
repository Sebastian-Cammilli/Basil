package it.banta.basil;
import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.android.controller.ActivityController; import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w344dp-h882dp-420dpi")
public class InteractTest {
    ActivityController<MainActivity> k; MainActivity a; int today;
    @Before public void b() throws Exception { Harness.fresh(); MainActivity x = Harness.open().get(); Seed.fill(x, x.prefs, x.S, "en"); x.finish(); Harness.fresh(); k = Harness.open(); a = k.get(); today = Nutrition.planDay(a.plan, System.currentTimeMillis()); }
    String db() { return Seed.dump(a.prefs.db().w()); }
    Slot slot(int d, String m) { for (Slot s : a.plan.days.get(d)) if (s.meal.equals(m)) return s; return null; }
    void undo(String before) { Harness.tap(a, "Undo"); Assert.assertEquals(norm(before), norm(db())); }
    /** Freezer and history get new row numbers when put back; sync ignores them. */
    String norm(String s) { List<String> l = Arrays.asList(s.replaceAll("saved=\\d+", "").replaceAll("(?m)^(freezer|history|food_log)\\|id=\\d+", "$1").split("\n")); Collections.sort(l); return String.join("\n", l); }
    @Test public void cookAndUndo() {
        String was = db(); Slot d = slot(today, "D"); a.cookSheet(today, d, Data.BY_ID.get(d.rid)); Harness.tap(a, "Done");
        Assert.assertTrue(slot(today, "D").cooked); Assert.assertTrue(a.loggedRefs().contains(Nutrition.planRef(a.plan, today, "D"))); Assert.assertNotEquals(norm(was), norm(db()));
        undo(was); Assert.assertFalse(slot(today, "D").cooked);
    }
    @Test public void swapAndUndo() { String was = db(), rid = slot(today, "D").rid; Harness.tap(a, "More: Dinner"); Harness.tap(a, "Swap"); Harness.tap(a, "Surprise me"); Assert.assertNotEquals(rid, slot(today, "D").rid); undo(was); }
    @Test public void skipAndUndo() { String was = db(); Harness.tap(a, "More: Dinner"); Harness.tap(a, "Skip this meal"); Assert.assertTrue(slot(today, "D").skip); undo(was); }
    @Test public void newWeekAndUndo() { String was = db(); Harness.tap(a, "Week"); Harness.tap(a, "Plan a new week"); for (int i = 0; i < 4 && ShadowDialog.getLatestDialog().isShowing(); i++) { String t = Harness.texts(Harness.top(a)); android.view.View v = null; for (String l : t.split("\n")) if (l.startsWith("This week (") ) v = Harness.find(Harness.top(a), l); if (v != null) { v.performClick(); Harness.idle(); } else Harness.tap(a, t.contains("Quick kitchen check") ? "Done" : "Cancel"); }
        Assert.assertNotEquals(norm(was), norm(db())); Harness.tap(a, "Undo"); Assert.assertEquals(planOf(was), planOf(db())); }
    String planOf(String s) { StringBuilder b = new StringBuilder(); for (String l : s.split("\n")) if (l.startsWith("plan|") || l.startsWith("past_plans|") || l.startsWith("checked|")) b.append(l).append('\n'); return b.toString().replaceAll("saved=\\d+", ""); }
    @Test public void logAllAndUndo() { String was = db(); Harness.tap(a, "Log all as eaten"); Assert.assertTrue(a.loggedRefs().contains(Nutrition.planRef(a.plan, today, "D"))); undo(was); }
    @Test public void shopTickAndAdd() {
        Harness.tap(a, "Shop"); int n = a.prefs.checked().size(); Harness.tap(a, "Coffee"); Assert.assertEquals(n + 1, a.prefs.checked().size()); Harness.tap(a, "Coffee"); Assert.assertEquals(n, a.prefs.checked().size());
        String was = db(); Harness.tap(a, "Remove"); Assert.assertEquals(1, a.prefs.extras().size()); undo(was);
        for (String l : Harness.texts(a.content).split("\n")) if (l.startsWith("Put ")) { Harness.tap(a, l); Harness.close(a); break; }
    }
    @Test public void extraPortionsThenSwap() {
        int day = 0; Slot d = slot(day, "D"); Recipe r = Data.BY_ID.get(d.rid); a.extraSheet(day, d, r); android.view.View b = Harness.top(a); List<android.widget.CheckBox> cb = new ArrayList<android.widget.CheckBox>(); boxes(b, cb); cb.get(cb.size() - 1).setChecked(true); int fz = a.prefs.freezer().size(); ed(b).setText("2"); Harness.tap(a, "Done");
        int linked = 0; for (int x = 1; x < 7; x++) for (Slot s : a.plan.days.get(x)) if (s.srcDay == day) linked++; Assert.assertEquals(1, linked); Assert.assertEquals(2, Planner.frozen(a.S, a.plan, day, slot(day, "D"))); int por = 0; for (FrozenPortion f : a.prefs.freezer()) por += f.portions; Assert.assertEquals(4, por);
        a.setSlot(day, slot(day, "D"), Planner.pick(a.S, a.plan, day, "D", r.id, a.rnd), "x"); for (int x = 1; x < 7; x++) for (Slot s : a.plan.days.get(x)) Assert.assertNotEquals(day, s.srcDay);
    }
    void boxes(android.view.View v, List<android.widget.CheckBox> l) { if (v instanceof android.widget.CheckBox) l.add((android.widget.CheckBox) v); if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) boxes(((android.view.ViewGroup) v).getChildAt(i), l); }
    android.widget.EditText ed(android.view.View v) { if (v instanceof android.widget.EditText) return (android.widget.EditText) v; if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.EditText e = ed(((android.view.ViewGroup) v).getChildAt(i)); if (e != null) return e; } return null; }
    /** Folding and unfolding while on every page: nothing lost, nothing crashes. */
    @Test public void foldEverywhere() {
        for (int i = 0; i < 9; i++) {
            if (i < 6) a.goTab(i); if (i == 6) { a.goTab(0); a.planDay = 2; a.show(false); } if (i == 7) { a.goTab(2); a.openDetail(Data.BY_ID.get(slot(1, "D").rid)); } if (i == 8) { a.goTab(5); a.setTopic = "goals"; a.show(false); }
            int tab = a.tab, pd = a.planDay; String st = a.setTopic, det = a.detail == null ? null : a.detail.id;
            for (String q : new String[]{"w690dp-h829dp-420dpi", "w344dp-h882dp-420dpi"}) { RuntimeEnvironment.setQualifiers("+" + q); k.configurationChange(); a = k.get(); Harness.idle(); Harness.healthy(a); Assert.assertEquals(q, q.startsWith("w690"), a.wide());
                Assert.assertEquals(tab, a.tab); Assert.assertEquals(pd, a.planDay); Assert.assertEquals(st, a.setTopic); Assert.assertEquals(det, a.detail == null ? null : a.detail.id); }
        }
    }
    @Test public void recreate() { a.goTab(5); a.setTopic = "week"; a.openFolds.add("aisles"); a.show(false); k.recreate(); a = k.get(); Harness.idle(); Harness.healthy(a); Assert.assertEquals("week", a.setTopic); Assert.assertTrue(a.openFolds.contains("aisles")); }
    @Test public void back() {
        a.goTab(4); a.goTab(5); a.setTopic = "look"; a.show(false); a.goBack(); Assert.assertEquals(5, a.tab); Assert.assertNull(a.setTopic); a.goBack(); Assert.assertEquals(4, a.tab); a.goBack(); Assert.assertEquals(0, a.tab); Assert.assertFalse(a.canGoBack());
        a.goTab(2); a.openDetail(Data.BY_ID.get(slot(1, "D").rid)); a.goBack(); Assert.assertNull(a.detail); Assert.assertEquals(2, a.tab);
    }
    @Test public void foodSheet() { String was = db(); a.goTab(4); Harness.tap(a, "Carrots"); Harness.tap(a, "Finished"); Assert.assertFalse(a.prefs.fridge().containsKey("carrot")); undo(was); }
    @Test public void everyRecipeOpens() { a.openFolds.add("nutri"); for (Recipe r : Data.RECIPES) { a.openDetail(r); if (!Data.steps(r).isEmpty()) { a.cookRid = r.id; a.cookStep = 0; a.show(false); a.cookRid = null; } } Harness.healthy(a); }
    @Test public void oldBackups() throws Exception {
        for (String f : new String[]{"v19", "v20", "iphone22", "v24"}) {
            String t = Seed.read(new java.io.File("tests/fixtures/" + f + "-backup.json")); a.confirmRestore(t);
            android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); Harness.idle();
            for (int i = 0; i < 50 && a.isDestroyed(); i++) Harness.idle();
            Harness.fresh(); k = Harness.open(); a = k.get(); if (!f.equals("v24")) Assert.assertTrue(f, a.S.onboarded); if (!f.equals("v24")) Assert.assertNotNull(f, a.plan); int rows = db().split("\n").length; Assert.assertTrue(f, rows > 4); System.out.println("backup " + f + ": rows kept " + rows); for (int x : new int[]{0, 1, 2, 3, 4, 5}) { a.goTab(x); Harness.idle(); Harness.healthy(a); }
        }
    }
    /** Database -> backup -> empty database -> import: every row the same, for current data and for a 2.4 (schema 3) backup. */
    @Test public void roundTrip() throws Exception {
        for (String f : new String[]{null, "v24"}) {
            if (f != null) a.prefs.importAll(Seed.read(new java.io.File("tests/fixtures/" + f + "-backup.json")));
            String was = db(), out = a.prefs.exportAll();
            for (String t : Db.TABLES) if (!t.equals("meta")) a.prefs.db().w().delete(t, null, null);
            Assert.assertNotEquals(was, db());
            a.prefs.importAll(out);
            Assert.assertEquals(norm(was), norm(db()));
            android.database.Cursor c = a.prefs.db().w().rawQuery("SELECT count(*), total(known_est) FROM receipts", null); c.moveToFirst(); if (f != null) { Assert.assertEquals(2, c.getInt(0)); Assert.assertEquals(0, c.getDouble(1), 0); } c.close();
            System.out.println("round trip " + (f == null ? "current" : f) + ": " + was.split("\n").length + " rows");
        }
    }
    /** Deleting an own ingredient must not make a recipe look free of its allergens, nor crash the pages that use it. */
    @Test public void deletedIngredientStaysAWarning() throws Exception {
        Ing g = Aliases.fromJson(Aliases.toJson(Data.ING.get("walnuts") != null ? Data.ING.get("walnuts") : Data.ING.get("almonds")).put("id", "c_nut_mix").put("name", "Nut mix").toString());
        a.prefs.saveIngredient(g);
        Recipe r = new Recipe(); r.id = "my_nutty"; r.name = "Nutty pasta"; r.meals = "LD"; r.custom = true; r.items.add(new Item("pasta", 200)); r.items.add(new Item("c_nut_mix", 50)); r.steps.add("Cook");
        Recipe only = new Recipe(); only.id = "my_only"; only.name = "Only nuts"; only.meals = "LD"; only.custom = true; only.items.add(new Item("c_nut_mix", 50));
        a.prefs.saveCustom(new ArrayList<Recipe>(Arrays.asList(r, only))); Data.setCustom(a.prefs.loadCustom());
        a.S.excl.add("N"); Assert.assertFalse(Data.fits(Data.BY_ID.get("my_nutty"), a.S)); a.S.excl.remove("N");
        slot(today, "D").rid = "my_nutty"; slot(today, "L").rid = "my_only"; a.prefs.savePlan(a.plan);
        a.goTab(5); a.setTopic = "foods"; a.show(false);
        for (String l : Harness.texts(a.content).split("\n")) if (l.contains("Nut mix")) { android.view.View v = Harness.find(a.content, l); while (!v.isLongClickable()) v = (android.view.View) v.getParent(); v.performLongClick(); break; }
        Harness.idle(); ((android.app.AlertDialog) ShadowDialog.getLatestDialog()).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); Harness.idle();
        Assert.assertFalse(Data.ING.containsKey("c_nut_mix"));
        for (int t : new int[]{0, 1, 2, 4, 3}) { a.goTab(t); Harness.idle(); Harness.healthy(a); }
        for (String id : new String[]{"my_nutty", "my_only"}) {
            Recipe x = Data.BY_ID.get(id); Assert.assertNotNull(id, x); Assert.assertTrue(id, x.unverified.toString().contains("nut mix"));
            a.openDetail(x); Harness.idle(); Harness.healthy(a); Assert.assertTrue(Harness.texts(Harness.top(a)).contains("nut mix"));
            a.S.excl.add("N"); Assert.assertTrue(Data.unverifiedBlocked(x, a.S)); a.S.excl.remove("N");
        }
        a.prefs.saveCustom(a.prefs.loadCustom()); Assert.assertEquals("still there after saving", 2, a.prefs.loadCustom().size()); Assert.assertFalse(a.prefs.loadCustom().get(0).unverified.isEmpty());
    }
    /** Play version: no exact-alarm permission. The timer still rings on time while Basil runs, once, and Cancel really cancels. */
    @Test public void timersWithoutExactAlarms() {
        Shadows.shadowOf(a.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
        android.app.AlarmManager am = (android.app.AlarmManager) a.getSystemService("alarm"); android.app.NotificationManager nm = (android.app.NotificationManager) a.getSystemService("notification"); ShadowNotificationManager sn = Shadows.shadowOf(nm);
        for (boolean ok : new boolean[]{false, true}) {
            ShadowAlarmManager.setCanScheduleExactAlarms(ok); Assert.assertEquals(ok, Timers.precise(a)); int before = Shadows.shadowOf(am).getScheduledAlarms().size(), id = Timers.idFor("Pasta");
            Timers.start(a, 5, "Pasta"); Assert.assertEquals(ok ? 1 : 2, Shadows.shadowOf(am).getScheduledAlarms().size() - before); Assert.assertEquals(Timers.RUNNING, sn.getNotification(id).getChannelId());
            Timers.addMinute(a, "Pasta"); Assert.assertEquals("no leftovers after +1", ok ? 1 : 2, Shadows.shadowOf(am).getScheduledAlarms().size() - before);
            Timers.cancel(a, "Pasta"); Assert.assertEquals(before, Shadows.shadowOf(am).getScheduledAlarms().size()); Assert.assertNull(sn.getNotification(id));
        }
        ShadowAlarmManager.setCanScheduleExactAlarms(false); int before = Shadows.shadowOf(am).getScheduledAlarms().size(); Timers.start(a, 5, "Rice");
        for (ShadowAlarmManager.ScheduledAlarm x : Shadows.shadowOf(am).getScheduledAlarms()) if (x.onAlarmListener != null) { x.onAlarmListener.onAlarm(); break; }
        Assert.assertEquals(Timers.RINGING, sn.getNotification(Timers.idFor("Rice")).getChannelId());
        for (ShadowAlarmManager.ScheduledAlarm x : Shadows.shadowOf(am).getScheduledAlarms()) if (x.operation != null) Assert.assertNotEquals("no second ring", Timers.DONE, Shadows.shadowOf(x.operation).getSavedIntent().getAction());
        a.goTab(2); a.startTimer(3, "Tea"); Harness.idle(); android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog(); Assert.assertTrue(d.isShowing()); d.getButton(-1).performClick(); Harness.idle();
        android.content.Intent i = Shadows.shadowOf(a).getNextStartedActivity(); Assert.assertEquals("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", i.getAction());
        a.startTimer(4, "Tea"); Harness.idle(); Assert.assertFalse("asked once", ShadowDialog.getLatestDialog().isShowing()); ShadowAlarmManager.setCanScheduleExactAlarms(true);
    }
    @Test public void privacyInBothLanguages() {
        for (String l : new String[]{"en", "it"}) { a.S.lang = l; a.save(); Strings.reset(); HealthRationale h = Robolectric.buildActivity(HealthRationale.class).setup().get(); String t = Harness.texts(h.getWindow().getDecorView()); Assert.assertTrue(t, t.contains(l.equals("it") ? "Informativa sulla privacy" : "Basil privacy policy") && t.contains("overpass-api.de") && !t.contains("# ")); h.finish(); }
    }
    /** "Use it up" says how much is at home and what is missing. */
    @Test public void useItUpNamesWhatIsMissing() {
        a.sortMode = 3; a.goTab(2); Harness.idle(); Harness.healthy(a); String t = Harness.texts(a.content);
        Assert.assertTrue(t.substring(0, Math.min(400, t.length())), t.contains("ingredients at home") && t.contains("missing: "));
    }
}
