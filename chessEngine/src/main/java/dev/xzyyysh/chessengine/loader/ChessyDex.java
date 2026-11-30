package dev.xzyyysh.chessengine.loader;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import dalvik.system.DexClassLoader;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ChessyDex {

    private final DexClassLoader classLoader;
    private final String dexPath;

    private ChessyDex(DexClassLoader classLoader, String dexPath) {
        this.classLoader = classLoader;
        this.dexPath = dexPath;
    }

    public static ChessyDex create(Context host, CheesseyPaths paths, ChessySource source) {
        if (source == null) {
            Cheessey.e("cannot create chessy classloader without source");
            return null;
        }

        List<File> archives = new ArrayList<>();
        addIfHasDex(archives, source.getBaseApk());
        for (File split : source.getSplits()) {
            addIfHasDex(archives, split);
        }
        ApplicationInfo hostInfo = host.getApplicationInfo();
        addIfHasDex(archives, new File(hostInfo.sourceDir));
        if (hostInfo.splitSourceDirs != null) {
            for (String split : hostInfo.splitSourceDirs) {
                addIfHasDex(archives, new File(split));
            }
        }

        if (archives.isEmpty()) {
            Cheessey.e("no dex archives found for chessy");
            return null;
        }

        StringBuilder dexPathBuilder = new StringBuilder();
        StringBuilder order = new StringBuilder();
        for (File archive : archives) {
            if (dexPathBuilder.length() > 0) {
                dexPathBuilder.append(File.pathSeparator);
                order.append('|');
            }
            dexPathBuilder.append(archive.getAbsolutePath());
            order.append(archive.getName());
        }

        File libraryDir = new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI);
        String dexPath = dexPathBuilder.toString();

        try {
            DexClassLoader classLoader = new DexClassLoader(
                    dexPath,
                    paths.getOdexDir().getAbsolutePath(),
                    libraryDir.isDirectory() ? libraryDir.getAbsolutePath() : null,
                    bootClassLoader());
            Cheessey.i("chessy classloader ready: archives=" + archives.size()
                    + " parent=boot"
                    + " order=" + order
                    + " odex=" + paths.getOdexDir().getAbsolutePath()
                    + " libs=" + libraryDir.getAbsolutePath());
            return new ChessyDex(classLoader, dexPath);
        } catch (Throwable throwable) {
            Cheessey.thrown("cannot create chessy classloader", throwable);
            return null;
        }
    }

    private static ClassLoader bootClassLoader() {
        ClassLoader system = ClassLoader.getSystemClassLoader();
        return system == null ? null : system.getParent();
    }

    private static void addIfHasDex(List<File> archives, File apk) {
        if (hasDex(apk)) {
            archives.add(apk);
        } else {
            Cheessey.d("skipping archive without dex: " + apk.getName());
        }
    }

    private static boolean hasDex(File apk) {
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith("classes") && name.endsWith(".dex")) {
                    return true;
                }
            }
        } catch (IOException e) {
            Cheessey.e("cannot read " + apk.getName(), e);
        }
        return false;
    }

    public boolean canLoad(String className) {
        if (classLoader == null || className == null) {
            return false;
        }
        try {
            Class<?> loaded = classLoader.loadClass(className);
            Cheessey.i("chessy class loaded: " + loaded.getName() + " via " + loaded.getClassLoader());
            return true;
        } catch (Throwable throwable) {
            Cheessey.thrown("cannot load chessy class " + className, throwable);
            return false;
        }
    }

    public DexClassLoader getClassLoader() {
        return classLoader;
    }

    public String getDexPath() {
        return dexPath;
    }
}
