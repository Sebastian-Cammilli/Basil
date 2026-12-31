package it.banta.basil;
import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import android.graphics.*;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34)
public class ScreensTest {
    static final String F = "w344dp-h882dp-420dpi", U = "w690dp-h829dp-420dpi", UL = "w829dp-h690dp-land-420dpi";
    @Before public void b() throws Exception { Harness.fresh(); }
    Set<String> bad = new TreeSet<String>();
    MainActivity seeded(String lang, String theme) throws Exception {
        MainActivity a = Harness.open().get(); Seed.fill(a, a.prefs, a.S, lang); a.S.theme = theme; a.save(); a.finish(); Harness.fresh(); return Harness.open().get();
    }
    void s(MainActivity a, String n) throws Exception { Harness.shot(a, n); for (String x : Harness.layout(a, Harness.top(a))) bad.add(n + " " + x); Harness.close(a); }
    void down(MainActivity a, int y) { Harness.idle(); a.scroll.scrollTo(0, y); if (a.scrollR != null) a.scrollR.scrollTo(0, y); }
    void downR(MainActivity a) { Harness.idle(); (a.scrollR != null ? a.scrollR : a.scroll).scrollTo(0, 100000); }
    void all(String p, String lang, String theme) throws Exception {
        String only = System.getProperty("only", ""); Assume.assumeTrue(only.isEmpty() || Arrays.asList(only.split(",")).contains(p));
        MainActivity a = seeded(lang, theme); s(a, p + "-plan");
        Slot main = null; int d = Nutrition.planDay(a.plan, System.currentTimeMillis()); for (Slot x : a.plan.days.get(d)) if (x.meal.equals("D")) main = x;
        a.planDay = 1; a.show(false); s(a, p + "-plan-tue"); a.planDay = -1; a.show(false);
        a.swapSheet(d, main); s(a, p + "-swap"); a.slotMenu(d, main); s(a, p + "-slotmenu"); a.cookSheet(d, main, Data.BY_ID.get(main.rid)); s(a, p + "-cook"); a.extraSheet(d, main, Data.BY_ID.get(main.rid)); s(a, p + "-extra"); a.servingsSheet(d, main); s(a, p + "-servings"); a.weekMenu(); s(a, p + "-weekmenu");
        a.goTab(1); s(a, p + "-shop"); a.openFolds.addAll(Arrays.asList("shops", "covered")); a.show(false); down(a, 100000); s(a, p + "-shop-end");
        a.goTab(2); s(a, p + "-recipes"); a.openFolds.add("nutri"); a.openDetail(Data.BY_ID.get(main.rid)); s(a, p + "-recipe"); downR(a); s(a, p + "-recipe-end");
        a.recipeMenu(Data.BY_ID.get(main.rid)); s(a, p + "-recipemenu"); a.cookRid = main.rid; a.show(false); s(a, p + "-cookmode"); a.cookRid = null;
        a.detail = null; a.draft = new MainActivity.Draft(); a.show(false); s(a, p + "-editor"); a.draft = null;
        a.goTab(4); s(a, p + "-kitchen"); FridgeItem fi = a.prefs.fridge().get("carrot"); a.ex.editFood(fi, Data.ING.get("carrot")); s(a, p + "-food"); a.ex.kitchenAudit(null); s(a, p + "-audit");
        a.openFolds.addAll(Arrays.asList("waste", "history", "prices")); a.show(false); down(a, 100000); s(a, p + "-kitchen-end");
        a.goTab(3); s(a, p + "-nutrition"); a.openFolds.addAll(Arrays.asList("nutrients", "balance", "watch")); a.show(false); down(a, 2000); s(a, p + "-nutrition-open");
        a.goTab(5); s(a, p + "-settings"); for (String t : SettingsScreen.TOPICS) { a.setTopic = t; a.openFolds.add("aisles"); a.show(false); s(a, p + "-set-" + t); }
        for (String x : bad) System.out.println("LAYOUT " + x);
        Assert.assertTrue(bad.toString(), bad.isEmpty());
    }
    @Test @Config(qualifiers = F) public void folded() throws Exception { all("f", "en", "light"); }
    @Test @Config(qualifiers = U) public void unfolded() throws Exception { all("u", "en", "light"); }
    @Test @Config(qualifiers = "it-" + F) public void foldedItalian() throws Exception { all("fi", "it", "light"); }
    @Test @Config(qualifiers = "it-" + U + "") public void unfoldedItalianDark() throws Exception { all("uid", "it", "dark"); }
    @Test @Config(qualifiers = UL, fontScale = 1.3f) public void landscapeBigText() throws Exception { all("ulb", "en", "light"); }
    @Test @Config(qualifiers = F, fontScale = 1.3f) public void foldedBigText() throws Exception { all("fb", "it", "dark"); }
    /** Pages with hardly anything on them, on a phone, the unfolded Fold and a small tablet. */
    void shortPages() throws Exception {
        String only = System.getProperty("only", ""); Assume.assumeTrue(only.isEmpty() || Arrays.asList(only.split(",")).contains("short"));
        MainActivity a = seeded("en", "light");
        List<String> bad = new ArrayList<String>();
        for (List<Slot> day : a.plan.days) for (Slot s : day) s.skip = !(day == a.plan.days.get(6) && s.meal.equals("L"));
        a.prefs.savePlan(a.plan); a.prefs.saveFridge(new LinkedHashMap<String, FridgeItem>()); a.prefs.saveFreezer(new ArrayList<FrozenPortion>()); a.prefs.saveExtras(new ArrayList<String>());
        for (int t : new int[]{0, 1, 2, 4, 3, 5}) { a.goTab(t); Harness.idle(); Harness.healthy(a); for (String x : Harness.layout(a, Harness.top(a))) bad.add(t + " " + x); }
        Assert.assertTrue(bad.toString(), bad.isEmpty());
    }
    @Test @Config(qualifiers = F) public void shortPagesPhone() throws Exception { shortPages(); }
    @Test @Config(qualifiers = "w690dp-h829dp-420dpi") public void shortPagesUnfolded() throws Exception { shortPages(); }
    @Test @Config(qualifiers = "w600dp-h960dp-xhdpi") public void shortPagesTablet() throws Exception { shortPages(); }
}
