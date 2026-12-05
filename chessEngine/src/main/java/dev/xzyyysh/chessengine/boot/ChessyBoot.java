package dev.xzyyysh.chessengine.boot;

import android.app.Application;
import android.content.Intent;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.crash.CrashReporter;
import dev.xzyyysh.chessengine.loader.ChessyDex;
import dev.xzyyysh.chessengine.loader.ChessyLibraries;
import dev.xzyyysh.chessengine.loader.ChessyPackage;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.loader.ChessySupport;
import dev.xzyyysh.chessengine.engine.ChessyEngine;
import dev.xzyyysh.chessengine.runtime.ChessyAds;
import dev.xzyyysh.chessengine.runtime.ChessyApplication;
import dev.xzyyysh.chessengine.runtime.ChessyContext;
import dev.xzyyysh.chessengine.runtime.ChessyFlags;
import dev.xzyyysh.chessengine.runtime.ChessyProviders;
import dev.xzyyysh.chessengine.runtime.ChessyTelemetry;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import dev.xzyyysh.cheessey.CheesseyDebug;

import java.io.File;

public final class ChessyBoot {

    private static volatile boolean booted;

    private ChessyBoot() {
    }

    public static boolean boot(Application host) {
        if (booted) {
            Cheessey.w("chessy boot already finished");
            return true;
        }

        try {
            ChessyConfig.captureLoaderVersion(host);
            CheesseyPaths paths = CheesseyPaths.of(host);
            File debugMarker = new File(paths.getRoot(), "debug_logs");
            CheesseyDebug.bind(debugMarker);
            ChessyEngine.setPaths(paths);
            ChessySource source = ChessySource.resolve(host, paths);
            if (source == null) {
                return false;
            }

            ChessyPackage chessy = ChessyPackage.read(host.getPackageManager(), source,
                    new File(paths.getRoot(), ChessyPackage.CACHE_NAME));
            ChessySupport.Status status = ChessySupport.evaluate(source, chessy);
            if (status != ChessySupport.Status.READY) {
                String reason = ChessySupport.describe(status, source, chessy);
                Cheessey.e("chessy not supported: " + reason);
                return false;
            }

            new ChessyLibraries(paths, source).extract();

            ChessyDex dex = ChessyDex.create(host, paths, source);
            if (dex == null) {
                return false;
            }

            ChessyCrash.install(host, dex.getClassLoader());
            ChessyAds.prepare(dex.getClassLoader());
            CheesseyDebug.bindNative(debugMarker);
            ChessyContext context = new ChessyContext(host, source, paths, dex.getClassLoader());
            ChessyApplication application = ChessyApplication.create(context, dex.getClassLoader(),
                    chessy.getApplicationClassName());
            if (application == null) {
                return false;
            }

            ChessyActivityThread.patch(context, application.getApplication(), source, chessy, dex.getClassLoader());
            ChessyTelemetry.disable(context, dex.getClassLoader());

            ChessyFlags.apply(dex.getClassLoader());

            application.onCreate();
            CrashReporter.install(host);

            int providers = ChessyProviders.start(context, dex.getClassLoader(), chessy.getProviders());
            CrashReporter.install(host);
            ChessyTelemetry.disable(context, dex.getClassLoader());

            ChessyWatchdog.start();
            booted = true;
            Cheessey.i("chessy boot finished in " + host.getProcessName());
            host.sendBroadcast(new Intent(ChessyConfig.ACTION_BOOT_FINISHED).setPackage(host.getPackageName()));
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("chessy boot failed", throwable);
            return false;
        }
    }
}
