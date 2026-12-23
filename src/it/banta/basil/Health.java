package it.banta.basil;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.AggregateRecordsResponse;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.RecordIdFilter;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.ExerciseSessionType;
import android.health.connect.datatypes.HydrationRecord;
import android.health.connect.datatypes.MealType;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.NutritionRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.StepsRecord;
import android.health.connect.datatypes.WeightRecord;
import android.health.connect.datatypes.units.Energy;
import android.health.connect.datatypes.units.Mass;
import android.health.connect.datatypes.units.Volume;
import android.os.Build;
import android.os.OutcomeReceiver;

import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.Executor;

/**
 * Health Connect (built into Android 14+). Samsung Health syncs Galaxy Watch data into it:
 * steps, active calories, workouts, weight and water. Basil can also send logged meals and water back.
 */
final class Health {
    private Health() { }

    static final String STEPS = "android.permission.health.READ_STEPS";
    static final String ACTIVE = "android.permission.health.READ_ACTIVE_CALORIES_BURNED";
    static final String WEIGHT = "android.permission.health.READ_WEIGHT";
    static final String EXERCISE = "android.permission.health.READ_EXERCISE";
    static final String WATER_R = "android.permission.health.READ_HYDRATION";
    static final String WATER_W = "android.permission.health.WRITE_HYDRATION";
    static final String FOOD_W = "android.permission.health.WRITE_NUTRITION";
    static final String[] ALL = {STEPS, ACTIVE, WEIGHT, EXERCISE, WATER_R, WATER_W, FOOD_W};
    static final int REQ = 61;

    /** Today's numbers from Health Connect; -1 = unknown. */
    static final class Day {
        String key;
        long steps = -1;
        double activeKcal = -1, waterL = -1;
        int exMinutes;
        String workouts = "";
        boolean strength;
        long synced;
    }

    static boolean available() { return Build.VERSION.SDK_INT >= 34; }

    static boolean has(Context c, String p) { return available() && c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    static boolean connected(Context c) { return has(c, STEPS) || has(c, ACTIVE) || has(c, WEIGHT); }

    static void request(Activity a) {
        if (!available()) return;
        a.requestPermissions(ALL, REQ);
    }

    /** Opens Health Connect's permission screen for Basil (to change or revoke access). */
    static void openSettings(Activity a) {
        try {
            Intent i = new Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS);
            i.putExtra(Intent.EXTRA_PACKAGE_NAME, a.getPackageName());
            a.startActivity(i);
        } catch (Exception e) {
            try { a.startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")); } catch (Exception ignored) { }
        }
    }

    static HealthConnectManager hc(Context c) { return c.getSystemService(HealthConnectManager.class); }

    static Instant dayStartInstant(String key) {
        int y = Integer.parseInt(key.substring(0, 4)), m = Integer.parseInt(key.substring(4, 6)), d = Integer.parseInt(key.substring(6, 8));
        return java.time.LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    static TimeInstantRangeFilter range(Instant a, Instant b) {
        return new TimeInstantRangeFilter.Builder().setStartTime(a).setEndTime(b).build();
    }

    /* ---------------- cache ---------------- */

    static Day cached(Context c, String key) {
        Day d = new Day();
        d.key = key;
        try {
            String j = Db.get(c).cache("hc:" + key);
            if (j != null) {
                JSONObject o = new JSONObject(j);
                d.steps = o.optLong("steps", -1); d.activeKcal = o.optDouble("active", -1); d.waterL = o.optDouble("water", -1);
                d.exMinutes = o.optInt("exMin", 0); d.workouts = o.optString("ex", ""); d.strength = o.optBoolean("str", false);
                d.synced = o.optLong("t", 0);
            }
        } catch (Exception ignored) { }
        return d;
    }

    static void store(Context c, Day d) {
        try {
            JSONObject o = new JSONObject();
            o.put("steps", d.steps); o.put("active", d.activeKcal); o.put("water", d.waterL);
            o.put("exMin", d.exMinutes); o.put("ex", d.workouts); o.put("str", d.strength); o.put("t", d.synced);
            Db db = Db.get(c);
            db.putCache("hc:" + d.key, o.toString());
            db.pruneCache("hc:", "hc:" + Nutrition.dayKey(System.currentTimeMillis() - 60L * 86400000L));
        } catch (Exception ignored) { }
    }

    /* ---------------- reading ---------------- */

    interface Done { void done(Day d, double newWeightKg, long weightTime, String error); }

    /**
     * Reads one day's steps, active calories, water and workouts, plus the latest weight of the last 60 days.
     * Calls back once on the main thread.
     */
    static void sync(final Context c, final String key, final Done cb) {
        final Day d = cached(c, key);
        if (!available() || !connected(c)) { cb.done(d, -1, 0, null); return; }
        final HealthConnectManager m = hc(c);
        final Executor ex = c.getMainExecutor();
        final Instant a = dayStartInstant(key), b = a.plusSeconds(86400);
        final int[] pending = {0};
        final double[] w = {-1, 0};
        final String[] err = {null};
        final Runnable step = new Runnable() {
            public void run() {
                if (--pending[0] > 0) return;
                d.synced = System.currentTimeMillis();
                store(c, d);
                cb.done(d, w[0], (long) w[1], err[0]);
            }
        };
        if (has(c, STEPS)) pending[0]++;
        if (has(c, ACTIVE)) pending[0]++;
        if (has(c, WATER_R)) pending[0]++;
        if (has(c, EXERCISE)) pending[0]++;
        if (has(c, WEIGHT)) pending[0]++;
        if (pending[0] == 0) { cb.done(d, -1, 0, null); return; }

        try {
            if (has(c, STEPS)) {
                AggregateRecordsRequest<Long> r = new AggregateRecordsRequest.Builder<Long>(range(a, b)).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build();
                m.aggregate(r, ex, new OutcomeReceiver<AggregateRecordsResponse<Long>, HealthConnectException>() {
                    public void onResult(AggregateRecordsResponse<Long> res) { Long v = res.get(StepsRecord.STEPS_COUNT_TOTAL); d.steps = v == null ? 0 : v; step.run(); }
                    public void onError(HealthConnectException e) { err[0] = e.getMessage(); step.run(); }
                });
            }
            if (has(c, ACTIVE)) {
                AggregateRecordsRequest<Energy> r = new AggregateRecordsRequest.Builder<Energy>(range(a, b)).addAggregationType(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL).build();
                m.aggregate(r, ex, new OutcomeReceiver<AggregateRecordsResponse<Energy>, HealthConnectException>() {
                    public void onResult(AggregateRecordsResponse<Energy> res) { Energy v = res.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL); d.activeKcal = v == null ? 0 : v.getInCalories() / 1000.0; step.run(); }
                    public void onError(HealthConnectException e) { err[0] = e.getMessage(); step.run(); }
                });
            }
            if (has(c, WATER_R)) {
                AggregateRecordsRequest<Volume> r = new AggregateRecordsRequest.Builder<Volume>(range(a, b)).addAggregationType(HydrationRecord.VOLUME_TOTAL).build();
                m.aggregate(r, ex, new OutcomeReceiver<AggregateRecordsResponse<Volume>, HealthConnectException>() {
                    public void onResult(AggregateRecordsResponse<Volume> res) { Volume v = res.get(HydrationRecord.VOLUME_TOTAL); d.waterL = v == null ? 0 : v.getInLiters(); step.run(); }
                    public void onError(HealthConnectException e) { err[0] = e.getMessage(); step.run(); }
                });
            }
            if (has(c, EXERCISE)) {
                ReadRecordsRequestUsingFilters<ExerciseSessionRecord> r = new ReadRecordsRequestUsingFilters.Builder<ExerciseSessionRecord>(ExerciseSessionRecord.class)
                        .setTimeRangeFilter(range(a, b)).setPageSize(50).build();
                m.readRecords(r, ex, new OutcomeReceiver<ReadRecordsResponse<ExerciseSessionRecord>, HealthConnectException>() {
                    public void onResult(ReadRecordsResponse<ExerciseSessionRecord> res) {
                        int mins = 0;
                        LinkedHashSet<String> names = new LinkedHashSet<String>();
                        boolean str = false;
                        for (ExerciseSessionRecord e : res.getRecords()) {
                            mins += (int) ((e.getEndTime().toEpochMilli() - e.getStartTime().toEpochMilli()) / 60000);
                            names.add(exerciseName(e.getExerciseType(), e.getTitle()));
                            int t = e.getExerciseType();
                            if (t == ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING || t == ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING
                                    || t == ExerciseSessionType.EXERCISE_SESSION_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING) str = true;
                        }
                        d.exMinutes = mins;
                        d.workouts = MainActivityText.join(new ArrayList<String>(names), ", ");
                        d.strength = str;
                        step.run();
                    }
                    public void onError(HealthConnectException e) { err[0] = e.getMessage(); step.run(); }
                });
            }
            if (has(c, WEIGHT)) {
                Instant now = Instant.now();
                ReadRecordsRequestUsingFilters<WeightRecord> r = new ReadRecordsRequestUsingFilters.Builder<WeightRecord>(WeightRecord.class)
                        .setTimeRangeFilter(range(now.minusSeconds(60L * 86400), now)).setAscending(false).setPageSize(1).build();
                m.readRecords(r, ex, new OutcomeReceiver<ReadRecordsResponse<WeightRecord>, HealthConnectException>() {
                    public void onResult(ReadRecordsResponse<WeightRecord> res) {
                        if (!res.getRecords().isEmpty()) {
                            WeightRecord wr = res.getRecords().get(0);
                            w[0] = wr.getWeight().getInGrams() / 1000.0;
                            w[1] = wr.getTime().toEpochMilli();
                        }
                        step.run();
                    }
                    public void onError(HealthConnectException e) { err[0] = e.getMessage(); step.run(); }
                });
            }
        } catch (Exception e) {
            err[0] = e.getMessage();
            pending[0] = 1;
            step.run();
        }
    }

    static String exerciseName(int t, CharSequence title) {
        if (title != null && title.length() > 0) return title.toString();
        switch (t) {
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_RUNNING: return Tr.t("Running");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_WALKING: return Tr.t("Walking");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_BIKING: return Tr.t("Cycling");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_SWIMMING_POOL: return Tr.t("Swimming");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING:
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_WEIGHTLIFTING: return Tr.t("Weights");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING: return "HIIT";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_YOGA: return "Yoga";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_PILATES: return "Pilates";
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_HIKING: return Tr.t("Hiking");
            case ExerciseSessionType.EXERCISE_SESSION_TYPE_DANCING: return Tr.t("Dancing");
            default: return Tr.t("Workout");
        }
    }

    /* ---------------- writing ---------------- */


    /** When a meal was eaten, for records written to Health Connect. */
    static Instant mealTime(Nutrition.Entry e) {
        Instant base = dayStartInstant(e.day);
        int min;
        switch (e.meal.charAt(0)) {
            case 'B': min = 8 * 60; break;
            case 'A': min = 10 * 60 + 30; break;
            case 'L': min = 13 * 60; break;
            case 'E': min = 17 * 60; break;
            case 'D': min = 20 * 60; break;
            default: min = 15 * 60;
        }
        Instant t = base.plusSeconds(min * 60L);
        Instant now = Instant.now();
        if (e.day.equals(Nutrition.dayKey(System.currentTimeMillis())) && t.isAfter(now)) t = now.minusSeconds(60);
        return t;
    }

    static int mealType(String m) {
        switch (m.charAt(0)) {
            case 'B': return MealType.MEAL_TYPE_BREAKFAST;
            case 'L': return MealType.MEAL_TYPE_LUNCH;
            case 'D': return MealType.MEAL_TYPE_DINNER;
            case 'A': case 'E': return MealType.MEAL_TYPE_SNACK;
            default: return MealType.MEAL_TYPE_UNKNOWN;
        }
    }

    static String mealId(Nutrition.Entry e) { return "basil-meal-" + e.time; }

    static ZoneOffset zone(Instant t) { return ZoneId.systemDefault().getRules().getOffset(t); }

    static void writeMeal(Context c, Nutrition.Entry e) {
        if (!has(c, FOOD_W)) return;
        try {
            Instant t = mealTime(e);
            NutritionRecord.Builder b = new NutritionRecord.Builder(new Metadata.Builder().setClientRecordId(mealId(e)).build(), t, t.plusSeconds(15 * 60))
                    .setStartZoneOffset(zone(t)).setEndZoneOffset(zone(t))
                    .setMealType(mealType(e.meal))
                    .setMealName(e.name)
                    .setEnergy(Energy.fromCalories(Math.max(0, e.n.kcal) * 1000.0));
            if (e.n.prot > 0) b.setProtein(Mass.fromGrams(e.n.prot));
            if (e.n.carb > 0) b.setTotalCarbohydrate(Mass.fromGrams(e.n.carb));
            if (e.n.fat > 0) b.setTotalFat(Mass.fromGrams(e.n.fat));
            if (e.n.fibre > 0) b.setDietaryFiber(Mass.fromGrams(e.n.fibre));
            if (e.n.sugar > 0) b.setSugar(Mass.fromGrams(e.n.sugar));
            if (e.n.salt > 0) b.setSodium(Mass.fromGrams(e.n.salt * 0.4)); // salt is 40% sodium
            List<Record> l = new ArrayList<Record>();
            l.add(b.build());
            hc(c).insertRecords(l, c.getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
                public void onResult(InsertRecordsResponse r) { }
                public void onError(HealthConnectException ex) { }
            });
        } catch (Exception ignored) { }
    }

    static void deleteMeal(Context c, Nutrition.Entry e) {
        if (!has(c, FOOD_W)) return;
        delete(c, RecordIdFilter.fromClientRecordId(NutritionRecord.class, mealId(e)));
    }

    static String waterId(String day, int n) { return "basil-water-" + day + "-" + n; }

    /** Records glass number n (1-based) of a day. */
    static void writeWater(Context c, String day, int n) {
        if (!has(c, WATER_W)) return;
        try {
            Instant t = Instant.now();
            if (!day.equals(Nutrition.dayKey(System.currentTimeMillis()))) t = dayStartInstant(day).plusSeconds(12 * 3600L);
            HydrationRecord r = new HydrationRecord.Builder(new Metadata.Builder().setClientRecordId(waterId(day, n)).build(), t.minusSeconds(60), t, Volume.fromLiters(0.25))
                    .setStartZoneOffset(zone(t)).setEndZoneOffset(zone(t)).build();
            List<Record> l = new ArrayList<Record>();
            l.add(r);
            hc(c).insertRecords(l, c.getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
                public void onResult(InsertRecordsResponse x) { }
                public void onError(HealthConnectException ex) { }
            });
        } catch (Exception ignored) { }
    }

    static void deleteWater(Context c, String day, int n) {
        if (!has(c, WATER_W)) return;
        delete(c, RecordIdFilter.fromClientRecordId(HydrationRecord.class, waterId(day, n)));
    }

    static void delete(Context c, RecordIdFilter f) {
        try {
            List<RecordIdFilter> l = new ArrayList<RecordIdFilter>();
            l.add(f);
            hc(c).deleteRecords(l, c.getMainExecutor(), new OutcomeReceiver<Void, HealthConnectException>() {
                public void onResult(Void v) { }
                public void onError(HealthConnectException ex) { }
            });
        } catch (Exception ignored) { }
    }
}
