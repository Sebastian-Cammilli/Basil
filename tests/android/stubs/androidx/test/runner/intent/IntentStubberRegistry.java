package androidx.test.runner.intent;

public final class IntentStubberRegistry { static IntentStubber m; public static IntentStubber getInstance(){return m;} public static boolean isLoaded(){return m!=null;} public static void load(IntentStubber x){m=x;} public static void reset(){m=null;} }
