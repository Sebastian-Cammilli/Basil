package it.banta.basil;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure helpers for ingredients Basil doesn't ship: the user's own ingredients (ids start with "c_"), the user's aliases
 * (a phrase → an ingredient), and Italian/English kitchen phrasing that the line parser should understand
 * ("un barattolo di ceci", "uno spicchio d'aglio", "una noce di burro", "q.b.").
 */
final class Aliases {
    private Aliases() { }

    /** User aliases: normalised phrase → {ingredient id, grams per piece (0 = unknown)}. Set at start-up from the database. */
    static final Map<String, String[]> USER = new LinkedHashMap<String, String[]>();

    static final String PREFIX = "c_";

    static boolean custom(String id) { return id != null && id.startsWith(PREFIX); }

    /* ---------------- own ingredients ---------------- */

    static JSONObject toJson(Ing g) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", g.id); o.put("name", g.name); o.put("nameIt", g.nameIt == null ? g.name : g.nameIt);
        o.put("cat", g.cat); o.put("unit", g.unit); o.put("flags", g.flags == null ? "" : g.flags);
        o.put("pack", g.pack); o.put("price", g.price); o.put("kcal", g.kcal); o.put("prot", g.prot);
        o.put("carb", g.carb); o.put("fat", g.fat); o.put("fibre", g.fibre); o.put("sugar", g.sugar); o.put("salt", g.salt); o.put("fv", g.fv);
        return o;
    }

    static Ing fromJson(String json) {
        try {
            JSONObject o = new JSONObject(json);
            Ing g = new Ing();
            g.id = o.getString("id"); g.name = o.getString("name"); g.nameIt = o.optString("nameIt", g.name);
            g.cat = o.optString("cat", "Other"); g.unit = o.optString("unit", "g"); g.flags = o.optString("flags", "");
            g.pack = o.optDouble("pack", g.unit.equals("pc") ? 1 : 500); g.price = o.optDouble("price", 0);
            g.kcal = o.optDouble("kcal", 0); g.prot = o.optDouble("prot", 0); g.carb = o.optDouble("carb", 0); g.fat = o.optDouble("fat", 0);
            g.fibre = o.optDouble("fibre", 0); g.sugar = o.optDouble("sugar", 0); g.salt = o.optDouble("salt", 0); g.fv = o.optDouble("fv", 0);
            if (!custom(g.id) || g.name.trim().isEmpty() || !(g.unit.equals("g") || g.unit.equals("ml") || g.unit.equals("pc")) || g.pack <= 0) return null;
            return g;
        } catch (Exception e) { return null; }
    }

    /** A new id for a user ingredient called name, not clashing with existing ones. */
    static String newId(String name, Map<String, Ing> existing) {
        String base = PREFIX + Importer.norm(name).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.length() > 30) base = base.substring(0, 30);
        if (base.equals(PREFIX)) base = PREFIX + "item";
        String id = base;
        for (int i = 2; existing.containsKey(id); i++) id = base + "_" + i;
        return id;
    }

    /** Puts the user's ingredients into the catalogue (built-ins are never replaced). Returns how many were added. */
    static int register(List<String> jsons) {
        int n = 0;
        for (String j : jsons) {
            Ing g = fromJson(j);
            if (g == null || (Data.ING.containsKey(g.id) && !custom(Data.ING.get(g.id).id))) continue;
            Data.ING.put(g.id, g);
            n++;
        }
        return n;
    }

    /** Normalised phrase used as an alias key: lower case, no accents, no amounts or units at the front. */
    static String key(String phrase) {
        String n = prepare(Importer.norm(phrase)).trim();
        n = n.replaceAll("^[\\d.,/\\s]+", "").replaceAll("^(g|kg|ml|l|tin|pc)\\b\\s*", "").replaceAll("^(di|d'|of)\\s*", "");
        return n.replaceAll("\\s+", " ").trim();
    }

    /* ---------------- kitchen phrasing ---------------- */

    private static final String[][] WORDS = {
            {"mezzo", "0.5"}, {"mezza", "0.5"}, {"half a", "0.5"}, {"half", "0.5"},
            {"uno", "1"}, {"una", "1"}, {"un'", "1 "}, {"un", "1"}, {"an", "1"}, {"a", "1"}, {"one", "1"},
            {"due", "2"}, {"two", "2"}, {"tre", "3"}, {"three", "3"}, {"quattro", "4"}, {"four", "4"},
            {"cinque", "5"}, {"five", "5"}, {"sei", "6"}, {"six", "6"}};

    /** Containers that mean "one pack of the ingredient" (the catalogue pack size). */
    private static final String CONTAINERS = "barattoli|barattolo|vasetti|vasetto|confezioni|confezione|buste|busta|bustine|bustina|pacchi|pacco|pacchetti|pacchetto|jars|jar|packets|packet|packs|pack|bottiglia|bottle|brick|tetrapak";
    /** Things counted as pieces. */
    private static final String PIECES = "foglie|foglia|leaves|leaf|rametti|rametto|sprigs|sprig|fette|fetta|slices|slice|filetti|filetto|fillets|fillet";
    /** Fixed amounts in grams or ml. */
    private static final String[][] AMOUNTS = {
            {"noce", "10 g"}, {"noci", "10 g"}, {"knob", "10 g"}, {"manciata", "30 g"}, {"manciate", "30 g"}, {"handful", "30 g"}, {"handfuls", "30 g"},
            {"bicchiere", "200 ml"}, {"bicchieri", "200 ml"}, {"glass", "200 ml"}, {"tazzina", "50 ml"}, {"filo", "5 ml"}, {"drizzle", "5 ml"},
            {"goccio", "5 ml"}, {"spruzzo", "5 ml"}, {"splash", "15 ml"}};

    private static final Pattern QB = Pattern.compile("\\b(q\\.?\\s?b\\.?|quanto basta|to taste|as needed|a piacere)\\b");

    /**
     * Rewrites kitchen phrasing into what the line parser reads: words → numbers, containers → "tin", pieces → "pc",
     * fixed amounts → grams/ml, and "q.b." dropped (amount then counts as a guess). Input is already normalised.
     */
    static String prepare(String n) {
        String s = " " + n.replace('’', '\'') + " ";
        s = QB.matcher(s).replaceAll(" ");
        // leading word number ("un barattolo", "mezza cipolla", "due spicchi")
        for (String[] w : WORDS) {
            String t = s.trim();
            String head = w[0];
            if (t.startsWith(head + " ") || (head.endsWith("'") && t.startsWith(head))) {
                s = " " + w[1] + (head.endsWith("'") ? "" : " ") + t.substring(head.length()).trim() + " ";
                break;
            }
        }
        Matcher m = Pattern.compile("^\\s*(\\d+(?:[.,]\\d+)?)\\s+(" + CONTAINERS + ")\\b\\s*(?:di|d'|of)?\\s*").matcher(s);
        if (m.find()) s = " " + m.group(1) + " tin " + s.substring(m.end()) + " ";
        m = Pattern.compile("^\\s*(\\d+(?:[.,]\\d+)?)\\s+(" + PIECES + ")\\b\\s*(?:di|d'|of)?\\s*").matcher(s);
        if (m.find()) s = " " + m.group(1) + " " + s.substring(m.end()) + " ";
        for (String[] a : AMOUNTS) {
            m = Pattern.compile("^\\s*(\\d+(?:[.,]\\d+)?)\\s+" + a[0] + "\\b\\s*(?:di|d'|of)?\\s*").matcher(s);
            if (m.find()) {
                String[] q = a[1].split(" ");
                double v = Importer.number(m.group(1)) * Double.parseDouble(q[0]);
                s = " " + (v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v)) + " " + q[1] + " " + s.substring(m.end()) + " ";
                break;
            }
        }
        return s.replaceAll("\\s+", " ").trim();
    }

    /** The best user alias contained in a normalised line, or null. Longest phrase wins. */
    static String[] userMatch(String n) {
        String[] best = null; int len = 0;
        for (Map.Entry<String, String[]> e : USER.entrySet()) {
            String k = e.getKey();
            if (k.length() > len && (" " + n + " ").contains(" " + k + " ") && Data.ING.containsKey(e.getValue()[0])) { best = e.getValue(); len = k.length(); }
        }
        return best;
    }

    /** Ingredient ids of a raw custom-recipe JSON that the catalogue doesn't know (so they'd be dropped on load). */
    static List<String> unknownIn(String recipeJson) {
        List<String> out = new ArrayList<String>();
        try {
            org.json.JSONArray it = new JSONObject(recipeJson).getJSONArray("items");
            for (int i = 0; i < it.length(); i++) { String id = it.getJSONArray(i).getString(0); if (!Data.ING.containsKey(id)) out.add(id); }
        } catch (Exception ignored) { }
        return out;
    }

    static Map<String, String> CATEGORY_IT = new HashMap<String, String>();

    static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
