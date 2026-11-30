package dev.xzyyysh.chessengine.boot;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.concurrent.atomic.AtomicLong;

import dev.xzyyysh.chessengine.Cheessey;

public final class ChessyWatchdog {

    private static final long TICK_MS = 400L;
    private static final long BLOCK_MS = 1500L;
    private static final long REPORT_MS = 4000L;
    private static final int FRAMES = 30;

    private static final AtomicLong ticks = new AtomicLong();
    private static volatile boolean started;
    private static volatile Thread ui;

    private ChessyWatchdog() {
    }

    public static void attach(Thread thread) {
        if (thread != null && ui == null) {
            ui = thread;
        }
    }

    public static void start() {
        if (started) {
            return;
        }
        started = true;

        Handler handler = new Handler(Looper.getMainLooper());
        Thread thread = new Thread(() -> loop(handler), "chessy-watchdog");
        thread.setDaemon(true);
        thread.start();
        Cheessey.i("watchdog started");
    }

    private static void loop(Handler handler) {
        long lastChange = SystemClock.uptimeMillis();
        long lastTicks = ticks.get();
        long lastReport = 0L;

        while (true) {
            handler.post(ticks::incrementAndGet);
            try {
                Thread.sleep(TICK_MS);
            } catch (InterruptedException interrupted) {
                return;
            }

            long current = ticks.get();
            long now = SystemClock.uptimeMillis();
            if (current != lastTicks) {
                lastTicks = current;
                lastChange = now;
                continue;
            }
            long blocked = now - lastChange;
            if (blocked < BLOCK_MS || now - lastReport < REPORT_MS) {
                continue;
            }
            lastReport = now;
            report(blocked);
        }
    }

    private static void report(long blocked) {
        Thread main = ui != null ? ui : Looper.getMainLooper().getThread();
        if (main == null || main.getState() == Thread.State.NEW || main == Thread.currentThread()) {
            Cheessey.w("ui thread stalled " + blocked + "ms");
            return;
        }
        StackTraceElement[] frames = main.getStackTrace();
        StringBuilder builder = new StringBuilder("main thread stuck ")
                .append(blocked).append("ms state=").append(main.getState());
        int limit = Math.min(frames.length, FRAMES);
        for (int index = 0; index < limit; index++) {
            builder.append("\n    at ").append(frames[index]);
        }
        Cheessey.w(builder.toString());
    }
}
