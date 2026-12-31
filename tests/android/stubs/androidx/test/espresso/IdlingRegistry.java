package androidx.test.espresso;
import android.app.*; import android.content.*; import android.os.*; import java.util.*;
public final class IdlingRegistry { static final IdlingRegistry R=new IdlingRegistry(); public static IdlingRegistry getInstance(){return R;} public Collection<IdlingResource> getResources(){return new ArrayList<>();} public Collection<android.os.Looper> getLoopers(){return new ArrayList<>();} }
