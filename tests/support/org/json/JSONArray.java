package org.json;

import java.util.*;

/** Test-only JSON array, API-compatible with the parts of Android's org.json that Basil uses. */
public class JSONArray {
    final List<Object> l = new ArrayList<Object>();

    public JSONArray() { }
    public JSONArray(String s) throws JSONException {
        Object v = new JSONTokener(s).nextValue();
        if (!(v instanceof JSONArray)) throw new JSONException("not an array");
        l.addAll(((JSONArray) v).l);
    }
    public JSONArray(Collection<?> c) { if (c != null) l.addAll(c); }

    public int length() { return l.size(); }
    public JSONArray put(Object v) { l.add(v == null ? JSONObject.NULL : v); return this; }
    public JSONArray put(boolean v) { l.add(v); return this; }
    public JSONArray put(int v) { l.add(v); return this; }
    public JSONArray put(long v) { l.add(v); return this; }
    public JSONArray put(double v) throws JSONException { l.add(v); return this; }
    public Object get(int i) throws JSONException { if (i < 0 || i >= l.size()) throw new JSONException("index " + i); return l.get(i); }
    public Object opt(int i) { return i >= 0 && i < l.size() ? l.get(i) : null; }
    public boolean isNull(int i) { Object v = opt(i); return v == null || v == JSONObject.NULL; }
    public String getString(int i) throws JSONException { return String.valueOf(get(i)); }
    public String optString(int i) { Object v = opt(i); return v == null || v == JSONObject.NULL ? "" : String.valueOf(v); }
    public String optString(int i, String d) { Object v = opt(i); return v == null || v == JSONObject.NULL ? d : String.valueOf(v); }
    public int getInt(int i) throws JSONException { return (int) JSONObject.num(get(i), "#" + i); }
    public int optInt(int i) { try { return getInt(i); } catch (JSONException e) { return 0; } }
    public long getLong(int i) throws JSONException { Object v = get(i); return v instanceof Number && !(v instanceof Double) ? ((Number) v).longValue() : (long) JSONObject.num(v, "#" + i); }
    public long optLong(int i, long d) { try { return getLong(i); } catch (JSONException e) { return d; } }
    public double getDouble(int i) throws JSONException { return JSONObject.num(get(i), "#" + i); }
    public double optDouble(int i, double d) { try { return getDouble(i); } catch (JSONException e) { return d; } }
    public boolean getBoolean(int i) throws JSONException { Object v = get(i); if (v instanceof Boolean) return (Boolean) v; throw new JSONException("not a boolean"); }
    public JSONObject getJSONObject(int i) throws JSONException { Object v = get(i); if (v instanceof JSONObject) return (JSONObject) v; throw new JSONException("not an object at " + i); }
    public JSONObject optJSONObject(int i) { Object v = opt(i); return v instanceof JSONObject ? (JSONObject) v : null; }
    public JSONArray getJSONArray(int i) throws JSONException { Object v = get(i); if (v instanceof JSONArray) return (JSONArray) v; throw new JSONException("not an array at " + i); }
    public JSONArray optJSONArray(int i) { Object v = opt(i); return v instanceof JSONArray ? (JSONArray) v : null; }

    @Override public String toString() {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < l.size(); i++) { if (i > 0) b.append(','); b.append(JSONTokener.write(l.get(i))); }
        return b.append(']').toString();
    }
    public String toString(int indent) throws JSONException { return toString(); }
}
