package it.banta.basil;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import java.util.*;

/** Visual helpers: recipe thumbnails, gradients and a progress ring. */
final class Look {
    private Look() { }

    static boolean has(Recipe r, String... ids) {
        for (Item it : r.items) for (String id : ids) if (it.id.equals(id)) return true;
        return false;
    }

    static boolean name(Recipe r, String... words) {
        String n = (r.name + " " + Data.name(r)).toLowerCase(Locale.ROOT);
        for (String w : words) if (n.contains(w)) return true;
        return false;
    }

    /** A food emoji that fits the dish. */
    /** Newer food emoji are missing on older phones: a plain plate instead of an empty box. */
    static String emoji(Recipe r) {
        String e = pickEmoji(r);
        return new Paint().hasGlyph(e) ? e : "🍽";
    }

    private static String pickEmoji(Recipe r) {
        if (name(r, "pizza", "focaccia")) return "🍕";
        if (name(r, "sushi", "poke", "onigiri")) return "🍣";
        if (name(r, "burger")) return "🍔";
        if (name(r, "taco", "wrap", "burrito", "quesadilla", "piadina")) return "🌯";
        if (name(r, "pancake", "crêpe", "crepe")) return "🥞";
        if (name(r, "toast", "bruschett", "sandwich", "panino", "tramezzin")) return "🥪";
        if (name(r, "soup", "zuppa", "minestr", "brodo", "ribollita", "vellutata", "pasta e fagioli", "broth")) return "🍲";
        if (name(r, "curry", "dal", "dhal", "masala", "korma", "aloo")) return "🍛";
        if (name(r, "salad", "insalat", "panzanella", "caprese", "slaw")) return "🥗";
        if (name(r, "risotto", "fried rice", "rice salad", "insalata di riso", "pilaf", "paella", "spanakorizo", "gyeran", "mujaddara", "bibimbap")) return "🍚";
        if (name(r, "noodle", "ramen", "udon", "soba", "pad thai", "spaghetti di riso")) return "🍜";
        if (name(r, "shakshuka", "frittata", "omelette", "eggs", "uova", "egg ")) return "🍳";
        if (name(r, "porridge", "oats", "overnight", "granola", "muesli", "chia")) return "🥣";
        boolean light = r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0;
        if (light && name(r, "yogurt", "yoghurt", "smoothie", "parfait")) return "🥛";
        if (name(r, "rice cake", "gallett")) return "🍘";
        if (name(r, "egg muffin", "muffin di uova")) return "🧁";
        if (name(r, "cake", "torta", "muffin", "biscott", "cookie", "brownie", "ciambell")) return "🍰";
        if (name(r, "chocolate", "cioccolat", "cocoa")) return "🍫";
        if (has(r, "spaghetti", "penne", "tagliatelle", "orecchiette", "lasagne_sheets", "gnocchi", "rm_tortellini", "rm_lasagne", "orzo")
                || name(r, "pasta", "lasagn", "gnocchi", "tortellini", "carbonara", "amatriciana")) return "🍝";
        if (has(r, "prawns", "mussels")) return "🦐";
        if (has(r, "salmon", "cod", "sea_bream", "tuna_tin", "anchovies", "rm_fishfingers")) return "🐟";
        if (has(r, "chicken_breast", "chicken_thigh", "drumsticks", "turkey", "rm_chicken")) return "🍗";
        if (has(r, "beef_mince", "beef_stew", "beef_steak", "pork_loin", "sausage")) return "🥩";
        if (has(r, "egg") && r.meals.indexOf('B') >= 0) return "🍳";
        if (has(r, "chickpeas", "cannellini", "black_beans", "lentils_tin", "red_lentils", "borlotti")) return "🫘";
        if (has(r, "tofu")) return "🥢";
        if (has(r, "couscous", "farro", "quinoa", "polenta")) return "🥙";
        if (r.meals.indexOf('A') >= 0 || r.meals.indexOf('E') >= 0) {
            if (has(r, "apple", "pear", "banana", "orange", "berries")) return "🍎";
            if (has(r, "almonds", "walnuts", "peanut_butter")) return "🥜";
            return "🥨";
        }
        if (has(r, "bread", "fette", "wraps")) return "🥪";
        return "🥦";
    }

    static final int[] TINTS = {0xFFFFE3D3, 0xFFFFF1C9, 0xFFDDF2D8, 0xFFD6ECF7, 0xFFEEDDF6, 0xFFFBD9E2};

    /** Soft tile colour from the dish, adapted to the theme. */
    static int tileColor(Recipe r, Pal P) {
        int c = TINTS[Math.abs(r.id.hashCode()) % TINTS.length];
        return P.dark ? Pal.blend(c, P.card, 0.82f) : c;
    }

    static TextView thumb(Ui a, Recipe r, int sizeDp) {
        TextView t = new TextView(a);
        t.setText(emoji(r));
        t.setGravity(Gravity.CENTER);
        t.setTextSize(sizeDp * 0.48f);
        t.setBackground(a.round(tileColor(r, a.P), Math.round(sizeDp * 0.3f), 0));
        t.setLayoutParams(new android.widget.LinearLayout.LayoutParams(a.dp(sizeDp), a.dp(sizeDp)));
        return t;
    }

    static GradientDrawable gradient(Pal P, int radiusPx) {
        int a = P.dark ? Pal.blend(P.swatch, 0xFF000000, 0.15f) : P.swatch;
        int b = P.dark ? Pal.blend(P.swatch, 0xFF000000, 0.55f) : Pal.blend(P.swatch, 0xFF0B1A10, 0.45f);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a, b});
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Circular progress with a big number in the middle. */
    static final class Ring extends View {
        float frac; int track, fill, text, sub; String big, small;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float d;
        Ring(Context c, float frac, int track, int fill, int text, int sub, String big, String small) {
            super(c);
            this.frac = frac; this.track = track; this.fill = fill; this.text = text; this.sub = sub; this.big = big; this.small = small;
            d = c.getResources().getDisplayMetrics().density;
        }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h), sw = s * 0.09f;
            RectF r = new RectF((w - s) / 2 + sw, (h - s) / 2 + sw, (w + s) / 2 - sw, (h + s) / 2 - sw);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(track);
            cv.drawArc(r, 0, 360, false, p);
            p.setColor(fill);
            float f = Math.max(0, Math.min(1, frac));
            if (f > 0) cv.drawArc(r, -90, 360 * f, false, p);
            if (frac > 1) {
                p.setAlpha(140);
                cv.drawArc(r, -90, 360 * Math.min(1, frac - 1), false, p);
                p.setAlpha(255);
            }
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(text);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextSize(s * 0.22f);
            cv.drawText(big, w / 2, h / 2 + s * 0.05f, p);
            p.setTypeface(Typeface.DEFAULT);
            p.setColor(sub);
            p.setTextSize(s * 0.095f);
            cv.drawText(small, w / 2, h / 2 + s * 0.2f, p);
        }
    }
}
