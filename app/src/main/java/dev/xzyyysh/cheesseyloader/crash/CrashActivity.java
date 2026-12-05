package dev.xzyyysh.cheesseyloader.crash;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import dev.xzyyysh.cheesseyloader.R;
import dev.xzyyysh.chessengine.crash.CrashReporter;

public class CrashActivity extends Activity {

    private static final int REQUEST_WRITE = 41;
    private static final int MAX_BYTES = 1024 * 1024;
    private static final String KEY_SCROLL = "scroll";

    private TextView output;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_crash);
        applyInsets();
        output = findViewById(R.id.crash_output);
        scroll = findViewById(R.id.crash_scroll);
        TextView meta = findViewById(R.id.crash_meta);
        String path = getIntent() == null ? null
                : getIntent().getStringExtra(CrashReporter.EXTRA_PATH);
        String label = getIntent() == null ? null
                : getIntent().getStringExtra(CrashReporter.EXTRA_META);
        output.setText(read(path));
        meta.setText(label == null ? getString(R.string.crash_empty) : label);
        ImageButton copy = findViewById(R.id.crash_copy);
        ImageButton export = findViewById(R.id.crash_export);
        copy.setOnClickListener(clicked -> copy());
        export.setOnClickListener(clicked -> export());
    }

    private void applyInsets() {
        View root = findViewById(R.id.crash_root);
        final int start = root.getPaddingStart();
        final int top = root.getPaddingTop();
        final int end = root.getPaddingEnd();
        final int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(start + bars.left, top + bars.top, end + bars.right,
                    bottom + bars.bottom);
            return insets;
        });
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!night);
        controller.setAppearanceLightNavigationBars(!night);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scroll != null) {
            outState.putInt(KEY_SCROLL, scroll.getScrollY());
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        int y = savedInstanceState == null ? 0 : savedInstanceState.getInt(KEY_SCROLL, 0);
        if (scroll != null) {
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private String read(String path) {
        File file = path == null
                ? new File(getFilesDir(), "crash/last-crash.log") : new File(path);
        if (!file.isFile()) {
            return getString(R.string.crash_empty);
        }
        try (InputStream stream = new FileInputStream(file)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while (total < MAX_BYTES && (read = stream.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
                total += read;
            }
            return buffer.toString(StandardCharsets.UTF_8.name());
        } catch (Throwable throwable) {
            return getString(R.string.crash_empty);
        }
    }

    private void copy() {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(
                getString(R.string.crash_title), output.getText().toString()));
        Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show();
    }

    private void export() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQUEST_WRITE);
            return;
        }
        String name = "Cheessey-crash-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date())
                + ".log";
        try {
            Uri exported = write(name, output.getText().toString());
            Toast.makeText(this, R.string.crash_exported, Toast.LENGTH_SHORT).show();
            openDownloads(exported);
        } catch (Throwable throwable) {
            Toast.makeText(this, R.string.crash_export_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_WRITE) {
            return;
        }
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            export();
        } else {
            Toast.makeText(this, R.string.crash_permission, Toast.LENGTH_SHORT).show();
        }
    }

    private Uri write(String name, String text) throws Exception {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IllegalStateException("no download uri");
            }
            try (OutputStream stream = getContentResolver().openOutputStream(uri)) {
                if (stream == null) {
                    throw new IllegalStateException("no download stream");
                }
                stream.write(bytes);
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            getContentResolver().update(uri, values, null, null);
            return uri;
        }
        File directory = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS);
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("no download dir");
        }
        File file = new File(directory, name);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            stream.write(bytes);
        }
        return FileProvider.getUriForFile(this, getPackageName() + ".files", file);
    }

    private void openDownloads(Uri exported) {
        Intent manager = new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS);
        try {
            startActivity(manager);
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        Intent view = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(exported, "text/plain")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(view);
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        Toast.makeText(this, R.string.crash_no_handler, Toast.LENGTH_SHORT).show();
    }
}
