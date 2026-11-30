package dev.xzyyysh.chessengine.runtime;

import android.content.Context;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.chessengine.Cheessey;

public final class ChessyTelemetry {

    private ChessyTelemetry() {
    }

    public static void disable(ChessyContext context, ClassLoader classLoader) {
        List<String> applied = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        attempt("crashlytics", applied, skipped, () -> crashlytics(classLoader));
        attempt("analytics", applied, skipped, () -> analytics(context, classLoader));
        attempt("performance", applied, skipped, () -> performance(classLoader));
        attempt("bugsnag", applied, skipped, () -> bugsnag(classLoader));
        attempt("appsflyer", applied, skipped, () -> appsflyer(context, classLoader));
        attempt("facebook", applied, skipped, () -> facebook(classLoader));
        attempt("intercom", applied, skipped, () -> intercom(classLoader));
        Cheessey.i("telemetry disabled: " + applied + " skipped: " + skipped);
    }

    private interface Action {
        void run() throws Throwable;
    }

    private static void attempt(String name, List<String> applied, List<String> skipped, Action action) {
        try {
            action.run();
            applied.add(name);
        } catch (Throwable throwable) {
            skipped.add(name);
            Cheessey.d("telemetry " + name + " skipped: " + describe(throwable));
        }
    }

    private static String describe(Throwable throwable) {
        Throwable cause = throwable.getCause();
        return cause == null ? String.valueOf(throwable) : throwable + " caused by " + cause;
    }

    private static void crashlytics(ClassLoader classLoader) throws Throwable {
        Class<?> crashlytics = Class.forName("com.google.firebase.crashlytics.FirebaseCrashlytics", false, classLoader);
        Object instance = invoke(crashlytics, null, "getInstance");
        invoke(crashlytics, instance, "setCrashlyticsCollectionEnabled", Boolean.FALSE);
    }

    private static void analytics(Context context, ClassLoader classLoader) throws Throwable {
        Class<?> analytics = Class.forName("com.google.firebase.analytics.FirebaseAnalytics", false, classLoader);
        Object instance = invoke(analytics, null, "getInstance", context);
        invoke(analytics, instance, "setAnalyticsCollectionEnabled", Boolean.FALSE);
    }

    private static void performance(ClassLoader classLoader) throws Throwable {
        Class<?> performance = Class.forName("com.google.firebase.perf.FirebasePerformance", false, classLoader);
        Object instance = invoke(performance, null, "getInstance");
        invoke(performance, instance, "setPerformanceCollectionEnabled", Boolean.FALSE);
    }

    private static void bugsnag(ClassLoader classLoader) throws Throwable {
        Class<?> bugsnag = Class.forName("com.bugsnag.android.Bugsnag", false, classLoader);
        Object client = invoke(bugsnag, null, "getClient");
        if (client == null) {
            throw new IllegalStateException("bugsnag client missing");
        }
        invoke(client.getClass(), client, "setAutoNotify", Boolean.FALSE);
        invoke(client.getClass(), client, "setAutoDetectAnrs", Boolean.FALSE);
        invoke(client.getClass(), client, "setAutoDetectCrashes", Boolean.FALSE);
    }

    private static void appsflyer(Context context, ClassLoader classLoader) throws Throwable {
        Class<?> lib = Class.forName("com.appsflyer.AppsFlyerLib", false, classLoader);
        Object instance = invoke(lib, null, "getInstance");
        invoke(lib, instance, "stop", Boolean.TRUE, context);
        invoke(lib, instance, "anonymizeUser", Boolean.TRUE);
    }

    private static void facebook(ClassLoader classLoader) throws Throwable {
        Class<?> facebook = Class.forName("com.facebook.FacebookSdk", false, classLoader);
        invoke(facebook, null, "setAutoLogAppEventsEnabled", Boolean.FALSE);
        invoke(facebook, null, "setAutoInitEnabled", Boolean.FALSE);
        invoke(facebook, null, "setDataProcessingOptions", new String[]{"LDU"}, 0, 0);
    }

    private static void intercom(ClassLoader classLoader) throws Throwable {
        Class<?> intercom = Class.forName("io.intercom.android.sdk.Intercom", false, classLoader);
        Object client = invoke(intercom, null, "client");
        invoke(client.getClass(), client, "logout");
    }

    private static Object invoke(Class<?> type, Object target, String name, Object... arguments) throws Throwable {
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != arguments.length) {
                continue;
            }
            try {
                method.setAccessible(true);
                return method.invoke(target, arguments);
            } catch (IllegalArgumentException ignored) {
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
