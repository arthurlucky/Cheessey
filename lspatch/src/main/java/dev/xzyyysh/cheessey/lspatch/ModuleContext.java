package dev.xzyyysh.cheessey.lspatch;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.AssetManager;
import android.content.res.Resources;

import java.io.File;
import java.lang.reflect.Method;

/**
 * A context that keeps the target app as its base (files, preferences, package manager) but
 * exposes the module APK's resources and class loader. The GUI is inflated from this resource
 * table, so it does not need any layout or drawable in the Chess.com APK.
 */
final class ModuleContext extends ContextWrapper {

    private final String apkPath;
    private final ClassLoader loader;
    private final AssetManager assets;
    private final Resources resources;

    ModuleContext(Context target, String apkPath, ClassLoader loader) {
        super(target);
        this.apkPath = apkPath;
        this.loader = loader;
        this.assets = assets(apkPath);
        Resources base = target.getResources();
        this.resources = new Resources(assets, base.getDisplayMetrics(), base.getConfiguration());
    }

    private static AssetManager assets(String apkPath) {
        try {
            AssetManager manager = AssetManager.class.getDeclaredConstructor().newInstance();
            Method addAssetPath = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
            addAssetPath.setAccessible(true);
            Object cookie = addAssetPath.invoke(manager, apkPath);
            if (!(cookie instanceof Integer) || ((Integer) cookie) == 0) {
                throw new IllegalStateException("addAssetPath returned " + cookie);
            }
            return manager;
        } catch (Throwable throwable) {
            throw new IllegalStateException("cannot open module resources", throwable);
        }
    }

    @Override
    public Context getApplicationContext() {
        return this;
    }

    @Override
    public AssetManager getAssets() {
        return assets;
    }

    @Override
    public Resources getResources() {
        return resources;
    }

    @Override
    public ClassLoader getClassLoader() {
        return loader;
    }

    @Override
    public String getPackageCodePath() {
        return apkPath;
    }

    @Override
    public String getPackageResourcePath() {
        return apkPath;
    }

    @Override
    public File getFilesDir() {
        return getBaseContext().getFilesDir();
    }

    @Override
    public File getCacheDir() {
        return getBaseContext().getCacheDir();
    }

    @Override
    public File getCodeCacheDir() {
        return getBaseContext().getCodeCacheDir();
    }

    @Override
    public File getNoBackupFilesDir() {
        return getBaseContext().getNoBackupFilesDir();
    }

    @Override
    public File getDataDir() {
        return getBaseContext().getDataDir();
    }
}
