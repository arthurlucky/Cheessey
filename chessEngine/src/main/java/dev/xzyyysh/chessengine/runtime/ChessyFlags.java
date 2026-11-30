package dev.xzyyysh.chessengine.runtime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import dev.xzyyysh.chessengine.CheesseyInit;

public final class ChessyFlags {

    private static final String FLAG_CLASS = "com.chess.featureflags.FeatureFlag";
    private static final String[] FORCED_ON = {"cee_binary", "cee_binary_direct_jni"};
    private static final String[] FORCED_OFF = {"cee_binary_killswitch"};

    private static volatile boolean applied;

    private ChessyFlags() {
    }

    public static void apply(ClassLoader classLoader) {
        if (applied || classLoader == null) {
            return;
        }
        try {
            Class<?> type = classLoader.loadClass(FLAG_CLASS);
            Method values = type.getMethod("values");
            Field name = type.getDeclaredField("flagName");
            Field override = type.getDeclaredField("localOverride");
            name.setAccessible(true);
            override.setAccessible(true);

            Object[] flags = (Object[]) values.invoke(null);
            StringBuilder report = new StringBuilder();
            for (Object flag : flags) {
                Object key = name.get(flag);
                if (!(key instanceof String)) {
                    continue;
                }
                String remote = (String) key;
                Boolean forced = forcedValue(remote);
                if (forced == null) {
                    continue;
                }
                override.set(flag, forced);
                report.append(remote).append('=').append(forced).append(' ');
            }
            applied = true;
            CheesseyInit.i("flags applied " + report.toString().trim());
        } catch (Throwable throwable) {
            CheesseyInit.e("flags apply failed", throwable);
        }
    }

    private static Boolean forcedValue(String key) {
        for (String on : FORCED_ON) {
            if (on.equals(key)) {
                return Boolean.TRUE;
            }
        }
        for (String off : FORCED_OFF) {
            if (off.equals(key)) {
                return Boolean.FALSE;
            }
        }
        return null;
    }
}
