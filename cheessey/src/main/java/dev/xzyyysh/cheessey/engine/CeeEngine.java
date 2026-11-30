package dev.xzyyysh.cheessey.engine;

public final class CeeEngine {

    static {
        System.loadLibrary("cheessey");
    }

    private CeeEngine() {
    }

    public static native boolean nativeLoad(String path);

    public static native boolean nativeReady();

    public static native void nativeInit(int processors, int pool);

    public static native boolean nativeSetLogFile(String path);

    public static native void nativeEnableLog();

    public static native int nativeNewFeature(int gamePoint, int feature, byte[] data);

    public static native int nativeRun(int handle, boolean async);

    public static native int nativeUpdate(int handle, byte[] out, boolean nonBlocking);

    public static native void nativeStop(int handle, boolean nonBlocking);

    public static native void nativeDisposeFeature(int handle);

    public static native void nativeDisposeGame(int gamePoint);

    public static native boolean nativeIsValidGamePoint(int gamePoint);

    public static native String nativeLastError();

    public static native String nativeLibDir();
}
