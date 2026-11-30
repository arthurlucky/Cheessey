package dev.xzyyysh.chessengine.runtime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import dev.xzyyysh.chessengine.Cheessey;

public final class ChessyAds {

    private static final String[] AD_PREFIXES = {
            "org.prebid.",
            "com.google.android.gms.ads.",
            "com.vungle.",
            "com.applovin.",
            "com.facebook.ads.",
            "com.unity3d.",
            "com.ironsource.",
            "com.mbridge.",
            "com.chartboost.",
            "com.criteo.",
            "io.bidmachine.",
            "com.aditude."
    };

    private ChessyAds() {
    }

    public static boolean isAdComponent(String className) {
        if (className == null) {
            return false;
        }
        for (String prefix : AD_PREFIXES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public static void prepare(ClassLoader classLoader) {
        prebidBlock(classLoader);
        prebidTimeout(classLoader);
    }

    private static void prebidBlock(ClassLoader classLoader) {
        try {
            Class<?> host = Class.forName("org.prebid.mobile.Host", false, classLoader);
            Field custom = host.getField("CUSTOM");
            Object instance = custom.get(null);
            Method setUrl = host.getMethod("setHostUrl", String.class);
            setUrl.invoke(instance, "http://127.0.0.1:1/");
            Cheessey.i("prebid host redirected to localhost");
        } catch (Throwable throwable) {
            Cheessey.d("prebid host not redirected: " + throwable);
        }
    }

    private static void prebidTimeout(ClassLoader classLoader) {
        try {
            Class<?> prebid = Class.forName("org.prebid.mobile.PrebidMobile", false, classLoader);
            prebid.getMethod("setTimeoutMillis", int.class).invoke(null, 500);
            prebid.getMethod("setShareGeoLocation", boolean.class).invoke(null, false);
            Cheessey.i("prebid timeout reduced");
        } catch (Throwable throwable) {
            Cheessey.d("prebid timeout not reduced: " + throwable);
        }
    }
}
