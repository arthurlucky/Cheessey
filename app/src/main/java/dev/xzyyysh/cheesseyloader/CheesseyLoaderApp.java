package dev.xzyyysh.cheesseyloader;

import android.app.Application;

import dev.xzyyysh.cheessey.CheesseyNet;
import dev.xzyyysh.cheessey.ads.CheesseyAds;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.boot.ChessyBoot;
import dev.xzyyysh.chessengine.ChessyConfig;

public class CheesseyLoaderApp extends Application {

    private static final String CHESSY_PROCESS_SUFFIX = ":chessy";

    @Override
    public void onCreate() {
        super.onCreate();

        String processName = getProcessName();
        Cheessey.i("application started in " + processName);

        if (processName != null && processName.endsWith(CHESSY_PROCESS_SUFFIX)) {
            Cheessey.attachConsole(this);
            CheesseyAds.start();
            // manually disabled, not needed for now xd
            // CheesseyNet.start();

            Cheessey.i("booting chessy in " + ChessyConfig.PACKAGE_NAME);
            boolean booted = ChessyBoot.boot(this);
            Cheessey.i("chessy boot result " + booted);
        }
    }
}
