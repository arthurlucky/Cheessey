package dev.xzyyysh.cheesseyloader.shell;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

public final class ChessyTheme {

    private static final String PREFS = "chessy_shell";
    private static final String KEY_MODE = "night_mode";

    public static final int SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    public static final int LIGHT = AppCompatDelegate.MODE_NIGHT_NO;
    public static final int DARK = AppCompatDelegate.MODE_NIGHT_YES;

    private ChessyTheme() {
    }

    public static int stored(Context context) {
        SharedPreferences prefs = prefs(context);
        int mode = prefs == null ? SYSTEM : prefs.getInt(KEY_MODE, SYSTEM);
        return mode == LIGHT || mode == DARK ? mode : SYSTEM;
    }

    public static void apply(Context context) {
        AppCompatDelegate.setDefaultNightMode(stored(context));
    }

    public static void save(Context context, int mode) {
        int value = mode == LIGHT || mode == DARK ? mode : SYSTEM;
        if (value == stored(context)) {
            return;
        }
        SharedPreferences prefs = prefs(context);
        if (prefs != null) {
            prefs.edit().putInt(KEY_MODE, value).apply();
        }
        AppCompatDelegate.setDefaultNightMode(value);
    }

    public static int index(Context context) {
        return index(stored(context));
    }

    public static int index(int mode) {
        return mode == LIGHT ? 1 : (mode == DARK ? 2 : 0);
    }

    public static int mode(int index) {
        return index == 1 ? LIGHT : (index == 2 ? DARK : SYSTEM);
    }

    private static SharedPreferences prefs(Context context) {
        return context == null ? null
                : context.getApplicationContext()
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
