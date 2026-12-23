package org.json;

import java.util.*;

/** Test-only JSON object, API-compatible with the parts of Android's org.json that Basil uses. */
public class JSONObject {
    public static final Object NULL = new Object() {
        @Override public String toString() { return "null"; }
        @Override public boolean equals(Object o) { return o == this || o == null; }
        @Override public int hashCode() { return 0; }
    };
    final LinkedHashMap<String, Object> m = new LinkedHashMap<String, Object>();

    public JSONObject() { }
    public JSONObject(String s) throws JSONException {
        Object v = new JSONTokener(s).nextValue();
        if (!(v instanceof JSONObject)) throw new JSONException("not an object");
        m.putAll(((JSONObject) v).m);
    }
    public JSONObject(Map<?, ?> map) { for (Map.Entry<?, ?> e : map.entrySet()) m.put(String.valueOf(e.getKey()), e.getValue()); }

    public JSONObject put(String k, Object v) throws JSONException { if (v == null) m.remove(k); else m.put(k, v); return this; }
    public JSONObject put(String k, boolean v) throws JSONException { m.put(k, v); return this; }
    public JSONObject put(String k, int v) throws JSONException { m.put(k, v); return this; }
    public JSONObject put(String k, long v) throws JSONException { m.put(k, v); return this; }
    public JSONObject put(String k, double v) throws JSONException { m.put(k, v); return this; }
    public Object remove(String k) { return m.remove(k); }
    public boolean has(String k) { return m.containsKey(k); }
    public boolean isNull(String k) { Object v = m.get(k); return v == null || v == NULL; }
    public int length() { return m.size(); }
    public Iterator<String> keys() { return new ArrayList<String>(m.keySet()).iterator(); }
    public JSONArray names() { return m.isEmpty() ? null : new JSONArray(m.keySet()); }

    public Object get(String k) throws JSONException { Object v = m.get(k); if (v == null) throw new JSONException("No value for " + k); return v; }
    public Object opt(String k) { return m.get(k); }
    public String getString(String k) throws JSONException { Object v = get(k); return v == NULL ? "null" : String.valueOf(v); }
    public String optString(String k) { return optString(k, ""); }
    public String optString(String k, String d) { Object v = m.get(k); return v == null || v == NULL ? d : String.valueOf(v); }
    public int getInt(String k) throws JSONException { return (int) num(get(k), k); }
    public int optInt(String k) { return optInt(k, 0); }
    public int optInt(String k, int d) { try { Object v = m.get(k); return v == null ? d : (int) num(v, k); } catch (JSONException e) { return d; } }
    public long getLong(String k) throws JSONException { Object v = get(k); return v instanceof Number && !(v instanceof Double) ? ((Number) v).longValue() : (long) num(v, k); }
    public long optLong(String k) { return optLong(k, 0); }
    public long optLong(String k, long d) { try { return m.containsKey(k) ? getLong(k) : d; } catch (JSONException e) { return d; } }
    public double getDouble(String k) throws JSONException { return num(get(k), k); }
    public double optDouble(String k) { return optDouble(k, Double.NaN); }
    public double optDouble(String k, double d) { try { Object v = m.get(k); return v == null ? d : num(v, k); } catch (JSONException e) { return d; } }
    public boolean getBoolean(String k) throws JSONException { Object v = get(k); if (v instanceof Boolean) return (Boolean) v; if ("true".equals(v)) return true; if ("false".equals(v)) return false; throw new JSONException("not a boolean: " + k); }
    public boolean optBoolean(String k) { return optBoolean(k, false); }
    public boolean optBoolean(String k, boolean d) { try { return m.containsKey(k) ? getBoolean(k) : d; } catch (JSONException e) { return d; } }
    public JSONObject getJSONObject(String k) throws JSONException { Object v = get(k); if (v instanceof JSONObject) return (JSONObject) v; throw new JSONException("not an object: " + k); }
    public JSONObject optJSONObject(String k) { Object v = m.get(k); return v instanceof JSONObject ? (JSONObject) v : null; }
    public JSONArray getJSONArray(String k) throws JSONException { Object v = get(k); if (v instanceof JSONArray) return (JSONArray) v; throw new JSONException("not an array: " + k); }
    public JSONArray optJSONArray(String k) { Object v = m.get(k); return v instanceof JSONArray ? (JSONArray) v : null; }

    static double num(Object v, String k) throws JSONException {
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) { try { return Double.parseDouble((String) v); } catch (NumberFormatException e) { } }
        throw new JSONException("not a number: " + k);
    }

    @Override public String toString() {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, Object> e : m.entrySet()) {
            if (b.length() > 1) b.append(',');
            b.append(JSONTokener.quote(e.getKey())).append(':').append(JSONTokener.write(e.getValue()));
        }
        return b.append('}').toString();
    }
    public String toString(int indent) throws JSONException { return toString(); }
}
