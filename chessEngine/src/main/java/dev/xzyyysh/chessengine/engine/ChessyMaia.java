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
import dev.xzyyysh.chessengine.ChessySettings;

/**
 * Maia3 Chess Engine Integration
 * Runs Maia3 ONNX model via native bridge
 */
public final class ChessyMaia {

    private static final String BINARY = "libmaia3.so";
    private static final int START_TIMEOUT_MS = 15_000;
    private static final int HANDSHAKE_TIMEOUT_MS = 20_000;
    private static final int SEARCH_TIMEOUT_MS = 30_000;
    public static final String GAME_OVER = "game over";

    private static final Object LOCK = new Object();
    private static final LinkedBlockingQueue<String> LINES = new LinkedBlockingQueue<>();

    private static Process process;
    private static Writer input;
    private static volatile String path;
    private static volatile boolean closing;
    private static volatile String engineName = "Maia 3";
    private static File modelFile;

    private ChessyMaia() {
    }

    public static boolean available(Context context, File maiaModel) {
        return maiaModel != null && maiaModel.isFile() && binary(context) != null;
    }

    private static boolean alive() {
        Process current = process;
        return current != null && current.isAlive();
    }

    public static boolean start(Context context, File maiaModel) {
        if (maiaModel == null || !maiaModel.isFile()) {
            CheesseyInit.e("maia model file missing or invalid");
            return false;
        }

        synchronized (LOCK) {
            if (process != null && process.isAlive()) {
                return true;
            }
            process = null;
            input = null;
            closing = false;
            LINES.clear();
            modelFile = maiaModel;

            File binary = binary(context);
            if (binary == null) {
                CheesseyInit.e("maia binary not found");
                return false;
            }

            try {
                ProcessBuilder builder = new ProcessBuilder(
                        binary.getAbsolutePath(),
                        "--model", maiaModel.getAbsolutePath()
                );
                builder.redirectErrorStream(true);
                process = builder.start();
                input = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
                path = binary.getAbsolutePath();
            } catch (Throwable throwable) {
                CheesseyInit.e("maia start failed " + throwable, throwable);
                process = null;
                return false;
            }

            Thread reader = new Thread(ChessyMaia::readLoop, "chessy-maia-out");
            reader.setDaemon(true);
            reader.start();

            CheesseyInit.i("maia started " + path + " model=" + maiaModel.getAbsolutePath());
            send("uci");
            String line = await(HANDSHAKE_TIMEOUT_MS, "uciok");
            if (line == null) {
                CheesseyInit.e("maia handshake failed");
                stop();
                return false;
            }

            send("isready");
            if (await(START_TIMEOUT_MS, "readyok") == null) {
                CheesseyInit.e("maia ready failed");
                stop();
                return false;
            }

            CheesseyInit.i("maia ready");
            return true;
        }
    }

    public static void stop() {
        closing = true;
        Process current = process;
        if (current != null) {
            try {
                current.destroy();
            } catch (Throwable throwable) {
                CheesseyInit.d("maia destroy skipped");
            }
        }
        synchronized (LOCK) {
            if (process != null) {
                try {
                    send("quit");
                } catch (Throwable ignored) {
                    CheesseyInit.d("maia quit skipped");
                }
                process.destroy();
                process = null;
                input = null;
                CheesseyInit.i("maia stopped");
            }
            LINES.clear();
        }
    }

    public static ChessyEngine.Analysis analyze(Context context, File maiaModel, String fen, int depth) {
        String full = ChessyEngine.fullFen(fen);
        if (full == null || context == null) {
            return ChessyEngine.Analysis.failed("invalid request");
        }

        synchronized (LOCK) {
            if (!start(context, maiaModel)) {
                return ChessyEngine.Analysis.failed("engine not ready");
            }

            ChessySettings settings = ChessySettings.active();
            int target = depth;

            send("position fen " + full);
            send(goCommand(target));

            String best = null;
            String pv = "";
            int cp = 0;
            int mate = 0;
            int reached = 0;
            Map<Integer, ChessyCandidate> candidates = new LinkedHashMap<>();

            long deadline = System.currentTimeMillis() + SEARCH_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (!alive()) {
                    CheesseyInit.e("maia process lost while searching");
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
                        CheesseyInit.i("maia game over " + full);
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
                CheesseyInit.e("maia search empty fen=" + full);
                return ChessyEngine.Analysis.failed("no bestmove");
            }

            ChessyCandidate pick = candidates.get(1);
            ChessyEngine.Analysis analysis;
            if (pick != null && pick.move != null) {
                CheesseyInit.i("maia best=" + pick.describe() + " pv=" + pick.pv);
                analysis = ChessyEngine.Analysis.value(pick.move, pick.pv, pick.cp, pick.mate, pick.depth);
            } else {
                CheesseyInit.i("maia best=" + best + " cp=" + cp + " mate=" + mate + " depth=" + reached + " pv=" + pv);
                analysis = ChessyEngine.Analysis.value(best, pv, cp, mate, reached);
            }
            analysis.lines = ranked(candidates);
            return analysis;
        }
    }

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

    private static String goCommand(int depth) {
        return "go depth " + depth;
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

    private static File binary(Context context) {
        File file = candidate(ownLibDir());
        if (file == null) {
            file = candidate(context == null ? null : context.getApplicationInfo().nativeLibraryDir);
        }
        if (file == null) {
            CheesseyInit.e("maia binary missing in " + ownLibDir());
        }
        return file;
    }

    private static String ownLibDir() {
        try {
            return dev.xzyyysh.cheessey.engine.CeeEngine.nativeLibDir();
        } catch (Throwable throwable) {
            CheesseyInit.e("maia lib dir failed", throwable);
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
            CheesseyInit.e("maia binary not executable " + file.getAbsolutePath());
            return null;
        }
        return file;
    }

    public static String name() {
        return engineName;
    }

    private static void send(String command) {
        try {
            input.write(command);
            input.write('\n');
            input.flush();
        } catch (IOException ioException) {
            if (closing) {
                CheesseyInit.d("maia write closed " + command);
            } else {
                CheesseyInit.e("maia write failed " + command, ioException);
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
                    CheesseyInit.d("maia " + line);
                }
                LINES.offer(line);
            }
        } catch (Throwable throwable) {
            if (!closing) {
                CheesseyInit.e("maia read failed", throwable);
            }
        }
    }
}
