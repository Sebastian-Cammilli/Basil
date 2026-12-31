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
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import java.util.Map;
import java.util.TreeMap;

/**
 * Kitchen timers started from recipe steps. A counting-down notification while running, and an alarm-sound
 * notification when done. Uses exact alarms when the system allows them (USE_EXACT_ALARM on Android 13+; the Google
 * Play version can't have that permission and asks for "Alarms & reminders" instead). Without either, the timer still
 * rings on time while Basil is running and may be a few minutes late when it isn't.
 */
public class Timers extends BroadcastReceiver {
    static final String DONE = "it.banta.basil.TIMER_DONE", CANCEL = "it.banta.basil.TIMER_CANCEL", ADD1 = "it.banta.basil.TIMER_ADD1";

    /** Running timers, label → end time, so Cook mode can show them and "+1 min" can move them. */
    static android.content.SharedPreferences running(Context c) { return c.getSharedPreferences("basil_timers", Context.MODE_PRIVATE); }

    static Map<String, Long> all(Context c) {
        Map<String, Long> m = new TreeMap<String, Long>();
        long now = System.currentTimeMillis();
        for (Map.Entry<String, ?> e : running(c).getAll().entrySet())
            if (e.getValue() instanceof Long && (Long) e.getValue() > now - 60000) m.put(e.getKey(), (Long) e.getValue());
        return m;
    }

    /** One more minute on a running timer (or a minute more after it rang). */
    static void addMinute(Context c, String label) {
        Long end = all(c).get(label);
        long base = end == null || end < System.currentTimeMillis() ? System.currentTimeMillis() : end;
        startAt(c, base + 60000L, label);
    }

    static void cancel(Context c, String label) {
        int id = idFor(label);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi(c, DONE, id, label));
        dropLocal(am, id);
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id);
        running(c).edit().remove(label).apply();
    }
    static final String RUNNING = "timers_running", RINGING = "timers_done";

    static int idFor(String label) { return 5000 + (label.hashCode() & 0xFFF); }

    static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    static void channels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel run = new NotificationChannel(RUNNING, Tr.t("Running timers"), NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);
        nm.createNotificationChannel(run);
        NotificationChannel done = new NotificationChannel(RINGING, Tr.t("Timer finished"), NotificationManager.IMPORTANCE_HIGH);
        done.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        done.enableVibration(true);
        done.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 600});
        nm.createNotificationChannel(done);
    }

    static PendingIntent pi(Context c, String action, int id, String label) {
        Intent i = new Intent(c, Timers.class).setAction(action).putExtra("id", id).putExtra("label", label);
        return PendingIntent.getBroadcast(c, id + (CANCEL.equals(action) ? 100000 : ADD1.equals(action) ? 200000 : 0), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean precise(Context c) {
        return Build.VERSION.SDK_INT < 31 || ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
    }

    /** Exact alarms that live only as long as the app process: they need no permission. */
    private static final Map<Integer, AlarmManager.OnAlarmListener> LOCAL = new java.util.HashMap<Integer, AlarmManager.OnAlarmListener>();

    private static void dropLocal(AlarmManager am, int id) {
        AlarmManager.OnAlarmListener l = LOCAL.remove(id);
        if (l != null) am.cancel(l);
    }

    /** Starts (or restarts) a labelled timer. Returns false if notifications are blocked. */
    static boolean start(Context c, int minutes, String label) { return startAt(c, System.currentTimeMillis() + minutes * 60000L, label); }

    static boolean startAt(Context c, long end, String label) {
        channels(c);
        int id = idFor(label);
        running(c).edit().putLong(label, end).apply();
        int minutes = (int) Math.max(1, Math.round((end - System.currentTimeMillis()) / 60000.0));
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent done = pi(c, DONE, id, label);
        dropLocal(am, id);
        if (precise(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, done);
        else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, done);   // the safety net if Basil is closed
            final Context app = c.getApplicationContext();
            final PendingIntent net = done;
            final int fid = id;
            final String fl = label;
            AlarmManager.OnAlarmListener l = new AlarmManager.OnAlarmListener() {
                public void onAlarm() {
                    LOCAL.remove(fid);
                    ((AlarmManager) app.getSystemService(Context.ALARM_SERVICE)).cancel(net);
                    ring(app, fid, fl);
                }
            };
            LOCAL.put(id, l);
            am.setExact(AlarmManager.RTC_WAKEUP, end, "basil-timer", l, new android.os.Handler(android.os.Looper.getMainLooper()));
        }
        if (!canNotify(c)) return false;
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, RUNNING)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏱ " + label)
                .setContentText(String.format(Tr.t("%d min timer"), minutes))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(end)
                .setShowWhen(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, Tr.t("+1 min"), pi(c, ADD1, id, label)).build())
                .addAction(new Notification.Action.Builder(null, Tr.t("Cancel"), pi(c, CANCEL, id, label)).build())
                .build();
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(id, n);
        return true;
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        try { Prefs.ensureData(c); } catch (Throwable ignored) { }
        int id = intent.getIntExtra("id", 0);
        String label = intent.getStringExtra("label");
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (CANCEL.equals(intent.getAction())) { cancel(c, label); return; }
        if (ADD1.equals(intent.getAction())) { addMinute(c, label); return; }
        if (!DONE.equals(intent.getAction())) return;
        dropLocal((AlarmManager) c.getSystemService(Context.ALARM_SERVICE), id);
        ring(c, id, label);
    }

    static void ring(Context c, int id, String label) {
        if (!canNotify(c)) return;
        channels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, RINGING)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏰ " + Tr.t("Time's up"))
                .setContentText(label)
                .addAction(new Notification.Action.Builder(null, Tr.t("+1 min"), pi(c, ADD1, id, label)).build())
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        n.flags |= Notification.FLAG_INSISTENT;
        nm.notify(id, n);
    }
}
