package androidx.test.platform.app;
import android.app.*; import android.content.*; import android.os.*; import java.util.*;
public final class InstrumentationRegistry { static Instrumentation i; static Bundle b; public static Instrumentation getInstrumentation(){return i;} public static Bundle getArguments(){return b;} public static void registerInstance(Instrumentation x, Bundle y){i=x;b=y;} }
