package dev.xzyyysh.chessengine.loader;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import java.util.List;

public final class ChessyPackage {

    private static final int FLAGS = PackageManager.GET_ACTIVITIES
            | PackageManager.GET_SERVICES
            | PackageManager.GET_RECEIVERS
            | PackageManager.GET_PROVIDERS
            | PackageManager.GET_PERMISSIONS
            | PackageManager.GET_META_DATA;

    private final String packageName;
    private final long versionCode;
    private final String versionName;
    private final String applicationClassName;
    private final String launcherActivity;
    private final List<String> splits;
    private final List<String> activities;
    private final List<String> services;
    private final List<ProviderInfo> providers;
    private final Map<String, ActivityInfo> activityInfos;
    private final Bundle metaData;

    private ChessyPackage(PackageInfo info, List<String> splits) {
        this.packageName = info.packageName;
        this.versionCode = info.getLongVersionCode();
        this.versionName = info.versionName;
        this.applicationClassName = info.applicationInfo == null
                ? null : info.applicationInfo.className;
        this.metaData = info.applicationInfo == null || info.applicationInfo.metaData == null
                ? null : new Bundle(info.applicationInfo.metaData);
        this.activityInfos = collectActivityInfos(info);
        this.activities = collectActivities(info);
        this.services = collectServices(info);
        this.providers = collectProviders(info);
        this.launcherActivity = resolveLauncher(activities);
        this.splits = Collections.unmodifiableList(splits);
    }

    public static ChessyPackage read(PackageManager packageManager, ChessySource source) {
        if (source == null) {
            return null;
        }
        return read(packageManager, source.getBaseApk(), source.getSplits());
    }

    public static ChessyPackage readLight(PackageManager packageManager, ChessySource source) {
        if (source == null || source.getBaseApk() == null || !source.getBaseApk().isFile()) {
            Cheessey.e("base apk missing for light read");
            return null;
        }
        PackageInfo info = packageManager.getPackageArchiveInfo(source.getBaseApk().getAbsolutePath(), 0);
        if (info == null) {
            Cheessey.e("unreadable base apk: " + source.getBaseApk().getAbsolutePath());
            return null;
        }
        List<String> splits = new ArrayList<>();
        if (source.getSplits() != null) {
            for (File splitFile : source.getSplits()) {
                splits.add(splitName(packageManager, splitFile));
            }
        }
        ChessyPackage chessy = new ChessyPackage(info, splits);
        Cheessey.i("chessy " + chessy.packageName + " v" + chessy.versionName + " (" + chessy.versionCode + ")"
                + " splits=" + chessy.splits + " light read");
        return chessy;
    }

    public static ChessyPackage read(PackageManager packageManager, File baseApk, List<File> splitFiles) {
        if (baseApk == null || !baseApk.isFile()) {
            Cheessey.e("base apk missing: " + (baseApk == null ? "null" : baseApk.getAbsolutePath()));
            return null;
        }

        PackageInfo info = packageManager.getPackageArchiveInfo(baseApk.getAbsolutePath(), FLAGS);
        if (info == null) {
            Cheessey.e("unreadable base apk: " + baseApk.getAbsolutePath());
            return null;
        }

        List<String> splits = new ArrayList<>();
        if (splitFiles != null) {
            for (File splitFile : splitFiles) {
                splits.add(splitName(packageManager, splitFile));
            }
        }

        ChessyPackage chessy = new ChessyPackage(info, splits);
        Cheessey.i("chessy " + chessy.packageName + " v" + chessy.versionName + " (" + chessy.versionCode + ")"
                + " activities=" + chessy.activities.size()
                + " services=" + chessy.services.size()
                + " splits=" + chessy.splits);
        return chessy;
    }

    private static Map<String, ActivityInfo> collectActivityInfos(PackageInfo info) {
        Map<String, ActivityInfo> infos = new HashMap<>();
        if (info.activities != null) {
            for (ActivityInfo activity : info.activities) {
                if (activity.name != null) {
                    infos.put(activity.name, activity);
                }
            }
        }
        return infos;
    }

    private static List<ProviderInfo> collectProviders(PackageInfo info) {
        List<ProviderInfo> providers = new ArrayList<>();
        if (info.providers == null) {
            return providers;
        }
        providers.addAll(Arrays.asList(info.providers));
        providers.sort((left, right) -> Integer.compare(left.initOrder, right.initOrder));
        return providers;
    }

    private static String splitName(PackageManager packageManager, File splitFile) {
        PackageInfo splitInfo = packageManager.getPackageArchiveInfo(splitFile.getAbsolutePath(), 0);
        if (splitInfo != null && splitInfo.splitNames != null && splitInfo.splitNames.length > 0) {
            return splitInfo.splitNames[0];
        }

        String name = splitFile.getName();
        int extension = name.lastIndexOf('.');
        if (extension > 0) {
            name = name.substring(0, extension);
        }
        if (name.startsWith("split_")) {
            name = name.substring("split_".length());
        }
        Cheessey.d("split name derived from file: " + name);
        return name;
    }

    private static List<String> collectActivities(PackageInfo info) {
        List<String> names = new ArrayList<>();
        if (info.activities == null) {
            return names;
        }
        for (ActivityInfo activity : info.activities) {
            if (activity.name != null) {
                names.add(activity.name);
            }
        }
        return names;
    }

    private static List<String> collectServices(PackageInfo info) {
        List<String> names = new ArrayList<>();
        if (info.services == null) {
            return names;
        }
        for (android.content.pm.ServiceInfo service : info.services) {
            if (service.name != null) {
                names.add(service.name);
            }
        }
        return names;
    }

    private static String resolveLauncher(List<String> activities) {
        if (activities.contains(ChessyConfig.LAUNCHER_ACTIVITY)) {
            return ChessyConfig.LAUNCHER_ACTIVITY;
        }
        for (String activity : activities) {
            if (activity.endsWith("SplashActivity")) {
                Cheessey.w("configured launcher missing, falling back to " + activity);
                return activity;
            }
        }
        Cheessey.w("no launcher activity resolved for chessy package");
        return null;
    }

    public String getPackageName() {
        return packageName;
    }

    public long getVersionCode() {
        return versionCode;
    }

    public String getVersionName() {
        return versionName;
    }

    public String getApplicationClassName() {
        return applicationClassName;
    }

    public String getLauncherActivity() {
        return launcherActivity;
    }

    public List<String> getSplits() {
        return splits;
    }

    public List<String> getActivities() {
        return Collections.unmodifiableList(activities);
    }

    public ActivityInfo getActivityInfo(String name) {
        return name == null ? null : activityInfos.get(name);
    }

    public Bundle getMetaData() {
        return metaData;
    }

    public List<ProviderInfo> getProviders() {
        return Collections.unmodifiableList(providers);
    }

    public List<String> getServices() {
        return Collections.unmodifiableList(services);
    }
}
