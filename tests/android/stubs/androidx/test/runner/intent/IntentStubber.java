package androidx.test.runner.intent;
import android.app.*; import android.content.*; import android.os.*; import java.util.*;
public interface IntentStubber { Instrumentation.ActivityResult getActivityResultForIntent(Intent i); }
