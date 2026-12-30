package it.banta.basil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Three-way merge of two phones' backup tables against the copy both last synced (the "base"). Edits to different
 * tables or different records merge by themselves: food logged on one phone and groceries ticked on the other just
 * combine, and a record deleted on one side stays deleted. Only the same record changed differently on both phones is
 * a clash; those are listed so the user can choose, and the merge provisionally keeps this phone's version.
 * Pure Java; core.js has the same rules (B.mergeTables) and tests check both give the same result.
 */
final class SyncMerge {
    private SyncMerge() { }

    static final class Result {
        final JSONObject tables = new JSONObject();
        final List<String> clashes = new ArrayList<String>();   // "table:key"
        boolean changedLocal, changedRemote;                     // the merge differs from local / from remote
    }

    /** The record key of each table (fields joined by |). A table missing here merges as a whole, grouped by its key. */
    static String[] key(String table) {
        if (table.equals("plan")) return new String[]{"slot"};
        if (table.equals("past_plans")) return new String[]{"start"};
        if (table.equals("checked")) return new String[]{"key"};
        if (table.equals("extras")) return new String[]{"text"};
        if (table.equals("notes")) return new String[]{"rid"};
        if (table.equals("custom_recipes") || table.equals("fridge") || table.equals("custom_ingredients")) return new String[]{"id"};
        if (table.equals("freezer")) return new String[]{"rid", "added"};
        if (table.equals("history")) return new String[]{"rid", "time"};
        if (table.equals("food_log") || table.equals("weights") || table.equals("receipts")) return new String[]{"time"};
        if (table.equals("waste")) return new String[]{"ing", "time"};
        if (table.equals("water")) return new String[]{"day"};
        if (table.equals("own_prices")) return new String[]{"store", "ing"};
        if (table.equals("products")) return new String[]{"code"};
        if (table.equals("meta")) return new String[]{"key"};
        if (table.equals("ingredient_aliases")) return new String[]{"alias"};
        if (table.equals("aisle_order")) return new String[]{"store"}; // a shop's whole aisle order is one record
        return null;
    }

    /** Per-device bookkeeping in meta that never syncs as data. */
    static boolean deviceMeta(String key) {
        return key.startsWith("sync") || key.equals("auditAt") || key.equals("backupAt") || key.equals("nudgeAt") || key.equals("firstUse");
    }

    /** Row text without device-local auto-increment ids, with keys sorted, numbers normalised. */
    static String canon(JSONObject row, String[] k, boolean skipPos) throws Exception {
        List<String> ks = new ArrayList<String>();
        for (Iterator<String> it = row.keys(); it.hasNext();) { String n = it.next(); if (!(n.equals("id") && !k[0].equals("id")) && !(skipPos && n.equals("pos"))
                && !(n.equals("known_est") && row.optDouble(n, 0) == 0)) ks.add(n); } // 2.4 receipts have no known_est: same as 0
        Collections.sort(ks);
        StringBuilder sb = new StringBuilder();
        for (String n : ks) {
            Object v = row.get(n);
            sb.append(n).append('=').append(v instanceof Number ? num(((Number) v).doubleValue()) : v == JSONObject.NULL ? "null" : String.valueOf(v)).append(';');
        }
        return sb.toString();
    }

    /** Numbers written the way JavaScript writes them (1 not 1.0), so both phones order rows the same way. */
    static String num(double d) {
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
        return String.valueOf(d);
    }

    static String keyOf(JSONObject row, String[] k) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k.length; i++) {
            if (i > 0) sb.append('|');
            Object v = row.opt(k[i]);
            sb.append(v instanceof Number ? String.valueOf(((Number) v).longValue()) : String.valueOf(v));
        }
        return sb.toString();
    }

    /** key → (canonical text of the record or group, the rows). */
    static Map<String, Object[]> index(JSONArray rows, String table, String[] k) throws Exception {
        Map<String, Object[]> m = new LinkedHashMap<String, Object[]>();
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            if (table.equals("meta") && deviceMeta(r.optString("key"))) continue;
            String key = keyOf(r, k);
            Object[] e = m.get(key);
            if (e == null) { e = new Object[]{"", new JSONArray()}; m.put(key, e); }
            ((JSONArray) e[1]).put(r);
        }
        for (Object[] e : m.values()) {
            JSONArray rs = (JSONArray) e[1];
            List<String> parts = new ArrayList<String>();
            for (int i = 0; i < rs.length(); i++) parts.add(canon(rs.getJSONObject(i), k, table.equals("extras") || table.equals("custom_recipes")));
            Collections.sort(parts);
            e[0] = parts.toString();
        }
        return m;
    }

    static Result merge(JSONObject base, JSONObject local, JSONObject remote) throws Exception {
        Result res = new Result();
        Set<String> names = new LinkedHashSet<String>();
        for (String n : Migration.TABLES) names.add(n);
        for (JSONObject o : new JSONObject[]{local, remote}) for (Iterator<String> it = o.keys(); it.hasNext();) names.add(it.next());
        for (String t : names) {
            if (t.equals("cache")) continue;
            String[] k = key(t);
            if (k == null) k = new String[]{"__all"};
            Map<String, Object[]> b = index(base == null ? null : base.optJSONArray(t), t, k), l = index(local.optJSONArray(t), t, k), r = index(remote.optJSONArray(t), t, k);
            Set<String> keys = new LinkedHashSet<String>(l.keySet());
            keys.addAll(r.keySet());
            keys.addAll(b.keySet());
            JSONArray out = new JSONArray();
            List<JSONObject> shifted = new ArrayList<JSONObject>(); // same-millisecond additions moved to a free time
            boolean noBase = base == null;
            for (String key : keys) {
                Object[] bb = b.get(key), ll = l.get(key), rr = r.get(key);
                String bs = bb == null ? null : (String) bb[0], ls = ll == null ? null : (String) ll[0], rs = rr == null ? null : (String) rr[0];
                Object[] take;
                if (eq(ls, rs)) take = ll;
                else if (eq(ls, bs)) take = rr;          // only the other phone changed (or deleted) it
                else if (eq(rs, bs)) take = ll;          // only this phone changed (or deleted) it
                else {
                    take = null;
                    boolean merged = false;
                    if (t.equals("meta") && ll != null && rr != null) take = mergeSettingsRow(bb, ll, rr, res, key);
                    else if (t.equals("water") || t.equals("fridge")) {
                        JSONObject row = t.equals("water") ? mergeWaterRow(one(bb), one(ll), one(rr), noBase) : mergeFridgeRow(one(bb), one(ll), one(rr), noBase);
                        if (row == DELETE) merged = true;               // both used it up: gone
                        else if (row != null) { take = wrap(row, k, t); merged = true; }
                    } else if (APPEND.contains(t) && bb == null && ll != null && rr != null) {
                        // both phones added a different row in the same millisecond: keep both. The row whose text
                        // sorts first keeps the time, so both phones end up with the same result whichever syncs first.
                        boolean localFirst = ls.compareTo(rs) <= 0;
                        take = localFirst ? ll : rr;
                        JSONArray later = (JSONArray) (localFirst ? rr : ll)[1];
                        for (int i = 0; i < later.length(); i++) shifted.add(new JSONObject(later.getJSONObject(i).toString()));
                        merged = true;
                    }
                    if (take == null && !merged) { take = ll != null ? ll : rr; res.clashes.add(t + ":" + key); }
                }
                if (take == null) continue;
                JSONArray rows = (JSONArray) take[1];
                for (int i = 0; i < rows.length(); i++) out.put(rows.getJSONObject(i));
            }
            if (!shifted.isEmpty()) {
                Set<String> used = new java.util.HashSet<String>();
                for (int i = 0; i < out.length(); i++) used.add(keyOf(out.getJSONObject(i), k));
                for (JSONObject row : shifted) {
                    long tm = row.getLong("time");
                    do { tm++; row.put("time", tm); } while (used.contains(keyOf(row, k)));
                    used.add(keyOf(row, k));
                    out.put(row);
                }
            }
            Map<String, Object[]> m = index(out, t, k);
            if (!same(m, l)) res.changedLocal = true;
            if (!same(m, r)) res.changedRemote = true;
            // device bookkeeping stays this phone's own
            if (t.equals("meta")) {
                JSONArray lm = local.optJSONArray("meta");
                for (int i = 0; lm != null && i < lm.length(); i++) if (deviceMeta(lm.getJSONObject(i).optString("key"))) out.put(lm.getJSONObject(i));
            }
            if (t.equals("extras")) for (int i = 0; i < out.length(); i++) out.getJSONObject(i).put("pos", i); // positions are only an order
            res.tables.put(t, out);
        }
        return res;
    }

    /** Tables of things added over time, keyed by the moment they were added. */
    static final Set<String> APPEND = new java.util.HashSet<String>(java.util.Arrays.asList("food_log", "weights", "receipts", "waste"));

    /** Marker: the merged record is deleted. */
    static final JSONObject DELETE = new JSONObject();

    static JSONObject one(Object[] e) {
        if (e == null) return null;
        JSONArray rows = (JSONArray) e[1];
        return rows.length() == 0 ? null : rows.optJSONObject(0);
    }

    static Object[] wrap(JSONObject row, String[] k, String t) throws Exception {
        JSONArray rows = new JSONArray();
        rows.put(row);
        return new Object[]{canon(row, k, false), rows};
    }

    /**
     * Water glasses for a day changed on both phones: the drinks logged on each are added up (base + both changes).
     * With no shared copy at all, the larger count is kept, since adding could count the same glasses twice.
     * A day cleared on one phone but changed on the other is a clash. Returns null for a clash.
     */
    static JSONObject mergeWaterRow(JSONObject b, JSONObject l, JSONObject r, boolean noBase) throws Exception {
        if (l == null || r == null) return null;
        Integer m = mergeGlasses(b == null ? null : b.optInt("glasses"), l.optInt("glasses"), r.optInt("glasses"), noBase);
        if (m == null) return null;
        JSONObject o = new JSONObject(l.toString());
        o.put("glasses", m.intValue());
        return o;
    }

    /** The water rule on plain numbers (null = no row). Returns null for a clash. */
    static Integer mergeGlasses(Integer b, Integer l, Integer r, boolean noBase) {
        if (l == null ? r == null : l.equals(r)) return l;
        if (l == null || r == null) {
            if (b != null && b.equals(l)) return r;
            if (b != null && b.equals(r)) return l;
            return null;                                   // cleared on one, changed on the other
        }
        if (noBase) return Math.max(l, r);
        int base = b == null ? 0 : b;                      // a day neither phone had at the last sync starts at 0
        if (b != null && b.equals(l)) return r;
        if (b != null && b.equals(r)) return l;
        return Math.max(0, base + (l - base) + (r - base));
    }

    /**
     * A kitchen item changed on both phones: quantities combine as changes from the shared copy, so cooking on one
     * phone and buying more on the other both count. Used up on one phone while the other only used some too: gone.
     * Used up on one phone while the other bought more: a clash, so new stock is never thrown away silently.
     * Added on both since the last sync: the larger amount, not the sum, because both phones often record the same
     * shopping trip. The earliest real expiry date is kept. With no shared copy at all, a difference is a clash.
     * Returns null for a clash, DELETE when the item is gone.
     */
    static JSONObject mergeFridgeRow(JSONObject b, JSONObject l, JSONObject r, boolean noBase) throws Exception {
        if (noBase) return null;
        Double q = mergeQty(b == null ? null : b.optDouble("qty"), l == null ? null : l.optDouble("qty"), r == null ? null : r.optDouble("qty"));
        if (q == null) return null;
        if (q <= 0.0001) return DELETE;
        JSONObject o = new JSONObject((l != null ? l : r).toString());
        o.put("qty", Math.round(q * 1000) / 1000.0);
        if (l != null && r != null) {
            long el = l.optLong("expires"), er = r.optLong("expires");
            o.put("expires", el == 0 ? er : er == 0 ? el : Math.min(el, er));
            o.put("added", Math.min(l.optLong("added"), r.optLong("added")));
        }
        return o;
    }

    /** The kitchen rule on plain quantities (null = no row). Returns null for a clash, 0 when used up. */
    static Double mergeQty(Double b, Double l, Double r) {
        if (l == null && r == null) return 0.0;
        if (b == null) {
            if (l == null || r == null) return l == null ? r : l;
            return Math.max(l, r);
        }
        if (l == null) return r > b ? null : 0.0;
        if (r == null) return l > b ? null : 0.0;
        double m = b + (l - b) + (r - b);
        return m <= 0.0001 ? 0.0 : m;
    }

    /**
     * A meta value that is a JSON object (the settings) merges field by field, so changing the theme on one phone and
     * the diet on the other is no clash. Returns null when it isn't JSON or one field changed differently on both.
     */
    static Object[] mergeSettingsRow(Object[] bb, Object[] ll, Object[] rr, Result res, String key) {
        try {
            JSONObject lr = ((JSONArray) ll[1]).getJSONObject(0), rrw = ((JSONArray) rr[1]).getJSONObject(0);
            JSONObject b = bb == null ? new JSONObject() : new JSONObject(((JSONArray) bb[1]).getJSONObject(0).getString("value"));
            JSONObject l = new JSONObject(lr.getString("value")), r = new JSONObject(rrw.getString("value"));
            JSONObject out = new JSONObject();
            Set<String> names = new LinkedHashSet<String>();
            for (JSONObject o : new JSONObject[]{l, r, b}) for (Iterator<String> it = o.keys(); it.hasNext();) names.add(it.next());
            for (String n : names) {
                String bs = b.has(n) ? String.valueOf(b.get(n)) : null, ls = l.has(n) ? String.valueOf(l.get(n)) : null, rs = r.has(n) ? String.valueOf(r.get(n)) : null;
                Object v;
                if (eq(ls, rs) || eq(rs, bs)) v = l.opt(n);
                else if (eq(ls, bs)) v = r.opt(n);
                else return null;
                if (v != null) out.put(n, v);
            }
            JSONObject row = new JSONObject();
            row.put("key", key);
            row.put("value", out.toString());
            JSONArray rows = new JSONArray();
            rows.put(row);
            return new Object[]{canon(row, new String[]{"key"}, false), rows};
        } catch (Exception e) { return null; }
    }

    static boolean same(Map<String, Object[]> a, Map<String, Object[]> b) {
        if (!a.keySet().equals(b.keySet())) return false;
        for (Map.Entry<String, Object[]> e : a.entrySet()) if (!e.getValue()[0].equals(b.get(e.getKey())[0])) return false;
        return true;
    }

    static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }
}
