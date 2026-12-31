package it.banta.basil;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.view.*; import android.widget.*; import java.io.*; import java.lang.reflect.*; import java.util.*;
import org.robolectric.*; import org.robolectric.android.controller.ActivityController; import org.robolectric.shadows.*;
class Harness {
    static final String OUT = System.getProperty("shots"), DATA = "tests/android/data/";
    /** A new process: the app's singletons start empty. */
    static void fresh() throws Exception {
        for (String n : new String[]{"instance"}) { Field f = Db.class.getDeclaredField(n); f.setAccessible(true); Db d = (Db) f.get(null); if (d != null) try { d.close(); } catch (Exception e) { } f.set(null, null); }
        Strings.reset();
    }
    static ActivityController<MainActivity> open() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup(); idle(); healthy(c.get()); return c;
    }
    static void idle() { ShadowLooper.idleMainLooper(); }
    /** The app catches startup errors and shows a report: that counts as a failure here. */
    static void healthy(MainActivity a) {
        for (String n : new String[]{"crash.txt", "crash-handled.txt"}) { File f = new File(a.getFilesDir(), n); if (f.exists()) try { throw new AssertionError(n + ": " + Seed.read(f)); } catch (IOException e) { throw new RuntimeException(e); } }
        if (a.prefs == null || a.content == null) throw new AssertionError("app did not start");
        String s = texts(a.getWindow().getDecorView()); if (s.contains("Exception") || s.contains("java.lang")) throw new AssertionError(s);
    }
    static String texts(View v) { StringBuilder b = new StringBuilder(); walk(v, b); return b.toString(); }
    static void walk(View v, StringBuilder b) { if (v.getVisibility() != View.VISIBLE) return; if (v instanceof TextView) b.append(((TextView) v).getText()).append('\n'); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i), b); }
    /** The clickable view that shows (or is described by) this text. */
    static View find(View v, String s) { return find(v, s, null); }
    static View find(View v, String s, View click) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v.hasOnClickListeners() && !(v instanceof ScrollView)) click = v;
        CharSequence d = v.getContentDescription();
        if ((v instanceof TextView && ((TextView) v).getText().toString().equals(s)) || (d != null && d.toString().equals(s))) return click;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = find(((ViewGroup) v).getChildAt(i), s, click); if (r != null) return r; }
        return null;
    }
    static View top(Activity a) { android.app.Dialog d = ShadowDialog.getLatestDialog(); return d != null && d.isShowing() ? d.getWindow().getDecorView() : a.getWindow().getDecorView(); }
    static void tap(MainActivity a, String s) {
        View v = find(top(a), s); if (v == null) throw new AssertionError("no button \"" + s + "\" in:\n" + texts(top(a))); if (!v.performClick()) throw new AssertionError("not clickable: " + s); idle(); healthy(a);
    }
    static void shot(Activity a, String name) throws Exception {
        idle(); View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); v.draw(c);
        android.app.Dialog d = ShadowDialog.getLatestDialog();
        if (d != null && d.isShowing()) { View w = d.getWindow().getDecorView(); c.drawColor(0x66000000); WindowManager.LayoutParams p = d.getWindow().getAttributes();
            c.translate((v.getWidth() - w.getWidth()) / 2f, (p.gravity & Gravity.BOTTOM) == Gravity.BOTTOM ? v.getHeight() - w.getHeight() : (v.getHeight() - w.getHeight()) / 2f); w.draw(c); }
        new File(OUT).mkdirs(); FileOutputStream o = new FileOutputStream(new File(OUT, name + ".png")); b.compress(Bitmap.CompressFormat.PNG, 100, o); o.close();
    }
    static void close(MainActivity a) { android.app.Dialog d = ShadowDialog.getLatestDialog(); if (d != null && d.isShowing()) { d.dismiss(); idle(); } }
    /** Text cut off or drawn over the edge, and touch targets that are too small. */
    static List<String> layout(MainActivity a, View root) {
        List<String> l = new ArrayList<String>(); check(a, root, l, new Rect(0, 0, a.getWindow().getDecorView().getWidth(), 100000), false); return l;
    }
    static void check(MainActivity a, View v, List<String> l, Rect win, boolean hs) {
        if (v.getVisibility() != View.VISIBLE) return;
        int[] xy = new int[2]; v.getLocationInWindow(xy);
        if (!hs && v.getWidth() > 0 && (xy[0] < 0 || xy[0] + v.getWidth() > win.right)) l.add("off screen: " + name(v));
        if (v instanceof TextView) { TextView t = (TextView) v; android.text.Layout y = t.getLayout();
            if (y != null && t.length() > 0) { if (t.getHeight() > 0 && y.getHeight() > t.getHeight() - t.getPaddingTop() - t.getPaddingBottom() + 3 && !(t instanceof EditText)) l.add("clipped: " + name(v));
                if (y.getLineCount() > 3 && t.length() < y.getLineCount() * 7) l.add("squeezed: " + name(v)); if (t.getWidth() == 0) l.add("zero width: " + name(v)); } }
        if (v.hasOnClickListeners() && v.getHeight() > 0 && (v.getHeight() < a.dp(34) || v.getWidth() < a.dp(34))) l.add("small target " + Math.round(v.getWidth() * 100 / a.dp(100)) + "x" + Math.round(v.getHeight() * 100 / a.dp(100)) + ": " + name(v));
        if (!(v instanceof ViewGroup) && v.getWidth() > a.dp(20) && v.getHeight() > a.dp(300) && !(v instanceof TextView)) l.add("stretched to " + v.getHeight() + "px: " + name(v));
        if (v instanceof HorizontalScrollView) hs = true;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) check(a, ((ViewGroup) v).getChildAt(i), l, win, hs);
    }
    static String name(View v) { String s = v.getContentDescription() != null ? v.getContentDescription().toString() : texts(v).replace('\n', ' ').trim(); return v.getClass().getSimpleName() + " \"" + (s.length() > 60 ? s.substring(0, 60) : s) + "\""; }
}
