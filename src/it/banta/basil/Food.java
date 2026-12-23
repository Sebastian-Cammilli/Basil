package it.banta.basil;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Packaged products from Open Food Facts (free, open data). Parsing is Android-free; the lookup itself and the
 * SQLite cache live in Prefs/Db so repeat scans work offline.
 */
final class Food {
    private Food() { }

    static final String UA = "Basil/" + BuildInfo.VERSION + " (Android meal planner; offline-first)";

    static String url(String code) {
        return "https://world.openfoodfacts.org/api/v2/product/" + code
                + ".json?fields=code,product_name,product_name_it,product_name_en,generic_name,brands,quantity,serving_quantity,nutriments,categories_tags";
    }

    static final class Product {
        String code, name = "", brand = "", quantity = "";
        double servingG;           // 0 if unknown
        Nutrition.Nut per100 = new Nutrition.Nut();
        boolean hasNutrition;
        String ing;                // matched Basil ingredient id, or null

        String label() { return brand.isEmpty() ? name : name + " · " + brand; }

        /** Nutrients for an amount in grams (or ml). Fruit & veg grams come from the matched ingredient, if it is produce. */
        Nutrition.Nut forGrams(double g) {
            Nutrition.Nut n = new Nutrition.Nut();
            n.add(per100, g / 100.0);
            Ing i = ing == null ? null : Data.ING.get(ing);
            n.fv = i != null && i.fv > 0 && !i.unit.equals("pc") ? g * i.fv / 100.0 : 0;
            return n;
        }

        String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("code", code); o.put("name", name); o.put("brand", brand); o.put("quantity", quantity); o.put("serving", servingG);
                o.put("kcal", per100.kcal); o.put("prot", per100.prot); o.put("carb", per100.carb); o.put("fat", per100.fat);
                o.put("fibre", per100.fibre); o.put("sugar", per100.sugar); o.put("salt", per100.salt); o.put("nut", hasNutrition);
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        static Product fromCache(String json, String ing) {
            try {
                JSONObject o = new JSONObject(json);
                Product p = new Product();
                p.code = o.optString("code"); p.name = o.optString("name"); p.brand = o.optString("brand"); p.quantity = o.optString("quantity");
                p.servingG = o.optDouble("serving", 0);
                p.per100.kcal = o.optDouble("kcal", 0); p.per100.prot = o.optDouble("prot", 0); p.per100.carb = o.optDouble("carb", 0);
                p.per100.fat = o.optDouble("fat", 0); p.per100.fibre = o.optDouble("fibre", 0); p.per100.sugar = o.optDouble("sugar", 0);
                p.per100.salt = o.optDouble("salt", 0); p.hasNutrition = o.optBoolean("nut", false);
                p.ing = ing;
                return p;
            } catch (Exception e) { return null; }
        }
    }

    /** Parses an Open Food Facts v2 product response; null if the product is unknown. */
    static Product parse(String json, String code, boolean italian) {
        try {
            JSONObject root = new JSONObject(json);
            if (root.optInt("status", 0) != 1) return null;
            JSONObject o = root.optJSONObject("product");
            if (o == null) return null;
            Product p = new Product();
            p.code = o.optString("code", code);
            String it = o.optString("product_name_it", ""), en = o.optString("product_name_en", ""), any = o.optString("product_name", "");
            p.name = clean(italian ? first(it, any, en) : first(en, any, it));
            if (p.name.isEmpty()) p.name = clean(o.optString("generic_name", ""));
            if (p.name.isEmpty()) p.name = code;
            String b = o.optString("brands", "");
            p.brand = clean(b.contains(",") ? b.substring(0, b.indexOf(',')) : b);
            p.quantity = clean(o.optString("quantity", ""));
            p.servingG = o.optDouble("serving_quantity", 0);
            if (Double.isNaN(p.servingG)) p.servingG = 0;
            JSONObject n = o.optJSONObject("nutriments");
            if (n != null) {
                double kcal = n.optDouble("energy-kcal_100g", Double.NaN);
                if (Double.isNaN(kcal)) { double kj = n.optDouble("energy_100g", Double.NaN); if (!Double.isNaN(kj)) kcal = kj / 4.184; }
                if (!Double.isNaN(kcal)) {
                    p.hasNutrition = true;
                    p.per100.kcal = kcal;
                    p.per100.prot = num(n, "proteins_100g");
                    p.per100.carb = num(n, "carbohydrates_100g");
                    p.per100.fat = num(n, "fat_100g");
                    p.per100.fibre = num(n, "fiber_100g");
                    p.per100.sugar = num(n, "sugars_100g");
                    double salt = n.optDouble("salt_100g", Double.NaN);
                    if (Double.isNaN(salt)) { double na = n.optDouble("sodium_100g", Double.NaN); salt = Double.isNaN(na) ? 0 : na * 2.5; }
                    p.per100.salt = salt;
                }
            }
            p.ing = guessIngredient(p.name);
            return p;
        } catch (Exception e) { return null; }
    }

    static double num(JSONObject n, String k) { double v = n.optDouble(k, 0); return Double.isNaN(v) ? 0 : v; }

    static String first(String... s) { for (String x : s) if (x != null && !x.trim().isEmpty()) return x; return ""; }

    static String clean(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }

    /** Best Basil ingredient for a product name ("Ceci lessati" → chickpeas), via the importer's matcher. */
    static String guessIngredient(String name) {
        if (name == null || name.isEmpty()) return null;
        Importer.Match m = Importer.match("1 " + name.toLowerCase(Locale.ROOT));
        return m == null ? null : m.id;
    }
}
