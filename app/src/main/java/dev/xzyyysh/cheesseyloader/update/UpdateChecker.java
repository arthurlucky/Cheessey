package dev.xzyyysh.cheesseyloader.update;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.cheesseyloader.BuildConfig;
import dev.xzyyysh.cheesseyloader.R;

public final class UpdateChecker {

    public static final String REPO = "arthurlucky/LucyGreet";
    private static final String RELEASE = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String README = "https://raw.githubusercontent.com/" + REPO + "/master/README.md";
    private static final String FOLDER = "updates";
    private static final String PREFS_NAME = "cheessey_updates";
    private static final String KEY_DISMISSED = "dismissed_version";
    private static final String KEY_LAST_CHECK = "last_check";
    private static final long INTERVAL_MS = 60 * 60 * 1000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean CHECKING = new AtomicBoolean();
    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Object LOCK = new Object();
    private static final Runnable AUTO = UpdateChecker::autoCheck;

    private static Context app;
    private static boolean started;
    private static Info pending;
    private static String notified;

    private UpdateChecker() {
    }

    public static final class Info {
        public final String version;
        public final String notes;
        public final String apkUrl;
        public final long size;

        private Info(String version, String notes, String apkUrl, long size) {
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.size = size;
        }
    }

    public interface CheckCallback {
        void onUpdate(Info info);

        void onLatest();

        void onError(String message);
    }

    public interface Listener {
        void onUpdateFound(Info info);
    }

    public interface DownloadCallback {
        void onProgress(long bytes, long total, long speed);

        void onDone(File file);

        void onError(String message);
    }

    public static void checkNow(Context context, CheckCallback callback) {
        if (!CHECKING.compareAndSet(false, true)) {
            return;
        }
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                Info info = check(app, true);
                MAIN.post(() -> {
                    CHECKING.set(false);
                    if (info == null) {
                        callback.onLatest();
                    } else {
                        callback.onUpdate(info);
                    }
                });
            } catch (Throwable throwable) {
                Cheessey.e("update check failed", throwable);
                MAIN.post(() -> {
                    CHECKING.set(false);
                    callback.onError(throwable.getMessage() == null
                            ? app.getString(R.string.source_check_failed) : throwable.getMessage());
                });
            }
        });
    }

    public static void start(Context context) {
        synchronized (LOCK) {
            if (started) {
                return;
            }
            started = true;
            app = context.getApplicationContext();
        }
        cleanup(app);
        MAIN.post(AUTO);
    }

    public static void listen(Listener listener) {
        if (listener == null || LISTENERS.contains(listener)) {
            return;
        }
        LISTENERS.add(listener);
        Info info = pending;
        if (info != null) {
            MAIN.post(() -> listener.onUpdateFound(info));
        }
    }

    public static void unlisten(Listener listener) {
        LISTENERS.remove(listener);
    }

    public static void clearPending() {
        pending = null;
    }

    private static void autoCheck() {
        Context context = app;
        if (context == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long remaining = INTERVAL_MS - (now - prefs(context).getLong(KEY_LAST_CHECK, 0L));
        if (remaining > 0L) {
            MAIN.postDelayed(AUTO, remaining);
            return;
        }
        if (!CHECKING.compareAndSet(false, true)) {
            MAIN.postDelayed(AUTO, INTERVAL_MS);
            return;
        }
        prefs(context).edit().putLong(KEY_LAST_CHECK, now).apply();
        EXECUTOR.execute(() -> {
            Info info = null;
            try {
                info = check(context, false);
            } catch (Throwable throwable) {
                Cheessey.e("auto update check failed", throwable);
            }
            Info found = info;
            MAIN.post(() -> {
                CHECKING.set(false);
                MAIN.removeCallbacks(AUTO);
                MAIN.postDelayed(AUTO, INTERVAL_MS);
                if (found == null || found.version.equals(notified)) {
                    return;
                }
                notified = found.version;
                pending = found;
                for (Listener listener : LISTENERS) {
                    listener.onUpdateFound(found);
                }
            });
        });
    }

    public static void download(Context context, Info info, DownloadCallback callback) {
        Context app = context.getApplicationContext();
        if (!canInstall(app)) {
            openInstallSettings(app);
            MAIN.post(() -> callback.onError(app.getString(R.string.update_allow_install)));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                File file = fetchApk(app, info, (bytes, total, speed) ->
                        MAIN.post(() -> callback.onProgress(bytes, total, speed)));
                MAIN.post(() -> callback.onDone(file));
            } catch (Throwable throwable) {
                Cheessey.e("update download failed", throwable);
                MAIN.post(() -> callback.onError(throwable.getMessage() == null
                        ? app.getString(R.string.update_download_failed) : throwable.getMessage()));
            }
        });
    }

    public static boolean install(Context context, File file) {
        Context app = context.getApplicationContext();
        try {
            Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".files", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            app.startActivity(intent);
            return true;
        } catch (Throwable throwable) {
            Cheessey.e("update install intent failed", throwable);
            return false;
        }
    }

    public static void dismiss(Context context, Info info) {
        pending = null;
        prefs(context).edit().putString(KEY_DISMISSED, info.version).apply();
    }

    public static void cleanup(Context context) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            File[] files = folder(app).listFiles();
            if (files == null) {
                return;
            }
            for (File file : files) {
                String name = file.getName();
                if (!name.startsWith("cheessey-") || !name.endsWith(".apk")) {
                    continue;
                }
                String version = name.substring("cheessey-".length(), name.length() - ".apk".length());
                if (!isNewer(version, BuildConfig.VERSION_NAME)) {
                    file.delete();
                }
            }
        });
    }

    private static Info check(Context context, boolean manual) throws Exception {
        String body = request(RELEASE);
        if (body == null) {
            return null;
        }
        JSONObject json = new JSONObject(body);
        String version = json.optString("tag_name");
        if (version.startsWith("v") || version.startsWith("V")) {
            version = version.substring(1);
        }
        version = version.trim();
        if (version.isEmpty() || !isNewer(version, BuildConfig.VERSION_NAME)) {
            return null;
        }
        String dismissed = prefs(context).getString(KEY_DISMISSED, null);
        if (!manual && version.equals(dismissed)) {
            return null;
        }
        JSONArray assets = json.optJSONArray("assets");
        JSONObject apk = null;
        for (int index = 0; assets != null && index < assets.length(); index++) {
            JSONObject item = assets.optJSONObject(index);
            if (item != null && item.optString("name").toLowerCase(Locale.US).endsWith(".apk")) {
                apk = item;
                break;
            }
        }
        if (apk == null) {
            return null;
        }
        String url = apk.optString("browser_download_url");
        if (url.isEmpty()) {
            return null;
        }
        String notes = json.optString("body");
        if (notes.trim().isEmpty()) {
            notes = request(README);
        }
        return new Info(version, notes == null ? "" : notes, url, apk.optLong("size"));
    }

    private static File fetchApk(Context context, Info info, Progress progress) throws Exception {
        File folder = folder(context);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("cannot create " + folder);
        }
        File target = new File(folder, "cheessey-" + info.version + ".apk");
        if (target.exists()) {
            target.delete();
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(info.apkUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "LucyGreet/" + BuildConfig.VERSION_NAME);
        connection.setRequestProperty("Accept", "application/octet-stream");
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code > 299) {
                throw new IOException("HTTP " + code);
            }
            long total = connection.getContentLengthLong();
            if (total <= 0L) {
                total = info.size;
            }
            byte[] buffer = new byte[64 * 1024];
            long bytes = 0L;
            long startedAt = 0L;
            long lastEmit = 0L;
            long speed = 0L;
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(target)) {
                while (true) {
                    int read = input.read(buffer);
                    if (read == -1) {
                        break;
                    }
                    output.write(buffer, 0, read);
                    bytes += read;
                    long now = SystemClock.elapsedRealtime();
                    if (startedAt == 0L) {
                        startedAt = now;
                    }
                    if (now - lastEmit >= 150L) {
                        long elapsed = now - startedAt;
                        if (elapsed > 400L) {
                            speed = bytes * 1000L / elapsed;
                        }
                        progress.update(bytes, total, speed);
                        lastEmit = now;
                    }
                }
            }
            progress.update(bytes, total, speed);
            return target;
        } catch (Throwable throwable) {
            target.delete();
            throw throwable;
        } finally {
            connection.disconnect();
        }
    }

    private static String request(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(20_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "LucyGreet/" + BuildConfig.VERSION_NAME);
        connection.setRequestProperty("Accept", "application/vnd.github+json, text/plain");
        try {
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }
            InputStream stream = code >= 200 && code <= 299
                    ? connection.getInputStream() : connection.getErrorStream();
            StringBuilder body = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line).append('\n');
                    }
                }
            }
            if (code < 200 || code > 299) {
                throw new IOException("HTTP " + code);
            }
            return body.toString();
        } finally {
            connection.disconnect();
        }
    }

    private static boolean canInstall(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || context.getPackageManager().canRequestPackageInstalls();
    }

    private static void openInstallSettings(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Throwable throwable) {
            Cheessey.w("install settings unavailable");
        }
    }

    private static File folder(Context context) {
        return new File(context.getCacheDir(), FOLDER);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static boolean isNewer(String remote, String current) {
        String[] left = remote.split("\\.");
        String[] right = current.split("\\.");
        int count = Math.max(left.length, right.length);
        for (int index = 0; index < count; index++) {
            int a = number(left, index);
            int b = number(right, index);
            if (a != b) {
                return a > b;
            }
        }
        return false;
    }

    private static int number(String[] parts, int index) {
        if (index >= parts.length) {
            return 0;
        }
        int end = 0;
        while (end < parts[index].length() && Character.isDigit(parts[index].charAt(end))) {
            end++;
        }
        if (end == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(parts[index].substring(0, end));
        } catch (NumberFormatException malformed) {
            return 0;
        }
    }

    private interface Progress {
        void update(long bytes, long total, long speed);
    }
}
