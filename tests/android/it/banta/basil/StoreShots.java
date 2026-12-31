package it.banta.basil;
import java.util.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Google Play screenshots with made-up data: sh tests/android/run.sh StoreShots, then build/robo/shots/store-*.png (phone 1080x1920, 7-inch tablet 1200x1920). */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34)
public class StoreShots {
    static final String P = "w360dp-h640dp-port-xxhdpi", T = "w600dp-h960dp-port-xhdpi";
    void go(String p, String lang) throws Exception {
        Harness.fresh(); MainActivity x = Harness.open().get(); Seed.fill(x, x.prefs, x.S, lang); if (lang.equals("it")) x.prefs.saveExtras(new ArrayList<String>(Arrays.asList("Caffè", "Detersivo piatti"))); x.finish(); Harness.fresh(); MainActivity a = Harness.open().get();
        int d = Nutrition.planDay(a.plan, System.currentTimeMillis()); Slot m = Planner.find(a.plan, d, "D"); Slot l = Planner.find(a.plan, d, "L");
        a.nu.logSlots(d, Arrays.asList(l)); Harness.idle(); Harness.fresh(); a.finish(); a = Harness.open().get(); m = Planner.find(a.plan, d, "D");
        // the dinner that suits the day best, without a book or chef credited (no names of other people in the store pictures)
        Recipe best = null; int top = -1; Nutrition.Targets g = Nutrition.targets(a.S);
        for (Recipe r : Data.RECIPES) if (r.meals.contains("D") && !r.ready && r.source == null) { m.rid = r.id; double[] sh = new double[1]; int sc = Nutrition.score(Nutrition.penalty(Nutrition.day(a.plan, d, sh), g, sh[0])); if (sc > top) { top = sc; best = r; } }
        m.rid = best.id; a.prefs.savePlan(a.plan); a.show(true); Harness.idle();
        List<String> bad = Harness.layout(a, Harness.top(a)); for (int t = 0; t < 6; t++) { a.goTab(t); Harness.idle(); bad.addAll(Harness.layout(a, Harness.top(a))); } a.goTab(0); Assert.assertTrue(bad.toString(), bad.isEmpty());
        Harness.shot(a, p + "-1-plan"); a.swapSheet(d, m); Harness.shot(a, p + "-2-swap"); Harness.close(a);
        a.goTab(1); Harness.shot(a, p + "-3-shop"); a.goTab(2); a.openDetail(Data.BY_ID.get(m.rid)); Harness.shot(a, p + "-4-recipe"); a.detail = null;
        a.goTab(4); Harness.shot(a, p + "-5-kitchen"); a.goTab(3); Harness.shot(a, p + "-6-nutrition");
    }
    @Test @Config(qualifiers = P) public void phoneEn() throws Exception { go("store-phone-en", "en"); }
    @Test @Config(qualifiers = "it-" + P) public void phoneIt() throws Exception { go("store-phone-it", "it"); }
    @Test @Config(qualifiers = T) public void tabletEn() throws Exception { go("store-tablet-en", "en"); }
    @Test @Config(qualifiers = "it-" + T) public void tabletIt() throws Exception { go("store-tablet-it", "it"); }
}
