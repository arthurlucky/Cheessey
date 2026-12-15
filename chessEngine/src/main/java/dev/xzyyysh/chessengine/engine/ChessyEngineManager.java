package dev.xzyyysh.chessengine.engine;

import android.content.Context;
import java.io.File;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.MaiaModelInitializer;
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
        } catch (Throwable ex) {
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
        if (paths != null) {
            try {
                if (ChessyEngine.ensure(paths)) {
                    CheesseyInit.i("using native engine");
                    return ChessyEngine.analyze(paths, fen, depth, lines);
                }
            } catch (Throwable throwable) {
                // A missing/unsupported libcee or libcheessey must not disable the other engines.
                CheesseyInit.w("native engine unavailable: " + throwable);
            }
        }

        // Try Stockfish
        if (ChessyUci.available(context)) {
            CheesseyInit.i("using stockfish engine");
            ChessyEngine.Analysis stockfish = ChessyUci.analyze(context, fen, depth);
            if (stockfish != null && stockfish.error == null) {
                return stockfish;
            }
            CheesseyInit.w("stockfish failed, trying next engine: "
                    + (stockfish == null ? "null" : stockfish.error));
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
     * Get a validated Maia3 model file. The bundled model is extracted atomically from the
     * assets on first use; a partially written cache file is detected and replaced.
     */
    public static File getMaiaModelPath(Context context) {
        if (context == null) {
            return null;
        }

        // Optional development override.
        try {
            File externalFiles = context.getExternalFilesDir(null);
            if (externalFiles != null && externalFiles.isDirectory()) {
                File file = new File(externalFiles, MaiaModelInitializer.MODEL_FILENAME);
                if (file.isFile() && file.length() > 20L * 1024L * 1024L) {
                    CheesseyInit.i("using maia model from external: " + file.getAbsolutePath());
                    return file;
                }
            }
        } catch (Throwable throwable) {
            CheesseyInit.d("external storage check failed: " + throwable.getMessage());
        }

        return MaiaModelInitializer.ensure(context);
    }

    /**
     * Check engine availability
     */
    public static boolean isEngineAvailable(Context context, CheesseyPaths paths, int engineType) {
        switch (engineType) {
            case ChessySettings.ENGINE_STOCKFISH:
                return ChessyUci.available(context);

            case ChessySettings.ENGINE_MAIA3:
                return MaiaModelInitializer.ready(context)
                        && ChessyMaia.available(context, getMaiaModelPath(context));

            case ChessySettings.ENGINE_AUTO:
                return paths != null || ChessyUci.available(context)
                        || MaiaModelInitializer.ready(context);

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
