package dev.xzyyysh.chessengine;

import android.util.Log;

import dev.xzyyysh.cheessey.CheesseyDebug;

public final class CheesseyInit {

    private static final String TAG = "CheesseyInit";
    private static final int CHUNK = 3400;

    private CheesseyInit() {
    }

    public static boolean debug() {
        return CheesseyDebug.enabled();
    }

    public static void d(String message) {
        if (CheesseyDebug.enabled()) {
            write(Log.DEBUG, message);
        }
    }

    public static void i(String message) {
        if (CheesseyDebug.enabled()) {
            write(Log.INFO, message);
        }
    }

    public static void w(String message) {
        write(Log.WARN, message);
    }

    public static void e(String message) {
        write(Log.ERROR, message);
    }

    public static void e(String message, Throwable throwable) {
        write(Log.ERROR, message + ": " + throwable.getClass().getName() + ": " + throwable.getMessage());
    }

    public static String hex(byte[] data) {
        if (!CheesseyDebug.enabled()) {
            return "";
        }
        if (data == null) {
            return "null";
        }
        StringBuilder builder = new StringBuilder(data.length * 2);
        for (byte value : data) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    private static void write(int priority, String message) {
        if (message == null) {
            return;
        }
        if (message.length() <= CHUNK) {
            Log.println(priority, TAG, message);
            return;
        }
        int index = 0;
        while (index < message.length()) {
            int end = Math.min(index + CHUNK, message.length());
            Log.println(priority, TAG, message.substring(index, end));
            index = end;
        }
    }
}
