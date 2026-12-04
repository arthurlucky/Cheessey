package dev.xzyyysh.cheessey;

import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;

public final class CheesseyDebug {

    private static final long CACHE_MS = 1000L;

    private static volatile File marker;
    private static volatile boolean cached;
    private static volatile long checked;

    private CheesseyDebug() {
    }

    public static void bind(File file) {
        marker = file;
        checked = 0L;
    }

    public static void bindNative(File file) {
        try {
            nativeBind(file == null ? null : file.getAbsolutePath());
        } catch (Throwable ignored) {
        }
    }

    public static boolean enabled() {
        if (BuildConfig.DEBUG) {
            return true;
        }
        File file = marker;
        if (file == null) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - checked < CACHE_MS) {
            return cached;
        }
        boolean value = file.isFile();
        cached = value;
        checked = now;
        return value;
    }

    public static boolean enabled(File file) {
        return file != null && file.isFile();
    }

    public static void set(File file, boolean on) {
        if (file == null) {
            return;
        }
        try {
            if (on) {
                File parent = file.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                try (FileOutputStream stream = new FileOutputStream(file)) {
                    stream.write('1');
                }
            } else {
                file.delete();
            }
        } catch (Throwable ignored) {
        }
        cached = on;
        checked = SystemClock.uptimeMillis();
    }

    private static native void nativeBind(String path);
}
