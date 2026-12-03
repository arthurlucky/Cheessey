package dev.xzyyysh.cheessey.ads;

import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.xzyyysh.cheessey.BuildConfig;

public final class CheesseyAds {

    public static final String TAG = "CheesseyAds";

    private static final boolean DEBUG = BuildConfig.DEBUG;

    private static final String[] DEFAULT_RULES = {
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "firebaseinappmessaging.googleapis.com",
            "app-measurement.com",
            "google-analytics.com",
            "crashlytics.com",
            "appsflyer.com",
            "appsflyersdk.com",
            "inmobi.com",
            "vungle.com",
            "aditude.io",
            "prebid-server.com",
            "confiant.com",
            "amazon-adsystem.com",
            "applovin.com",
            "unityads.unity3d.com",
            "ironsrc.com",
            "ironsource.com",
            "chartboost.com",
            "mintegral.com",
            "bidmachine.io",
            "criteo.com",
            "criteo.net",
            "mopub.com",
            "adcolony.com",
            "smartadserver.com",
            "teads.tv",
            "fyber.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "cas.ai",
    };

    private static final Map<String, Integer> hits = new LinkedHashMap<>();
    private static final int LOG_PER_HOST = 3;
    private static final int LOG_EVERY = 50;

    private static volatile boolean available;

    static {
        try {
            System.loadLibrary("cheessey");
            available = true;
        } catch (Throwable throwable) {
            Log.w(TAG, "native library unavailable: " + throwable);
        }
    }

    private CheesseyAds() {
    }

    public static boolean start() {
        return start(new String[0]);
    }

    public static boolean start(String[] extra) {
        if (!available) {
            return false;
        }
        try {
            String[] rules = merge(DEFAULT_RULES, extra);
            boolean started = nativeStart(CheesseyAds.class, rules);
            if (DEBUG) {
                Log.i(TAG, "blocklist " + (started ? "started with " + rules.length + " rules" : "not started"));
            }
            return started;
        } catch (Throwable throwable) {
            Log.e(TAG, "blocklist start failed", throwable);
            return false;
        }
    }

    public static void stop() {
        if (!available) {
            return;
        }
        try {
            nativeStop();
            if (DEBUG) {
                Log.i(TAG, "blocklist stopped");
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "blocklist stop failed", throwable);
        }
    }

    public static boolean isActive() {
        return available && nativeActive();
    }

    public static String report() {
        synchronized (hits) {
            StringBuilder summary = new StringBuilder();
            for (Map.Entry<String, Integer> entry : hits.entrySet()) {
                if (summary.length() > 0) {
                    summary.append(", ");
                }
                summary.append(entry.getKey()).append('=').append(entry.getValue());
            }
            return summary.length() == 0 ? "none" : summary.toString();
        }
    }

    private static void onBlocked(String host) {
        String label = host == null || host.isEmpty() ? "?" : host;
        int count;
        synchronized (hits) {
            Integer previous = hits.get(label);
            count = previous == null ? 1 : previous + 1;
            hits.put(label, count);
        }
        if (DEBUG && (count <= LOG_PER_HOST || count % LOG_EVERY == 0)) {
            Log.i(TAG, "blocked " + label + " (" + count + ")");
        }
    }

    private static String[] merge(String[] base, String[] extra) {
        List<String> merged = new ArrayList<>(base.length + (extra == null ? 0 : extra.length));
        for (String rule : base) {
            merged.add(rule);
        }
        if (extra != null) {
            for (String rule : extra) {
                if (rule != null && !rule.isEmpty() && !merged.contains(rule)) {
                    merged.add(rule);
                }
            }
        }
        return merged.toArray(new String[0]);
    }

    private static native boolean nativeStart(Class<?> receiver, String[] rules);

    private static native void nativeStop();

    private static native boolean nativeActive();
}
