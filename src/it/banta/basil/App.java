package it.banta.basil;

import android.app.Application;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Writes any crash to a file so MainActivity can show it on the next launch. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    FileWriter fw = new FileWriter(new File(getFilesDir(), "crash.txt"));
                    fw.write("Basil " + BuildInfo.VERSION + " · Android " + android.os.Build.VERSION.RELEASE
                            + " · " + android.os.Build.MODEL + "\n\n" + sw);
                    fw.close();
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
                else System.exit(2);
            }
        });
    }
}
