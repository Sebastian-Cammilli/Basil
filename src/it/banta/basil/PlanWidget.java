package it.banta.basil;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.*;

/** Home screen widget: today's (or tomorrow's) meals, one-tap "Log" per meal, calorie and protein progress. */
public class PlanWidget extends AppWidgetProvider {
    static final String TOGGLE = "it.banta.basil.WIDGET_TOGGLE", LOG = "it.banta.basil.WIDGET_LOG", WATER = "it.banta.basil.WIDGET_WATER";
    static final int[] ROWS = {R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4};
    static final int[] MEALS = {R.id.meal0, R.id.meal1, R.id.meal2, R.id.meal3, R.id.meal4};
    static final int[] LOGS = {R.id.log0, R.id.log1, R.id.log2, R.id.log3, R.id.log4};

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        try {
            if (TOGGLE.equals(a)) {
                Db db = Db.get(c);
                db.putCache("widget:tomorrow", "1".equals(db.cache("widget:tomorrow")) ? "0" : "1");
                updateAll(c);
            } else if (LOG.equals(a)) {
                log(c, i.getIntExtra("day", -1), i.getStringExtra("meal"));
            } else if (WATER.equals(a)) {
                // one glass = 250 ml, as in the app; also to Health Connect when allowed
                Prefs.ensureData(c);
                Prefs prefs = new Prefs(c);
                String key = Nutrition.dayKey(System.currentTimeMillis());
                int g = prefs.water(key) + 1;
                prefs.saveWater(key, g);
                Settings s = prefs.loadSettings();
                if (s.hcMeals) try { Health.writeWater(c, key, g); } catch (Throwable ignored) { }
                updateAll(c);
            }
        } catch (Throwable ignored) { }
    }

    /** Log one serving of a planned meal (also to Health Connect when allowed), then refresh. */
    static void log(Context c, int d, String meal) throws Exception {
        Prefs.ensureData(c);
        Prefs prefs = new Prefs(c);
        Plan plan = prefs.loadPlan();
        Settings s = prefs.loadSettings();
        if (plan == null || d < 0 || d > 6 || meal == null) return;
        for (Slot sl : plan.days.get(d)) {
            if (!sl.meal.equals(meal)) continue;
            Recipe r = Nutrition.recipe(sl);
            if (r == null) return;
            String ref = Nutrition.planRef(plan, d, meal);
            for (Nutrition.Entry e : prefs.foodLog()) if (ref.equals(e.ref)) { updateAll(c); return; }
            Nutrition.Entry e = Nutrition.fromRecipe(r, 1, meal, Nutrition.dayKey(plan.start + d * 86400000L), ref);
            prefs.addFood(e);
            if (s.hcMeals) Health.writeMeal(c, e);
        }
        updateAll(c);
    }

    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, PlanWidget.class));
            if (ids == null || ids.length == 0) return;
            m.updateAppWidget(ids, build(c));
        } catch (Throwable ignored) { }
    }

    static PendingIntent broadcast(Context c, String action, int code, int day, String meal) {
        Intent i = new Intent(c, PlanWidget.class).setAction(action).putExtra("day", day).putExtra("meal", meal);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static RemoteViews build(Context c) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        Intent open = new Intent(c, MainActivity.class);
        rv.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        rv.setOnClickPendingIntent(R.id.toggle, broadcast(c, TOGGLE, 900, -1, null));
        rv.setOnClickPendingIntent(R.id.water, broadcast(c, WATER, 901, -1, null));
        for (int k = 0; k < ROWS.length; k++) rv.setViewVisibility(ROWS[k], View.GONE);
        try {
            Prefs.ensureData(c);
            Prefs prefs = new Prefs(c);
            Plan plan = prefs.loadPlan();
            Settings s = prefs.loadSettings();
            boolean tomorrow = "1".equals(prefs.db().cache("widget:tomorrow"));
            long now = System.currentTimeMillis(), when = now + (tomorrow ? 86400000L : 0);
            rv.setTextViewText(R.id.toggle, tomorrow ? Tr.t("Tomorrow") + " ⇄" : Tr.t("Today") + " ⇄");
            SimpleDateFormat df = new SimpleDateFormat("EEE d MMM", Data.it ? Locale.ITALIAN : Locale.UK);
            rv.setTextViewText(R.id.title, "🌿 " + df.format(new Date(when)));
            int gl = prefs.water(Nutrition.dayKey(now));
            rv.setTextViewText(R.id.water, "💧 " + (gl * 250) + " ml +");

            // progress: eaten today vs target; tomorrow shows what's planned
            Health.Day hd = Health.available() && Health.connected(c) ? Health.cached(c, Nutrition.dayKey(when)) : null;
            Nutrition.Targets t = hd == null ? Nutrition.targets(s) : Nutrition.targets(s, hd.activeKcal, hd.exMinutes, hd.strength);
            int d = Reminders.dayIndex(plan, when);
            Nutrition.Nut n;
            String kcalFmt, protFmt;
            if (tomorrow) {
                n = plan != null && d >= 0 && d <= 6 ? Nutrition.day(plan, d, null) : new Nutrition.Nut();
                kcalFmt = Tr.t("Planned %d of %d kcal"); protFmt = Tr.t("Protein planned %d of %d g");
            } else {
                n = Nutrition.total(prefs.foodLog(), Nutrition.dayKey(now));
                kcalFmt = Tr.t("Eaten %d of %d kcal"); protFmt = Tr.t("Protein %d of %d g");
            }
            rv.setTextViewText(R.id.kcal_label, String.format(Locale.ROOT, kcalFmt, Math.round(n.kcal), t.kcal));
            rv.setProgressBar(R.id.kcal_bar, 100, (int) Math.min(100, Math.round(n.kcal * 100 / Math.max(1, t.kcal))), false);
            rv.setTextViewText(R.id.prot_label, String.format(Locale.ROOT, protFmt, Math.round(n.prot), Math.round(t.protMin)));
            rv.setProgressBar(R.id.prot_bar, 100, (int) Math.min(100, Math.round(n.prot * 100 / Math.max(1, t.protMin))), false);

            if (plan == null || d < 0 || d > 6) {
                rv.setTextViewText(R.id.empty, Tr.t("No plan for this week — tap to plan"));
                rv.setViewVisibility(R.id.empty, View.VISIBLE);
                return rv;
            }
            Set<String> logged = new HashSet<String>();
            if (!tomorrow) for (Nutrition.Entry e : prefs.foodLog()) if (e.ref != null) logged.add(e.ref);
            int row = 0;
            for (Slot sl : plan.days.get(d)) {
                if (row >= ROWS.length) break;
                Recipe r = sl.rid == null ? null : Data.BY_ID.get(sl.rid);
                if (r == null) continue;
                String text = Data.mealName(sl.meal) + " · " + (sl.skip ? Tr.t("skipped") : Data.name(r)) + (s.workLunch(d, sl.meal) && !sl.skip ? " 🥡" : "");
                rv.setViewVisibility(ROWS[row], View.VISIBLE);
                rv.setTextViewText(MEALS[row], text);
                String ref = Nutrition.planRef(plan, d, sl.meal);
                if (tomorrow || sl.skip) rv.setViewVisibility(LOGS[row], View.GONE);
                else if (logged.contains(ref)) {
                    rv.setViewVisibility(LOGS[row], View.VISIBLE);
                    rv.setTextViewText(LOGS[row], "✓");
                    rv.setOnClickPendingIntent(LOGS[row], PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                } else {
                    rv.setViewVisibility(LOGS[row], View.VISIBLE);
                    rv.setTextViewText(LOGS[row], Tr.t("Log"));
                    rv.setOnClickPendingIntent(LOGS[row], broadcast(c, LOG, 910 + row, d, sl.meal));
                }
                row++;
            }
            rv.setViewVisibility(R.id.empty, row == 0 ? View.VISIBLE : View.GONE);
            if (row == 0) rv.setTextViewText(R.id.empty, Tr.t(tomorrow ? "Nothing planned tomorrow" : "Nothing planned today"));
        } catch (Throwable e) {
            rv.setTextViewText(R.id.empty, Tr.t("Open Basil to see today's meals"));
            rv.setViewVisibility(R.id.empty, View.VISIBLE);
        }
        return rv;
    }
}
