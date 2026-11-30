package dev.xzyyysh.chessengine;

import android.util.Log;

public final class Cheessey {

    private static final String TAG = "Cheessey";

    private Cheessey() {
    }

    public static void d(String message) {
        Log.d(TAG, message);
    }

    public static void i(String message) {
        Log.i(TAG, message);
    }

    public static void w(String message) {
        Log.w(TAG, message);
    }

    public static void e(String message) {
        Log.e(TAG, message);
    }

    public static void e(String message, Throwable throwable) {
        Log.e(TAG, message, throwable);
    }

    public static void thrown(String message, Throwable throwable) {
        Log.e(TAG, message + ": " + throwable.getClass().getName() + ": " + throwable.getMessage());
    }
}
