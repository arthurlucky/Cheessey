package dev.xzyyysh.chessengine.boot;

import android.content.Context;

import dev.xzyyysh.chessengine.Cheessey;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ChessyCrash {

    private static final String CHESSY_CLASS_PREFIX = "com.chess.";
    private static final int MAX_FRAMES = 16;

    private static final AtomicBoolean installed = new AtomicBoolean(false);
    private static Thread.UncaughtExceptionHandler previous;
    private static ClassLoader chessyClassLoader;
    private static WeakReference<Context> hostContext;

    private ChessyCrash() {
    }

    public static void install(Context context, ClassLoader classLoader) {
        chessyClassLoader = classLoader;
        hostContext = new WeakReference<>(context.getApplicationContext());
        if (!installed.compareAndSet(false, true)) {
            return;
        }

        previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            boolean guest = comesFromChessy(throwable);
            Cheessey.e((guest ? "chessy crash [guest] on " : "chessy crash [host] on ") + thread.getName(), throwable);
            Context hostApplication = hostContext == null ? null : hostContext.get();
            if (hostApplication != null) {
                ChessyStages.emitThrowable(hostApplication, guest ? "crash guest" : "crash host", throwable);
            }
            if (!guest && previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
        Cheessey.i("chessy crash guard installed");
    }

    private static boolean comesFromChessy(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            StackTraceElement[] frames = current.getStackTrace();
            int limit = Math.min(frames.length, MAX_FRAMES);
            for (int index = 0; index < limit; index++) {
                if (isChessyClass(frames[index].getClassName())) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isChessyClass(String className) {
        if (className.startsWith(CHESSY_CLASS_PREFIX)) {
            return true;
        }
        ClassLoader classLoader = chessyClassLoader;
        if (classLoader == null) {
            return false;
        }
        try {
            Class.forName(className, false, classLoader);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
