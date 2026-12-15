package dev.xzyyysh.cheessey.lspatch;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small diagnostic log that survives in the target app's external files directory. */
final class ModuleLog {

    private static final String TAG = "CheesseyLSPatch";
    private static volatile File file;

    private ModuleLog() {
    }

    static void init(Context context) {
        try {
            File dir = context.getExternalFilesDir(null);
            if (dir == null) {
                dir = context.getFilesDir();
            }
            if (dir != null) {
                if (!dir.isDirectory()) {
                    dir.mkdirs();
                }
                file = new File(dir, "cheessey-lspatch.log");
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "log init failed", throwable);
        }
    }

    static void write(String message) {
        String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                + " " + message;
        Log.i(TAG, line);
        File target = file;
        if (target == null) {
            return;
        }
        try (FileOutputStream output = new FileOutputStream(target, true)) {
            output.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }
}
