package it.banta.basil;

import java.util.*;

/**
 * EAN-13 / EAN-8 / UPC-A decoder for camera frames (luminance plane). No libraries: scans a band of rows and columns,
 * binarises each line, run-length encodes it and matches the standard digit patterns, validating the check digit.
 * UPC-A comes back as its 13-digit EAN form (leading 0), which is what Open Food Facts uses.
 */
final class Barcode {
    private Barcode() { }

    /** Widths (space, bar, space, bar) of the left-hand odd-parity "L" digits; R digits are the same widths starting with a bar. */
    static final int[][] L = {{3, 2, 1, 1}, {2, 2, 2, 1}, {2, 1, 2, 2}, {1, 4, 1, 1}, {1, 1, 3, 2}, {1, 2, 3, 1}, {1, 1, 1, 4}, {1, 3, 1, 2}, {1, 2, 1, 3}, {3, 1, 1, 2}};
    /** Parity of the six left digits (0 = L, 1 = G) that encodes the first digit of an EAN-13. */
    static final String[] FIRST = {"000000", "001011", "001101", "001110", "010011", "011001", "011100", "010101", "010110", "011010"};

    static final double MAX_DIGIT_ERROR = 1.5;

    /** Decode from a luminance image. y[row * rowStride + col]. Returns digits or null. */
    static String decode(byte[] y, int width, int height, int rowStride) {
        int[] line = new int[Math.max(width, height)];
        Map<String, Integer> votes = new HashMap<String, Integer>();
        // rows through the middle band
        for (int k = 0; k < 11; k++) {
            int r = height / 2 + (k % 2 == 0 ? 1 : -1) * (k + 1) / 2 * height / 28;
            if (r < 0 || r >= height) continue;
            for (int x = 0; x < width; x++) line[x] = y[r * rowStride + x] & 0xFF;
            String c = decodeLine(line, width);
            if (c != null) { Integer v = votes.get(c); votes.put(c, v == null ? 1 : v + 1); if (votes.get(c) >= 2) return c; }
        }
        // columns (barcode held the other way round relative to the sensor)
        for (int k = 0; k < 11; k++) {
            int col = width / 2 + (k % 2 == 0 ? 1 : -1) * (k + 1) / 2 * width / 28;
            if (col < 0 || col >= width) continue;
            for (int r = 0; r < height; r++) line[r] = y[r * rowStride + col] & 0xFF;
            String c = decodeLine(line, height);
            if (c != null) { Integer v = votes.get(c); votes.put(c, v == null ? 1 : v + 1); if (votes.get(c) >= 2) return c; }
        }
        // a single clean read is still checksum-valid
        for (Map.Entry<String, Integer> e : votes.entrySet()) return e.getKey();
        return null;
    }

    /** Decode one scanline in both directions. */
    static String decodeLine(int[] v, int n) {
        int[] runs = runs(v, n);
        if (runs == null) return null;
        String c = decodeRuns(runs);
        if (c != null) return c;
        int[] rev = new int[runs.length];
        // reversing keeps "first run is dark" only if the run count is odd; runs() always starts with a light run
        for (int i = 0; i < runs.length; i++) rev[i] = runs[runs.length - 1 - i];
        if (runs.length % 2 == 0) { int[] r2 = new int[rev.length + 1]; System.arraycopy(rev, 0, r2, 1, rev.length); r2[0] = 0; rev = r2; }
        return decodeRuns(rev);
    }

    /** Run lengths, always starting with a light run (possibly 0 wide): light, dark, light, dark… */
    static int[] runs(int[] v, int n) {
        if (n < 60) return null;
        // light smoothing, then a threshold halfway between the darkest and lightest parts of the middle of the line
        int[] s = new int[n];
        for (int i = 0; i < n; i++) s[i] = (v[Math.max(0, i - 1)] + 2 * v[i] + v[Math.min(n - 1, i + 1)]) / 4;
        int lo = 255, hi = 0;
        for (int i = n / 10; i < n - n / 10; i++) { lo = Math.min(lo, s[i]); hi = Math.max(hi, s[i]); }
        if (hi - lo < 40) return null;
        int th = (lo + hi) / 2;
        List<Integer> out = new ArrayList<Integer>();
        boolean dark = false;
        int len = 0;
        for (int i = 0; i < n; i++) {
            boolean d = s[i] < th;
            if (d == dark) len++;
            else { out.add(len); dark = d; len = 1; }
        }
        out.add(len);
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    /** runs[0] is light; dark runs are at odd indices. */
    static String decodeRuns(int[] runs) {
        for (int i = 1; i + 2 < runs.length; i += 2) {
            double m = (runs[i] + runs[i + 1] + runs[i + 2]) / 3.0;
            if (m < 1) continue;
            if (!even(runs, i, 3, m)) continue;
            if (runs[i - 1] < 2.5 * m && i - 1 != 0) continue; // quiet zone before the start guard
            String c = ean13(runs, i, m);
            if (c != null) return c;
            c = ean8(runs, i, m);
            if (c != null) return c;
        }
        return null;
    }

    static boolean even(int[] runs, int at, int count, double m) {
        for (int k = 0; k < count; k++) { double r = runs[at + k] / m; if (r < 0.5 || r > 1.6) return false; }
        return true;
    }

    /** Best digit for 4 runs: returns digit*2 + (1 if G-parity) or -1. */
    static int digit(int[] runs, int at, boolean right) {
        double sum = runs[at] + runs[at + 1] + runs[at + 2] + runs[at + 3];
        if (sum <= 0) return -1;
        double[] x = new double[4];
        for (int k = 0; k < 4; k++) x[k] = runs[at + k] * 7.0 / sum;
        double best = 99; int bd = -1;
        for (int d = 0; d < 10; d++) {
            double eL = 0, eG = 0;
            for (int k = 0; k < 4; k++) { eL += Math.abs(x[k] - L[d][k]); eG += Math.abs(x[k] - L[d][3 - k]); }
            if (eL < best) { best = eL; bd = d * 2; }
            if (!right && eG < best) { best = eG; bd = d * 2 + 1; }
        }
        return best <= MAX_DIGIT_ERROR ? bd : -1;
    }

    static String ean13(int[] runs, int i, double m) {
        if (i + 59 > runs.length) return null;
        StringBuilder left = new StringBuilder(), parity = new StringBuilder();
        int p = i + 3;
        double sum = 0;
        for (int d = 0; d < 6; d++, p += 4) {
            int g = digit(runs, p, false);
            if (g < 0) return null;
            left.append(g / 2); parity.append(g % 2);
            sum += runs[p] + runs[p + 1] + runs[p + 2] + runs[p + 3];
        }
        double mm = sum / 42.0;
        if (!even(runs, p, 5, mm)) return null; // middle guard
        p += 5;
        StringBuilder right = new StringBuilder();
        for (int d = 0; d < 6; d++, p += 4) {
            int g = digit(runs, p + 0, true);
            if (g < 0) return null;
            right.append(g / 2);
        }
        if (!even(runs, p, 3, mm)) return null; // end guard
        int first = Arrays.asList(FIRST).indexOf(parity.toString());
        if (first < 0) return null;
        String code = first + left.toString() + right;
        return checksum(code) ? code : null;
    }

    static String ean8(int[] runs, int i, double m) {
        if (i + 43 > runs.length) return null;
        StringBuilder code = new StringBuilder();
        int p = i + 3;
        double sum = 0;
        for (int d = 0; d < 4; d++, p += 4) {
            int g = digit(runs, p, true); // EAN-8 left digits are all L (same widths as R)
            if (g < 0) return null;
            code.append(g / 2);
            sum += runs[p] + runs[p + 1] + runs[p + 2] + runs[p + 3];
        }
        double mm = sum / 28.0;
        if (!even(runs, p, 5, mm)) return null;
        p += 5;
        for (int d = 0; d < 4; d++, p += 4) {
            int g = digit(runs, p, true);
            if (g < 0) return null;
            code.append(g / 2);
        }
        if (!even(runs, p, 3, mm)) return null;
        // must not be the start of a longer EAN-13 that failed
        return checksum(code.toString()) ? code.toString() : null;
    }

    /** EAN-8/12/13 check digit (weights 3/1 from the right, excluding the check digit). */
    static boolean checksum(String code) {
        if (code == null || !(code.length() == 8 || code.length() == 12 || code.length() == 13) || !code.matches("\\d+")) return false;
        int sum = 0;
        int n = code.length() - 1;
        for (int k = 0; k < n; k++) {
            int d = code.charAt(n - 1 - k) - '0';
            sum += d * (k % 2 == 0 ? 3 : 1);
        }
        return (10 - sum % 10) % 10 == code.charAt(n) - '0';
    }

    /** Normalise typed numbers: UPC-A (12 digits) becomes EAN-13 with a leading 0. */
    static String normalise(String typed) {
        String d = typed == null ? "" : typed.replaceAll("\\D", "");
        if (d.length() == 12 && checksum(d)) return "0" + d;
        return checksum(d) ? d : null;
    }

    /** Module pattern (true = bar) for an EAN-13, for tests. */
    static boolean[] modules13(String code) {
        List<Boolean> b = new ArrayList<Boolean>();
        add(b, new int[]{1, 1, 1}, true);
        String par = FIRST[code.charAt(0) - '0'];
        for (int k = 1; k <= 6; k++) {
            int d = code.charAt(k) - '0';
            int[] w = par.charAt(k - 1) == '0' ? L[d] : new int[]{L[d][3], L[d][2], L[d][1], L[d][0]};
            add(b, w, false);
        }
        add(b, new int[]{1, 1, 1, 1, 1}, false);
        for (int k = 7; k <= 12; k++) add(b, L[code.charAt(k) - '0'], true);
        add(b, new int[]{1, 1, 1}, true);
        boolean[] out = new boolean[b.size()];
        for (int i = 0; i < out.length; i++) out[i] = b.get(i);
        return out;
    }

    private static void add(List<Boolean> b, int[] widths, boolean startDark) {
        boolean dark = startDark;
        for (int w : widths) { for (int k = 0; k < w; k++) b.add(dark); dark = !dark; }
    }
}
