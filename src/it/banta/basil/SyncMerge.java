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
        for (Iterator<String> it = row.keys(); it.hasNext();) { String n = it.next(); if (!(n.equals("id") && !k[0].equals("id")) && !(skipPos && n.equals("pos"))) ks.add(n); }
        Collections.sort(ks);
        StringBuilder sb = new StringBuilder();
        for (String n : ks) {
            Object v = row.get(n);
            sb.append(n).append('=').append(v instanceof Number ? String.valueOf(((Number) v).doubleValue()) : v == JSONObject.NULL ? "null" : String.valueOf(v)).append(';');
        }
        return sb.toString();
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
            for (String key : keys) {
                Object[] bb = b.get(key), ll = l.get(key), rr = r.get(key);
                String bs = bb == null ? null : (String) bb[0], ls = ll == null ? null : (String) ll[0], rs = rr == null ? null : (String) rr[0];
                Object[] take;
                if (eq(ls, rs)) take = ll;
                else if (eq(ls, bs)) take = rr;          // only the other phone changed (or deleted) it
                else if (eq(rs, bs)) take = ll;          // only this phone changed (or deleted) it
                else {
                    take = null;
                    if (t.equals("meta") && ll != null && rr != null) take = mergeSettingsRow(bb, ll, rr, res, key);
                    if (take == null) { take = ll != null ? ll : rr; res.clashes.add(t + ":" + key); }
                }
                if (take == null) continue;
                JSONArray rows = (JSONArray) take[1];
                for (int i = 0; i < rows.length(); i++) out.put(rows.getJSONObject(i));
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
