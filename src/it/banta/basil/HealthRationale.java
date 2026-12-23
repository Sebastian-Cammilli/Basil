package it.banta.basil;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shown by Health Connect when the user taps "privacy policy" on Basil's permission screen. */
public class HealthRationale extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { Prefs.ensureData(this); } catch (Exception ignored) { }
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        TextView t = new TextView(this);
        t.setPadding(pad, pad, pad, pad);
        t.setTextSize(16);
        t.setLineSpacing(0, 1.2f);
        t.setText(Tr.t("Basil and your health data") + "\n\n"
                + Tr.t("Basil reads steps, active calories, workouts, weight and water from Health Connect (for example from Samsung Health and your Galaxy Watch). It uses them only on this phone, to show your day and, if you choose, to adjust your calorie target.") + "\n\n"
                + Tr.t("If you allow it, Basil writes the meals and water you log in Basil to Health Connect, so Samsung Health can show them.") + "\n\n"
                + Tr.t("Basil has no account and no server: nothing is uploaded or shared. You can change or remove access at any time in Health Connect."));
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.addView(t);
        setContentView(sv);
    }
}
