package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;

/** Finds supermarkets near a location (OpenStreetMap data) and weighs distance against estimated cost. */
final class Shops {

    static class Branch {
        Store store;
        String name, address;
        double lat, lon, km;
        double total;   // estimated cost of this week's list here
        double score;   // total + travel penalty (lower is better)
    }

    /** Overpass API query for supermarkets within radius metres. */
    static String query(double lat, double lon, int radius) {
        String around = "(around:" + radius + "," + lat + "," + lon + ")";
        return "[out:json][timeout:20];(node[\"shop\"=\"supermarket\"]" + around + ";way[\"shop\"=\"supermarket\"]" + around
                + ";node[\"shop\"=\"convenience\"][\"brand\"]" + around + ";);out center 80;";
    }

    /** Which of Basil's chains an OSM shop belongs to (null if not one we price). */
    static Store chainOf(String name, String brand) {
        String n = Importer.norm((brand == null ? "" : brand) + " " + (name == null ? "" : name));
        if (n.contains("esselunga")) return Data.store("esselunga");
        if (n.contains("eurospin")) return Data.store("eurospin");
        if (n.contains("naturasi")) return Data.store("naturasi");
        if (n.contains("coop")) return Data.store("coop");
        if (n.contains("conad")) return Data.store("conad");
        if (n.contains("carrefour")) return Data.store("carrefour");
        if (n.contains("lidl")) return Data.store("lidl");
        if (n.contains("aldi")) return Data.store("aldi");
        if (n.contains("penny")) return Data.store("penny");
        if (n.contains("despar") || n.contains("interspar") || n.contains("eurospar") || n.matches(".*\\bspar\\b.*")) return Data.store("despar");
        if (n.matches(".*\\bpam\\b.*") || n.contains("pam local") || n.contains("panorama")) return Data.store("pam");
        if (n.matches(".*\\bmd\\b.*") || n.contains("md discount")) return Data.store("md");
        return null;
    }

    static List<Branch> parse(String json, double lat, double lon) {
        List<Branch> out = new ArrayList<Branch>();
        try {
            JSONArray els = new JSONObject(json).optJSONArray("elements");
            if (els == null) return out;
            for (int i = 0; i < els.length(); i++) {
                JSONObject e = els.getJSONObject(i);
                JSONObject tags = e.optJSONObject("tags");
                if (tags == null) continue;
                Store st = chainOf(tags.optString("name", ""), tags.optString("brand", ""));
                if (st == null) continue;
                double la = e.has("lat") ? e.optDouble("lat") : e.optJSONObject("center") != null ? e.optJSONObject("center").optDouble("lat") : Double.NaN;
                double lo = e.has("lon") ? e.optDouble("lon") : e.optJSONObject("center") != null ? e.optJSONObject("center").optDouble("lon") : Double.NaN;
                if (Double.isNaN(la) || Double.isNaN(lo)) continue;
                Branch b = new Branch();
                b.store = st;
                b.name = tags.optString("name", st.name);
                String street = tags.optString("addr:street", "");
                String num = tags.optString("addr:housenumber", "");
                b.address = (street + " " + num).trim();
                b.lat = la; b.lon = lo;
                b.km = km(lat, lon, la, lo);
                out.add(b);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Nearest branch of each chain, with estimated cost and a combined score. €1 per km travel penalty (rough). */
    static List<Branch> rank(List<Branch> all, Settings s, List<Line> lines) {
        Map<String, Branch> nearest = new LinkedHashMap<String, Branch>();
        for (Branch b : all) {
            Branch cur = nearest.get(b.store.id);
            if (cur == null || b.km < cur.km) nearest.put(b.store.id, b);
        }
        List<Branch> out = new ArrayList<Branch>(nearest.values());
        for (Branch b : out) {
            b.total = Shopping.total(s, lines, b.store);
            b.score = b.total + b.km * 1.0;
        }
        Collections.sort(out, new Comparator<Branch>() {
            public int compare(Branch a, Branch b) { return Double.compare(a.score, b.score); }
        });
        return out;
    }

    static double km(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0, dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
