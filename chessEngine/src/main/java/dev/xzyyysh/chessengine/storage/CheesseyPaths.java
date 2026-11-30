package dev.xzyyysh.chessengine.storage;

import android.content.Context;
import dev.xzyyysh.chessengine.Cheessey;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class CheesseyPaths {

    private static final String ROOT_DIR = "chessy";
    private static final String APK_DIR = "apk";
    private static final String BASE_APK_NAME = "com.chess.apk";
    private static final String SPLITS_DIR = "splits";
    private static final String DATA_DIR = "data";
    private static final String ODEX_DIR = "odex";
    private static final String LIB_DIR = "lib";

    private final File root;
    private final File apkDir;
    private final File splitsDir;
    private final File dataDir;
    private final File odexDir;
    private final File libDir;

    private CheesseyPaths(File root) {
        this.root = root;
        this.apkDir = new File(root, APK_DIR);
        this.splitsDir = new File(apkDir, SPLITS_DIR);
        this.dataDir = new File(root, DATA_DIR);
        this.odexDir = new File(root, ODEX_DIR);
        this.libDir = new File(root, LIB_DIR);
    }

    public static CheesseyPaths of(Context context) {
        return new CheesseyPaths(new File(context.getFilesDir(), ROOT_DIR));
    }

    public static CheesseyPaths at(File root) {
        return new CheesseyPaths(root);
    }

    public boolean prepare() {
        boolean created = apkDir.isDirectory() && splitsDir.isDirectory()
                && dataDir.isDirectory() && odexDir.isDirectory() && libDir.isDirectory();
        apkDir.mkdirs();
        splitsDir.mkdirs();
        dataDir.mkdirs();
        odexDir.mkdirs();
        libDir.mkdirs();
        Cheessey.d("prepared chessy root " + root.getAbsolutePath() + " reused=" + created);
        return created;
    }

    public boolean hasBaseApk() {
        File baseApk = getBaseApk();
        return baseApk.isFile() && baseApk.length() > 0;
    }

    public List<File> listSplits() {
        File[] files = splitsDir.listFiles((dir, name) -> name.endsWith(".apk"));
        if (files == null || files.length == 0) {
            return Collections.emptyList();
        }
        List<File> splits = new ArrayList<>(Arrays.asList(files));
        Collections.sort(splits);
        return splits;
    }

    public File getRoot() {
        return root;
    }

    public File getApkDir() {
        return apkDir;
    }

    public File getSplitsDir() {
        return splitsDir;
    }

    public File getBaseApk() {
        return new File(apkDir, BASE_APK_NAME);
    }

    public File getDataDir() {
        return dataDir;
    }

    public File getOdexDir() {
        return odexDir;
    }

    public File getLibDir() {
        return libDir;
    }
}
