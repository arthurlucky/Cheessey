package dev.xzyyysh.chessengine;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Initialize Maia3 model file on first run
 * Auto-extract from assets to cache directory
 */
public class MaiaModelInitializer {

    private static final String MODEL_FILENAME = "maia3-5m.onnx";
    private static final String INIT_MARKER = ".maia_initialized";

    /**
     * Initialize Maia3 model - should be called once on app startup
     */
    public static void initialize(Context context) {
        if (context == null) {
            return;
        }

        // Check if already initialized
        File marker = new File(context.getCacheDir(), INIT_MARKER);
        if (marker.exists()) {
            CheesseyInit.d("maia model already initialized");
            return;
        }

        // Try to extract model from assets
        extractModelFromAssets(context);

        // Mark as initialized
        try {
            marker.createNewFile();
            CheesseyInit.i("maia initialization marker created");
        } catch (Exception ex) {
            CheesseyInit.d("cannot create marker: " + ex.getMessage());
        }
    }

    private static void extractModelFromAssets(Context context) {
        File cacheDir = context.getCacheDir();
        File modelFile = new File(cacheDir, MODEL_FILENAME);

        // Check if model already exists
        if (modelFile.exists() && modelFile.length() > 20 * 1024 * 1024) {
            CheesseyInit.i("maia model already in cache: " + modelFile.getAbsolutePath());
            return;
        }

        try (InputStream assetStream = context.getAssets().open(MODEL_FILENAME);
             FileOutputStream fos = new FileOutputStream(modelFile)) {

            byte[] buffer = new byte[64 * 1024];
            int length;
            long totalBytes = 0;

            while ((length = assetStream.read(buffer)) > 0) {
                fos.write(buffer, 0, length);
                totalBytes += length;
            }

            fos.flush();
            CheesseyInit.i("extracted maia model: " + modelFile.getAbsolutePath() + 
                          " (" + (totalBytes / (1024 * 1024)) + "MB)");

        } catch (Exception ex) {
            CheesseyInit.e("cannot extract maia model: " + ex.getMessage(), ex);
            // Fallback to Stockfish if model extraction fails
        }
    }

    /**
     * Reset initialization (for testing)
     */
    public static void reset(Context context) {
        if (context == null) {
            return;
        }

        File marker = new File(context.getCacheDir(), INIT_MARKER);
        if (marker.exists()) {
            marker.delete();
            CheesseyInit.i("maia initialization reset");
        }
    }
}
