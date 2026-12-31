package it.banta.basil;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import android.graphics.*; import android.view.View; import java.io.*;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class StartTest {
    @Test @Config(sdk = 34, qualifiers = "w344dp-h882dp-420dpi") public void start() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Assert.assertNull(a.isFinishing() ? "finishing" : null);
        
    }
}
