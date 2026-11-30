package dev.xzyyysh.chessengine;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class Cheessey {

    private static final String TAG = "Cheessey";

    private static volatile Context console;

    private Cheessey() {
    }

    public static void attachConsole(Context context) {
        console = context.getApplicationContext();
    }

    public static void detachConsole() {
        console = null;
    }

    public static void d(String message) {
        Log.d(TAG, message);
        console("D", message);
    }

    public static void i(String message) {
        Log.i(TAG, message);
        console("I", message);
    }

    public static void w(String message) {
        Log.w(TAG, message);
        console("W", message);
    }

    public static void e(String message) {
        Log.e(TAG, message);
        console("E", message);
    }

    public static void e(String message, Throwable throwable) {
        Log.e(TAG, message, throwable);
        console("E", message);
    }

    public static void thrown(String message, Throwable throwable) {
        Log.e(TAG, message + ": " + throwable.getClass().getName() + ": " + throwable.getMessage());
        console("E", message + ": " + throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
    }

    private static void console(String level, String message) {
        Context context = console;
        if (context == null || message == null) {
            return;
        }
        Intent intent = new Intent(ChessyConfig.ACTION_BOOT_STAGE);
        intent.setPackage(context.getPackageName());
        intent.putExtra(ChessyConfig.EXTRA_STAGE, level);
        intent.putExtra(ChessyConfig.EXTRA_DETAIL, message);
        context.sendBroadcast(intent);
    }
}
