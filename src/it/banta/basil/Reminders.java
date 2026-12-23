package it.banta.basil;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.*;

/** Evening prep and dinner reminders. Also reschedules after reboot/update. */
public class Reminders extends BroadcastReceiver {
    static final String PREP = "it.banta.basil.PREP", DINNER = "it.banta.basil.DINNER", LEAD = "it.banta.basil.LEAD";
    /** Notification buttons: log tonight's dinner as eaten; remind again in 30 minutes (and the alarm that does it). */
    static final String EATEN = "it.banta.basil.EATEN", SNOOZE = "it.banta.basil.SNOOZE", SNOOZED = "it.banta.basil.SNOOZED";
    static final String CHANNEL = "reminders";

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        try {
            if (EATEN.equals(a)) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                nm.cancel(intent.getIntExtra("id", 2));
                Plan p = new Prefs(c).loadPlan();
                int d = dayIndex(p, System.currentTimeMillis());
                PlanWidget.log(c, d, "D");
                return;
            }
            if (SNOOZE.equals(a)) {
                int id = intent.getIntExtra("id", 2);
                ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id);
                Intent again = new Intent(c, Reminders.class).setAction(SNOOZED).putExtra("id", id)
                        .putExtra("title", intent.getStringExtra("title")).putExtra("text", intent.getStringExtra("text"));
                PendingIntent pi = PendingIntent.getBroadcast(c, 60 + id, again, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 30 * 60000L, pi);
                return;
            }
            if (SNOOZED.equals(a)) {
                Prefs.ensureData(c);
                notify(c, intent.getIntExtra("id", 2), intent.getStringExtra("title"), intent.getStringExtra("text"));
                return;
            }
            if (LEAD.equals(a)) {
                Prefs.ensureData(c);
                String key = intent.getStringExtra("key");
                Db db = Db.get(c);
                if (key != null && db.cache("lead:" + key) == null) {
                    db.putCache("lead:" + key, "1");
                    notify(c, 3, intent.getStringExtra("title"), intent.getStringExtra("text"));
                }
            } else if (PREP.equals(a) || DINNER.equals(a)) {
                Prefs.ensureData(c);
                String text = PREP.equals(a) ? prepText(c) : dinnerText(c);
                if (text != null) notify(c, PREP.equals(a) ? 1 : 2,
                        Tr.t(PREP.equals(a) ? "Prep for tomorrow" : "Dinner tonight"), text);
            }
        } catch (Throwable ignored) { }
        schedule(c);
        PlanWidget.updateAll(c);
    }

    static void schedule(Context c) {
        try {
            Settings s = new Prefs(c).loadSettings();
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            set(c, am, PREP, 41, s.remindPrep, s.prepTime);
            set(c, am, DINNER, 42, s.remindDinner, s.dinnerTime);
            scheduleLead(c, am, s);
        } catch (Throwable ignored) { }
    }

    private static void set(Context c, AlarmManager am, String action, int code, boolean on, int minutes) {
        Intent i = new Intent(c, Reminders.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if (!on) return;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minutes / 60);
        cal.set(Calendar.MINUTE, minutes % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 30000) cal.add(Calendar.DAY_OF_MONTH, 1);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
    }

    /** Next daily reminder (prep or dinner) after now, or 0 if both are off. */
    static long nextAt(Settings s, long now) {
        long best = 0;
        int[][] r = {{s.remindPrep ? 1 : 0, s.prepTime}, {s.remindDinner ? 1 : 0, s.dinnerTime}};
        for (int[] x : r) {
            if (x[0] == 0) continue;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);
            cal.set(Calendar.HOUR_OF_DAY, x[1] / 60); cal.set(Calendar.MINUTE, x[1] % 60); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= now + 30000) cal.add(Calendar.DAY_OF_MONTH, 1);
            if (best == 0 || cal.getTimeInMillis() < best) best = cal.getTimeInMillis();
        }
        return best;
    }

    /** When a meal is usually eaten, in minutes after midnight. */
    static int mealMinutes(String meal) {
        switch (meal.charAt(0)) {
            case 'B': return 8 * 60;
            case 'A': return 10 * 60 + 30;
            case 'L': return 13 * 60;
            case 'E': return 17 * 60;
            default: return 20 * 60;
        }
    }

    /** A planned meal that needs work hours in advance (soaking, marinating, overnight oats, thawing). */
    static final class LeadEvent {
        long at;
        String key, title, text;
    }

    /** Next advance-prep moment in the current plan: 8–12 h before the meal for overnight jobs, lead + 30 min for shorter rests. */
    static LeadEvent nextLead(Context c, Plan p, Settings s, long now) {
        if (p == null || p.start <= 0) return null;
        Db db = Db.get(c);
        LeadEvent best = null;
        for (int d = 0; d < 7; d++) {
            for (Slot sl : p.days.get(d)) {
                if (sl.rid == null || sl.skip || sl.cooked) continue;
                Recipe r = Data.BY_ID.get(sl.rid);
                if (r == null) continue;
                int lead;
                String what;
                if (sl.freezer) {
                    lead = 12;
                    what = String.format(Tr.t("Move %s from the freezer to the fridge to thaw."), Data.name(r));
                } else {
                    if (Kitchen.fromEarlier(p, d, sl)) continue;
                    int[] at = new int[1];
                    lead = Data.leadHours(r, at);
                    if (lead <= 0) continue;
                    String step = at[0] >= 0 ? Data.step(Data.steps(r).get(at[0]), (double) s.servings(d, sl)) : "";
                    what = step.length() > 160 ? step.substring(0, 157) + "…" : step;
                }
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(p.start);
                cal.add(Calendar.DAY_OF_MONTH, d);
                int mm = mealMinutes(sl.meal);
                cal.set(Calendar.HOUR_OF_DAY, mm / 60); cal.set(Calendar.MINUTE, mm % 60); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
                long meal = cal.getTimeInMillis();
                long ahead = lead >= 8 ? Math.min(12, Math.max(8, lead)) * 3600000L : lead * 3600000L + 1800000L;
                long at = meal - ahead;
                // no reminders in the middle of the night: move 23:00–07:00 to 22:00 the evening before
                Calendar a = Calendar.getInstance(); a.setTimeInMillis(at);
                int h = a.get(Calendar.HOUR_OF_DAY);
                if (h >= 23 || h < 7) {
                    if (h < 7) a.add(Calendar.DAY_OF_MONTH, -1);
                    a.set(Calendar.HOUR_OF_DAY, 22); a.set(Calendar.MINUTE, 0);
                    at = a.getTimeInMillis();
                }
                if (at < now - 60000 || meal < now) continue;
                String key = Nutrition.dayKey(meal) + ":" + sl.meal + ":" + r.id;
                if (db.cache("lead:" + key) != null) continue;
                if (best == null || at < best.at) {
                    best = new LeadEvent();
                    best.at = Math.max(at, now + 5000);
                    best.key = key;
                    best.title = String.format(Tr.t("Get ahead for %s: %s"), Data.mealName(sl.meal).toLowerCase(Locale.ROOT) + " " + Data.day(d).toLowerCase(Locale.ROOT), Data.name(r));
                    best.text = what;
                }
            }
        }
        return best;
    }

    static void scheduleLead(Context c, AlarmManager am, Settings s) {
        Intent base = new Intent(c, Reminders.class).setAction(LEAD);
        PendingIntent old = PendingIntent.getBroadcast(c, 43, base, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(old);
        if (!s.remindLead) return;
        try { Prefs.ensureData(c); } catch (Exception e) { return; }
        LeadEvent ev = nextLead(c, new Prefs(c).loadPlan(), s, System.currentTimeMillis());
        if (ev == null) return;
        Intent i = new Intent(c, Reminders.class).setAction(LEAD).putExtra("key", ev.key).putExtra("title", ev.title).putExtra("text", ev.text);
        PendingIntent pi = PendingIntent.getBroadcast(c, 43, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.at, pi);
    }

    /** Index (0–6) of the given moment within the plan's week, or -1. */
    static int dayIndex(Plan p, long now) {
        if (p == null || p.start <= 0) return -1;
        Calendar a = Calendar.getInstance(); a.setTimeInMillis(p.start);
        a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0);
        Calendar b = Calendar.getInstance(); b.setTimeInMillis(now);
        b.set(Calendar.HOUR_OF_DAY, 0); b.set(Calendar.MINUTE, 0); b.set(Calendar.SECOND, 0); b.set(Calendar.MILLISECOND, 0);
        return (int) Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0);
    }

    static String prepText(Context c) {
        Prefs prefs = new Prefs(c);
        Plan p = prefs.loadPlan();
        Settings s = prefs.loadSettings();
        int t = dayIndex(p, System.currentTimeMillis()) + 1;
        if (p == null || t < 0 || t > 6) return null;
        List<String> lines = new ArrayList<String>();
        Set<String> thaw = new LinkedHashSet<String>();
        for (Slot sl : p.days.get(t)) {
            if (sl.rid == null || sl.skip || sl.cooked) continue;
            Recipe r = Data.BY_ID.get(sl.rid);
            if (r == null) continue;
            if (sl.srcDay >= 0) {
                if (sl.meal.equals("L") && s.workLunch(t, "L")) lines.add("🍱 " + String.format(Tr.t("Pack an extra portion of %s"), Data.name(r)));
                continue;
            }
            if (sl.freezer) thaw.add(String.format(Tr.t("a freezer portion of %s"), Data.name(r)));
            else for (Item it : r.items) {
                Ing g = Data.ING.get(it.id);
                if (g.cat.equals("Frozen") && !it.id.startsWith("rm_")) thaw.add(Data.name(g).toLowerCase(Locale.ROOT));
            }
            if (sl.meal.equals("L") && s.workLunch(t, "L")) {
                int[] bi = Planner.batchInfo(p, t, sl);
                if (bi != null && bi[0] == t)
                    lines.add("🍲 " + String.format(Tr.t("Batch-cook tonight: %d portions of %s"), (bi[1] - bi[0] + 1) * s.workLunches, Data.name(r)));
                else if (bi != null) lines.add("🥡 " + String.format(Tr.t("Pack a portion of your batch: %s"), Data.name(r)));
                else if (sl.leftover) lines.add("🥡 " + String.format(Tr.t("Pack tonight's leftovers for lunch: %s"), Data.name(r)));
                else lines.add("🥡 " + String.format(Tr.t("Prepare tomorrow's packed lunch: %s"), Data.name(r)));
            }
            if (sl.meal.equals("A") && s.workLunch(t, "A")) lines.add("🍎 " + String.format(Tr.t("Pack your morning snack: %s"), Data.name(r)));
        }
        if (!thaw.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String x : thaw) { if (sb.length() > 0) sb.append(", "); sb.append(x); }
            lines.add("❄️ " + String.format(Tr.t("Move to the fridge to thaw: %s"), sb));
        }
        if (lines.isEmpty()) return null;
        StringBuilder out = new StringBuilder();
        for (String l : lines) { if (out.length() > 0) out.append('\n'); out.append(l); }
        return out.toString();
    }

    static String dinnerText(Context c) {
        Prefs prefs = new Prefs(c);
        Plan p = prefs.loadPlan();
        Settings s = prefs.loadSettings();
        prefs.applyKitchen(s);
        int d = dayIndex(p, System.currentTimeMillis());
        if (p == null || d < 0 || d > 6) return null;
        for (Slot sl : p.days.get(d)) {
            if (!sl.meal.equals("D") || sl.rid == null || sl.skip || sl.cooked) continue;
            Recipe r = Data.BY_ID.get(sl.rid);
            if (r == null) return null;
            String t = sl.srcDay >= 0 || sl.leftover || sl.freezer ? String.format(Tr.t("Reheat: %s"), Data.name(r)) : Data.name(r) + " · " + r.time + " min";
            if (sl.extra > 0) t += "\n🍱 " + String.format(Tr.t("Cook extra: %d portions for later in the week"), sl.extra);
            if (!s.fridgeUrgent.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (String id : s.fridgeUrgent) { Ing g = Data.ING.get(id); if (g == null) continue; if (sb.length() > 0) sb.append(", "); sb.append(Data.name(g).toLowerCase(Locale.ROOT)); }
                t += "\n🧊 " + String.format(Tr.t("Use soon: %s"), sb);
            }
            return t;
        }
        return null;
    }

    static void notify(Context c, int id, String title, String text) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, Tr.t("Meal reminders"), NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true);
        if (id == 2) {
            Intent e = new Intent(c, Reminders.class).setAction(EATEN).putExtra("id", id);
            b.addAction(new Notification.Action.Builder(null, Tr.t("Log as eaten"),
                    PendingIntent.getBroadcast(c, 70, e, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        }
        Intent z = new Intent(c, Reminders.class).setAction(SNOOZE).putExtra("id", id).putExtra("title", title).putExtra("text", text);
        b.addAction(new Notification.Action.Builder(null, Tr.t("Snooze 30 min"),
                PendingIntent.getBroadcast(c, 80 + id, z, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        nm.notify(id, b.build());
    }
}
