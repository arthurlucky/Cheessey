package dev.xzyyysh.chessengine;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Chess Engine Settings
 * Manage engine selection and configuration
 */
public final class ChessySettings {

    private static volatile ChessySettings instance;
    private final SharedPreferences prefs;

    // Engine types
    public static final int ENGINE_AUTO = 0;
    public static final int ENGINE_STOCKFISH = 1;
    public static final int ENGINE_MAIA3 = 2;

    private ChessySettings(Context context) {
        this.prefs = context.getSharedPreferences("chessy_settings", Context.MODE_PRIVATE);
    }

    public static ChessySettings init(Context context) {
        if (instance == null) {
            synchronized (ChessySettings.class) {
                if (instance == null) {
                    instance = new ChessySettings(context);
                }
            }
        }
        return instance;
    }

    public static ChessySettings active() {
        if (instance == null) {
            throw new IllegalStateException("ChessySettings not initialized. Call init() first.");
        }
        return instance;
    }

    // Engine selection
    public int engineType() {
        return prefs.getInt("engine_type", ENGINE_AUTO);
    }

    public void setEngineType(int type) {
        prefs.edit().putInt("engine_type", type).apply();
    }

    public String engineName() {
        switch (engineType()) {
            case ENGINE_STOCKFISH:
                return "Stockfish";
            case ENGINE_MAIA3:
                return "Maia 3";
            case ENGINE_AUTO:
            default:
                return "Auto (Best Available)";
        }
    }

    // Existing settings (from original code)
    public int threads() {
        return Math.max(1, prefs.getInt("threads", Runtime.getRuntime().availableProcessors() - 1));
    }

    public void setThreads(int threads) {
        prefs.edit().putInt("threads", Math.max(1, threads)).apply();
    }

    public int hash() {
        return Math.max(16, prefs.getInt("hash", 256));
    }

    public void setHash(int hash) {
        prefs.edit().putInt("hash", Math.max(16, hash)).apply();
    }

    public int arrows() {
        return Math.max(1, prefs.getInt("arrows", 3));
    }

    public void setArrows(int arrows) {
        prefs.edit().putInt("arrows", Math.max(1, arrows)).apply();
    }

    public boolean humanize() {
        return prefs.getBoolean("humanize", false);
    }

    public void setHumanize(boolean humanize) {
        prefs.edit().putBoolean("humanize", humanize).apply();
    }

    public int preset() {
        return prefs.getInt("preset", 5);
    }

    public void setPreset(int preset) {
        prefs.edit().putInt("preset", preset).apply();
    }

    public int elo() {
        return Math.max(800, Math.min(3000, prefs.getInt("elo", 1600)));
    }

    public void setElo(int elo) {
        prefs.edit().putInt("elo", Math.max(800, Math.min(3000, elo))).apply();
    }
}
