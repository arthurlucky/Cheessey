package dev.xzyyysh.chessengine.crash;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class CrashReporter {

    public static final String ACTION_CRASH = "dev.xzyyysh.cheesseyloader.action.CRASH";
    public static final String EXTRA_PATH = "crash_path";
    public static final String EXTRA_META = "crash_meta";

    private static final String TAG = "CheesseyCrash";
    private static final String ACTIVITY = "dev.xzyyysh.cheesseyloader.crash.CrashActivity";
    private static final String FILE = "crash/last-crash.log";

    private static volatile boolean handling;

    private CrashReporter() {
    }

    public static synchronized void install(Context context) {
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler current = Thread.getDefaultUncaughtExceptionHandler();
        if (current instanceof CrashHandler) {
            ((CrashHandler) current).context = app;
            return;
        }
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(app, current));
    }

    private static final class CrashHandler implements Thread.UncaughtExceptionHandler {

        private Context context;
        private final Thread.UncaughtExceptionHandler previous;

        private CrashHandler(Context context, Thread.UncaughtExceptionHandler previous) {
            this.context = context;
            this.previous = previous;
        }

        @Override
        public void uncaughtException(Thread thread, Throwable throwable) {
            report(context, thread, throwable);
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        }
    }

    private static void report(Context context, Thread thread, Throwable throwable) {
        if (context == null || handling) {
            return;
        }
        handling = true;
        String text = build(context, thread, throwable);
        File file = file(context);
        write(file, text);
        String meta = process(context) + " · " + time();
        Log.e(TAG, "crash in " + process(context) + ": " + throwable.toString());
        try {
            Intent intent = new Intent(ACTION_CRASH);
            intent.setClassName(context, ACTIVITY);
            intent.putExtra(EXTRA_PATH, file.getAbsolutePath());
            intent.putExtra(EXTRA_META, meta);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            context.startActivity(intent);
        } catch (Throwable failed) {
            Log.e(TAG, "crash activity failed", failed);
        }
    }

    private static File file(Context context) {
        return new File(context.getFilesDir(), FILE);
    }

    private static void write(File file, String text) {
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream stream = new FileOutputStream(temp)) {
            stream.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            stream.getFD().sync();
        } catch (Throwable throwable) {
            Log.e(TAG, "crash write failed", throwable);
            return;
        }
        if (!temp.renameTo(file)) {
            temp.delete();
        }
    }

    private static String build(Context context, Thread thread, Throwable throwable) {
        StringBuilder text = new StringBuilder(4096);
        text.append("LucyGreet crash report\n\n");
        entry(text, "app", app(context));
        entry(text, "process", process(context));
        entry(text, "device", Build.MANUFACTURER + " " + Build.MODEL);
        entry(text, "brand", Build.BRAND);
        entry(text, "android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        entry(text, "abi", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?");
        entry(text, "locale", Locale.getDefault().toString());
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        entry(text, "screen", metrics.widthPixels + "x" + metrics.heightPixels);
        entry(text, "density", metrics.densityDpi + "dpi");
        entry(text, "heap", memory(context) + "MB");
        entry(text, "fingerprint", Build.FINGERPRINT);
        entry(text, "time", time());
        text.append('\n');
        text.append("thread=").append(thread == null ? "?" : thread.getName()).append('\n');
        text.append("fatal=").append(throwable == null ? "?" : throwable.getClass().getName()).append('\n');
        text.append("\nFATAL EXCEPTION\n");
        StringWriter stack = new StringWriter();
        if (throwable != null) {
            throwable.printStackTrace(new PrintWriter(stack));
        }
        text.append(stack);
        return text.toString();
    }

    private static void entry(StringBuilder text, String key, String value) {
        text.append(key).append('=').append(value == null ? "?" : value).append('\n');
    }

    private static String app(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Throwable throwable) {
            return "?";
        }
    }

    private static String process(Context context) {
        try {
            if (context instanceof android.app.Application) {
                String name = ((android.app.Application) context).getProcessName();
                if (name != null) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            int pid = android.os.Process.myPid();
            ActivityManager manager =
                    (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null) {
                for (ActivityManager.RunningAppProcessInfo info : manager.getRunningAppProcesses()) {
                    if (info.pid == pid) {
                        return info.processName;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return context.getPackageName();
    }

    private static int memory(Context context) {
        try {
            ActivityManager manager =
                    (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            return manager == null ? 0 : manager.getMemoryClass();
        } catch (Throwable throwable) {
            return 0;
        }
    }

    private static String time() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(new Date());
    }
}
