package dev.xzyyysh.chessengine.runtime;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Resources;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.loader.ChessySource;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class ChessyContext extends ContextWrapper {

    public static final String PREF_PREFIX = "chessy_";

    private static volatile Context hostContext;

    private final CheesseyPaths paths;
    private final ApplicationInfo chessyApplicationInfo;
    private final AssetManager chessyAssets;
    private final Resources chessyResources;
    private final ClassLoader chessyClassLoader;
    private final String frameworkPackageName;

    public ChessyContext(Context hostContext, ChessySource source, CheesseyPaths paths, ClassLoader chessyClassLoader) {
        super(hostContext.getApplicationContext());
        ChessyContext.hostContext = hostContext.getApplicationContext();
        this.paths = paths;
        this.chessyClassLoader = chessyClassLoader;
        this.frameworkPackageName = hostContext.getPackageName();

        ApplicationInfo installed = readInstalledApplicationInfo(hostContext);
        this.chessyApplicationInfo = buildApplicationInfo(installed, source, paths, frameworkPackageName);
        this.chessyAssets = buildAssetManager(source);
        Resources hostResources = hostContext.getResources();
        this.chessyResources = new Resources(chessyAssets,
                hostResources.getDisplayMetrics(),
                hostResources.getConfiguration());

        Cheessey.i("chessy context ready: pkg=" + chessyApplicationInfo.packageName
                + " data=" + chessyApplicationInfo.dataDir
                + " libs=" + chessyApplicationInfo.nativeLibraryDir);
    }

    private static ApplicationInfo readInstalledApplicationInfo(Context hostContext) {
        try {
            return hostContext.getPackageManager().getApplicationInfo(ChessyConfig.PACKAGE_NAME,
                    PackageManager.GET_META_DATA | PackageManager.GET_SHARED_LIBRARY_FILES);
        } catch (PackageManager.NameNotFoundException e) {
            Cheessey.w("installed application info unavailable for " + ChessyConfig.PACKAGE_NAME);
            return new ApplicationInfo();
        }
    }

    private static ApplicationInfo buildApplicationInfo(ApplicationInfo installed, ChessySource source,
                                                        CheesseyPaths paths, String frameworkPackageName) {
        ApplicationInfo info = new ApplicationInfo(installed);
        info.packageName = frameworkPackageName;
        info.sourceDir = source.getBaseApk().getAbsolutePath();
        info.publicSourceDir = info.sourceDir;
        info.nativeLibraryDir = new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI).getAbsolutePath();
        info.dataDir = paths.getDataDir().getAbsolutePath();
        info.deviceProtectedDataDir = info.dataDir;

        List<String> splits = new ArrayList<>();
        for (File split : source.getSplits()) {
            splits.add(split.getAbsolutePath());
        }
        if (splits.isEmpty()) {
            info.splitSourceDirs = null;
            info.splitPublicSourceDirs = null;
        } else {
            info.splitSourceDirs = splits.toArray(new String[0]);
            info.splitPublicSourceDirs = info.splitSourceDirs;
        }
        return info;
    }

    private static AssetManager buildAssetManager(ChessySource source) {
        try {
            AssetManager assets = AssetManager.class.getConstructor().newInstance();
            Method addAssetPath = AssetManager.class.getMethod("addAssetPath", String.class);
            addAssetPath.invoke(assets, source.getBaseApk().getAbsolutePath());
            for (File split : source.getSplits()) {
                addAssetPath.invoke(assets, split.getAbsolutePath());
            }
            return assets;
        } catch (Throwable throwable) {
            Cheessey.thrown("cannot build chessy asset manager", throwable);
            throw new IllegalStateException("chessy asset manager unavailable", throwable);
        }
    }

    public String readLabel() {
        int labelRes = chessyApplicationInfo.labelRes;
        if (labelRes == 0) {
            return null;
        }
        try {
            return chessyResources.getString(labelRes);
        } catch (Throwable throwable) {
            Cheessey.thrown("cannot read chessy label", throwable);
            return null;
        }
    }

    public static Context host() {
        return hostContext;
    }

    /**
     * Install a host context for a non-virtual integration (for example an LSPatch module).
     * The virtual-app loader uses the constructor above; modules can point the GUI at their
     * own resource table without booting a second application.
     */
    public static void installHost(Context context) {
        hostContext = context;
    }

    @Override
    public String getPackageName() {
        return frameworkPackageName;
    }

    @Override
    public AssetManager getAssets() {
        return chessyAssets;
    }

    @Override
    public Resources getResources() {
        return chessyResources;
    }

    @Override
    public ClassLoader getClassLoader() {
        return chessyClassLoader;
    }

    @Override
    public ApplicationInfo getApplicationInfo() {
        return chessyApplicationInfo;
    }

    @Override
    public String getPackageCodePath() {
        return chessyApplicationInfo.sourceDir;
    }

    @Override
    public String getPackageResourcePath() {
        return chessyApplicationInfo.sourceDir;
    }

    @Override
    public File getFilesDir() {
        return directory("files");
    }

    @Override
    public File getCacheDir() {
        return directory("cache");
    }

    @Override
    public File getNoBackupFilesDir() {
        return directory("no_backup");
    }

    @Override
    public File getCodeCacheDir() {
        return directory("code_cache");
    }

    @Override
    public File getDataDir() {
        return paths.getDataDir();
    }

    @Override
    public File getDatabasePath(String name) {
        File databases = directory("databases");
        return new File(databases, name);
    }

    @Override
    public File getObbDir() {
        return directory("obb");
    }

    @Override
    public File getExternalFilesDir(String type) {
        return type == null ? directory("external_files") : directory("external_files/" + type);
    }

    @Override
    public File[] getExternalFilesDirs(String type) {
        return new File[]{getExternalFilesDir(type)};
    }

    @Override
    public File getExternalCacheDir() {
        return directory("external_cache");
    }

    @Override
    public File[] getExternalCacheDirs() {
        return new File[]{getExternalCacheDir()};
    }

    @Override
    public File[] getExternalMediaDirs() {
        return new File[]{directory("external_media")};
    }

    @Override
    public File[] getObbDirs() {
        return new File[]{getObbDir()};
    }

    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return super.getSharedPreferences(PREF_PREFIX + name, mode);
    }

    private File directory(String name) {
        File directory = new File(paths.getDataDir(), name);
        if (!directory.isDirectory()) {
            directory.mkdirs();
        }
        return directory;
    }

}
