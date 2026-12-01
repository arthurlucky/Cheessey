package dev.xzyyysh.chessengine.boot;

import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.loader.ChessyPackage;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.runtime.ChessyApplication;
import dev.xzyyysh.chessengine.runtime.ChessyContext;
import dev.xzyyysh.chessengine.runtime.ChessyInstrumentation;
import java.lang.reflect.Field;

public final class ChessyActivityThread {

    private ChessyActivityThread() {
    }

    public static void patch(ChessyContext context, Application application, ChessySource source,
                             ChessyPackage chessyPackage, ClassLoader merged) {
        try {
            Object activityThread = currentActivityThread();
            Object bindData = read(activityThread, "mBoundApplication");
            if (bindData == null) {
                Cheessey.e("activity thread bind data missing");
                return;
            }

            Object loadedApk = read(bindData, "info");
            ApplicationInfo chessyInfo = context.getApplicationInfo();
            Cheessey.i("framework identity " + chessyInfo.packageName + " with chessy payload");
            mergeMetaData(chessyInfo, chessyPackage, loadedApk);
            ChessyPackageManager.install(context.getBaseContext(), source.getBaseApk().getAbsolutePath(), chessyInfo);

            if (loadedApk != null) {
                write(loadedApk, "mClassLoader", merged);
                write(loadedApk, "mApplicationInfo", chessyInfo);
                write(loadedApk, "mPackageName", chessyInfo.packageName);
                write(loadedApk, "mApplication", application);
                writeResourcePaths(loadedApk, source);
            }
            write(bindData, "appInfo", chessyInfo);

            if (loadedApk != null) {
                ChessyApplication.rebase(application, activityThread, loadedApk);
            }

            Object instrumentation = read(activityThread, "mInstrumentation");
            if (instrumentation instanceof Instrumentation) {
                write(activityThread, "mInstrumentation",
                        new ChessyInstrumentation((Instrumentation) instrumentation, context, chessyPackage));
                Cheessey.i("instrumentation wrapped");
            }

            Cheessey.i("activity thread patched: loader=" + merged.getClass().getSimpleName()
                    + " app=" + chessyInfo.className
                    + " resources=" + (context.getResources() != null));
        } catch (Throwable throwable) {
            Cheessey.e("cannot patch activity thread", throwable);
        }
    }

    private static void mergeMetaData(ApplicationInfo info, ChessyPackage chessyPackage, Object loadedApk) {
        if (info == null) {
            return;
        }
        Bundle metaData = new Bundle();
        Object frameworkInfo = loadedApk == null ? null : read(loadedApk, "mApplicationInfo");
        if (frameworkInfo instanceof ApplicationInfo && ((ApplicationInfo) frameworkInfo).metaData != null) {
            metaData.putAll(((ApplicationInfo) frameworkInfo).metaData);
        }
        if (chessyPackage != null && chessyPackage.getMetaData() != null) {
            metaData.putAll(chessyPackage.getMetaData());
        }
        metaData.putBoolean("firebase_crashlytics_collection_enabled", false);
        metaData.putBoolean("firebase_performance_collection_enabled", false);
        metaData.putBoolean("firebase_analytics_collection_enabled", false);
        metaData.putBoolean("firebase_analytics_collection_deactivated", true);
        metaData.putBoolean("google_analytics_adid_collection_enabled", false);
        metaData.putBoolean("com.facebook.sdk.AutoLogAppEventsEnabled", false);
        metaData.putBoolean("com.facebook.sdk.AutoInitEnabled", false);
        if (metaData.isEmpty()) {
            return;
        }
        info.metaData = metaData;
        Cheessey.i("chessy meta data merged: " + metaData.keySet());
    }

    private static void writeResourcePaths(Object loadedApk, ChessySource source) {
        String[] splitResDirs = new String[source.getSplits().size()];
        for (int index = 0; index < splitResDirs.length; index++) {
            splitResDirs[index] = source.getSplits().get(index).getAbsolutePath();
        }

        write(loadedApk, "mResDir", source.getBaseApk().getAbsolutePath());
        write(loadedApk, "mSplitResDirs", splitResDirs);
        write(loadedApk, "mOverlayDirs", null);
        write(loadedApk, "mResources", null);
        Cheessey.i("resource paths pointed at chessy: base=" + source.getBaseApk().getName()
                + " splits=" + splitResDirs.length);
    }

    private static Object currentActivityThread() throws Exception {
        Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
        return activityThreadClass.getMethod("currentActivityThread").invoke(null);
    }

    private static Object read(Object target, String name) {
        try {
            Field field = findField(target.getClass(), name);
            return field == null ? null : field.get(target);
        } catch (Throwable throwable) {
            Cheessey.e("cannot read field " + name, throwable);
            return null;
        }
    }

    private static void write(Object target, String name, Object value) {
        try {
            Field field = findField(target.getClass(), name);
            if (field != null) {
                field.set(target, value);
            }
        } catch (Throwable throwable) {
            Cheessey.e("cannot write field " + name, throwable);
        }
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        Cheessey.d("field not found: " + name + " on " + type.getName());
        return null;
    }
}
