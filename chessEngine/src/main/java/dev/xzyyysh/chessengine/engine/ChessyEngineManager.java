package dev.xzyyysh.chessengine.engine;

import android.content.Context;
import java.io.File;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

/**
 * Engine Manager - Handle engine selection and analysis
 * Support multiple engines: Native, Stockfish, Maia3
 */
public final class ChessyEngineManager {

    private ChessyEngineManager() {
    }

    /**
     * Analyze position dengan engine yang dipilih
     * 
     * @param context Android context
     * @param paths Path configuration
     * @param fen Position FEN
     * @param depth Search depth
     * @param lines Number of variation lines
     * @return Analysis result
     */
    public static ChessyEngine.Analysis analyze(
            Context context,
            CheesseyPaths paths,
            String fen,
            int depth,
            int lines) {

        int engineType = ChessySettings.active().engineType();
        CheesseyInit.i("analyze engine=" + engineType + " fen=" + fen + " depth=" + depth);

        try {
            switch (engineType) {
                case ChessySettings.ENGINE_STOCKFISH:
                    return analyzeStockfish(context, fen, depth);

                case ChessySettings.ENGINE_MAIA3:
                    return analyzeMaia3(context, fen, depth);

                case ChessySettings.ENGINE_AUTO:
                default:
                    return analyzeAuto(context, paths, fen, depth, lines);
            }
        } catch (Exception ex) {
            CheesseyInit.e("analyze failed engine=" + engineType, ex);
            return ChessyEngine.Analysis.failed("Engine error: " + ex.getMessage());
        }
    }

    /**
     * Auto mode: Try best available engine
     */
    private static ChessyEngine.Analysis analyzeAuto(
            Context context,
            CheesseyPaths paths,
            String fen,
            int depth,
            int lines) {

        // Priority: Native > Stockfish > Maia3
        
        // Try native engine (fastest)
        if (paths != null && ChessyEngine.ensure(paths)) {
            CheesseyInit.i("using native engine");
            return ChessyEngine.analyze(paths, fen, depth, lines);
        }

        // Try Stockfish
        if (ChessyUci.available(context)) {
            CheesseyInit.i("using stockfish engine");
            return ChessyUci.analyze(context, fen, depth);
        }

        // Try Maia3
        File maiaModel = getMaiaModelPath(context);
        if (maiaModel != null && maiaModel.isFile()) {
            CheesseyInit.i("using maia3 engine");
            return ChessyMaia.analyze(context, maiaModel, fen, depth);
        }

        return ChessyEngine.Analysis.failed("no engine available");
    }

    /**
     * Analyze dengan Stockfish
     */
    private static ChessyEngine.Analysis analyzeStockfish(
            Context context,
            String fen,
            int depth) {

        if (!ChessyUci.available(context)) {
            return ChessyEngine.Analysis.failed("stockfish not available");
        }
        return ChessyUci.analyze(context, fen, depth);
    }

    /**
     * Analyze dengan Maia3
     */
    private static ChessyEngine.Analysis analyzeMaia3(
            Context context,
            String fen,
            int depth) {

        File maiaModel = getMaiaModelPath(context);
        if (maiaModel == null || !maiaModel.isFile()) {
            return ChessyEngine.Analysis.failed("maia3 model not found");
        }
        return ChessyMaia.analyze(context, maiaModel, fen, depth);
    }

    /**
     * Get Maia3 model file path
     * Mencari file di berbagai lokasi:
     * 1. App cache directory
     * 2. App files directory
     * 3. Project folder (development)
     */
    public static File getMaiaModelPath(Context context) {
        if (context == null) {
            return null;
        }

        String[] candidates = {
                "maia3-5m.onnx",
                "models/maia3-5m.onnx",
                "data/maia3-5m.onnx"
        };

        // Check app cache
        for (String filename : candidates) {
            File file = new File(context.getCacheDir(), filename);
            if (file.isFile()) {
                CheesseyInit.d("found maia model in cache: " + file.getAbsolutePath());
                return file;
            }
        }

        // Check app files
        for (String filename : candidates) {
            File file = new File(context.getFilesDir(), filename);
            if (file.isFile()) {
                CheesseyInit.d("found maia model in files: " + file.getAbsolutePath());
                return file;
            }
        }

        // Check external storage (development)
        try {
            File externalFiles = context.getExternalFilesDir(null);
            if (externalFiles != null) {
                for (String filename : candidates) {
                    File file = new File(externalFiles, filename);
                    if (file.isFile()) {
                        CheesseyInit.d("found maia model in external: " + file.getAbsolutePath());
                        return file;
                    }
                }
            }
        } catch (Exception ex) {
            CheesseyInit.d("external files not available");
        }

        CheesseyInit.w("maia model not found in any location");
        return null;
    }

    /**
     * Check engine availability
     */
    public static boolean isEngineAvailable(Context context, CheesseyPaths paths, int engineType) {
        switch (engineType) {
            case ChessySettings.ENGINE_STOCKFISH:
                return ChessyUci.available(context);

            case ChessySettings.ENGINE_MAIA3:
                File maiaModel = getMaiaModelPath(context);
                return maiaModel != null && maiaModel.isFile() && ChessyMaia.available(context, maiaModel);

            case ChessySettings.ENGINE_AUTO:
                return paths != null || ChessyUci.available(context) || getMaiaModelPath(context) != null;

            default:
                return false;
        }
    }

    /**
     * Stop all engines
     */
    public static void stopAll() {
        ChessyUci.stop();
        ChessyMaia.stop();
    }

    /**
     * Get engine info
     */
    public static String getEngineInfo(Context context, CheesseyPaths paths, int engineType) {
        switch (engineType) {
            case ChessySettings.ENGINE_STOCKFISH:
                String sfName = ChessyUci.name();
                return sfName != null ? sfName : "Stockfish";

            case ChessySettings.ENGINE_MAIA3:
                return ChessyMaia.name();

            case ChessySettings.ENGINE_AUTO:
                if (paths != null) {
                    return "Native Engine (Auto)";
                } else if (ChessyUci.available(context)) {
                    String name = ChessyUci.name();
                    return (name != null ? name : "Stockfish") + " (Auto)";
                } else if (getMaiaModelPath(context) != null) {
                    return "Maia 3 (Auto)";
                }
                return "No Engine Available";

            default:
                return "Unknown";
        }
    }
}
