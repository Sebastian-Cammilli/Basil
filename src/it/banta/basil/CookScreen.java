package it.banta.basil;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.AlarmClock;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Cook mode: one large, high-contrast step at a time, screen kept on, timers on every duration,
 * ticked-off progress, and ingredients beside the steps on wide screens.
 */
abstract class CookScreen extends EditorScreen {

    /** Running timers in Cook mode: what's left, "+1 min" and stop, updated every second. */
    void timerBar(LinearLayout col) {
        final java.util.Map<String, Long> all = Timers.all(this);
        if (all.isEmpty()) return;
        final LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(round(P.tint, 14, 0));
        bar.setPadding(dp(12), dp(6), dp(8), dp(6));
        final java.util.List<TextView> left = new java.util.ArrayList<TextView>();
        final java.util.List<Long> ends = new java.util.ArrayList<Long>();
        for (final java.util.Map.Entry<String, Long> e : all.entrySet()) {
            LinearLayout r = row();
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView lt = t("", 18, P.onTint, true);
            lt.setMinWidth(fdp(70));
            r.addView(lt);
            r.addView(t(e.getKey(), 13, P.onTint, false), weight());
            r.addView(smallButton("+1 min", new View.OnClickListener() {
                public void onClick(View v) { Timers.addMinute(CookScreen.this, e.getKey()); show(true); }
            }));
            r.addView(space(6));
            r.addView(smallButton("✕", new View.OnClickListener() {
                public void onClick(View v) { Timers.cancel(CookScreen.this, e.getKey()); show(true); }
            }));
            bar.addView(r);
            left.add(lt);
            ends.add(e.getValue());
        }
        col.addView(bar, topMargin(8));
        Runnable tick = new Runnable() {
            public void run() {
                if (!bar.isAttachedToWindow() && bar.getParent() == null) return;
                long now = System.currentTimeMillis();
                for (int i = 0; i < left.size(); i++) {
                    long s = Math.max(0, (ends.get(i) - now + 999) / 1000);
                    left.get(i).setText(s == 0 ? "⏰ 0:00" : String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60));
                }
                bar.postDelayed(this, 1000);
            }
        };
        tick.run();
    }


    void buildCook(LinearLayout col) {
        final Recipe r = Data.BY_ID.get(cookRid);
        if (r == null) { cookRid = null; show(false); return; }
        final List<String> steps = Data.steps(r);
        if (steps.isEmpty()) { cookRid = null; show(false); return; }
        cookStep = Math.max(0, Math.min(cookStep, steps.size() - 1));
        final double scale = scaleOverride > 0 ? scaleOverride : detailServings / 2.0;
        // high contrast regardless of theme
        final int bg = P.dark ? 0xFF000000 : 0xFFFFFFFF, fg = P.dark ? 0xFFFFFFFF : 0xFF111111;
        col.setBackgroundColor(bg);
        content.setBackgroundColor(bg);

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView x = t("✕", 22, fg, true);
        x.setPadding(dp(4), dp(6), dp(16), dp(6));
        x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cookRid = null; show(false); } });
        top.addView(x);
        TextView ttl = t(Data.name(r), 17, fg, true);
        ttl.setSingleLine(true);
        ttl.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(ttl, weight());
        top.addView(t((cookStep + 1) + " / " + steps.size(), 15, P.primary, true));
        if (!wide()) {
            // tabletop layout: step and timers on top, ingredients and big buttons below (Fold half-open on the counter)
            final boolean split = getSharedPreferences("basil", MODE_PRIVATE).getBoolean("cookSplit", false);
            TextView sp = t(split ? "⬓" : "⬒", 22, split ? P.primary : fg, true);
            sp.setPadding(dp(16), dp(6), dp(4), dp(6));
            sp.setContentDescription(tr("Split layout"));
            sp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    getSharedPreferences("basil", MODE_PRIVATE).edit().putBoolean("cookSplit", !split).apply();
                    toast(!split ? tr("Split layout: step on top, ingredients below") : tr("Single column"));
                    show(false);
                }
            });
            top.addView(sp);
        }
        col.addView(top);
        timerBar(col);

        // progress: one segment per step, filled when done
        LinearLayout prog = row();
        for (int i = 0; i < steps.size(); i++) {
            View seg = new View(this);
            int c = doneSteps.contains(i) ? P.primary : i == cookStep ? Pal.blend(P.primary, bg, 0.5f) : (P.dark ? 0xFF333333 : 0xFFDDDDDD);
            seg.setBackground(round(c, 3, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(6), 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            prog.addView(seg, lp);
        }
        col.addView(prog, topMargin(10));

        LinearLayout stepCol = col, ingCol = null;
        final boolean splitLayout = !wide() && getSharedPreferences("basil", MODE_PRIVATE).getBoolean("cookSplit", false);
        if (wide()) {
            LinearLayout two = row();
            ingCol = new LinearLayout(this);
            ingCol.setOrientation(LinearLayout.VERTICAL);
            stepCol = new LinearLayout(this);
            stepCol.setOrientation(LinearLayout.VERTICAL);
            two.addView(ingCol, new LinearLayout.LayoutParams(0, -2, 0.38f));
            two.addView(space(24));
            two.addView(stepCol, new LinearLayout.LayoutParams(0, -2, 0.62f));
            col.addView(two, topMargin(16));
            ingCol.addView(t(tr("Ingredients"), 18, fg, true));
            for (Item it : r.items) {
                Ing g = Data.ING.get(it.id);
                final String key = it.id;
                final TextView li = t(Data.qty(it.qty * scale, g.unit) + "  " + Data.name(g), 18, fg, false);
                li.setPadding(0, dp(8), 0, dp(8));
                styleChecked(li, li, doneIngs.contains(key));
                li.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (doneIngs.contains(key)) doneIngs.remove(key); else doneIngs.add(key);
                        styleChecked(li, li, doneIngs.contains(key));
                    }
                });
                ingCol.addView(li);
            }
        }

        final int idx = cookStep;
        final String text = Data.step(steps.get(idx), scale * 2);
        boolean done = doneSteps.contains(idx);
        TextView big = t(text, 26, done ? P.sub : fg, false);
        big.setLineSpacing(dp(4), 1f);
        big.setPadding(0, dp(20), 0, dp(12));
        stepCol.addView(big);
        final boolean last = idx == steps.size() - 1;
        final Runnable goNext = new Runnable() {
            public void run() {
                doneSteps.add(idx);
                if (!last) { cookStep++; show(false); return; }
                final Recipe rr = r;
                cookRid = null;
                show(false);
                confirm(tr("Enjoy your meal!"), tr("Log a portion to Nutrition now?"), tr("Log it"), new Runnable() {
                    public void run() { nu.eatenDialog(prefs.foodLog(), rr, null, Nutrition.dayKey(System.currentTimeMillis()), rr.id); }
                });
            }
        };
        final Runnable goBack = new Runnable() { public void run() { if (cookStep > 0) { cookStep--; show(false); } } };
        // messy hands: tap the left third of the step to go back, the rest to go on; swipe works too; long-press ticks it
        handsFree(big, goBack, goNext, new Runnable() { public void run() { toggleStep(idx); } });
        handsFree(col, goBack, goNext, null);

        List<Integer> times = Data.stepTimes(text);
        if (!times.isEmpty()) {
            FlowLayout tf = new FlowLayout(this, dp(10));
            for (final int mins : times) {
                TextView tb = t("⏱  " + timeLabel(mins), 20, P.onPrimary, true);
                tb.setPadding(dp(18), dp(12), dp(18), dp(12));
                tb.setBackground(ripple(P.primary, 26));
                tb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { startTimer(mins, Data.name(r) + " · " + tr("step") + " " + (idx + 1)); }
                });
                tf.addView(tb);
            }
            stepCol.addView(tf, topMargin(4));
        }

        if (splitLayout) {
            View div = new View(this);
            div.setBackgroundColor(P.dark ? 0xFF333333 : 0xFFDDDDDD);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, dp(2));
            dl.topMargin = dp(16); dl.bottomMargin = dp(8);
            stepCol.addView(div, dl);
            FlowLayout ings = new FlowLayout(this, dp(8));
            for (Item it : r.items) {
                Ing g = Data.ING.get(it.id);
                final String key = it.id;
                final TextView li = t(Data.qty(it.qty * scale, g.unit) + " " + Data.name(g), 16, fg, false);
                li.setPadding(dp(12), dp(8), dp(12), dp(8));
                li.setBackground(round(P.dark ? 0xFF1E1E1E : 0xFFF2F2F2, 14, 0));
                styleChecked(li, li, doneIngs.contains(key));
                li.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (doneIngs.contains(key)) doneIngs.remove(key); else doneIngs.add(key);
                        styleChecked(li, li, doneIngs.contains(key));
                    }
                });
                ings.addView(li);
            }
            stepCol.addView(ings);
        }

        // big navigation
        LinearLayout nav = row();
        TextView prev = bigButton("‹  " + tr("Back"), false);
        prev.setEnabled(idx > 0);
        prev.setAlpha(idx > 0 ? 1f : 0.4f);
        prev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { goBack.run(); } });
        nav.addView(prev, new LinearLayout.LayoutParams(0, -2, 1f));
        nav.addView(space(12));
        TextView next = bigButton(last ? "✓  " + tr("Finish") : (done ? tr("Next") : "✓  " + tr("Done, next")) + "  ›", true);
        next.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { goNext.run(); } });
        nav.addView(next, new LinearLayout.LayoutParams(0, -2, 1.4f));
        stepCol.addView(nav, topMargin(28));
        stepCol.addView(t(tr("Tap the right of the step (or swipe left) to go on, the left to go back; long-press to tick it. The screen stays on."), 12, P.sub, false), topMargin(12));
    }

    /** Tap zones and swipes for cooking with wet or oily hands. Taps only on the view itself when onLong is set. */
    void handsFree(final View v, final Runnable back, final Runnable next, final Runnable onLong) {
        final float slop = dp(80);
        final float[] down = new float[2];
        final long[] at = new long[1];
        final boolean[] longFired = new boolean[1];
        final Runnable longPress = new Runnable() { public void run() { longFired[0] = true; if (onLong != null) { onLong.run(); v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); } } };
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0] = e.getX(); down[1] = e.getY(); at[0] = e.getEventTime(); longFired[0] = false;
                        if (onLong != null) view.postDelayed(longPress, 600);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getX() - down[0]) > dp(12) || Math.abs(e.getY() - down[1]) > dp(12)) view.removeCallbacks(longPress);
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        view.removeCallbacks(longPress);
                        if (longFired[0]) return true;
                        float dx = e.getX() - down[0], dy = e.getY() - down[1];
                        if (Math.abs(dx) > slop && Math.abs(dx) > 1.5f * Math.abs(dy)) { if (dx < 0) next.run(); else back.run(); return true; }
                        if (onLong != null && Math.abs(dx) < dp(12) && Math.abs(dy) < dp(12)) {
                            if (down[0] < view.getWidth() / 3f) back.run(); else next.run();
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        view.removeCallbacks(longPress);
                        return true;
                }
                return false;
            }
        });
    }

    void toggleStep(int i) {
        if (doneSteps.contains(i)) doneSteps.remove(i); else doneSteps.add(i);
        show(true);
    }

    TextView bigButton(String label, boolean primary) {
        TextView b = t(label, 19, primary ? P.onPrimary : P.text, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(18), dp(12), dp(18));
        b.setMinHeight(fdp(60));
        b.setBackground(primary ? ripple(P.primary, 18) : ripple(P.dark ? 0xFF222222 : 0xFFEEEEEE, 18));
        return b;
    }
}
