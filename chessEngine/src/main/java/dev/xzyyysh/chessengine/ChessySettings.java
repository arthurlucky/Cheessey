package dev.xzyyysh.chessengine;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

public final class ChessySettings {

    public static final String FILE_NAME = "settings.properties";
    public static final int MIN_DEPTH = 1;
    public static final int MAX_DEPTH = 26;
    public static final int MIN_THREADS = 1;
    public static final int MAX_THREADS = 8;
    public static final int MIN_HASH = 16;
    public static final int MAX_HASH = 512;
    public static final int MIN_SCALE = 50;
    public static final int MAX_SCALE = 200;
    public static final int MIN_HUMAN_TIME = 0;
    public static final int MAX_HUMAN_TIME = 8000;
    public static final int MIN_ARROWS = 0;
    public static final int MAX_ARROWS = 3;

    // Engine selection
    public static final int ENGINE_AUTO = 0;
    public static final int ENGINE_STOCKFISH = 1;
    public static final int ENGINE_MAIA3 = 2;

    // Which side the user is playing (controls whose arrows are shown)
    public static final int PLAYER_AUTO = 0;
    public static final int PLAYER_WHITE = 1;
    public static final int PLAYER_BLACK = 2;

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_OVERLAY = "overlay";
    private static final String KEY_AUTO_RUN = "auto_run";
    private static final String KEY_DEPTH = "depth";
    private static final String KEY_THREADS = "threads";
    private static final String KEY_HASH = "hash";
    private static final String KEY_ARROW_COLOR = "arrow_color";
    private static final String KEY_ARROW_SCALE = "arrow_scale";
    private static final String KEY_HUMANIZE = "humanize";
    private static final String KEY_PRESET = "human_preset";
    private static final String KEY_HUMAN_TIME = "human_time";
    private static final String KEY_ARROWS = "arrows";
    private static final String KEY_ENGINE_TYPE = "engine_type";
    private static final String KEY_ELO = "elo";
    private static final String KEY_PLAYER_COLOR = "player_color";
    private static final String KEY_STREAMING = "streaming";

    private static final boolean DEFAULT_ENABLED = false;
    private static final boolean DEFAULT_OVERLAY = true;
    private static final boolean DEFAULT_AUTO_RUN = true;
    private static final int DEFAULT_DEPTH = 4;
    private static final int DEFAULT_THREADS = 2;
    private static final int DEFAULT_HASH = 64;
    private static final int DEFAULT_ARROW_COLOR = 0xD981B64C;
    private static final int DEFAULT_ARROW_SCALE = 100;
    private static final boolean DEFAULT_HUMANIZE = false;
    private static final String DEFAULT_PRESET = "master";
    private static final int DEFAULT_HUMAN_TIME = 0;
    private static final int DEFAULT_ARROWS = MAX_ARROWS;
    private static final int DEFAULT_ENGINE_TYPE = ENGINE_AUTO;
    private static final int DEFAULT_ELO = 1600;
    private static final int DEFAULT_PLAYER_COLOR = PLAYER_AUTO;
    private static final boolean DEFAULT_STREAMING = false;

    private static volatile ChessySettings active = new ChessySettings(DEFAULT_ENABLED,
            DEFAULT_OVERLAY, DEFAULT_AUTO_RUN, DEFAULT_DEPTH, DEFAULT_THREADS, DEFAULT_HASH,
            DEFAULT_ARROW_COLOR, DEFAULT_ARROW_SCALE, DEFAULT_HUMANIZE, DEFAULT_PRESET,
            DEFAULT_HUMAN_TIME, DEFAULT_ARROWS, DEFAULT_ENGINE_TYPE, DEFAULT_ELO,
            DEFAULT_PLAYER_COLOR, DEFAULT_STREAMING);

    private final boolean enabled;
    private final boolean overlay;
    private final boolean autoRun;
    private final int depth;
    private final int threads;
    private final int hash;
    private final int arrowColor;
    private final int arrowScale;
    private final boolean humanize;
    private final String preset;
    private final int humanTime;
    private final int arrows;
    private final int engineType;
    private final int elo;
    private final int playerColor;
    private final boolean streaming;

    private ChessySettings(boolean enabled, boolean overlay, boolean autoRun, int depth, int threads,
                           int hash, int arrowColor, int arrowScale, boolean humanize, String preset,
                           int humanTime, int arrows, int engineType, int elo, int playerColor,
                           boolean streaming) {
        this.enabled = enabled;
        this.overlay = overlay;
        this.autoRun = autoRun;
        this.depth = depth;
        this.threads = threads;
        this.hash = hash;
        this.arrowColor = arrowColor;
        this.arrowScale = arrowScale;
        this.humanize = humanize;
        this.preset = preset;
        this.humanTime = humanTime;
        this.arrows = arrows;
        this.engineType = engineType;
        this.elo = elo;
        this.playerColor = playerColor;
        this.streaming = streaming;
    }

    public static ChessySettings active() {
        return active;
    }

    /**
     * Optional context initializer kept for API compatibility. The active settings are
     * already created with sane defaults, so this simply returns the current instance.
     */
    public static ChessySettings init(Context context) {
        return active();
    }

    /**
     * Build a new settings instance, inheriting the current engine selection / elo.
     */
    public static ChessySettings of(boolean enabled, boolean overlay, boolean autoRun, int depth,
                                    int threads, int hash, int arrowColor, int arrowScale,
                                    boolean humanize, String preset, int humanTime, int arrows) {
        ChessySettings current = active;
        return of(enabled, overlay, autoRun, depth, threads, hash, arrowColor, arrowScale,
                humanize, preset, humanTime, arrows, current.engineType, current.elo,
                current.playerColor, current.streaming);
    }

    /**
     * Build a new settings instance including engine selection / elo.
     */
    public static ChessySettings of(boolean enabled, boolean overlay, boolean autoRun, int depth,
                                    int threads, int hash, int arrowColor, int arrowScale,
                                    boolean humanize, String preset, int humanTime, int arrows,
                                    int engineType, int elo) {
        return of(enabled, overlay, autoRun, depth, threads, hash, arrowColor, arrowScale,
                humanize, preset, humanTime, arrows, engineType, elo, active.playerColor,
                active.streaming);
    }

    /**
     * Build a new settings instance including engine selection, elo and player colour.
     */
    public static ChessySettings of(boolean enabled, boolean overlay, boolean autoRun, int depth,
                                    int threads, int hash, int arrowColor, int arrowScale,
                                    boolean humanize, String preset, int humanTime, int arrows,
                                    int engineType, int elo, int playerColor) {
        return of(enabled, overlay, autoRun, depth, threads, hash, arrowColor, arrowScale,
                humanize, preset, humanTime, arrows, engineType, elo, playerColor,
                active.streaming);
    }

    /**
     * Build a new settings instance including engine selection, elo, player colour and streaming.
     */
    public static ChessySettings of(boolean enabled, boolean overlay, boolean autoRun, int depth,
                                    int threads, int hash, int arrowColor, int arrowScale,
                                    boolean humanize, String preset, int humanTime, int arrows,
                                    int engineType, int elo, int playerColor, boolean streaming) {
        return new ChessySettings(enabled, overlay, autoRun, clamp(depth, MIN_DEPTH, MAX_DEPTH),
                clamp(threads, MIN_THREADS, MAX_THREADS), clamp(hash, MIN_HASH, MAX_HASH),
                arrowColor, clamp(arrowScale, MIN_SCALE, MAX_SCALE), humanize,
                preset == null ? DEFAULT_PRESET : preset.trim().toLowerCase(),
                clamp(humanTime, MIN_HUMAN_TIME, MAX_HUMAN_TIME),
                clamp(arrows, MIN_ARROWS, MAX_ARROWS),
                clampEngine(engineType), clamp(elo, 800, 3000), clampPlayer(playerColor), streaming);
    }

    public static ChessySettings load(File root) {
        File file = file(root);
        if (file == null || !file.isFile()) {
            active.save(root);
            return active;
        }
        ChessySettings loaded = read(root);
        active = loaded;
        return loaded;
    }

    public static ChessySettings read(File root) {
        File file = file(root);
        if (file == null || !file.isFile()) {
            return active;
        }
        Properties properties = new Properties();
        try (FileInputStream stream = new FileInputStream(file)) {
            properties.load(stream);
        } catch (Throwable throwable) {
            CheesseyInit.e("settings read failed", throwable);
            return active;
        }
        ChessySettings current = active;
        int arrows = number(properties, KEY_ARROWS, current.arrows);
        if (arrows == 1) {
            // Migrate the old "one arrow" default to the new 3-arrow default.
            arrows = MAX_ARROWS;
        }
        return of(flag(properties, KEY_ENABLED, current.enabled),
                flag(properties, KEY_OVERLAY, current.overlay),
                flag(properties, KEY_AUTO_RUN, current.autoRun),
                number(properties, KEY_DEPTH, current.depth),
                number(properties, KEY_THREADS, current.threads),
                number(properties, KEY_HASH, current.hash),
                number(properties, KEY_ARROW_COLOR, current.arrowColor),
                number(properties, KEY_ARROW_SCALE, current.arrowScale),
                flag(properties, KEY_HUMANIZE, current.humanize),
                text(properties, KEY_PRESET, current.preset),
                number(properties, KEY_HUMAN_TIME, current.humanTime),
                arrows,
                number(properties, KEY_ENGINE_TYPE, current.engineType),
                number(properties, KEY_ELO, current.elo),
                number(properties, KEY_PLAYER_COLOR, current.playerColor),
                flag(properties, KEY_STREAMING, current.streaming));
    }

    public boolean save(File root) {
        File file = file(root);
        if (file == null) {
            return false;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            CheesseyInit.e("settings dir failed " + parent.getAbsolutePath());
            return false;
        }
        Properties properties = new Properties();
        properties.setProperty(KEY_ENABLED, Boolean.toString(enabled));
        properties.setProperty(KEY_OVERLAY, Boolean.toString(overlay));
        properties.setProperty(KEY_AUTO_RUN, Boolean.toString(autoRun));
        properties.setProperty(KEY_DEPTH, Integer.toString(depth));
        properties.setProperty(KEY_THREADS, Integer.toString(threads));
        properties.setProperty(KEY_HASH, Integer.toString(hash));
        properties.setProperty(KEY_ARROW_COLOR, Integer.toString(arrowColor));
        properties.setProperty(KEY_ARROW_SCALE, Integer.toString(arrowScale));
        properties.setProperty(KEY_HUMANIZE, Boolean.toString(humanize));
        properties.setProperty(KEY_PRESET, preset);
        properties.setProperty(KEY_HUMAN_TIME, Integer.toString(humanTime));
        properties.setProperty(KEY_ARROWS, Integer.toString(arrows));
        properties.setProperty(KEY_ENGINE_TYPE, Integer.toString(engineType));
        properties.setProperty(KEY_ELO, Integer.toString(elo));
        properties.setProperty(KEY_PLAYER_COLOR, Integer.toString(playerColor));
        properties.setProperty(KEY_STREAMING, Boolean.toString(streaming));
        try (FileOutputStream stream = new FileOutputStream(file)) {
            properties.store(stream, null);
        } catch (Throwable throwable) {
            CheesseyInit.e("settings write failed", throwable);
            return false;
        }
        active = this;
        return true;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean overlay() {
        return overlay;
    }

    public boolean autoRun() {
        return autoRun;
    }

    public int depth() {
        return depth;
    }

    public int threads() {
        return threads;
    }

    public int hash() {
        return hash;
    }

    public int arrowColor() {
        return arrowColor;
    }

    public int arrowScale() {
        return arrowScale;
    }

    public float arrowFactor() {
        return arrowScale / 100f;
    }

    public boolean humanize() {
        return humanize;
    }

    public String preset() {
        return preset;
    }

    public int humanTime() {
        return humanTime;
    }

    public int arrows() {
        return arrows;
    }

    public int engineType() {
        return engineType;
    }

    public int elo() {
        return elo;
    }

    public int playerColor() {
        return playerColor;
    }

    public boolean streaming() {
        return streaming;
    }

    public String playerName() {
        switch (playerColor) {
            case PLAYER_WHITE:
                return "White";
            case PLAYER_BLACK:
                return "Black";
            case PLAYER_AUTO:
            default:
                return "Auto";
        }
    }

    public String engineName() {
        switch (engineType) {
            case ENGINE_STOCKFISH:
                return "Stockfish";
            case ENGINE_MAIA3:
                return "Maia 3";
            case ENGINE_AUTO:
            default:
                return "Auto (Best Available)";
        }
    }

    /**
     * Return a copy of these settings with a different engine selection.
     */
    public ChessySettings withEngineType(int type) {
        return new ChessySettings(enabled, overlay, autoRun, depth, threads, hash, arrowColor,
                arrowScale, humanize, preset, humanTime, arrows, clampEngine(type), elo, playerColor,
                streaming);
    }

    /**
     * Return a copy of these settings with a different target elo.
     */
    public ChessySettings withElo(int value) {
        return new ChessySettings(enabled, overlay, autoRun, depth, threads, hash, arrowColor,
                arrowScale, humanize, preset, humanTime, arrows, engineType,
                clamp(value, 800, 3000), playerColor, streaming);
    }

    /**
     * Return a copy of these settings with a different player colour.
     */
    public ChessySettings withPlayerColor(int value) {
        return new ChessySettings(enabled, overlay, autoRun, depth, threads, hash, arrowColor,
                arrowScale, humanize, preset, humanTime, arrows, engineType, elo,
                clampPlayer(value), streaming);
    }

    /**
     * Return a copy of these settings with streaming mode enabled/disabled.
     */
    public ChessySettings withStreaming(boolean value) {
        return new ChessySettings(enabled, overlay, autoRun, depth, threads, hash, arrowColor,
                arrowScale, humanize, preset, humanTime, arrows, engineType, elo, playerColor,
                value);
    }

    /**
     * Persist a new engine selection to the given root directory and make it active.
     */
    public static ChessySettings selectEngine(File root, int type) {
        ChessySettings next = active.withEngineType(type);
        next.save(root);
        active = next;
        return next;
    }

    public String describe() {
        return "enabled=" + enabled + " overlay=" + overlay + " autoRun=" + autoRun
                + " depth=" + depth + " threads=" + threads + " hash=" + hash
                + " color=" + Integer.toHexString(arrowColor) + " scale=" + arrowScale
                + " humanize=" + humanize + " preset=" + preset + " humanTime=" + humanTime
                + " arrows=" + arrows + " engine=" + engineName() + " elo=" + elo
                + " player=" + playerName() + " streaming=" + streaming;
    }

    private static int clampEngine(int value) {
        if (value == ENGINE_STOCKFISH || value == ENGINE_MAIA3) {
            return value;
        }
        return ENGINE_AUTO;
    }

    private static int clampPlayer(int value) {
        if (value == PLAYER_WHITE || value == PLAYER_BLACK) {
            return value;
        }
        return PLAYER_AUTO;
    }

    private static File file(File root) {
        return root == null ? null : new File(root, FILE_NAME);
    }

    private static int number(Properties properties, String key, int fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException malformed) {
            return fallback;
        }
    }

    private static boolean flag(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
    }

    private static String text(Properties properties, String key, String fallback) {
        String value = properties.getProperty(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
