package dev.xzyyysh.chessengine.runtime;

import android.content.ContentProvider;
import android.content.Context;
import android.content.pm.ProviderInfo;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.boot.ChessyStages;
import java.lang.reflect.Method;
import java.util.List;

public final class ChessyProviders {

    private static final java.util.List<Runnable> deferred = new java.util.ArrayList<>();
    private static ChessyContext deferredContext;
    private static ClassLoader deferredClassLoader;

    private ChessyProviders() {
    }

    public static int start(ChessyContext context, ClassLoader classLoader, List<ProviderInfo> providers) {
        int started = 0;
        if (providers == null) {
            return started;
        }

        for (ProviderInfo info : providers) {
            if (info == null || info.name == null) {
                continue;
            }
            if (ChessyAds.isAdComponent(info.name)) {
                Cheessey.i("providers deferred " + info.name);
                defer(context, classLoader, info);
                continue;
            }
            if (startProvider(context, classLoader, info)) {
                started++;
            }
        }

        Cheessey.i("providers ready " + started + "/" + providers.size());
        return started;
    }

    private static void defer(ChessyContext context, ClassLoader classLoader, ProviderInfo info) {
        deferredContext = context;
        deferredClassLoader = classLoader;
        deferred.add(() -> startDeferredProvider(deferredContext, deferredClassLoader, info));
    }

    public static int startDeferred() {
        if (deferred.isEmpty()) {
            return 0;
        }
        int started = 0;
        for (Runnable action : new java.util.ArrayList<>(deferred)) {
            action.run();
            started++;
        }
        deferred.clear();
        Cheessey.i("providers deferred ready " + started);
        return started;
    }

    private static boolean startProvider(ChessyContext context, ClassLoader classLoader, ProviderInfo info) {
        try {
            if (info.applicationInfo == null) {
                info.applicationInfo = context.getApplicationInfo();
            }
            Class<?> providerClass = classLoader.loadClass(info.name);
            ContentProvider provider = (ContentProvider) providerClass.getConstructor().newInstance();
            attachInfo(provider, context, info);
            provider.onCreate();
            Cheessey.i("providers started " + info.name + " authorities=" + info.authority);
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("providers failed " + info.name, throwable);
            ChessyStages.emitThrowable(context, "provider " + simpleName(info.name), throwable);
            return false;
        }
    }

    private static void startDeferredProvider(ChessyContext context, ClassLoader classLoader, ProviderInfo info) {
        try {
            if (info.applicationInfo == null) {
                info.applicationInfo = context.getApplicationInfo();
            }
            Class<?> providerClass = classLoader.loadClass(info.name);
            ContentProvider provider = (ContentProvider) providerClass.getConstructor().newInstance();
            attachInfo(provider, context, info);
            provider.onCreate();
            Cheessey.i("providers started deferred " + info.name);
        } catch (Throwable throwable) {
            Cheessey.e("providers failed deferred " + info.name, throwable);
        }
    }

    private static String simpleName(String name) {
        int separator = name.lastIndexOf('.');
        return separator < 0 ? name : name.substring(separator + 1);
    }

    private static void attachInfo(ContentProvider provider, Context context, ProviderInfo info) throws Exception {
        Method method = ContentProvider.class.getDeclaredMethod("attachInfo", Context.class, ProviderInfo.class);
        method.setAccessible(true);
        method.invoke(provider, context, info);
    }
}
