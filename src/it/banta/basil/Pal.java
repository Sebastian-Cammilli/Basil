package it.banta.basil;

/** Colour palette for the current theme. */
final class Pal {
    static final String[] ACCENT_NAMES = {"Basil", "Tomato", "Ocean", "Aubergine", "Saffron"};
    static final int[] ACCENTS = {0xFF2F6B3A, 0xFFB3402F, 0xFF1F5F8B, 0xFF6A3E7C, 0xFF9A6410};

    final boolean dark;
    final int primary, primaryDark, tint, onPrimary, onTint, bg, card, text, sub, line, warn, warnBg, gold, swatch;

    Pal(int accent, boolean dark) {
        this.dark = dark;
        int base = ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, accent))];
        swatch = base;
        if (!dark) {
            bg = 0xFFF5F6F0; card = 0xFFFFFFFF; text = 0xFF1E2A1F; sub = 0xFF667064; line = 0xFFE1E4DA;
            primary = base; primaryDark = blend(base, 0xFF000000, 0.25f);
            tint = blend(base, 0xFFFFFFFF, 0.86f); onPrimary = 0xFFFFFFFF; onTint = primaryDark;
            warn = 0xFFB3261E; warnBg = 0xFFFBE9E7; gold = 0xFFC99A06;
        } else {
            bg = 0xFF121412; card = 0xFF1C1F1C; text = 0xFFE6E8E3; sub = 0xFFA0A69C; line = 0xFF2E332D;
            primary = blend(base, 0xFFFFFFFF, 0.45f); primaryDark = blend(base, 0xFFFFFFFF, 0.6f);
            tint = blend(base, card, 0.62f); onPrimary = 0xFF111311; onTint = blend(base, 0xFFFFFFFF, 0.7f);
            warn = 0xFFF2B8B5; warnBg = 0xFF3A1F1E; gold = 0xFFE8C25A;
        }
    }

    static int blend(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
