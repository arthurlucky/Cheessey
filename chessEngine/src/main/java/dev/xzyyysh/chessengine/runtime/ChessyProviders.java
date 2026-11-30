package dev.xzyyysh.chessengine.runtime;

import android.content.ContentProvider;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.os.Bundle;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.boot.ChessyStages;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ChessyProviders {

    private static final String STARTUP_PROVIDER = "androidx.startup.InitializationProvider";
    private static final String STARTUP_VALUE = "androidx.startup";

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
            if (STARTUP_PROVIDER.equals(info.name)) {
                started += startInitializers(context, classLoader, info.metaData) > 0 ? 1 : 0;
                continue;
            }
            try {
                if (info.applicationInfo == null) {
                    info.applicationInfo = context.getApplicationInfo();
                }
                Class<?> providerClass = classLoader.loadClass(info.name);
                ContentProvider provider = (ContentProvider) providerClass.getConstructor().newInstance();
                attachInfo(provider, context, info);
                provider.onCreate();
                started++;
                Cheessey.i("providers started " + info.name + " authorities=" + info.authority);
            } catch (Throwable throwable) {
                Cheessey.e("providers failed " + info.name, throwable);
                ChessyStages.emitThrowable(context, "provider " + simpleName(info.name), throwable);
            }
        }

        Cheessey.i("providers ready " + started + "/" + providers.size());
        return started;
    }

    private static void defer(ChessyContext context, ClassLoader classLoader, ProviderInfo info) {
        deferredContext = context;
        deferredClassLoader = classLoader;
        deferred.add(() -> startProvider(deferredContext, deferredClassLoader, info));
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

    private static void startProvider(ChessyContext context, ClassLoader classLoader, ProviderInfo info) {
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

    private static int startInitializers(ChessyContext context, ClassLoader classLoader, Bundle metadata) {
        if (metadata == null) {
            Cheessey.w("startup provider without metadata");
            return 0;
        }

        Set<String> visited = new HashSet<>();
        int started = 0;
        for (String key : metadata.keySet()) {
            Object value = metadata.get(key);
            if (!STARTUP_VALUE.equals(String.valueOf(value))) {
                continue;
            }
            if (startInitializer(context, classLoader, key, visited)) {
                started++;
            }
        }
        Cheessey.i("startup initializers " + started);
        return started;
    }

    private static boolean startSpecial(ChessyContext context, ClassLoader classLoader, String className) {
        try {
            if ("androidx.lifecycle.ProcessLifecycleInitializer".equals(className)) {
                Class<?> owner = classLoader.loadClass("androidx.lifecycle.ProcessLifecycleOwner");
                owner.getMethod("get").invoke(null);
                Cheessey.i("startup started " + className);
                return true;
            }
            if ("androidx.emoji2.text.EmojiCompatInitializer".equals(className)) {
                Class<?> config = classLoader.loadClass("androidx.emoji2.text.DefaultEmojiCompatConfig");
                Object emojiConfig = config.getMethod("create", Context.class).invoke(null, context);
                Class<?> emoji = classLoader.loadClass("androidx.emoji2.text.EmojiCompat");
                emoji.getMethod("init", Class.forName("androidx.emoji2.text.EmojiCompat$Config"))
                        .invoke(null, emojiConfig);
                Cheessey.i("startup started " + className);
                return true;
            }
            return false;
        } catch (Throwable throwable) {
            Cheessey.d("startup special not handled " + className + ": " + throwable);
            return false;
        }
    }

    private static boolean startInitializer(ChessyContext context, ClassLoader classLoader, String className, Set<String> visited) {
        if (className == null || !visited.add(className)) {
            return true;
        }

        if (startSpecial(context, classLoader, className)) {
            return true;
        }

        try {
            Class<?> initializerClass = classLoader.loadClass(className);
            Object initializer = initializerClass.getConstructor().newInstance();

            try {
                List<?> dependencies = (List<?>) initializerClass.getMethod("dependencies").invoke(initializer);
                if (dependencies != null) {
                    for (Object dependency : dependencies) {
                        startInitializer(context, classLoader, cleanClassName(String.valueOf(dependency)), visited);
                    }
                }
            } catch (NoSuchMethodException ignored) {
                Cheessey.d("startup without dependencies: " + className);
            }

            initializerClass.getMethod("create", Context.class).invoke(initializer, context);
            Cheessey.i("startup started " + className);
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("startup failed " + className, throwable);
            return false;
        }
    }

    private static String cleanClassName(String value) {
        return value.startsWith("class ") ? value.substring("class ".length()) : value;
    }

    private static void attachInfo(ContentProvider provider, Context context, ProviderInfo info) throws Exception {
        Method method = ContentProvider.class.getDeclaredMethod("attachInfo", Context.class, ProviderInfo.class);
        method.setAccessible(true);
        method.invoke(provider, context, info);
    }
}
