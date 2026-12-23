package org.json;

/** Minimal recursive-descent JSON parser for the JVM tests. */
public class JSONTokener {
    final String s; int i;
    public JSONTokener(String s) { this.s = s; }

    void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

    public Object nextValue() throws JSONException {
        ws();
        if (i >= s.length()) throw new JSONException("end of input");
        char c = s.charAt(i);
        if (c == '{') return obj();
        if (c == '[') return arr();
        if (c == '"' || c == '\'') return str();
        int st = i;
        while (i < s.length() && ",:]} \t\r\n".indexOf(s.charAt(i)) < 0) i++;
        String w = s.substring(st, i);
        if (w.equals("true")) return Boolean.TRUE;
        if (w.equals("false")) return Boolean.FALSE;
        if (w.equals("null")) return JSONObject.NULL;
        try {
            if (w.matches("-?\\d+")) { long l = Long.parseLong(w); return l == (int) l ? (Object) (int) l : (Object) l; }
            return Double.parseDouble(w);
        } catch (NumberFormatException e) { throw new JSONException("bad value " + w); }
    }

    JSONObject obj() throws JSONException {
        JSONObject o = new JSONObject();
        i++; ws();
        if (s.charAt(i) == '}') { i++; return o; }
        while (true) {
            ws();
            String k = str();
            ws();
            if (s.charAt(i++) != ':') throw new JSONException("expected : at " + i);
            o.put(k, nextValue());
            ws();
            char c = s.charAt(i++);
            if (c == '}') return o;
            if (c != ',') throw new JSONException("expected , or } at " + i);
        }
    }

    JSONArray arr() throws JSONException {
        JSONArray a = new JSONArray();
        i++; ws();
        if (s.charAt(i) == ']') { i++; return a; }
        while (true) {
            a.put(nextValue());
            ws();
            char c = s.charAt(i++);
            if (c == ']') return a;
            if (c != ',') throw new JSONException("expected , or ] at " + i);
        }
    }

    String str() throws JSONException {
        char q = s.charAt(i++);
        StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == q) return b.toString();
            if (c == '\\') {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                    default: b.append(e);
                }
            } else b.append(c);
        }
        throw new JSONException("unterminated string");
    }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default: if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    static String write(Object v) {
        if (v == null || v == JSONObject.NULL) return "null";
        if (v instanceof String) return quote((String) v);
        if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
        }
        return v.toString();
    }
}
