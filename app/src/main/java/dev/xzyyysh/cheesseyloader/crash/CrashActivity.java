package dev.xzyyysh.cheesseyloader.crash;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import dev.xzyyysh.cheesseyloader.R;
import dev.xzyyysh.chessengine.crash.CrashReporter;

public class CrashActivity extends Activity {

    private static final int REQUEST_CREATE = 41;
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
        String name = "LucyGreet-crash-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date())
                + ".log";
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(create, REQUEST_CREATE);
        } catch (ActivityNotFoundException missing) {
            Toast.makeText(this, R.string.crash_no_handler, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CREATE || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        write(data.getData());
    }

    private void write(Uri uri) {
        try (OutputStream stream = getContentResolver().openOutputStream(uri)) {
            if (stream == null) {
                throw new IllegalStateException("no stream");
            }
            stream.write(output.getText().toString().getBytes(StandardCharsets.UTF_8));
            Toast.makeText(this, R.string.crash_saved, Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            Toast.makeText(this, R.string.crash_export_failed, Toast.LENGTH_SHORT).show();
        }
    }
}
