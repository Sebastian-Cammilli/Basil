package it.banta.basil;

import java.util.HashMap;
import java.util.Map;

/**
 * UI text lookup. The strings themselves live in res/values/strings.xml (and values-it); Strings.init() loads the
 * English text → current-language text table from resources. Without Android (unit tests) every
 * key returns itself, which is the English text.
 */
final class Tr {
    private Tr() { }

    static volatile Map<String, String> m = new HashMap<String, String>();
    /** Plural forms by resource name: {"one" form, "other" form} in the current language. */
    static volatile Map<String, String[]> plurals = new HashMap<String, String[]>();
    static volatile boolean italianPlurals;

    static String t(String en) {
        String s = m.get(en);
        return s != null ? s : en;
    }

    /** Plural resource (e.g. "meals_swapped") already formatted with n. */
    static String pl(String name, int n, String fallbackOne, String fallbackOther) {
        String[] f = plurals.get(name);
        String pat = f == null ? (n == 1 ? fallbackOne : fallbackOther) : (n == 1 ? f[0] : f[1]);
        return pat.contains("%d") ? String.format(java.util.Locale.ROOT, pat, n) : pat;
    }

    static void init(android.content.Context c, String lang) { Strings.init(c, lang); }
}
