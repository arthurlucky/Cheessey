package dev.xzyyysh.cheesseyloader.shell;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatDelegate;

import java.io.File;
import java.io.FileOutputStream;

public final class ChessyTheme {

    private static final String PREFS = "chessy_shell";
    private static final String KEY_MODE = "night_mode";
    private static final String FADE_FILE = "chessy_theme_fade.jpg";
    private static final long FADE_MS = 220L;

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

    public static void saveAndFade(Activity activity, int mode) {
        if (activity == null) {
            return;
        }
        if (targetNight(activity, mode) != currentNight(activity)) {
            snapshot(activity);
        }
        save(activity, mode);
    }

    public static void fadeIn(Activity activity) {
        if (activity == null) {
            return;
        }
        File file = fadeFile(activity);
        if (!file.isFile()) {
            return;
        }
        Bitmap bitmap = null;
        try {
            bitmap = android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Throwable ignored) {
        }
        file.delete();
        if (bitmap == null) {
            return;
        }
        final Bitmap cover = bitmap;
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) {
            cover.recycle();
            return;
        }
        ViewGroup root = (ViewGroup) decor;
        ImageView overlay = new ImageView(activity);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setImageBitmap(cover);
        root.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            root.removeView(overlay);
            cover.recycle();
        }).start();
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

    private static int currentNight(Context context) {
        return context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
    }

    private static int targetNight(Context context, int mode) {
        if (mode == LIGHT) {
            return Configuration.UI_MODE_NIGHT_NO;
        }
        if (mode == DARK) {
            return Configuration.UI_MODE_NIGHT_YES;
        }
        int system = Resources.getSystem().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return system == Configuration.UI_MODE_NIGHT_YES
                ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
    }

    private static void snapshot(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            decor.draw(new Canvas(bitmap));
            File file = fadeFile(activity);
            try (FileOutputStream stream = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream);
            }
            bitmap.recycle();
        } catch (Throwable ignored) {
        }
    }

    private static File fadeFile(Context context) {
        return new File(context.getCacheDir(), FADE_FILE);
    }

    private static SharedPreferences prefs(Context context) {
        return context == null ? null
                : context.getApplicationContext()
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
