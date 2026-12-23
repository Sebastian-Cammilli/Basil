package it.banta.basil;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Loads strings.xml into Tr and applies the app language (per-app locale on Android 13+). */
final class Strings {
    private Strings() { }

    private static String loadedFor;

    /** lang: "auto" (system / per-app setting), "en" or "it". */
    static synchronized void init(Context c, String lang) {
        Locale target = target(c, lang);
        String key = target.toLanguageTag();
        if (key.equals(loadedFor)) return;
        Resources en = localized(c, Locale.ENGLISH), cur = localized(c, target);
        Map<String, String> map = new HashMap<String, String>();
        Map<String, String[]> pl = new HashMap<String, String[]>();
        try {
            // static table generated at build time (no reflection); "@name" keys reach a string by its resource name
            for (int i = 0; i < StringIds.IDS.length; i++) {
                int id = StringIds.IDS[i];
                String v = cur.getString(id);
                map.put(en.getString(id), v);
                map.put("@" + StringIds.NAMES[i], v);
            }
            for (int i = 0; i < StringIds.PLURAL_IDS.length; i++) {
                int id = StringIds.PLURAL_IDS[i];
                pl.put(StringIds.PLURAL_NAMES[i], new String[]{cur.getQuantityString(id, 1), cur.getQuantityString(id, 2)});
            }
        } catch (Exception ignored) { }
        Tr.m = map;
        Tr.plurals = pl;
        loadedFor = key;
    }

    static void reset() { loadedFor = null; }

    static Resources localized(Context c, Locale l) {
        Configuration cfg = new Configuration(c.getResources().getConfiguration());
        cfg.setLocale(l);
        return c.createConfigurationContext(cfg).getResources();
    }

    /** The language the UI should use right now. */
    static Locale target(Context c, String lang) {
        if ("it".equals(lang)) return Locale.ITALIAN;
        if ("en".equals(lang)) return Locale.ENGLISH;
        Locale sys = Build.VERSION.SDK_INT >= 24 ? c.getResources().getConfiguration().getLocales().get(0) : c.getResources().getConfiguration().locale;
        return "it".equals(sys.getLanguage()) ? Locale.ITALIAN : Locale.ENGLISH;
    }

    /** Android 13+: Basil's language lives in the system per-app setting. Push our setting there. */
    static void applyAppLocale(Context c, String lang) {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            LocaleManager lm = c.getSystemService(LocaleManager.class);
            LocaleList want = "auto".equals(lang) ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(lang);
            if (!lm.getApplicationLocales().equals(want)) lm.setApplicationLocales(want);
        } catch (Exception ignored) { }
    }

    /** Android 13+: if the user picked a language for Basil in system settings, reflect it in our setting. */
    static String systemAppLanguage(Context c) {
        if (Build.VERSION.SDK_INT < 33) return null;
        try {
            LocaleList l = c.getSystemService(LocaleManager.class).getApplicationLocales();
            if (l.isEmpty()) return null; // nothing chosen in system settings: keep the in-app choice
            String lang = l.get(0).getLanguage();
            return lang.equals("it") || lang.equals("en") ? lang : "auto";
        } catch (Exception e) { return null; }
    }

    /** Older Android: wrap the base context so resources follow the in-app language. */
    static Context wrap(Context base, String lang) {
        if (Build.VERSION.SDK_INT >= 33 || "auto".equals(lang)) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocale("it".equals(lang) ? Locale.ITALIAN : Locale.ENGLISH);
        return base.createConfigurationContext(cfg);
    }
}
