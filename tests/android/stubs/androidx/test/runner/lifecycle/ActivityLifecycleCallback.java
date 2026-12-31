package androidx.test.runner.lifecycle;
import android.app.*; import android.content.*; import android.os.*; import java.util.*;
public interface ActivityLifecycleCallback { void onActivityLifecycleChanged(Activity a, Stage s); }
