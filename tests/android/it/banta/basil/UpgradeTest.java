package it.banta.basil;
import android.content.*; import android.database.sqlite.*; import java.io.*; import java.util.*;
import org.json.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.android.controller.ActivityController;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w344dp-h882dp-420dpi")
public class UpgradeTest {
    @Before public void b() throws Exception { Harness.fresh(); }
    @After public void a() throws Exception { Harness.fresh(); }
    Context c() { return RuntimeEnvironment.getApplication(); }
    /** Everything the old version wrote is still there, unchanged, after 3.0 has started, been used and restarted. */
    void old(String v) throws Exception {
        File in = new File(Harness.DATA, v), dir = c().getDataDir();
        Seed.copy(new File(in, "databases"), new File(dir, "databases")); Seed.copy(new File(in, "shared_prefs"), new File(dir, "shared_prefs"));
        same(v, Seed.read(new File(in, "dump.txt")));
    }
    void same(String v, String want) throws Exception {
        ActivityController<MainActivity> k = Harness.open(); MainActivity a = k.get();
        Assert.assertEquals(v, want, Seed.dump(a.prefs.db().w()));
        Assert.assertTrue(a.S.onboarded); Assert.assertEquals(0, a.tab); Assert.assertFalse(a.isEmpty(a.plan));
        Assert.assertEquals(4, a.prefs.db().w().getVersion());
        Assert.assertTrue(Data.BY_ID.containsKey("u_test"));
        for (int t : new int[]{1, 2, 4, 3, 5, 0}) { a.goTab(t); Harness.idle(); Harness.healthy(a); }
        k.pause().stop().destroy(); Harness.fresh();
        Harness.open();
        System.out.println(v + ": " + want.split("\n").length + " rows kept");
    }
    @Test public void from23() throws Exception { old("2.3"); }
    @Test public void from24() throws Exception { old("2.4"); }
    @Test public void from25() throws Exception { old("2.5"); }
    @Test @Config(sdk = 36, qualifiers = "w344dp-h882dp-420dpi") public void from25on16() throws Exception { old("2.5"); }
    @Test @Config(sdk = 26, qualifiers = "w360dp-h740dp-420dpi") public void from25on8() throws Exception { old("2.5"); }
    /** 2.1/2.2: no receipts or waste. 2.0: settings still in SharedPreferences too. */
    void older(boolean v1) throws Exception {
        File in = new File(Harness.DATA, "2.3"), dir = c().getDataDir(); Seed.copy(new File(in, "databases"), new File(dir, "databases")); Seed.copy(new File(in, "shared_prefs"), new File(dir, "shared_prefs"));
        SQLiteDatabase db = SQLiteDatabase.openDatabase(new File(dir, "databases/basil.db").getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        for (String x : new String[]{"history_rid", "waste_ing", "freezer_rid", "fridge_expires", "food_log_ref"}) db.execSQL("DROP INDEX " + x);
        db.execSQL("DROP TABLE receipts"); db.execSQL("DROP TABLE waste");
        String want = Seed.dump(db);
        if (v1) {
            android.database.Cursor q = db.rawQuery("SELECT value FROM meta WHERE key='settings'", null); q.moveToFirst(); String s = q.getString(0); q.close();
            q = db.rawQuery("SELECT key FROM meta", null); while (q.moveToNext()) System.out.println("meta " + q.getString(0)); q.close();
            db.execSQL("DROP TABLE meta"); db.execSQL("DROP TABLE custom_ingredients"); db.execSQL("DROP TABLE ingredient_aliases");
            c().getSharedPreferences("basil", 0).edit().putString("settings", s).putInt("storage", 2).commit();
        }
        db.setVersion(v1 ? 1 : 2); db.close();
        same(v1 ? "2.0" : "2.1", want);
    }
    @Test public void from21() throws Exception { older(false); }
    @Test public void from20() throws Exception { older(true); }
    @Test public void from19() throws Exception {
        JSONObject p = new JSONObject(Seed.read(new File("tests/fixtures/v19-backup.json"))); p = p.has("prefs") ? p.getJSONObject("prefs") : p.getJSONObject("data");
        SharedPreferences.Editor e = c().getSharedPreferences("basil", 0).edit(); int n = 0;
        for (Iterator<String> i = p.keys(); i.hasNext();) { String k = i.next(); Object o = Migration.unwrap(p.getJSONObject(k)); n++;
            if (o instanceof String) e.putString(k, (String) o); else if (o instanceof Boolean) e.putBoolean(k, (Boolean) o); else if (o instanceof Integer) e.putInt(k, (Integer) o); else if (o instanceof Long) e.putLong(k, (Long) o); else if (o instanceof Float) e.putFloat(k, (Float) o);
            else if (o instanceof Set) { Set<String> s = new HashSet<String>(); for (Object x : (Set<?>) o) s.add(String.valueOf(x)); e.putStringSet(k, s); } }
        e.remove("storage"); e.commit();
        MainActivity a = Harness.open().get();
        Assert.assertTrue(a.prefs.foodLog().size() + a.prefs.db().count("food_log") > 0); Assert.assertNotNull(a.plan);
        for (int t : new int[]{1, 2, 4, 3, 5, 0}) { a.goTab(t); Harness.idle(); Harness.healthy(a); }
        System.out.println("1.9: " + n + " keys, food_log " + a.prefs.db().count("food_log") + ", recipes " + a.prefs.db().count("custom_recipes"));
    }
    void clean() throws Exception {
        MainActivity a = Harness.open().get(); Assert.assertFalse(a.S.onboarded); String en = a.tr("Continue");
        for (int i = 0; i < 3; i++) Harness.tap(a, en);
        a.goBack(); Harness.idle(); Assert.assertEquals(2, a.setupStep); Harness.tap(a, en);
        Harness.tap(a, "Lidl"); Harness.tap(a, a.tr("Plan my week"));
        Assert.assertTrue(a.S.onboarded); Assert.assertEquals(0, a.tab); Assert.assertFalse(a.isEmpty(a.plan));
        for (int t : new int[]{1, 2, 4, 3, 5, 0}) { a.goTab(t); Harness.idle(); Harness.healthy(a); }
    }
    @Test @Config(sdk = 26, qualifiers = "w360dp-h740dp-420dpi") public void cleanOn8() throws Exception { clean(); }
    @Test public void cleanOn14() throws Exception { clean(); }
    @Test @Config(sdk = 36, qualifiers = "it-w690dp-h829dp-420dpi") public void cleanOn16Italian() throws Exception { clean(); }
    /** Moving to the Google Play version (another signing key): a file exported by the real 2.5, imported on a clean 3.0. */
    @Test public void moveByBackup() throws Exception {
        for (String sdkIndependent : new String[]{"2.5"}) {
            File in = new File(Harness.DATA, sdkIndependent); Harness.fresh(); MainActivity a = Harness.open().get(); Assert.assertFalse(a.S.onboarded);
            a.confirmRestore(Seed.read(new File(in, "backup.json"))); ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(-1).performClick(); Harness.idle();
            Harness.fresh(); a = Harness.open().get(); Assert.assertTrue(a.S.onboarded);
            String was = rows(Seed.read(new File(in, "backup.dump.txt"))), now = rows(Seed.dump(a.prefs.db().w())); Assert.assertEquals(was, now);
            System.out.println("moved by backup: " + now.split("\n").length + " rows");
            for (int t = 0; t < 6; t++) { a.goTab(t); Harness.idle(); Harness.healthy(a); }
        }
    }
    static String rows(String s) { java.util.List<String> l = new java.util.ArrayList<String>(); for (String x : s.split("\n")) if (!x.trim().isEmpty()) l.add(x.replaceAll("^(freezer|history|food_log)\\|id=\\d+", "$1")); java.util.Collections.sort(l); return String.join("\n", l); }
}
