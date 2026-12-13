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

import org.lsposed.hiddenapibypass.HiddenApiBypass;

public class CheesseyLoaderApp extends Application {

    private static final String CHESSY_PROCESS_SUFFIX = ":chessy";

    @Override
    public void onCreate() {
        super.onCreate();

        // Install this before any window/view is created. SurfaceControl's skip-screenshot
        // methods are hidden APIs and ART caches their access flags on first use, so a late
        // exemption can leave streaming permanently unavailable (notably on Android 13).
        try {
            boolean ok = HiddenApiBypass.addHiddenApiExemptions("");
            Cheessey.i("early hidden api exemptions=" + ok);
        } catch (Throwable throwable) {
            Cheessey.e("early hidden api exemptions failed", throwable);
        }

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
