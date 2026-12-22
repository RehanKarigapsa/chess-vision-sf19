package com.chessvision.sf19;

import android.app.Application;
import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Application class that installs a global UncaughtExceptionHandler
 * so any crash in MainActivity or ScreenAnalyzerService is saved to disk
 * and displayed with a Copy button on next launch.
 */
public class ChessVisionApp extends Application {

    private static final String CRASH_FILE = "last_crash.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            saveCrash(this, thread, throwable);
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        });
    }

    public static void saveCrash(Context ctx, Thread thread, Throwable throwable) {
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            pw.println("Time: " + time);
            pw.println("Thread: " + (thread != null ? thread.getName() : "unknown"));
            pw.println();
            throwable.printStackTrace(pw);
            pw.flush();

            File f = new File(ctx.getFilesDir(), CRASH_FILE);
            try (FileOutputStream fos = new FileOutputStream(f, false)) {
                fos.write(sw.toString().getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
        } catch (Throwable ignored) {}
    }

    public static String readAndClearCrash(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), CRASH_FILE);
            if (!f.exists() || f.length() == 0) return null;
            byte[] bytes = java.nio.file.Files.readAllBytes(f.toPath());
            // Keep or delete? Delete after reading so it only shows once
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Throwable e) {
            return null;
        }
    }
}
