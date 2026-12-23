package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads schema.org Recipe data (JSON-LD) from a web page and maps ingredients to Basil's catalogue. */
final class Importer {

    static class Parsed {
        String name, url, host;
        int servings = 2, minutes = 30;
        final List<String> ingredients = new ArrayList<String>();
        final List<String> steps = new ArrayList<String>();
    }

    static class Match {
        String line;      // original text
        String id;        // catalogue id or null
        double qty;       // in the catalogue unit
        boolean guessed;  // amount was guessed
    }

    /* ---------------- page → recipe ---------------- */

    private static final Pattern LD = Pattern.compile(
            "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** schema.org JSON-LD first, then microdata, then a plain-HTML reading of "Ingredients"/"Method" sections. */
    /**
     * A pasted recipe: a page's source, just its JSON-LD (from the "Copy for Basil" Shortcut on iPhone), or plain text
     * (title line, ingredient lines, then steps). Null if nothing usable.
     */
    static Parsed parseText(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String t = text.trim();
        if (t.indexOf("<script") >= 0 || t.indexOf("<html") >= 0 || t.indexOf("<body") >= 0) return parse(t, null);
        if ((t.startsWith("{") || t.startsWith("[")) && t.indexOf("Recipe") >= 0) return parse("<script type=\"application/ld+json\">" + t + "</script>", null);
        Parsed p = new Parsed();
        List<String> lines = new ArrayList<String>();
        for (String l : t.split("\n+")) { String x = l.replaceFirst("^[-•*\\s]+", "").trim(); if (!x.isEmpty()) lines.add(x); }
        if (lines.isEmpty()) return null;
        p.name = lines.remove(0);
        boolean inSteps = false;
        for (String l : lines) {
            String n = norm(l);
            if (n.matches("^(ingredienti|ingredients)\\b.*")) { inSteps = false; continue; }
            if (n.matches("^(procedimento|preparazione|method|instructions|directions|steps)\\b.*")) { inSteps = true; continue; }
            if (!inSteps && l.length() < 70 && (l.matches("^[\\d½¼¾].*") || match(l).id != null)) p.ingredients.add(l);
            else { inSteps = true; p.steps.add(l.replaceFirst("^\\d+[.)]\\s*", "")); }
        }
        return p.ingredients.isEmpty() && p.steps.isEmpty() ? null : p;
    }

    static Parsed parse(String html, String url) {
        if (html == null) return null;
        Matcher m = LD.matcher(html);
        while (m.find()) {
            String json = m.group(1).trim();
            try {
                Object root = json.startsWith("[") ? new JSONArray(json) : new JSONObject(json);
                JSONObject r = findRecipe(root);
                if (r != null) { Parsed p = fromJson(r, url); if (!p.ingredients.isEmpty()) return p; }
            } catch (Exception ignored) { }
        }
        String body = stripFiller(html);
        Parsed p = microdata(body, url);
        if (usable(p)) return p;
        p = sections(body, url);
        return usable(p) ? p : null;
    }

    static boolean usable(Parsed p) { return p != null && p.ingredients.size() >= 2 && !p.steps.isEmpty(); }

    /** Drop scripts, styles, navigation, comments, footers, comment sections and share widgets. */
    static String stripFiller(String html) {
        String s = html.replaceAll("(?is)<!--.*?-->", " ");
        for (String tag : new String[]{"script", "style", "noscript", "nav", "footer", "aside", "form", "svg", "iframe", "header"})
            s = s.replaceAll("(?is)<" + tag + "\\b.*?</" + tag + ">", " ");
        return s;
    }

    private static final Pattern ITEMPROP = Pattern.compile(
            "<(\\w+)[^>]*\\bitemprop\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ITEMPROP_ATTR = Pattern.compile(
            "<\\w+[^>]*\\bitemprop\\s*=\\s*[\"']([^\"']+)[\"'][^>]*\\bcontent\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern LI = Pattern.compile("<li[^>]*>(.*?)</li>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern PARA = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** schema.org microdata (itemprop="recipeIngredient" etc.). */
    static Parsed microdata(String html, String url) {
        if (!html.toLowerCase(Locale.ROOT).contains("schema.org/recipe")) return null;
        Parsed p = new Parsed();
        p.url = url; p.host = host(url); p.name = "";
        Matcher m = ITEMPROP.matcher(html);
        while (m.find()) {
            String prop = m.group(2).toLowerCase(Locale.ROOT), inner = m.group(3);
            if (prop.contains("recipeingredient") || prop.equals("ingredients")) { String c = clean(inner); if (!c.isEmpty()) p.ingredients.add(c); }
            else if (prop.contains("recipeinstructions")) splitSteps(inner, p.steps);
            else if (prop.equals("name") && p.name.isEmpty()) p.name = clean(inner);
            else if (prop.equals("recipeyield")) { int y = firstInt(clean(inner)); if (y > 0) p.servings = Math.max(1, Math.min(12, y)); }
        }
        Matcher a = ITEMPROP_ATTR.matcher(html);
        while (a.find()) {
            String prop = a.group(1).toLowerCase(Locale.ROOT), v = a.group(2);
            if (prop.equals("totaltime")) { int t = minutes(v); if (t > 0) p.minutes = Math.min(600, t); }
            else if (prop.equals("recipeyield")) { int y = firstInt(v); if (y > 0) p.servings = Math.max(1, Math.min(12, y)); }
            else if (prop.equals("name") && p.name.isEmpty()) p.name = clean(v);
        }
        if (p.name.isEmpty()) p.name = title(html);
        return p;
    }

    static void splitSteps(String inner, List<String> out) {
        Matcher li = LI.matcher(inner);
        boolean any = false;
        while (li.find()) { String c = clean(li.group(1)); if (c.length() > 2) { out.add(c); any = true; } }
        if (any) return;
        Matcher pm = PARA.matcher(inner);
        while (pm.find()) { String c = clean(pm.group(1)); if (c.length() > 2) { out.add(c); any = true; } }
        if (any) return;
        collectSteps(clean(inner.replaceAll("(?i)<br\\s*/?>", "\n")), out);
    }

    private static final Pattern HEADING = Pattern.compile("<(h[1-6]|strong|b)[^>]*>(.*?)</\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ING_HEAD = Pattern.compile("^(ingredients?|ingredienti|ingredienti per .*|what you need|you will need)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern STEP_HEAD = Pattern.compile("^(method|instructions|directions|preparation|steps|preparazione|procedimento|come preparare.*|how to make.*)\\b.*", Pattern.CASE_INSENSITIVE);

    /** Plain HTML: the list after an "Ingredients" heading and the list/paragraphs after a "Method" heading. */
    static Parsed sections(String html, String url) {
        Parsed p = new Parsed();
        p.url = url; p.host = host(url); p.name = title(html);
        Matcher h = HEADING.matcher(html);
        int ingAt = -1, stepAt = -1;
        while (h.find()) {
            String t = clean(h.group(2));
            if (t.length() > 60) continue;
            if (ingAt < 0 && ING_HEAD.matcher(t).matches()) ingAt = h.end();
            else if (stepAt < 0 && STEP_HEAD.matcher(t).matches()) stepAt = h.end();
        }
        if (ingAt < 0 || stepAt < 0) return null;
        String ingPart = html.substring(ingAt, stepAt > ingAt ? stepAt : Math.min(html.length(), ingAt + 20000));
        Matcher li = LI.matcher(ingPart);
        while (li.find()) { String c = clean(li.group(1)); if (!c.isEmpty() && c.length() < 160) p.ingredients.add(c); }
        int end = Math.min(html.length(), stepAt + 30000);
        Matcher next = Pattern.compile("<h[1-3][^>]*>", Pattern.CASE_INSENSITIVE).matcher(html);
        if (next.find(stepAt)) end = Math.min(end, next.start());
        splitSteps(html.substring(stepAt, end), p.steps);
        return p;
    }

    static String title(String html) {
        Matcher og = Pattern.compile("<meta[^>]*property\\s*=\\s*[\"']og:title[\"'][^>]*content\\s*=\\s*[\"']([^\"']+)", Pattern.CASE_INSENSITIVE).matcher(html);
        if (og.find()) return clean(og.group(1));
        Matcher h1 = Pattern.compile("<h1[^>]*>(.*?)</h1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        if (h1.find()) return clean(h1.group(1));
        Matcher t = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return t.find() ? clean(t.group(1)) : "Imported recipe";
    }

    private static boolean isRecipe(JSONObject o) {
        Object t = o.opt("@type");
        if (t instanceof String) return ((String) t).equalsIgnoreCase("Recipe");
        if (t instanceof JSONArray) {
            JSONArray a = (JSONArray) t;
            for (int i = 0; i < a.length(); i++) if ("Recipe".equalsIgnoreCase(a.optString(i))) return true;
        }
        return false;
    }

    private static JSONObject findRecipe(Object node) {
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            if (isRecipe(o)) return o;
            for (String k : new String[]{"@graph", "mainEntity", "itemListElement"}) {
                Object c = o.opt(k);
                if (c != null) { JSONObject r = findRecipe(c); if (r != null) return r; }
            }
        } else if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) { JSONObject r = findRecipe(a.opt(i)); if (r != null) return r; }
        }
        return null;
    }

    private static Parsed fromJson(JSONObject r, String url) {
        Parsed p = new Parsed();
        p.url = url;
        p.host = host(url);
        p.name = clean(r.optString("name", "Imported recipe"));
        JSONArray ing = r.optJSONArray("recipeIngredient");
        if (ing == null) ing = r.optJSONArray("ingredients");
        if (ing != null) for (int i = 0; i < ing.length(); i++) {
            String s = clean(ing.optString(i));
            if (!s.isEmpty()) p.ingredients.add(s);
        }
        collectSteps(r.opt("recipeInstructions"), p.steps);
        int y = firstInt(r.opt("recipeYield"));
        if (y > 0) p.servings = Math.max(1, Math.min(12, y));
        int t = minutes(r.optString("totalTime", ""));
        if (t <= 0) t = minutes(r.optString("cookTime", "")) + minutes(r.optString("prepTime", ""));
        if (t > 0) p.minutes = Math.min(600, t);
        return p;
    }

    static void collectSteps(Object o, List<String> out) {
        if (o == null) return;
        if (o instanceof String) {
            for (String line : ((String) o).split("\\n|(?<=\\.)\\s{2,}")) { String c = clean(line); if (c.length() > 2) out.add(c); }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) collectSteps(a.opt(i), out);
        } else if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            if (j.has("itemListElement")) collectSteps(j.opt("itemListElement"), out);
            else {
                String t = j.optString("text", j.optString("name", ""));
                String c = clean(t);
                if (c.length() > 2) out.add(c);
            }
        }
    }

    static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("|", "/");
        return s.replaceAll("\\s+", " ").trim();
    }

    static String host(String url) {
        try {
            String h = url.replaceFirst("^https?://", "");
            int i = h.indexOf('/');
            if (i > 0) h = h.substring(0, i);
            return h.replaceFirst("^www\\.", "");
        } catch (Exception e) { return url; }
    }

    static int firstInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof JSONArray) { JSONArray a = (JSONArray) o; return a.length() > 0 ? firstInt(a.opt(0)) : 0; }
        Matcher m = Pattern.compile("(\\d+)").matcher(String.valueOf(o));
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** ISO 8601 duration like PT1H30M → 90. */
    static int minutes(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        Matcher m = Pattern.compile("(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?", Pattern.CASE_INSENSITIVE).matcher(iso.replace("P", ""));
        if (!m.find()) return 0;
        int d = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        int h = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int min = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return d * 1440 + h * 60 + min;
    }

    /* ---------------- ingredient line → catalogue item ---------------- */

    private static final Map<String, String> SYN = new HashMap<String, String>();
    private static final Map<String, Double> PIECE = new HashMap<String, Double>();
    static {
        String[][] syn = {
                {"olio extravergine", "olive_oil"}, {"olio evo", "olive_oil"}, {"olio d'oliva", "olive_oil"}, {"olive oil", "olive_oil"}, {"olio", "olive_oil"},
                {"parmigiano", "parmesan"}, {"grana", "parmesan"}, {"parmesan", "parmesan"}, {"pecorino", "pecorino"},
                {"pomodori pelati", "chopped_tom"}, {"pelati", "chopped_tom"}, {"polpa di pomodoro", "chopped_tom"}, {"tinned tomatoes", "chopped_tom"},
                {"canned tomatoes", "chopped_tom"}, {"chopped tomatoes", "chopped_tom"}, {"passata", "passata"}, {"salsa di pomodoro", "passata"},
                {"concentrato di pomodoro", "passata"}, {"tomato paste", "passata"}, {"pomodorini", "cherry_tomato"}, {"cherry tomatoes", "cherry_tomato"},
                {"pomodori", "tomato"}, {"pomodoro", "tomato"}, {"tomatoes", "tomato"}, {"tomato", "tomato"},
                {"aglio", "garlic"}, {"garlic", "garlic"}, {"cipolla rossa", "red_onion"}, {"red onion", "red_onion"}, {"cipolla", "onion"}, {"cipolle", "onion"},
                {"scalogno", "onion"}, {"shallot", "onion"}, {"onion", "onion"}, {"uova", "egg"}, {"uovo", "egg"}, {"tuorl", "egg"}, {"egg", "egg"},
                {"farina", "flour"}, {"flour", "flour"}, {"latte", "milk"}, {"milk", "milk"}, {"burro", "butter"}, {"butter", "butter"},
                {"zucchero", "sugar"}, {"sugar", "sugar"}, {"sale", "salt"}, {"salt", "salt"}, {"pepe nero", "pepper"}, {"pepe", "pepper"}, {"black pepper", "pepper"},
                {"peperoncino", "chilli_flakes"}, {"chilli", "chilli_flakes"}, {"chili", "chilli_flakes"}, {"red pepper flakes", "chilli_flakes"},
                {"basilico", "basil"}, {"basil", "basil"}, {"prezzemolo", "parsley"}, {"parsley", "parsley"}, {"rosmarino", "rosemary"}, {"rosemary", "rosemary"},
                {"coriandolo", "coriander"}, {"cilantro", "coriander"}, {"coriander", "coriander"}, {"menta", "mint"}, {"mint", "mint"},
                {"zenzero", "ginger"}, {"ginger", "ginger"}, {"limone", "lemon"}, {"lemon", "lemon"}, {"lime", "lime"}, {"arancia", "orange"}, {"orange", "orange"},
                {"carote", "carrot"}, {"carota", "carrot"}, {"carrot", "carrot"}, {"sedano", "celery"}, {"celery", "celery"},
                {"patate dolci", "sweet_potato"}, {"sweet potato", "sweet_potato"}, {"patate", "potato"}, {"patata", "potato"}, {"potato", "potato"},
                {"zucchine", "zucchini"}, {"zucchina", "zucchini"}, {"courgette", "zucchini"}, {"zucchini", "zucchini"},
                {"melanzane", "aubergine"}, {"melanzana", "aubergine"}, {"aubergine", "aubergine"}, {"eggplant", "aubergine"},
                {"peperoni", "pepper_red"}, {"peperone", "pepper_red"}, {"bell pepper", "pepper_red"}, {"red pepper", "pepper_red"},
                {"spinaci", "spinach"}, {"spinach", "spinach"}, {"rucola", "rocket"}, {"rocket", "rocket"}, {"arugula", "rocket"},
                {"funghi", "mushroom"}, {"champignon", "mushroom"}, {"mushroom", "mushroom"}, {"zucca", "pumpkin"}, {"pumpkin", "pumpkin"}, {"squash", "pumpkin"},
                {"cavolo nero", "kale"}, {"kale", "kale"}, {"cavolfiore", "cauliflower"}, {"cauliflower", "cauliflower"}, {"broccoli", "broccoli"},
                {"porri", "leek"}, {"porro", "leek"}, {"leek", "leek"}, {"finocchi", "fennel"}, {"finocchio", "fennel"}, {"fennel", "fennel"},
                {"fagiolini", "green_beans"}, {"green beans", "green_beans"}, {"piselli", "peas_frozen"}, {"peas", "peas_frozen"},
                {"ceci", "chickpeas"}, {"chickpea", "chickpeas"}, {"cannellini", "cannellini"}, {"fagioli bianchi", "cannellini"}, {"white beans", "cannellini"},
                {"borlotti", "borlotti"}, {"fagioli neri", "black_beans"}, {"black beans", "black_beans"}, {"lenticchie rosse", "red_lentils"},
                {"red lentils", "red_lentils"}, {"lenticchie", "lentils_tin"}, {"lentils", "lentils_tin"},
                {"spaghetti", "spaghetti"}, {"linguine", "spaghetti"}, {"bucatini", "spaghetti"}, {"penne", "penne"}, {"rigatoni", "penne"},
                {"fusilli", "penne"}, {"pasta corta", "penne"}, {"pasta", "penne"}, {"tagliatelle", "tagliatelle"}, {"pappardelle", "tagliatelle"},
                {"fettuccine", "tagliatelle"}, {"orecchiette", "orecchiette"}, {"lasagne", "lasagne_sheets"}, {"gnocchi", "gnocchi"},
                {"riso basmati", "basmati"}, {"basmati", "basmati"}, {"riso", "rice"}, {"rice", "rice"}, {"cous cous", "couscous"}, {"couscous", "couscous"},
                {"farro", "farro"}, {"orzo perlato", "orzo"}, {"barley", "orzo"}, {"polenta", "polenta"}, {"quinoa", "quinoa"}, {"avena", "oats"}, {"oats", "oats"},
                {"pangrattato", "breadcrumbs"}, {"breadcrumbs", "breadcrumbs"}, {"pane", "bread"}, {"bread", "bread"},
                {"mozzarella", "mozzarella"}, {"ricotta", "ricotta"}, {"feta", "feta"}, {"gorgonzola", "gorgonzola"}, {"scamorza", "scamorza"},
                {"halloumi", "halloumi"}, {"yogurt", "yogurt"}, {"yoghurt", "yogurt"}, {"panna", "cream"}, {"cream", "cream"},
                {"petto di pollo", "chicken_breast"}, {"chicken breast", "chicken_breast"}, {"cosce di pollo", "chicken_thigh"}, {"sovracosce", "chicken_thigh"},
                {"chicken thigh", "chicken_thigh"}, {"pollo", "chicken_breast"}, {"chicken", "chicken_thigh"}, {"macinato", "beef_mince"},
                {"carne trita", "beef_mince"}, {"mince", "beef_mince"}, {"ground beef", "beef_mince"}, {"manzo", "beef_stew"}, {"beef", "beef_stew"},
                {"salsiccia", "sausage"}, {"sausage", "sausage"}, {"guanciale", "guanciale"}, {"pancetta", "pancetta"}, {"bacon", "pancetta"},
                {"prosciutto cotto", "ham"}, {"ham", "ham"}, {"prosciutto crudo", "prosciutto"}, {"prosciutto", "prosciutto"}, {"speck", "speck"},
                {"salmone", "salmon"}, {"salmon", "salmon"}, {"merluzzo", "cod"}, {"baccalà", "cod"}, {"cod", "cod"}, {"tonno", "tuna_tin"}, {"tuna", "tuna_tin"},
                {"gamberi", "prawns"}, {"gamberetti", "prawns"}, {"prawn", "prawns"}, {"shrimp", "prawns"}, {"cozze", "mussels"}, {"mussels", "mussels"},
                {"acciughe", "anchovies"}, {"alici", "anchovies"}, {"anchov", "anchovies"}, {"capperi", "capers"}, {"caper", "capers"},
                {"olive", "olives"}, {"pinoli", "pine_nuts"}, {"pine nut", "pine_nuts"}, {"noci", "walnuts"}, {"walnut", "walnuts"},
                {"mandorle", "almonds"}, {"almond", "almonds"}, {"latte di cocco", "coconut_milk"}, {"coconut milk", "coconut_milk"},
                {"salsa di soia", "soy_sauce"}, {"soy sauce", "soy_sauce"}, {"miele", "honey"}, {"honey", "honey"}, {"aceto", "vinegar"}, {"vinegar", "vinegar"},
                {"curcuma", "turmeric"}, {"turmeric", "turmeric"}, {"cumino", "cumin"}, {"cumin", "cumin"}, {"paprika", "paprika"}, {"cannella", "cinnamon"},
                {"cinnamon", "cinnamon"}, {"curry", "curry_powder"}, {"origano", "oregano"}, {"oregano", "oregano"}, {"brodo", "veg_stock"}, {"stock", "veg_stock"},
                {"dado", "veg_stock"}, {"tahin", "tahini"}, {"miso", "miso"}, {"harissa", "harissa"}, {"olio di sesamo", "sesame_oil"}, {"sesame oil", "sesame_oil"},
                {"semi di sesamo", "sesame_seeds"}, {"sesame seeds", "sesame_seeds"}, {"tofu", "tofu"}, {"avocado", "avocado"}, {"cetriolo", "cucumber"},
                {"cucumber", "cucumber"}, {"lattuga", "lettuce"}, {"insalata", "lettuce"}, {"lettuce", "lettuce"}, {"cavolo", "cabbage"}, {"cabbage", "cabbage"},
                {"bietole", "chard"}, {"chard", "chard"}, {"asparagi", "asparagus"}, {"asparagus", "asparagus"}, {"radicchio", "radicchio"},
                {"mele", "apple"}, {"mela", "apple"}, {"apple", "apple"}, {"pere", "pear"}, {"pera", "pear"}, {"pear", "pear"}, {"banan", "banana"},
                {"frutti di bosco", "berries"}, {"berries", "berries"}, {"cioccolato fondente", "dark_chocolate"}, {"dark chocolate", "dark_chocolate"},
                {"cacao", "cocoa"}, {"cocoa", "cocoa"}, {"burro di arachidi", "peanut_butter"}, {"peanut butter", "peanut_butter"}, {"marmellata", "jam"}, {"jam", "jam"},
                {"mais", "corn"}, {"corn", "corn"}, {"pasta sfoglia", "puff_pastry"}, {"puff pastry", "puff_pastry"}, {"lievito", null},
        };
        for (String[] e : syn) SYN.put(e[0], e[1]);
        String[][] pc = {{"onion", "150"}, {"red_onion", "120"}, {"carrot", "80"}, {"potato", "150"}, {"sweet_potato", "250"}, {"tomato", "120"},
                {"zucchini", "200"}, {"aubergine", "300"}, {"pepper_red", "180"}, {"leek", "150"}, {"fennel", "250"}, {"celery", "50"}, {"mushroom", "20"},
                {"chicken_breast", "200"}, {"chicken_thigh", "120"}, {"sausage", "100"}, {"salmon", "125"}, {"cod", "150"}, {"mozzarella", "125"}};
        for (String[] e : pc) PIECE.put(e[0], Double.parseDouble(e[1]));
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('’', '\'');
    }

    private static final Pattern NUM = Pattern.compile("^\\s*(\\d+(?:[.,]\\d+)?(?:\\s*/\\s*\\d+)?|[½¼¾⅓⅔])(?:\\s*[-–]\\s*\\d+(?:[.,]\\d+)?)?\\s*");

    /** Parse one ingredient line into a catalogue match (id may be null if nothing fits). */
    static Match match(String line) {
        Match m = new Match();
        m.line = line;
        String n = Aliases.prepare(norm(line));
        // amount + unit token: "320 g", "Melanzane 2", "1 x 400g can", "2 tbsp", "½ tsp"
        double q = -1;
        String unitTok = null;
        Matcher mx = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*x\\s*(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l)\\b").matcher(n);
        if (mx.find()) {
            q = number(mx.group(1)) * number(mx.group(2));
            unitTok = mx.group(3);
        } else {
            Matcher mm = Pattern.compile("(\\d+(?:[.,]\\d+)?(?:\\s*/\\s*\\d+)?|[½¼¾⅓⅔])(?:\\s*[-–]\\s*\\d+(?:[.,]\\d+)?)?\\s*([a-z]+\\.?)?").matcher(n);
            if (mm.find()) { q = number(mm.group(1)); unitTok = mm.group(2); }
        }
        String unit = null; double factor = 1; // to grams/ml
        String[][] units = {{"kg", "1000"}, {"g", "1"}, {"gr", "1"}, {"grammi", "1"}, {"grams", "1"}, {"ml", "1"}, {"cl", "10"}, {"dl", "100"},
                {"l", "1000"}, {"litri", "1000"}, {"litro", "1000"}, {"cucchiai", "15"}, {"cucchiaio", "15"}, {"tbsp", "15"}, {"tablespoons", "15"},
                {"tablespoon", "15"}, {"cucchiaini", "5"}, {"cucchiaino", "5"}, {"tsp", "5"}, {"teaspoons", "5"}, {"teaspoon", "5"},
                {"cups", "240"}, {"cup", "240"}, {"tazze", "240"}, {"tazza", "240"}, {"oz", "28"}, {"lb", "454"}, {"pizzico", "0.5"}, {"pinch", "0.5"},
                {"spicchi", "pc"}, {"spicchio", "pc"}, {"cloves", "pc"}, {"clove", "pc"}, {"mazzetto", "pc"}, {"bunch", "pc"}, {"ciuffo", "pc"},
                {"scatola", "tin"}, {"scatole", "tin"}, {"lattina", "tin"}, {"can", "tin"}, {"cans", "tin"}, {"tin", "tin"}, {"tins", "tin"}};
        if (unitTok != null) {
            String ut = unitTok.replace(".", "");
            for (String[] u : units) if (u[0].equals(ut)) {
                unit = u[1];
                if (!u[1].equals("pc") && !u[1].equals("tin")) factor = Double.parseDouble(u[1]);
                break;
            }
        }
        if (mx.find(0)) { unit = "g"; factor = mx.group(3).equals("kg") || mx.group(3).equals("l") ? 1000 : 1; }
        String r2 = n;
        // ingredient: longest synonym contained, else catalogue names
        String best = null; int bestLen = 0; boolean blocked = false;
        Double userPiece = null;
        String[] ua = Aliases.userMatch(n); // the user's own links win over the built-in list
        if (ua != null) { best = ua[0]; bestLen = 1000; double gp = Double.parseDouble(ua[1]); if (gp > 0) userPiece = gp; }
        for (Map.Entry<String, String> e : SYN.entrySet()) {
            String k = e.getKey();
            if (k.length() > bestLen && containsWord(n, k)) {
                bestLen = k.length();
                best = e.getValue();
                blocked = e.getValue() == null;
            }
        }
        if (!blocked && best == null) {
            for (Ing g : Data.ING.values()) {
                for (String nameKey : new String[]{norm(g.name), norm(g.nameIt)}) {
                    String key = nameKey.replaceAll("\\s*\\(.*?\\)", "").trim();
                    if (key.length() > bestLen && key.length() >= 4 && n.contains(key)) { bestLen = key.length(); best = g.id; }
                }
            }
        }
        if (blocked || best == null || !Data.ING.containsKey(best)) { m.id = null; return m; }
        m.id = best;
        Ing g = Data.ING.get(best);
        // convert to catalogue unit
        if (q < 0) {
            m.guessed = true;
            m.qty = g.unit.equals("pc") ? 1 : g.cat.equals("Oils, Spices & Condiments") ? 10 : 100;
        } else if ("tin".equals(unit)) {
            m.qty = g.unit.equals("pc") ? q : q * g.pack;
        } else if (g.unit.equals("pc")) {
            if (unit == null || "pc".equals(unit)) m.qty = q;
            else { Double pw = userPiece != null ? userPiece : PIECE.get(best); m.qty = Math.max(0.25, q * factor / (pw != null ? pw : 100)); m.guessed = pw == null; }
        } else {
            if (unit == null || "pc".equals(unit)) {
                Double pw = userPiece != null ? userPiece : PIECE.get(best);
                if (pw != null) m.qty = q * pw;
                else { m.qty = q * (g.unit.equals("g") ? 100 : 100); m.guessed = true; }
            } else m.qty = q * factor;
        }
        m.qty = Kitchen.round(m.qty, g.unit);
        if (m.qty <= 0) m.qty = g.unit.equals("pc") ? 0.25 : 5;
        return m;
    }

    private static boolean containsWord(String text, String key) {
        int i = text.indexOf(key);
        while (i >= 0) {
            boolean startOk = i == 0 || !Character.isLetter(text.charAt(i - 1));
            if (startOk) return true; // allow plural/suffix endings (e.g. "anchov" → anchovies)
            i = text.indexOf(key, i + 1);
        }
        return false;
    }

    static double number(String s) {
        s = s.trim().replace(',', '.');
        if (s.equals("½")) return 0.5; if (s.equals("¼")) return 0.25; if (s.equals("¾")) return 0.75;
        if (s.equals("⅓")) return 0.33; if (s.equals("⅔")) return 0.67;
        if (s.contains("/")) {
            String[] p = s.split("/");
            try { return Double.parseDouble(p[0].trim()) / Double.parseDouble(p[1].trim()); } catch (Exception e) { return 1; }
        }
        try { return Double.parseDouble(s); } catch (Exception e) { return 1; }
    }
}
