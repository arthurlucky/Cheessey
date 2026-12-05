package dev.xzyyysh.cheesseyloader;

import android.app.Application;

import java.io.File;

import dev.xzyyysh.cheessey.CheesseyNet;
import dev.xzyyysh.cheessey.ads.CheesseyAds;
import dev.xzyyysh.cheesseyloader.update.UpdateChecker;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.boot.ChessyBoot;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.crash.CrashReporter;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

public class CheesseyLoaderApp extends Application {

    private static final String CHESSY_PROCESS_SUFFIX = ":chessy";

    @Override
    public void onCreate() {
        super.onCreate();

        CrashReporter.install(this);
        dev.xzyyysh.cheessey.CheesseyDebug.bind(
                new File(CheesseyPaths.of(this).getRoot(), "debug_logs"));

        String processName = getProcessName();
        Cheessey.i("application started in " + processName);

        if (processName != null && processName.endsWith(CHESSY_PROCESS_SUFFIX)) {
            CheesseyAds.start();
            // CheesseyNet.start();

            Cheessey.i("booting chessy in " + ChessyConfig.PACKAGE_NAME);
            boolean booted = ChessyBoot.boot(this);
            Cheessey.i("chessy boot result " + booted);
        } else if (getPackageName().equals(processName)) {
            UpdateChecker.start(this);
        }
    }
}
