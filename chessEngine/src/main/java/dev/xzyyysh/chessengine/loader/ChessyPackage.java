package dev.xzyyysh.chessengine.loader;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ChessyPackage {

    public static final String CACHE_NAME = "package.json";

    private static final Object CACHE_LOCK = new Object();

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
    private final String cacheSignature;

    private ChessyPackage(PackageInfo info, List<String> splits, String cacheSignature) {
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
        this.cacheSignature = cacheSignature;
    }

    private ChessyPackage(String packageName, long versionCode, String versionName, String applicationClassName,
                          String launcherActivity, List<String> splits, List<String> activities,
                          List<String> services, List<ProviderInfo> providers,
                          Map<String, ActivityInfo> activityInfos, Bundle metaData, String cacheSignature) {
        this.packageName = packageName;
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.applicationClassName = applicationClassName;
        this.launcherActivity = launcherActivity;
        this.splits = Collections.unmodifiableList(splits);
        this.activities = activities;
        this.services = services;
        this.providers = providers;
        this.activityInfos = activityInfos;
        this.metaData = metaData;
        this.cacheSignature = cacheSignature;
    }

    public static ChessyPackage read(PackageManager packageManager, ChessySource source) {
        return read(packageManager, source, null);
    }

    public static ChessyPackage read(PackageManager packageManager, ChessySource source, File cache) {
        if (source == null) {
            return null;
        }
        return read(packageManager, source.getBaseApk(), source.getSplits(), cache, false);
    }

    public static ChessyPackage readLight(PackageManager packageManager, ChessySource source) {
        return readLight(packageManager, source, null);
    }

    public static ChessyPackage readLight(PackageManager packageManager, ChessySource source, File cache) {
        if (source == null || source.getBaseApk() == null || !source.getBaseApk().isFile()) {
            Cheessey.e("base apk missing for light read");
            return null;
        }
        return read(packageManager, source.getBaseApk(), source.getSplits(), cache, true);
    }

    public static ChessyPackage read(PackageManager packageManager, File baseApk, List<File> splitFiles) {
        return read(packageManager, baseApk, splitFiles, null, false);
    }

    private static ChessyPackage read(PackageManager packageManager, File baseApk, List<File> splitFiles,
                                      File cache, boolean light) {
        if (baseApk == null || !baseApk.isFile()) {
            Cheessey.e("base apk missing: " + (baseApk == null ? "null" : baseApk.getAbsolutePath()));
            return null;
        }

        String signature = signature(baseApk, splitFiles);
        ChessyPackage cached = load(cache, signature);
        if (cached != null) {
            Cheessey.i("chessy " + cached.packageName + " v" + cached.versionName + " (" + cached.versionCode + ")"
                    + " activities=" + cached.activities.size()
                    + " services=" + cached.services.size()
                    + " splits=" + cached.splits + " cache hit");
            return cached;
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

        ChessyPackage chessy = new ChessyPackage(info, splits, signature);
        write(cache, chessy);
        Cheessey.i("chessy " + chessy.packageName + " v" + chessy.versionName + " (" + chessy.versionCode + ")"
                + " activities=" + chessy.activities.size()
                + " services=" + chessy.services.size()
                + " splits=" + chessy.splits + (light ? " light read" : ""));
        return chessy;
    }

    private static String signature(File baseApk, List<File> splitFiles) {
        StringBuilder builder = new StringBuilder();
        builder.append(baseApk.getAbsolutePath()).append(':').append(baseApk.lastModified())
                .append(':').append(baseApk.length());
        if (splitFiles != null) {
            for (File split : splitFiles) {
                builder.append('|').append(split.getAbsolutePath()).append(':').append(split.lastModified())
                        .append(':').append(split.length());
            }
        }
        return builder.toString();
    }

    private static ChessyPackage load(File cache, String signature) {
        if (cache == null || !cache.isFile()) {
            return null;
        }
        synchronized (CACHE_LOCK) {
            try (FileInputStream input = new FileInputStream(cache)) {
                byte[] data = new byte[(int) cache.length()];
                int read = input.read(data);
                if (read <= 0) {
                    return null;
                }
                JSONObject json = new JSONObject(new String(data, 0, read, StandardCharsets.UTF_8));
                if (!signature.equals(json.optString("signature"))) {
                    return null;
                }
                String packageName = json.optString("packageName");
                long versionCode = json.optLong("versionCode");
                String versionName = json.optString("versionName");
                String applicationClassName = json.optString("applicationClassName", null);
                String launcherActivity = json.optString("launcherActivity", null);
                List<String> splits = strings(json.optJSONArray("splits"));
                List<String> activities = strings(json.optJSONArray("activities"));
                List<String> services = strings(json.optJSONArray("services"));

                Map<String, ActivityInfo> activityInfos = new HashMap<>();
                JSONArray infos = json.optJSONArray("activityInfos");
                if (infos != null) {
                    for (int index = 0; index < infos.length(); index++) {
                        JSONObject item = infos.optJSONObject(index);
                        if (item == null) {
                            continue;
                        }
                        String name = item.optString("name", null);
                        if (name == null) {
                            continue;
                        }
                        ActivityInfo activity = new ActivityInfo();
                        activity.name = name;
                        activity.packageName = packageName;
                        activity.theme = item.optInt("theme");
                        activityInfos.put(name, activity);
                    }
                }

                List<ProviderInfo> providers = new ArrayList<>();
                JSONArray entries = json.optJSONArray("providers");
                if (entries != null) {
                    for (int index = 0; index < entries.length(); index++) {
                        JSONObject item = entries.optJSONObject(index);
                        if (item == null) {
                            continue;
                        }
                        ProviderInfo provider = new ProviderInfo();
                        provider.name = item.optString("name", null);
                        provider.packageName = packageName;
                        provider.authority = item.optString("authority", null);
                        provider.exported = item.optBoolean("exported");
                        provider.grantUriPermissions = item.optBoolean("grantUriPermissions");
                        provider.readPermission = item.optString("readPermission", null);
                        provider.writePermission = item.optString("writePermission", null);
                        provider.initOrder = item.optInt("initOrder");
                        provider.enabled = item.optBoolean("enabled");
                        provider.directBootAware = item.optBoolean("directBootAware");
                        provider.processName = item.optString("processName", null);
                        provider.multiprocess = item.optBoolean("multiprocess");
                        providers.add(provider);
                    }
                }

                Bundle metaData = bundle(json.optJSONObject("metaData"));
                return new ChessyPackage(packageName, versionCode, versionName, applicationClassName,
                        launcherActivity, splits, activities, services, providers, activityInfos,
                        metaData, signature);
            } catch (Throwable throwable) {
                Cheessey.d("package cache ignored: " + throwable);
                return null;
            }
        }
    }

    private static void write(File cache, ChessyPackage chessy) {
        if (cache == null || chessy.cacheSignature == null) {
            return;
        }
        synchronized (CACHE_LOCK) {
            try {
                JSONObject json = new JSONObject();
                json.put("signature", chessy.cacheSignature);
                json.put("packageName", chessy.packageName);
                json.put("versionCode", chessy.versionCode);
                json.put("versionName", chessy.versionName);
                json.put("applicationClassName", chessy.applicationClassName);
                json.put("launcherActivity", chessy.launcherActivity);
                json.put("splits", new JSONArray(chessy.splits));
                json.put("activities", new JSONArray(chessy.activities));
                json.put("services", new JSONArray(chessy.services));

                JSONArray infos = new JSONArray();
                for (Map.Entry<String, ActivityInfo> entry : chessy.activityInfos.entrySet()) {
                    JSONObject item = new JSONObject();
                    item.put("name", entry.getKey());
                    item.put("theme", entry.getValue().theme);
                    infos.put(item);
                }
                json.put("activityInfos", infos);

                JSONArray providers = new JSONArray();
                for (ProviderInfo provider : chessy.providers) {
                    JSONObject item = new JSONObject();
                    item.put("name", provider.name);
                    item.put("authority", provider.authority);
                    item.put("exported", provider.exported);
                    item.put("grantUriPermissions", provider.grantUriPermissions);
                    item.put("readPermission", provider.readPermission);
                    item.put("writePermission", provider.writePermission);
                    item.put("initOrder", provider.initOrder);
                    item.put("enabled", provider.enabled);
                    item.put("directBootAware", provider.directBootAware);
                    item.put("processName", provider.processName);
                    item.put("multiprocess", provider.multiprocess);
                    providers.put(item);
                }
                json.put("providers", providers);
                json.put("metaData", metaData(chessy.metaData));

                File parent = cache.getParentFile();
                if (parent != null && !parent.isDirectory()) {
                    parent.mkdirs();
                }
                File temporary = new File(cache.getPath() + ".tmp");
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(json.toString().getBytes(StandardCharsets.UTF_8));
                }
                if (!temporary.renameTo(cache)) {
                    cache.delete();
                    temporary.renameTo(cache);
                }
                Cheessey.d("package cache written " + cache.getAbsolutePath());
            } catch (Throwable throwable) {
                Cheessey.e("cannot write package cache", throwable);
            }
        }
    }

    private static List<String> strings(JSONArray array) {
        List<String> values = new ArrayList<>();
        if (array == null) {
            return values;
        }
        for (int index = 0; index < array.length(); index++) {
            String value = array.optString(index, null);
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private static JSONObject metaData(Bundle bundle) throws Exception {
        JSONObject json = new JSONObject();
        if (bundle == null) {
            return json;
        }
        for (String key : bundle.keySet()) {
            Object value = bundle.get(key);
            if (value instanceof Boolean || value instanceof Integer || value instanceof Long
                    || value instanceof Double || value instanceof String) {
                json.put(key, value);
            }
        }
        return json;
    }

    private static Bundle bundle(JSONObject json) {
        Bundle bundle = new Bundle();
        if (json == null) {
            return bundle;
        }
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = json.opt(key);
            if (value instanceof Boolean) {
                bundle.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                bundle.putInt(key, (Integer) value);
            } else if (value instanceof Long) {
                bundle.putLong(key, (Long) value);
            } else if (value instanceof Double) {
                bundle.putDouble(key, (Double) value);
            } else if (value instanceof String) {
                bundle.putString(key, (String) value);
            }
        }
        return bundle;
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
