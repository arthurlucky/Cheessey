package dev.xzyyysh.chessengine.loader;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ChessySource {

    public enum Origin {
        INSTALLED,
        ASSETS
    }

    private static final String ABI_LIB_PREFIX = "lib/" + ChessyConfig.REQUIRED_ABI + "/";

    private final Origin origin;
    private final File baseApk;
    private final List<File> splits;

    private ChessySource(Origin origin, File baseApk, List<File> splits) {
        this.origin = origin;
        this.baseApk = baseApk;
        this.splits = Collections.unmodifiableList(splits);
    }

    public static ChessySource resolve(Context context, CheesseyPaths paths) {
        String abi = deviceAbi();
        if (!ChessyConfig.REQUIRED_ABI.equals(abi)) {
            Cheessey.e("unsupported device abi " + abi + ", " + ChessyConfig.REQUIRED_ABI + " required");
            return null;
        }

        ChessySource source = fromInstalled(context.getPackageManager());
        if (source == null) {
            Cheessey.w("chessy package not installed, importing bundled assets");
            paths.prepare();
            if (new ChessyInstaller(context, paths).importChessy()) {
                source = fromAssets(paths);
            }
        }

        if (source == null) {
            Cheessey.e("chessy source unresolved, no installed package and no usable assets");
            return null;
        }

        return source;
    }

    public static String deviceAbi() {
        String[] abis = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        return abis.length == 0 ? null : abis[0];
    }

    private static ChessySource fromInstalled(PackageManager packageManager) {
        PackageInfo info;
        try {
            info = packageManager.getPackageInfo(ChessyConfig.PACKAGE_NAME, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }

        ApplicationInfo applicationInfo = info.applicationInfo;
        if (applicationInfo == null || applicationInfo.sourceDir == null) {
            return null;
        }

        File baseApk = new File(applicationInfo.sourceDir);
        if (!baseApk.isFile()) {
            Cheessey.w("installed base apk unreadable: " + applicationInfo.sourceDir);
            return null;
        }

        List<File> splits = new ArrayList<>();
        if (applicationInfo.splitSourceDirs != null) {
            for (String splitPath : applicationInfo.splitSourceDirs) {
                File split = new File(splitPath);
                if (split.isFile()) {
                    splits.add(split);
                }
            }
        }

        Cheessey.i("chessy source: installed " + baseApk.getAbsolutePath() + " splits=" + splits.size());
        return new ChessySource(Origin.INSTALLED, baseApk, splits);
    }

    private static ChessySource fromAssets(CheesseyPaths paths) {
        if (!paths.hasBaseApk()) {
            return null;
        }
        Cheessey.i("chessy source: bundled assets");
        return new ChessySource(Origin.ASSETS, paths.getBaseApk(), paths.listSplits());
    }

    public boolean hasRequiredAbi() {
        if (containsAbiLibs(baseApk)) {
            return true;
        }
        for (File split : splits) {
            if (containsAbiLibs(split)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAbiLibs(File apk) {
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (entries.nextElement().getName().startsWith(ABI_LIB_PREFIX)) {
                    Cheessey.i("abi libs found in " + apk.getName());
                    return true;
                }
            }
        } catch (IOException e) {
            Cheessey.e("cannot read apk " + apk.getName(), e);
        }
        return false;
    }

    public Origin getOrigin() {
        return origin;
    }

    public File getBaseApk() {
        return baseApk;
    }

    public List<File> getSplits() {
        return splits;
    }
}
