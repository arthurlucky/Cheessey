package dev.xzyyysh.chessengine;

public final class ChessyConfig {

    public static final String PACKAGE_NAME = "com.chess";
    public static final String LAUNCHER_ACTIVITY = "com.chess.splash.SplashActivity";
    public static final String HOME_ACTIVITY = "com.chess.home.HomeActivity";
    public static final String REQUIRED_ABI = "arm64-v8a";
    public static final long SUPPORTED_VERSION_CODE = 280131L;
    public static final String SUPPORTED_VERSION_NAME = "4.10.29-googleplay";
    public static final String ACTION_BOOT_FINISHED = "dev.xzyyysh.cheesseyloader.CHESSY_BOOT_FINISHED";
    public static final String ACTION_ACTIVITY_READY = "dev.xzyyysh.cheesseyloader.CHESSY_ACTIVITY_READY";
    public static final String ACTION_BOOT_STAGE = "dev.xzyyysh.cheesseyloader.CHESSY_BOOT_STAGE";
    public static final String EXTRA_STAGE = "stage";
    public static final String EXTRA_DETAIL = "detail";
    public static final String ACTION_FIRST_FRAME = "dev.xzyyysh.cheesseyloader.CHESSY_FIRST_FRAME";

    private ChessyConfig() {
    }
}
