package dev.xzyyysh.chessengine.engine;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

public final class ChessyUci {

    private static final String BINARY = "libstockfish.so";
    private static final int START_TIMEOUT_MS = 15_000;
    private static final int HANDSHAKE_TIMEOUT_MS = 20_000;
    private static final int SEARCH_TIMEOUT_MS = 30_000;
    private static final int PERFT_TIMEOUT_MS = 10_000;
    public static final String GAME_OVER = "game over";

    private static final Object LOCK = new Object();
    private static final LinkedBlockingQueue<String> LINES = new LinkedBlockingQueue<>();

    private static Process process;
    private static Writer input;
    private static volatile String path;
    private static volatile boolean closing;
    private static int appliedThreads;
    private static int appliedHash;
    private static int appliedMultiPv;
    private static int appliedSkill = -1;
    private static volatile String engineName;

    private ChessyUci() {
    }

    public static boolean available(Context context) {
        return binary(context) != null;
    }

    private static boolean alive() {
        Process current = process;
        return current != null && current.isAlive();
    }

    public static boolean start(Context context) {
        synchronized (LOCK) {
            if (process != null && process.isAlive()) {
                return true;
            }
            process = null;
            input = null;
            closing = false;
            appliedThreads = 0;
            appliedHash = 0;
            appliedMultiPv = 0;
            appliedSkill = -1;
            engineName = null;
            LINES.clear();
            File binary = binary(context);
            if (binary == null) {
                return false;
            }
            try {
                ProcessBuilder builder = processBuilder(binary, context);
                builder.redirectErrorStream(true);
                process = builder.start();
                input = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
                path = binary.getAbsolutePath();
            } catch (Throwable throwable) {
                CheesseyInit.e("uci start failed " + throwable, throwable);
                process = null;
                return false;
            }
            Thread reader = new Thread(ChessyUci::readLoop, "chessy-uci-out");
            reader.setDaemon(true);
            reader.start();
            CheesseyInit.i("uci started " + path);
            send("uci");
            String line = await(HANDSHAKE_TIMEOUT_MS, "uciok");
            if (line == null) {
                CheesseyInit.e("uci handshake failed");
                stop();
                return false;
            }
            apply(ChessySettings.active());
            send("isready");            if (await(START_TIMEOUT_MS, "readyok") == null) {
                CheesseyInit.e("uci ready failed");
                stop();
                return false;
            }
            CheesseyInit.i("uci ready threads=" + appliedThreads + " hash=" + appliedHash
                    + " multipv=" + appliedMultiPv + " skill=" + appliedSkill);
            return true;
        }
    }

    private static void apply(ChessySettings settings) {
        if (settings.threads() != appliedThreads) {
            send("setoption name Threads value " + settings.threads());
            appliedThreads = settings.threads();
        }
        if (settings.hash() != appliedHash) {
            send("setoption name Hash value " + settings.hash());
            appliedHash = settings.hash();
        }
        int multiPv = Math.max(settings.arrows(), settings.humanize() ? ChessyHuman.LINES : 1);
        if (multiPv != appliedMultiPv) {
            send("setoption name MultiPV value " + multiPv);
            appliedMultiPv = multiPv;
        }
        int skill = settings.humanize() ? ChessyHuman.preset(settings.preset()).skill : ChessyHuman.MAX_SKILL;
        if (skill != appliedSkill) {
            send("setoption name Skill Level value " + skill);
            appliedSkill = skill;
        }
    }

    public static void stop() {
        closing = true;
        Process current = process;
        if (current != null) {
            try {
                current.destroy();
            } catch (Throwable throwable) {
                CheesseyInit.d("uci destroy skipped");
            }
        }
        synchronized (LOCK) {
            if (process != null) {
                try {
                    send("quit");
                } catch (Throwable ignored) {
                    CheesseyInit.d("uci quit skipped");
                }
                process.destroy();
                process = null;
                input = null;
                CheesseyInit.i("uci stopped");
            }
            LINES.clear();
        }
    }

    public static ChessyEngine.Analysis analyze(Context context, String fen, int depth) {
        String full = ChessyEngine.fullFen(fen);
        if (full == null || context == null) {
            return ChessyEngine.Analysis.failed("invalid request");
        }
        synchronized (LOCK) {
            if (!start(context)) {
                return ChessyEngine.Analysis.failed("engine not ready");
            }
            ChessySettings settings = ChessySettings.active();
            apply(settings);
            ChessyHuman.Preset preset = ChessyHuman.preset(settings.preset());
            int target = settings.humanize() ? ChessyHuman.depth(depth, preset) : depth;
            send("position fen " + full);
            send(go(settings, target));
            String best = null;
            String pv = "";
            int cp = 0;
            int mate = 0;
            int reached = 0;
            Map<Integer, ChessyCandidate> candidates = new LinkedHashMap<>();
            long deadline = System.currentTimeMillis() + SEARCH_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (!alive()) {
                    CheesseyInit.e("uci process lost while searching");
                    stop();
                    return ChessyEngine.Analysis.failed("engine lost");
                }
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    break;
                }
                String line = await(Math.min(left, 250L), null);
                if (line == null) {
                    break;
                }
                if (line.startsWith("info") && line.contains(" pv ")) {
                    Parsed current = Parsed.parse(line);
                    if (current.valid) {
                        cp = current.cp;
                        mate = current.mate;
                        reached = current.depth;
                        pv = current.pv;
                        candidates.put(current.multipv, current.candidate());
                    }
                } else if (line.startsWith("bestmove")) {
                    String[] parts = line.trim().split("\\s+");
                    if (parts.length > 1 && parts[1].equals("(none)")) {
                        CheesseyInit.i("uci game over " + full);
                        return ChessyEngine.Analysis.failed(GAME_OVER);
                    }
                    if (parts.length > 1) {
                        best = parts[1];
                    }
                    break;
                }
            }
            if (best == null) {
                if (closing) {
                    return ChessyEngine.Analysis.failed("stopped");
                }
                CheesseyInit.e("uci search empty fen=" + full);
                return ChessyEngine.Analysis.failed("no bestmove");
            }
            ChessyCandidate human = settings.humanize() ? ChessyHuman.choose(preset, candidates) : null;
            ChessyCandidate pick = human != null ? human : candidates.get(1);
            ChessyEngine.Analysis analysis;
            if (pick != null && pick.move != null) {
                CheesseyInit.i("uci best=" + pick.describe() + (human == null ? "" : " human preset=" + preset.name)
                        + " target=" + target + " pv=" + pick.pv);
                analysis = ChessyEngine.Analysis.value(pick.move, pick.pv, pick.cp, pick.mate, pick.depth);
            } else {
                CheesseyInit.i("uci best=" + best + " cp=" + cp + " mate=" + mate + " depth=" + reached
                        + " pv=" + pv);
                analysis = ChessyEngine.Analysis.value(best, pv, cp, mate, reached);
            }
            analysis.lines = ranked(candidates);
            return analysis;
        }
    }

    /**
     * Enumerate the legal moves for a position using Stockfish's perft output.
     * Returns moves in the actual board orientation (e.g. "e2e4", "e7e8q").
     */
    public static List<String> legalMoves(Context context, String fen) {
        List<String> moves = new ArrayList<>();
        String full = ChessyEngine.fullFen(fen);
        if (full == null || context == null) {
            return moves;
        }
        synchronized (LOCK) {
            if (!start(context)) {
                return moves;
            }
            send("position fen " + full);
            send("go perft 1");
            long deadline = System.currentTimeMillis() + PERFT_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (!alive()) {
                    CheesseyInit.e("uci process lost while enumerating moves");
                    stop();
                    break;
                }
                long left = deadline - System.currentTimeMillis();
                String line = await(Math.min(left, 500L), null);
                if (line == null) {
                    continue;
                }
                String trimmed = line.trim();
                if (trimmed.startsWith("Nodes searched")) {
                    break;
                }
                int colon = trimmed.indexOf(':');
                if (colon > 0) {
                    String move = trimmed.substring(0, colon).trim();
                    if (MOVE_PATTERN.matcher(move).matches()) {
                        moves.add(move);
                    }
                }
            }
        }
        CheesseyInit.d("uci legal moves count=" + moves.size() + " fen=" + full);
        return moves;
    }

    private static final java.util.regex.Pattern MOVE_PATTERN =
            java.util.regex.Pattern.compile("[a-h][1-8][a-h][1-8][qrbn]?");

    private static List<ChessyCandidate> ranked(Map<Integer, ChessyCandidate> candidates) {
        List<ChessyCandidate> lines = new ArrayList<>(candidates.size());
        for (ChessyCandidate candidate : candidates.values()) {
            if (candidate.move != null) {
                lines.add(candidate);
            }
        }
        lines.sort((left, right) -> Integer.compare(left.rank, right.rank));
        return lines;
    }

    private static String go(ChessySettings settings, int target) {
        StringBuilder command = new StringBuilder("go depth ").append(target);
        if (settings.humanize()) {
            int budget = ChessyHuman.time(settings);
            if (budget > 0) {
                command.append(" movetime ").append(budget);
            }
        }
        return command.toString();
    }

    private static final class Parsed {

        private boolean valid;
        private int multipv = 1;
        private int depth;
        private int cp;
        private int mate;
        private String pv = "";

        private ChessyCandidate candidate() {
            int space = pv.indexOf(' ');
            String move = pv.isEmpty() ? null : (space < 0 ? pv : pv.substring(0, space));
            return new ChessyCandidate(multipv, move, pv, cp, mate, depth);
        }

        private static Parsed parse(String line) {
            Parsed result = new Parsed();
            String[] tokens = line.trim().split("\\s+");
            int index = 0;
            while (index < tokens.length) {
                String token = tokens[index];
                if ("multipv".equals(token) && index + 1 < tokens.length) {
                    result.multipv = Math.max(1, number(tokens[index + 1]));
                } else if ("depth".equals(token) && index + 1 < tokens.length) {
                    result.depth = number(tokens[index + 1]);
                } else if ("score".equals(token) && index + 2 < tokens.length) {
                    String kind = tokens[index + 1];
                    int value = number(tokens[index + 2]);
                    if ("cp".equals(kind)) {
                        result.cp = value;
                        result.mate = 0;
                    } else if ("mate".equals(kind)) {
                        result.mate = value;
                        result.cp = value > 0 ? 10_000 - value : -10_000 - value;
                    }
                } else if ("pv".equals(token)) {
                    StringBuilder builder = new StringBuilder();
                    for (int move = index + 1; move < tokens.length; move++) {
                        builder.append(tokens[move]).append(' ');
                    }
                    result.pv = builder.toString().trim();
                    result.valid = true;
                    return result;
                }
                index++;
            }
            result.valid = false;
            return result;
        }

        private static int number(String token) {
            try {
                return Integer.parseInt(token);
            } catch (Throwable throwable) {
                return 0;
            }
        }
    }

    /**
     * Android 10+ forbids execve() on files in the writable app home directory. Stockfish is
     * copied there by the LSPatch module, so launch it through the system linker instead. The
     * linker itself is executable, and it maps the PIE binary from app data (mapping executable
     * code from app_data_file is still allowed).
     */
    private static ProcessBuilder processBuilder(File binary, Context context) {
        String path = binary.getAbsolutePath();
        String nativeDir = null;
        try {
            nativeDir = context == null ? null : context.getApplicationInfo().nativeLibraryDir;
        } catch (Throwable ignored) {
        }
        if (nativeDir != null && (path.equals(nativeDir)
                || path.startsWith(nativeDir + File.separator))) {
            return new ProcessBuilder(path);
        }
        File linker = new File("/system/bin/linker64");
        if (linker.isFile()) {
            CheesseyInit.i("uci launching via linker64 " + path);
            return new ProcessBuilder(linker.getAbsolutePath(), path);
        }
        return new ProcessBuilder(path);
    }

    private static File binary(Context context) {
        // LSPatch/module builds keep Stockfish in the writable engine directory instead of the
        // target app's nativeLibraryDir. Check it before the virtual-app fallback.
        CheesseyPaths paths = ChessyEngine.getPaths();
        if (paths != null) {
            File moduleLib = new File(new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI),
                    BINARY);
            // Use the file directly: it is launched through linker64 below, and Android may
            // report X_OK differently for app_data_file than for nativeLibraryDir.
            if (moduleLib.isFile()) {
                return moduleLib;
            }
        }
        File file = candidate(ownLibDir());
        if (file == null) {
            file = candidate(context == null ? null : context.getApplicationInfo().nativeLibraryDir);
        }
        if (file == null) {
            CheesseyInit.e("uci binary missing in " + ownLibDir());
        }
        return file;
    }

    private static String ownLibDir() {
        try {
            return dev.xzyyysh.cheessey.engine.CeeEngine.nativeLibDir();
        } catch (Throwable throwable) {
            CheesseyInit.e("uci lib dir failed", throwable);
            return null;
        }
    }

    private static File candidate(String dir) {
        if (dir == null || dir.isEmpty()) {
            return null;
        }
        File file = new File(dir, BINARY);
        if (!file.isFile()) {
            return null;
        }
        if (!file.canExecute()) {
            CheesseyInit.e("uci binary not executable " + file.getAbsolutePath());
            return null;
        }
        return file;
    }

    public static String name() {
        return engineName;
    }

    private static void send(String command) {
        java.io.Writer writer = input;
        if (writer == null) {
            return;
        }
        try {
            writer.write(command);
            writer.write('\n');
            writer.flush();
        } catch (IOException ioException) {
            if (closing) {
                CheesseyInit.d("uci write closed " + command);
            } else {
                CheesseyInit.e("uci write failed " + command, ioException);
            }
        }
    }

    private static String await(long timeoutMs, String marker) {
        long deadline = System.currentTimeMillis() + Math.max(1L, timeoutMs);
        while (true) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) {
                return null;
            }
            String line;
            try {
                line = LINES.poll(left, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return null;
            }
            if (line == null) {
                return null;
            }
            record(line);
            if (marker == null || line.trim().equals(marker)) {
                return line;
            }
        }
    }

    private static void record(String line) {
        if (line.startsWith("id name ")) {
            engineName = line.substring("id name ".length()).trim();
        }
    }

    private static void readLoop() {
        Process current = process;
        if (current == null) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(current.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                record(line);
                if (line.startsWith("info string")) {
                    CheesseyInit.d("uci " + line);
                }
                LINES.offer(line);
            }
        } catch (Throwable throwable) {
            if (!closing) {
                CheesseyInit.e("uci read failed", throwable);
            }
        }
    }
}
