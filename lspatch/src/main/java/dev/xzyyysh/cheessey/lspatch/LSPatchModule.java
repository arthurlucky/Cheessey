package dev.xzyyysh.cheessey.lspatch;

import android.app.Activity;
import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.engine.ChessyEngine;
import dev.xzyyysh.chessengine.live.ChessyLive;
import dev.xzyyysh.chessengine.loader.ChessyLibraries;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.runtime.ChessyContext;
import dev.xzyyysh.chessengine.runtime.ChessyInstrumentation;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

/**
 * Implementation loaded inside the real Chess.com process by {@link LSPatchEntry}.
 *
 * <p>Unlike the virtual-app loader, the original application is already running. We therefore
 * do not boot a second application; we only prepare the engine paths, expose this module's
 * resources to the existing GUI, and attach the overlay to the real activities.</p>
 */
public final class LSPatchModule {

    private static String moduleApk;
    private static File moduleLibDir;
    private static volatile boolean initialized;
    private static volatile boolean initializing;

    private LSPatchModule() {
    }

    public static void start(String apkPath, String libDir) {
        moduleApk = apkPath;
        moduleLibDir = new File(libDir);
        Cheessey.i("lspatch module prepared " + apkPath + " libs=" + libDir);
    }

    public static void onActivity(Activity activity, String phase) {
        if (activity == null) {
            return;
        }
        if ("destroy".equals(phase)) {
            if (initialized) {
                ChessyLive.detach(activity);
            }
            return;
        }
        try {
            initialize(activity);
        } catch (Throwable throwable) {
            Cheessey.e("lspatch initialize failed", throwable);
            return;
        }
        if (!initialized) {
            return;
        }
        try {
            // Online games set FLAG_SECURE, which turns their recordings black. We are in the
            // real process now, so clear it and keep it clear while the activity lives.
            ChessyInstrumentation.keepUnsecured(activity);
            ChessyLive.attach(activity);
        } catch (Throwable throwable) {
            Cheessey.e("lspatch activity attach failed " + activity.getClass().getName(), throwable);
        }
    }

    private static void initialize(Activity activity) {
        if (initialized) {
            return;
        }
        synchronized (LSPatchModule.class) {
            if (initialized) {
                return;
            }
            if (initializing) {
                return;
            }
            initializing = true;
            try {
                Context target = activity.getApplicationContext();
                ModuleContext module = new ModuleContext(target, moduleApk,
                        LSPatchModule.class.getClassLoader());
                ChessyContext.installHost(module);
                ChessyConfig.LOADER_VERSION_NAME = BuildConfig.VERSION_NAME;
                ChessyConfig.LOADER_VERSION_CODE = BuildConfig.VERSION_CODE;

                CheesseyPaths paths = CheesseyPaths.of(module);
                paths.prepare();
                ChessyEngine.setPaths(paths);

                copyModuleLibraries(paths);
                extractTargetLibraries(module, paths);
                preloadNativeLibraries();
                ChessySettings.load(paths.getRoot());

                initialized = true;
                Cheessey.i("lspatch module ready paths=" + paths.getRoot().getAbsolutePath());
            } finally {
                initializing = false;
            }
        }
    }

    /**
     * The executable Stockfish is not a JNI library, so it cannot be loaded through the child
     * class loader. Copy it to the writable engine library directory where ChessyUci looks.
     */
    private static void copyModuleLibraries(CheesseyPaths paths) {
        File target = new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI);
        if (!target.isDirectory() && !target.mkdirs()) {
            Cheessey.e("lspatch cannot create engine lib dir " + target);
            return;
        }
        copy(new File(moduleLibDir, "libstockfish.so"), new File(target, "libstockfish.so"));
    }

    /**
     * Copy the target app's own libraries (notably libcee.so) so the optional Native engine can
     * be used. If the patched APK no longer exposes them, Auto mode simply falls back to
     * Stockfish.
     */
    private static void extractTargetLibraries(Context context, CheesseyPaths paths) {
        try {
            ChessySource source = ChessySource.resolve(context, paths);
            if (source == null) {
                Cheessey.w("lspatch target libraries unavailable");
                return;
            }
            new ChessyLibraries(paths, source).extract();
        } catch (Throwable throwable) {
            Cheessey.w("lspatch target library extraction failed: " + throwable);
        }
    }

    /**
     * Preload the shared libraries that other module libraries depend on. ONNX Runtime's JNI
     * library is left for its own static initializer, which will find it through the child
     * class loader's library search path.
     */
    private static void preloadNativeLibraries() {
        String[] names = {"libc++_shared.so", "libshadowhook.so", "libonnxruntime.so"};
        for (String name : names) {
            File file = new File(moduleLibDir, name);
            if (!file.isFile()) {
                continue;
            }
            try {
                System.load(file.getAbsolutePath());
                Cheessey.i("lspatch preloaded " + name);
            } catch (Throwable throwable) {
                Cheessey.w("lspatch preload skipped " + name + ": " + throwable);
            }
        }
    }

    private static void copy(File from, File to) {
        if (from == null || !from.isFile()) {
            Cheessey.w("lspatch missing " + (from == null ? "null" : from.getAbsolutePath()));
            return;
        }
        if (to.isFile() && to.length() == from.length()) {
            to.setExecutable(true, false);
            return;
        }
        File temp = new File(to.getAbsolutePath() + ".tmp");
        try (FileInputStream input = new FileInputStream(from);
             FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            output.flush();
        } catch (Throwable throwable) {
            Cheessey.e("lspatch copy failed " + from.getName(), throwable);
            return;
        }
        if (to.exists() && !to.delete()) {
            Cheessey.e("lspatch cannot replace " + to);
            return;
        }
        if (!temp.renameTo(to)) {
            Cheessey.e("lspatch cannot publish " + to);
            return;
        }
        to.setReadable(true, false);
        to.setExecutable(true, false);
    }
}
