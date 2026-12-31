package androidx.test.runner.lifecycle;
import android.app.*; import android.content.*; import android.os.*; import java.util.*;
public interface ApplicationLifecycleCallback { void onApplicationLifecycleChanged(Application a, ApplicationStage s); }
