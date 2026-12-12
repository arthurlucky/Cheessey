package dev.xzyyysh.chessengine;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Makes the bundled Maia 3 model available to the engine.
 *
 * <p>Extraction is atomic (temp file + rename) and the cached copy is validated against the
 * size stored in the APK, so a half-written file can never be handed to ONNX Runtime.</p>
 */
public final class MaiaModelInitializer {

    public static final String MODEL_FILENAME = "maia3-5m.onnx";

    private static final long MIN_BYTES = 20L * 1024L * 1024L;
    private static final Object LOCK = new Object();

    private static volatile long expected = -1L;

    private MaiaModelInitializer() {
    }

    /** Should be called once on app startup; safe to call repeatedly. */
    public static void initialize(Context context) {
        if (context == null) {
            return;
        }
        try {
            ensure(context);
        } catch (Throwable throwable) {
            CheesseyInit.e("maia init failed: " + throwable, throwable);
        }
    }

    /**
     * The virtual app context points its AssetManager at the target APK (com.chess), but the Maia
     * model and move vocabulary are packaged in the loader APK. Use the host/loader context when
     * available so asset lookups succeed.
     */
    public static Context assets(Context context) {
        try {
            Context host = dev.xzyyysh.chessengine.runtime.ChessyContext.host();
            if (host != null) {
                return host;
            }
        } catch (Throwable ignored) {
        }
        return context;
    }

    /** True when a complete model already exists. Does not extract. */
    public static boolean ready(Context context) {
        if (context == null) {
            return false;
        }
        Context source = assets(context);
        return valid(source, cached(source)) || valid(source, files(source));
    }

    /**
     * Return a valid model file, extracting it atomically from the assets if needed.
     * Returns null when the model is missing or could not be written.
     */
    public static File ensure(Context context) {
        if (context == null) {
            return null;
        }
        Context source = assets(context);
        synchronized (LOCK) {
            // The loader pre-extracts the model in one process while the target app may extract it
            // in :chessy. Serialize across processes so a half-written temp file is never renamed.
            File lockFile = new File(source.getCacheDir(), MODEL_FILENAME + ".lock");
            try (RandomAccessFile raf = new RandomAccessFile(lockFile, "rw");
                 FileChannel channel = raf.getChannel();
                 FileLock ignored = channel.lock()) {
                return ensureLocked(source);
            } catch (Throwable throwable) {
                CheesseyInit.d("maia file lock unavailable: " + throwable.getMessage());
                return ensureLocked(source);
            }
        }
    }

    private static File ensureLocked(Context source) {
        File cache = cached(source);
        if (valid(source, cache)) {
            return cache;
        }
        File internal = files(source);
        if (valid(source, internal)) {
            return internal;
        }
        if (extract(source, cache)) {
            return cache;
        }
        CheesseyInit.e("maia model unavailable");
        return null;
    }

    public static void reset(Context context) {
        if (context == null) {
            return;
        }
        Context source = assets(context);
        synchronized (LOCK) {
            delete(cached(source));
            delete(files(source));
            delete(new File(source.getCacheDir(), MODEL_FILENAME + ".tmp"));
        }
    }

    private static File cached(Context context) {
        return new File(context.getCacheDir(), MODEL_FILENAME);
    }

    private static File files(Context context) {
        return new File(context.getFilesDir(), MODEL_FILENAME);
    }

    private static void delete(File file) {
        try {
            if (file != null && file.exists() && !file.delete()) {
                CheesseyInit.d("cannot delete " + file);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean valid(Context context, File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        long size = expected(context);
        long length = file.length();
        if (size > 0) {
            return length == size;
        }
        return length >= MIN_BYTES;
    }

    private static long expected(Context context) {
        long cachedSize = expected;
        if (cachedSize > 0) {
            return cachedSize;
        }
        long found = -1L;
        try (ZipFile zip = new ZipFile(context.getPackageCodePath())) {
            ZipEntry entry = zip.getEntry("assets/" + MODEL_FILENAME);
            if (entry != null && entry.getSize() > 0) {
                found = entry.getSize();
            }
        } catch (Throwable throwable) {
            CheesseyInit.d("maia asset size unavailable: " + throwable.getMessage());
        }
        if (found > 0) {
            expected = found;
        }
        return found;
    }

    private static boolean extract(Context context, File target) {
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            CheesseyInit.e("maia cache dir failed " + parent.getAbsolutePath());
            return false;
        }
        File tmp = new File(parent, MODEL_FILENAME + ".tmp");
        delete(tmp);
        try (InputStream input = context.getAssets().open(MODEL_FILENAME);
             FileOutputStream output = new FileOutputStream(tmp)) {
            byte[] buffer = new byte[128 * 1024];
            long total = 0L;
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
                total += read;
            }
            output.flush();
            try {
                output.getFD().sync();
            } catch (Throwable ignored) {
            }
            if (!valid(context, tmp)) {
                CheesseyInit.e("maia extract incomplete bytes=" + total);
                delete(tmp);
                return false;
            }
            delete(target);
            if (!tmp.renameTo(target)) {
                copy(tmp, target);
                delete(tmp);
            }
            if (valid(context, target)) {
                CheesseyInit.i("maia model ready " + target.getAbsolutePath()
                        + " (" + (total / (1024L * 1024L)) + "MB)");
                return true;
            }
            CheesseyInit.e("maia extract rename failed");
            return false;
        } catch (Throwable throwable) {
            CheesseyInit.e("maia extract failed: " + throwable, throwable);
            delete(tmp);
            return false;
        }
    }

    private static void copy(File from, File to) {
        try (FileInputStream input = new FileInputStream(from);
             FileOutputStream output = new FileOutputStream(to)) {
            byte[] buffer = new byte[128 * 1024];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
            output.flush();
        } catch (Throwable throwable) {
            CheesseyInit.e("maia copy failed: " + throwable, throwable);
        }
    }
}
