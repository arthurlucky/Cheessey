package dev.xzyyysh.chessengine.engine;

import android.content.Context;
import android.util.Log;

import java.io.File;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

/**
 * Engine Testing & Diagnostics Utility
 * Gunakan untuk debug dan verify engine availability
 */
public final class ChessyEngineTest {

    private static final String TAG = "ChessyEngineTest";
    private static final String TEST_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private ChessyEngineTest() {
    }

    /**
     * Run all engine diagnostics
     */
    public static void runDiagnostics(Context context, CheesseyPaths paths) {
        Log.i(TAG, "=== Chess Engine Diagnostics ===");
        
        // Test each engine
        testNativeEngine(paths);
        testStockfishEngine(context);
        testMaia3Engine(context);
        
        Log.i(TAG, "=== Diagnostics Complete ===");
    }

    /**
     * Test Native Engine (via libcee.so)
     */
    private static void testNativeEngine(CheesseyPaths paths) {
        Log.i(TAG, "\n--- Testing Native Engine ---");
        
        if (paths == null) {
            Log.w(TAG, "Paths not provided");
            return;
        }

        if (!ChessyEngine.ensure(paths)) {
            Log.e(TAG, "Native engine failed to initialize");
            return;
        }

        try {
            ChessyEngine.Analysis result = ChessyEngine.analyze(paths, TEST_FEN, 10, 1);
            if (result.ok) {
                Log.i(TAG, "✓ Native engine OK");
                Log.i(TAG, "  Move: " + result.move);
                Log.i(TAG, "  Eval: " + result.cp + " cp");
                Log.i(TAG, "  Depth: " + result.depth);
            } else {
                Log.e(TAG, "✗ Native engine failed: " + result.error);
            }
        } catch (Exception ex) {
            Log.e(TAG, "✗ Native engine error", ex);
        }
    }

    /**
     * Test Stockfish Engine (via UCI)
     */
    private static void testStockfishEngine(Context context) {
        Log.i(TAG, "\n--- Testing Stockfish Engine ---");

        if (!ChessyUci.available(context)) {
            Log.w(TAG, "Stockfish binary not available");
            return;
        }

        try {
            if (!ChessyUci.start(context)) {
                Log.e(TAG, "Failed to start Stockfish");
                return;
            }

            ChessyEngine.Analysis result = ChessyUci.analyze(context, TEST_FEN, 10);
            if (result.ok) {
                Log.i(TAG, "✓ Stockfish engine OK");
                Log.i(TAG, "  Move: " + result.move);
                Log.i(TAG, "  Eval: " + result.cp + " cp");
                Log.i(TAG, "  Depth: " + result.depth);
                Log.i(TAG, "  Name: " + ChessyUci.name());
            } else {
                Log.e(TAG, "✗ Stockfish engine failed: " + result.error);
            }
        } catch (Exception ex) {
            Log.e(TAG, "✗ Stockfish engine error", ex);
        } finally {
            ChessyUci.stop();
        }
    }

    /**
     * Test Maia3 Engine (via ONNX)
     */
    private static void testMaia3Engine(Context context) {
        Log.i(TAG, "\n--- Testing Maia3 Engine ---");

        File modelFile = ChessyEngineManager.getMaiaModelPath(context);
        
        if (modelFile == null) {
            Log.w(TAG, "Maia3 model file not found");
            return;
        }

        if (!modelFile.isFile()) {
            Log.e(TAG, "Model file doesn't exist: " + modelFile.getAbsolutePath());
            return;
        }

        Log.i(TAG, "Model file: " + modelFile.getAbsolutePath() + " (" + formatSize(modelFile.length()) + ")");

        if (!ChessyMaia.available(context, modelFile)) {
            Log.w(TAG, "Maia3 binary not available");
            return;
        }

        try {
            if (!ChessyMaia.start(context, modelFile)) {
                Log.e(TAG, "Failed to start Maia3");
                return;
            }

            ChessyEngine.Analysis result = ChessyMaia.analyze(context, modelFile, TEST_FEN, 10);
            if (result.ok) {
                Log.i(TAG, "✓ Maia3 engine OK");
                Log.i(TAG, "  Move: " + result.move);
                Log.i(TAG, "  Eval: " + result.cp + " cp");
                Log.i(TAG, "  Depth: " + result.depth);
                Log.i(TAG, "  Name: " + ChessyMaia.name());
            } else {
                Log.e(TAG, "✗ Maia3 engine failed: " + result.error);
            }
        } catch (Exception ex) {
            Log.e(TAG, "✗ Maia3 engine error", ex);
        } finally {
            ChessyMaia.stop();
        }
    }

    /**
     * Test engine availability
     */
    public static void testEngineAvailability(Context context, CheesseyPaths paths) {
        Log.i(TAG, "\n--- Engine Availability ---");

        // Native
        boolean nativeAvailable = paths != null;
        Log.i(TAG, "Native engine: " + (nativeAvailable ? "✓ Available" : "✗ Not available"));

        // Stockfish
        boolean stockfishAvailable = ChessyUci.available(context);
        Log.i(TAG, "Stockfish: " + (stockfishAvailable ? "✓ Available" : "✗ Not available"));

        // Maia3
        File maiaModel = ChessyEngineManager.getMaiaModelPath(context);
        boolean maia3Available = maiaModel != null && maiaModel.isFile();
        Log.i(TAG, "Maia3: " + (maia3Available ? "✓ Available (" + maiaModel.getAbsolutePath() + ")" : "✗ Not available"));

        // Current selection
        int engineType = ChessySettings.active().engineType();
        Log.i(TAG, "\nCurrent engine: " + ChessySettings.active().engineName() + " (type=" + engineType + ")");
    }

    /**
     * Compare engine performance
     */
    public static void compareEnginePerformance(Context context, CheesseyPaths paths) {
        Log.i(TAG, "\n=== Engine Performance Comparison ===");
        Log.i(TAG, "FEN: " + TEST_FEN);
        Log.i(TAG, "Depth: 15\n");

        long nativeTime = 0, stockfishTime = 0, maia3Time = 0;

        // Native
        try {
            long start = System.currentTimeMillis();
            ChessyEngine.Analysis result = ChessyEngine.analyze(paths, TEST_FEN, 15, 1);
            nativeTime = System.currentTimeMillis() - start;
            if (result.ok) {
                Log.i(TAG, String.format("Native:    %.2fs → %s (%d cp)", nativeTime / 1000.0, result.move, result.cp));
            }
        } catch (Exception ex) {
            Log.e(TAG, "Native engine error", ex);
        }

        // Stockfish
        try {
            long start = System.currentTimeMillis();
            ChessyEngine.Analysis result = ChessyUci.analyze(context, TEST_FEN, 15);
            stockfishTime = System.currentTimeMillis() - start;
            if (result.ok) {
                Log.i(TAG, String.format("Stockfish: %.2fs → %s (%d cp)", stockfishTime / 1000.0, result.move, result.cp));
            }
            ChessyUci.stop();
        } catch (Exception ex) {
            Log.e(TAG, "Stockfish engine error", ex);
        }

        // Maia3
        try {
            File modelFile = ChessyEngineManager.getMaiaModelPath(context);
            if (modelFile != null && modelFile.isFile()) {
                long start = System.currentTimeMillis();
                ChessyEngine.Analysis result = ChessyMaia.analyze(context, modelFile, TEST_FEN, 15);
                maia3Time = System.currentTimeMillis() - start;
                if (result.ok) {
                    Log.i(TAG, String.format("Maia3:     %.2fs → %s (%d cp)", maia3Time / 1000.0, result.move, result.cp));
                }
                ChessyMaia.stop();
            }
        } catch (Exception ex) {
            Log.e(TAG, "Maia3 engine error", ex);
        }

        Log.i(TAG, "\n=== Summary ===");
        if (nativeTime > 0) Log.i(TAG, "Native:    " + nativeTime + "ms");
        if (stockfishTime > 0) Log.i(TAG, "Stockfish: " + stockfishTime + "ms");
        if (maia3Time > 0) Log.i(TAG, "Maia3:     " + maia3Time + "ms");
    }

    /**
     * Test model file integrity
     */
    public static void testModelFileIntegrity(Context context) {
        Log.i(TAG, "\n--- Testing Model File ---");

        File modelFile = ChessyEngineManager.getMaiaModelPath(context);
        if (modelFile == null) {
            Log.e(TAG, "Model file not found");
            return;
        }

        Log.i(TAG, "Path: " + modelFile.getAbsolutePath());
        Log.i(TAG, "Exists: " + (modelFile.isFile() ? "✓" : "✗"));
        Log.i(TAG, "Readable: " + (modelFile.canRead() ? "✓" : "✗"));
        Log.i(TAG, "Size: " + formatSize(modelFile.length()));
        Log.i(TAG, "Last modified: " + modelFile.lastModified());

        // Check file magic
        try {
            byte[] magic = new byte[4];
            java.io.FileInputStream fis = new java.io.FileInputStream(modelFile);
            int read = fis.read(magic);
            fis.close();

            if (read >= 4) {
                String magicStr = new String(magic, 0, Math.min(4, read));
                Log.i(TAG, "File magic: " + bytesToHex(magic));
                
                // ONNX files typically start with specific bytes
                if (magic[0] == (byte) 0x08 || magic[1] == (byte) 0x00) {
                    Log.i(TAG, "✓ Looks like valid ONNX file");
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "Could not read file magic", ex);
        }
    }

    /**
     * Display engine configuration
     */
    public static void displayEngineConfig(Context context) {
        Log.i(TAG, "\n--- Current Configuration ---");
        
        ChessySettings settings = ChessySettings.active();
        Log.i(TAG, "Engine Type: " + settings.engineName());
        Log.i(TAG, "Threads: " + settings.threads());
        Log.i(TAG, "Hash: " + settings.hash() + " MB");
        Log.i(TAG, "Arrows: " + settings.arrows());
        Log.i(TAG, "Humanize: " + settings.humanize());
        if (settings.humanize()) {
            Log.i(TAG, "Preset: " + settings.preset());
        }
        Log.i(TAG, "ELO: " + settings.elo());
    }

    // Utility methods
    private static String formatSize(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        return String.format("%.2f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
