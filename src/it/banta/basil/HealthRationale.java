package it.banta.basil;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

/** Basil's privacy policy: opened from Settings, and by Health Connect from its permission screen. */
public class HealthRationale extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { Prefs.ensureData(this); } catch (Exception ignored) { }
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        TextView t = new TextView(this);
        t.setPadding(pad, pad, pad, pad);
        t.setTextSize(16);
        t.setTextIsSelectable(true);
        t.setLineSpacing(0, 1.2f);
        t.setText(text());
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.addView(t);
        setContentView(sv);
    }

    /** The same text as the public web page: tools/make_privacy.py turns these assets into docs/. */
    private String text() {
        try {
            java.io.InputStream in = getAssets().open(Data.it ? "privacy_it.txt" : "privacy_en.txt");
            try {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                return o.toString("UTF-8").replace("# ", "");
            } finally { in.close(); }
        } catch (Exception e) { return Tr.t("Privacy policy"); }
    }
}
