package dev.xzyyysh.chessengine.runtime;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.boot.ChessyWatchdog;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.live.ChessyLive;
import dev.xzyyysh.chessengine.loader.ChessyPackage;

public class ChessyInstrumentation extends Instrumentation {

    private final Instrumentation base;
    private final ChessyContext chessyContext;
    private final ChessyPackage chessyPackage;
    private volatile WeakReference<Activity> splash;
    private static final WeakHashMap<Activity, Boolean> SECURE_WATCHED = new WeakHashMap<>();

    private static final String[] STATE_FIELDS = {
            "mThread", "mAppContext", "mInstrContext", "mComponent",
            "mUiAutomationConnection", "mMessageQueue", "mProfiler", "mRestrictedProfiler"
    };

    public ChessyInstrumentation(Instrumentation base, ChessyContext chessyContext, ChessyPackage chessyPackage) {
        this.base = base;
        this.chessyContext = chessyContext;
        this.chessyPackage = chessyPackage;
        copyState(base);
    }

    private void copyState(Instrumentation source) {
        for (String name : STATE_FIELDS) {
            Class<?> current = Instrumentation.class;
            while (current != null) {
                try {
                    Field field = current.getDeclaredField(name);
                    field.setAccessible(true);
                    field.set(this, field.get(source));
                    break;
                } catch (NoSuchFieldException ignored) {
                    current = current.getSuperclass();
                } catch (Throwable throwable) {
                    Cheessey.e("cannot copy instrumentation field " + name, throwable);
                    break;
                }
            }
        }
    }

    @Override
    public void onCreate(Bundle arguments) {
        base.onCreate(arguments);
    }

    @Override
    public void start() {
        base.start();
    }

    @Override
    public void callApplicationOnCreate(Application app) {
        base.callApplicationOnCreate(app);
    }

    @Override
    public Application newApplication(ClassLoader cl, String className, Context context) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        return base.newApplication(cl, className, context);
    }

    @Override
    public Activity newActivity(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        Activity activity = base.newActivity(cl, className, intent);
        Cheessey.i("activity instantiated " + className);
        if (isSplash(className)) {
            splash = new WeakReference<>(activity);
            Intent ready = new Intent(ChessyConfig.ACTION_ACTIVITY_READY);
            ready.setPackage(chessyContext.getPackageName());
            chessyContext.sendBroadcast(ready);
        }
        return activity;
    }

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle) {
        ChessyWatchdog.attach(Thread.currentThread());
        prepare(activity);
        base.callActivityOnCreate(activity, icicle);
        watchFirstFrame(activity);
        clearSecure(activity);
        watchSecure(activity);
        ChessyLive.attach(activity);
    }

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle, PersistableBundle persistentState) {
        ChessyWatchdog.attach(Thread.currentThread());
        prepare(activity);
        base.callActivityOnCreate(activity, icicle, persistentState);
        clearSecure(activity);
        watchSecure(activity);
        watchFirstFrame(activity);
    }

    @Override
    public void callActivityOnPostCreate(Activity activity, Bundle icicle) {
        base.callActivityOnPostCreate(activity, icicle);
    }

    @Override
    public void callActivityOnPostCreate(Activity activity, Bundle icicle, PersistableBundle persistentState) {
        base.callActivityOnPostCreate(activity, icicle, persistentState);
    }

    @Override
    public void callActivityOnRestoreInstanceState(Activity activity, Bundle savedInstanceState) {
        base.callActivityOnRestoreInstanceState(activity, savedInstanceState);
    }

    @Override
    public void callActivityOnRestoreInstanceState(Activity activity, Bundle savedInstanceState, PersistableBundle persistentState) {
        base.callActivityOnRestoreInstanceState(activity, savedInstanceState, persistentState);
    }

    @Override
    public void callActivityOnStart(Activity activity) {
        base.callActivityOnStart(activity);
    }

    @Override
    public void callActivityOnRestart(Activity activity) {
        base.callActivityOnRestart(activity);
    }

    @Override
    public void callActivityOnResume(Activity activity) {
        base.callActivityOnResume(activity);
        dropSplash(activity);
        clearSecure(activity);
        watchSecure(activity);
        ChessyLive.attach(activity);
    }

    @Override
    public void callActivityOnPause(Activity activity) {
        base.callActivityOnPause(activity);
    }

    @Override
    public void callActivityOnStop(Activity activity) {
        base.callActivityOnStop(activity);
    }

    @Override
    public void callActivityOnDestroy(Activity activity) {
        SECURE_WATCHED.remove(activity);
        ChessyLive.detach(activity);
        base.callActivityOnDestroy(activity);
    }

    @Override
    public void callActivityOnSaveInstanceState(Activity activity, Bundle outState) {
        base.callActivityOnSaveInstanceState(activity, outState);
    }

    @Override
    public void callActivityOnSaveInstanceState(Activity activity, Bundle outState, PersistableBundle outPersistentState) {
        base.callActivityOnSaveInstanceState(activity, outState, outPersistentState);
    }

    @Override
    public void callActivityOnNewIntent(Activity activity, Intent intent) {
        base.callActivityOnNewIntent(activity, intent);
    }

    @Override
    public void callActivityOnUserLeaving(Activity activity) {
        base.callActivityOnUserLeaving(activity);
    }

    /**
     * Clear and keep clearing FLAG_SECURE. Exposed for integrations that own the real
     * activity lifecycle (for example an LSPatch module) instead of replacing Instrumentation.
     */
    public static void keepUnsecured(Activity activity) {
        clearSecure(activity);
        watchSecure(activity);
    }

    private static void clearSecure(Activity activity) {
        if (activity == null) {
            return;
        }
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return;
            }
            WindowManager.LayoutParams attrs = window.getAttributes();
            if (attrs == null
                    || (attrs.flags & WindowManager.LayoutParams.FLAG_SECURE) == 0) {
                return;
            }
            // Online chess games often mark their window FLAG_SECURE, which makes every
            // screen recording of the board black. We own this guest activity in the virtual
            // app process, so clear the flag and keep it cleared while the activity is alive.
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            Cheessey.w("cleared FLAG_SECURE for " + activity.getClass().getName());
        } catch (Throwable throwable) {
            Cheessey.w("cannot clear FLAG_SECURE: " + throwable);
        }
    }

    private static void watchSecure(Activity activity) {
        if (activity == null) {
            return;
        }
        synchronized (SECURE_WATCHED) {
            if (SECURE_WATCHED.containsKey(activity)) {
                return;
            }
            SECURE_WATCHED.put(activity, Boolean.TRUE);
        }
        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (decor == null) {
            synchronized (SECURE_WATCHED) {
                SECURE_WATCHED.remove(activity);
            }
            return;
        }
        decor.post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    synchronized (SECURE_WATCHED) {
                        SECURE_WATCHED.remove(activity);
                    }
                    return;
                }
                clearSecure(activity);
                decor.postDelayed(this, 200L);
            }
        });
    }

    private void watchFirstFrame(Activity activity) {
        if (isSplash(activity.getClass().getName())) {
            return;
        }
        activity.getWindow().getDecorView().getViewTreeObserver()
                .addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        ViewTreeObserver observer = activity.getWindow().getDecorView().getViewTreeObserver();
                        if (observer.isAlive()) {
                            observer.removeOnPreDrawListener(this);
                        }
                        Intent intent = new Intent(ChessyConfig.ACTION_FIRST_FRAME);
                        intent.setPackage(chessyContext.getPackageName());
                        chessyContext.sendBroadcast(intent);
                        Cheessey.i("first frame reported for " + activity.getClass().getName());
                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                                ChessyProviders::startDeferred, 800L);
                        return true;
                    }
                });
    }

    private static boolean isSplash(String name) {
        return name != null && name.contains("SplashActivity");
    }

    private void dropSplash(Activity activity) {
        if (isSplash(activity.getClass().getName())) {
            return;
        }
        WeakReference<Activity> reference = splash;
        Activity guest = reference == null ? null : reference.get();
        if (guest == null || guest.isFinishing() || guest.isDestroyed()) {
            return;
        }
        guest.finish();
        Cheessey.i("guest splash dropped after " + activity.getClass().getName());
    }

    private void prepare(Activity activity) {
        ActivityInfo info = chessyPackage.getActivityInfo(activity.getClass().getName());
        if (info == null || info.theme == 0) {
            Cheessey.w("no chessy theme for " + activity.getClass().getName());
            return;
        }

        Resources resources = activity.getResources();
        try {
            resources.getResourceName(info.theme);
        } catch (Throwable throwable) {
            Cheessey.w("chessy theme " + Integer.toHexString(info.theme) + " is not in resources of "
                    + activity.getClass().getName() + ", keeping framework theme");
            return;
        }

        try {
            Resources.Theme theme = activity.getTheme();
            theme.applyStyle(info.theme, true);
            writeField(activity, "mTheme", theme);
            writeField(activity, "mThemeResource", info.theme);
            applyWindowBackground(activity, theme);
            applyBars(activity);
            Cheessey.i("activity theme applied " + Integer.toHexString(info.theme)
                    + " for " + activity.getClass().getName());
        } catch (Throwable throwable) {
            Cheessey.e("cannot apply chessy theme " + Integer.toHexString(info.theme), throwable);
        }
    }

    private static void applyBars(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return;
            }
            Resources.Theme theme = activity.getTheme();
            TypedValue value = new TypedValue();
            int background = barColor(activity, theme, value);
            boolean light;
            if (background != 0) {
                light = isLight(background);
            } else if (theme != null
                    && theme.resolveAttribute(android.R.attr.windowLightStatusBar, value, true)) {
                light = value.data != 0;
            } else {
                return;
            }
            View decor = window.getDecorView();
            if (decor == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController controller = window.getInsetsController();
                if (controller == null) {
                    return;
                }
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                controller.setSystemBarsAppearance(light ? mask : 0, mask);
            } else {
                int flags = decor.getSystemUiVisibility();
                flags = light
                        ? flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        : flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                decor.setSystemUiVisibility(flags);
            }
            Cheessey.i("window bars light=" + light + " tint=" + Integer.toHexString(background)
                    + " for " + activity.getClass().getName());
        } catch (Throwable throwable) {
            Cheessey.e("cannot apply window bars", throwable);
        }
    }

    private static int barColor(Activity activity, Resources.Theme theme, TypedValue value) {
        if (theme == null) {
            return 0;
        }
        if (Build.VERSION.SDK_INT >= 31
                && theme.resolveAttribute(android.R.attr.windowSplashScreenBackground, value, true)) {
            int splash = color(activity, value);
            if (splash != 0 && android.graphics.Color.alpha(splash) != 0) {
                return splash;
            }
        }
        if (theme.resolveAttribute(android.R.attr.statusBarColor, value, true)) {
            int bar = color(activity, value);
            if (bar != 0 && android.graphics.Color.alpha(bar) != 0) {
                return bar;
            }
        }
        if (theme.resolveAttribute(android.R.attr.windowBackground, value, true)) {
            return color(activity, value);
        }
        return 0;
    }

    private static int color(Activity activity, TypedValue value) {
        if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        if (value.resourceId == 0) {
            return 0;
        }
        try {
            return activity.getResources().getColor(value.resourceId, activity.getTheme());
        } catch (Throwable throwable) {
            return 0;
        }
    }

    private static boolean isLight(int color) {
        double luminance = (0.299 * android.graphics.Color.red(color)
                + 0.587 * android.graphics.Color.green(color)
                + 0.114 * android.graphics.Color.blue(color)) / 255.0;
        return luminance > 0.55;
    }

    private static void applyWindowBackground(Activity activity, Resources.Theme theme) {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        TypedValue value = new TypedValue();
        if (!theme.resolveAttribute(android.R.attr.windowBackground, value, true)) {
            return;
        }
        if (value.resourceId != 0) {
            if ((value.resourceId >>> 24) != 0x7f) {
                Cheessey.i("window background kept, framework res " + Integer.toHexString(value.resourceId));
                return;
            }
            window.setBackgroundDrawableResource(value.resourceId);
            Cheessey.i("window background res " + Integer.toHexString(value.resourceId));
        } else if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            window.setBackgroundDrawable(new ColorDrawable(value.data));
            Cheessey.i("window background color " + Integer.toHexString(value.data));
        }
    }

    private static boolean writeField(Object target, String name, Object value) {
        Class<?> current = target.getClass();
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return true;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (Throwable throwable) {
                Cheessey.e("cannot write " + name, throwable);
                return false;
            }
        }
        return false;
    }
}
