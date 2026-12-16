package dev.xzyyysh.chessengine.engine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.cheessey.engine.CeeEngine;
import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

public final class ChessyEngine {

    public static final int FEATURE_GET_FEN = 13;
    public static final int FEATURE_LOAD_GAME_STATE = 22;
    public static final int FEATURE_NEW_GAME = 26;
    public static final int FEATURE_RUN_SEARCH = 29;
    public static final int FEATURE_VALIDATE_FEN = 32;

    public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private static final int SESSION_GAME_POINT = -1;
    private static final int POOL_SIZE = 3;
    private static final int UPDATE_BUFFER = 1 << 16;
    private static final int FEATURE_TIMEOUT_MS = 10_000;
    private static final int SEARCH_TIMEOUT_MS = 20_000;
    private static final int CREATE_ATTEMPTS = 3;
    private static final int GAME_ATTEMPTS = 4;
    private static final int ENGINE_TORCH_3 = 11;
    private static final int ENGINE_DEFAULT = 0;
    private static final int ENGINE_STOCKFISH_19 = 14;
    private static final int PROGRESS_POLLS = 20;
    private static final String CEE_LOG = "cee.log";

    private static volatile boolean started;
    private static volatile CheesseyPaths hostPaths;
    private static volatile int workingEngine = ENGINE_DEFAULT;
    private static volatile boolean probed;

    private ChessyEngine() {
    }

    public static void setPaths(CheesseyPaths paths) {
        hostPaths = paths;
    }

    public static CheesseyPaths getPaths() {
        return hostPaths;
    }

    public static boolean start(CheesseyPaths paths) {
        return ensure(paths);
    }

    public static synchronized boolean ensure(CheesseyPaths paths) {
        if (started) {
            return true;
        }
        File library = new File(new File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI), "libcee.so");
        if (!library.isFile()) {
            CheesseyInit.e("cee engine skipped, missing " + library.getAbsolutePath());
            return false;
        }
        if (!CeeEngine.nativeLoad(library.getAbsolutePath())) {
            CheesseyInit.e("cee engine failed to load " + library.getAbsolutePath());
            return false;
        }
        File log = new File(paths.getDataDir(), CEE_LOG);
        CheesseyInit.i("cee log file " + log.getAbsolutePath() + " enabled=" + CeeEngine.nativeSetLogFile(log.getAbsolutePath()));
        CeeEngine.nativeEnableLog();

        int processors = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        CeeEngine.nativeInit(processors, POOL_SIZE);
        started = true;
        CheesseyInit.i("cee engine ready processors=" + processors + " pool=" + POOL_SIZE);
        validateFen(START_FEN);
        return true;
    }

    public static boolean selfCheck(CheesseyPaths paths, int depth, int lines) {
        if (!ensure(paths)) {
            return false;
        }
        int gamePoint = newGame(START_FEN);
        if (gamePoint <= 0) {
            CheesseyInit.e("cee self check new_game failed error=" + CeeEngine.nativeLastError());
            return false;
        }
        CheesseyInit.i("cee self check gamePoint=" + gamePoint);
        getFen(gamePoint);
        boolean searched = search(gamePoint, depth, lines);
        CeeEngine.nativeDisposeGame(gamePoint);
        return searched;
    }

    public static void validateFen(String fen) {
        byte[] request = new ChessyProto.Writer().string(1, fen).bool(2, false).toByteArray();
        FeatureResult result = runFeature(SESSION_GAME_POINT, FEATURE_VALIDATE_FEN, request,
                FEATURE_TIMEOUT_MS, "validate_fen");
        if (result.payload.length == 0) {
            CheesseyInit.i("cee validate_fen ok, empty response (sin error)");
            return;
        }
        ChessyProto.Message message = ChessyProto.Message.parse(result.payload);
        CheesseyInit.i("cee validate_fen response " + result.payload.length + "B error="
                + message.string(1) + " result=" + message.int32(2, 0));
    }

    public static int newGame(String fen) {
        byte[] position = ChessyPosition.fromFen(fen);
        byte[] initialPosition = new ChessyProto.Writer()
                .message(2, position)
                .string(4, fen)
                .toByteArray();
        String pgn = "[Event \"LucyGreet\"]\n[Site \"?\"]\n[SetUp \"1\"]\n[FEN \"" + fen + "\"]\n*\n";
        String[] labels = {"fen_only", "position_and_fen", "pgn_game"};
        byte[][] candidates = {
                newGameRequest(new ChessyProto.Writer().string(4, fen).toByteArray(), 2),
                newGameRequest(initialPosition, 2),
                newGameRequest(new ChessyProto.Writer().string(1, pgn).toByteArray(), 6)
        };
        CheesseyInit.i("cee new_game position encoded " + position.length + "B");
        for (int round = 1; round <= GAME_ATTEMPTS; round++) {
            for (int index = 0; index < candidates.length; index++) {
                FeatureResult result = runFeature(SESSION_GAME_POINT, FEATURE_NEW_GAME, candidates[index],
                        FEATURE_TIMEOUT_MS, "new_game/" + labels[index] + "#" + round);
                if (result.handle <= 0 || result.payload.length == 0) {
                    continue;
                }
                CheesseyInit.d("cee new_game " + labels[index] + " raw " + CheesseyInit.hex(result.payload));
                List<ChessyProto.Message> played = ChessyProto.Message.parse(result.payload).messages(1);
                int gamePoint = played.isEmpty() ? 0 : played.get(0).int32(1, 0);
                CheesseyInit.i("cee new_game " + labels[index] + " response " + result.payload.length
                        + "B played=" + played.size() + " gamePoint=" + gamePoint);
                if (gamePoint > 0) {
                    return gamePoint;
                }
            }
            sleep(300L);
        }
        return 0;
    }

    public static void getFen(int gamePoint) {
        FeatureResult result = runFeature(gamePoint, FEATURE_GET_FEN, new byte[0],
                FEATURE_TIMEOUT_MS, "get_fen");
        if (result.payload.length == 0) {
            CheesseyInit.e("cee get_fen empty error=" + CeeEngine.nativeLastError());
            return;
        }
        CheesseyInit.d("cee get_fen raw " + CheesseyInit.hex(result.payload));
        CheesseyInit.i("cee get_fen fen=" + ChessyProto.Message.parse(result.payload).string(1));
    }

    public static boolean search(int gamePoint, int depth, int lines) {
        return search(gamePoint, depth, lines, workingEngine) || search(gamePoint, depth, lines, ENGINE_DEFAULT);
    }

    private static boolean search(int gamePoint, int depth, int lines, int engineId) {
        byte[] payload = searchRaw(gamePoint, depth, lines, engineId);
        if (payload.length == 0) {
            return false;
        }
        ChessyProto.Message message = ChessyProto.Message.parse(payload);
        List<ChessyProto.Message> evaluations = message.messages(1);
        CheesseyInit.d("cee search raw " + CheesseyInit.hex(payload));
        CheesseyInit.i("cee search engineId=" + engineId + " response " + payload.length + "B aborted="
                + message.bool(3) + " evaluations=" + evaluations.size() + " log=" + message.string(4));
        for (int index = 0; index < evaluations.size(); index++) {
            CheesseyInit.i("cee line " + index + " " + describe(evaluations.get(index)));
        }
        return !evaluations.isEmpty();
    }

    private static byte[] searchRaw(int gamePoint, int depth, int lines, int engineId) {
        byte[] parameters = new ChessyProto.Writer()
                .int32(1, depth)
                .int32(4, lines)
                .int32(6, 1)
                .toByteArray();
        byte[] request = new ChessyProto.Writer()
                .message(1, parameters)
                .int32(6, engineId)
                .toByteArray();
        FeatureResult result = runFeature(gamePoint, FEATURE_RUN_SEARCH, request, SEARCH_TIMEOUT_MS,
                engineId == 0 ? "search/default" : "search/engine" + engineId, false);
        byte[] payload = result.payload;
        if (result.handle <= 0 || payload.length == 0) {
            CheesseyInit.e("cee search engineId=" + engineId + " empty error=" + CeeEngine.nativeLastError());
            return new byte[0];
        }
        return payload;
    }

    public static String fullFen(String fen) {
        if (fen == null) {
            return null;
        }
        String value = fen.trim();
        if (value.isEmpty()) {
            return null;
        }
        String[] parts = value.split("\\s+");
        StringBuilder builder = new StringBuilder(value);
        if (parts.length < 2) {
            return null;
        }
        if (parts.length == 2 || parts.length == 3) {
            builder.append(" -");
        }
        if (parts.length <= 4) {
            builder.append(" 0 1");
        }
        return builder.toString();
    }

    public static Analysis analyze(CheesseyPaths paths, String fen, int depth, int lines) {
        String full = fullFen(fen);
        if (full == null) {
            return Analysis.failed("invalid fen");
        }
        if (!ensure(paths)) {
            return Analysis.failed("engine not ready");
        }
        int gamePoint = newGame(full);
        if (gamePoint <= 0) {
            return Analysis.failed("new_game failed");
        }
        CheesseyInit.i("cee analyze gamePoint=" + gamePoint + " valid=" + CeeEngine.nativeIsValidGamePoint(gamePoint)
                + " depth=" + depth);
        if (!probed) {
            probed = true;
            probe(gamePoint, depth);
        }
        byte[] payload = searchPayload(gamePoint, depth, lines);
        CheesseyInit.i("cee analyze done bytes=" + payload.length + " valid=" + CeeEngine.nativeIsValidGamePoint(gamePoint));
        CeeEngine.nativeDisposeGame(gamePoint);
        return Analysis.parse(payload);
    }

    private static void probe(int gamePoint, int depth) {
        StringBuilder builder = new StringBuilder();
        for (int engineId = 0; engineId <= 14; engineId++) {
            byte[] payload = searchRaw(gamePoint, depth, 1, engineId);
            builder.append(engineId).append(payload.length > 0 ? "+" : "-").append(' ');
        }
        CheesseyInit.i("cee engine probe " + builder.toString().trim());
    }

    private static byte[] searchPayload(int gamePoint, int depth, int lines) {
        int[] order = {workingEngine, ENGINE_DEFAULT, ENGINE_TORCH_3, ENGINE_STOCKFISH_19};
        for (int engineId : order) {
            byte[] payload = searchRaw(gamePoint, depth, lines, engineId);
            if (payload.length > 0) {
                workingEngine = engineId;
                return payload;
            }
        }
        return new byte[0];
    }

    private static byte[] newGameRequest(byte[] newGame, int field) {
        return new ChessyProto.Writer().message(1, new ChessyProto.Writer().message(field, newGame)).toByteArray();
    }

    private static String describe(ChessyProto.Message evaluation) {
        ChessyProto.Message score = evaluation.message(1);
        ChessyProto.Message centipawns = score.message(1);
        StringBuilder builder = new StringBuilder();
        builder.append("cp=").append(centipawns.sint32(1, 0));
        builder.append(" mateW=").append(centipawns.int32(2, 0));
        builder.append(" mateB=").append(centipawns.int32(3, 0));
        builder.append(" depth=").append(score.int32(2, 0));
        builder.append(" nodes=").append(score.int64(6, 0L));
        builder.append(" line=");
        for (ChessyProto.Message move : evaluation.messages(2)) {
            builder.append(square(move.int32(1, 0))).append(square(move.int32(2, 0)));
            int promotion = move.int32(3, 0);
            if (promotion != 0) {
                builder.append('=').append(promotion);
            }
            builder.append(' ');
        }
        return builder.toString();
    }

    private static String square(int value) {
        if (value <= 0) {
            return "??";
        }
        int index = value - 1;
        return "" + (char) ('a' + (index % 8)) + (char) ('1' + (index / 8));
    }

    public static final class Analysis {

        public boolean ok;
        public String move;
        public String line;
        public int cp;
        public int mate;
        public int depth;
        public String error;
        public List<ChessyCandidate> lines;
        private String fen;

        public static Analysis value(String move, String line, int cp, int mate, int depth) {
            Analysis analysis = new Analysis();
            analysis.move = move;
            analysis.line = line;
            analysis.cp = cp;
            analysis.mate = mate;
            analysis.depth = depth;
            analysis.ok = move != null;
            return analysis;
        }

        public static Analysis failed(String error) {
            Analysis analysis = new Analysis();
            analysis.ok = false;
            analysis.error = error;
            return analysis;
        }

        private static Analysis parse(byte[] payload) {
            if (payload.length == 0) {
                return failed("empty search");
            }
            ChessyProto.Message message = ChessyProto.Message.parse(payload);
            List<ChessyProto.Message> evaluations = message.messages(1);
            if (evaluations.isEmpty()) {
                return failed("no evaluations");
            }
            Analysis analysis = new Analysis();
            analysis.lines = new ArrayList<>();
            CheesseyInit.d("cee analysis raw " + CheesseyInit.hex(payload));
            CheesseyInit.i("cee analysis log=" + message.string(4));
            for (int index = 0; index < evaluations.size(); index++) {
                ChessyProto.Message evaluation = evaluations.get(index);
                ChessyProto.Message score = evaluation.message(1);
                ChessyProto.Message centipawns = score.message(1);
                int cp = centipawns.sint32(1, 0);
                int mate = centipawns.int32(2, 0) - centipawns.int32(3, 0);
                int depth = score.int32(2, 0);
                StringBuilder builder = new StringBuilder();
                String first = null;
                for (ChessyProto.Message move : evaluation.messages(2)) {
                    String uci = square(move.int32(1, 0)) + square(move.int32(2, 0));
                    int promotion = move.int32(3, 0);
                    if (promotion != 0) {
                        uci = uci + PROMOTION.charAt(Math.min(PROMOTION.length() - 1,
                                Math.max(0, promotion - 2)));
                    }
                    if (first == null) {
                        first = uci;
                    }
                    builder.append(uci).append(' ');
                }
                if (first == null) {
                    continue;
                }
                String pv = builder.toString().trim();
                analysis.lines.add(new ChessyCandidate(index + 1, first, pv, cp, mate, depth));
                if (analysis.move == null) {
                    analysis.move = first;
                    analysis.line = pv;
                    analysis.cp = cp;
                    analysis.mate = mate;
                    analysis.depth = depth;
                }
            }
            analysis.ok = analysis.move != null;
            if (!analysis.ok) {
                analysis.error = "empty line";
            }
            return analysis;
        }

        public String describe() {
            if (!ok) {
                return "failed " + error;
            }
            return move + " cp=" + cp + " mate=" + mate + " depth=" + depth + " line=" + line;
        }
    }

    private static final String PROMOTION = "xxnbrqk";

    private static final class FeatureResult {

        private final int handle;
        private final byte[] payload;

        private FeatureResult(int handle, byte[] payload) {
            this.handle = handle;
            this.payload = payload;
        }
    }

    private static FeatureResult runFeature(int gamePoint, int feature, byte[] request, int timeoutMs, String label) {
        return runFeature(gamePoint, feature, request, timeoutMs, label, true);
    }

    private static FeatureResult runFeature(int gamePoint, int feature, byte[] request, int timeoutMs, String label, boolean async) {
        for (int attempt = 1; attempt <= CREATE_ATTEMPTS; attempt++) {
            int handle = CeeEngine.nativeNewFeature(gamePoint, feature, request);
            if (handle <= 0) {
                CheesseyInit.e("cee " + label + " feature=" + feature + " rejected handle=" + handle
                        + " attempt=" + attempt + " error=" + CeeEngine.nativeLastError());
                sleep(120L);
                continue;
            }
            long began = System.currentTimeMillis();
            int run = CeeEngine.nativeRun(handle, async);
            CheesseyInit.i("cee " + label + " feature=" + feature + " handle=" + handle
                    + " request=" + request.length + "B attempt=" + attempt + " async=" + async
                    + " run=" + run + " took=" + (System.currentTimeMillis() - began) + "ms");
            if (run <= 0) {
                CheesseyInit.e("cee " + label + " run rejected run=" + run + " error=" + CeeEngine.nativeLastError());
                CeeEngine.nativeDisposeFeature(handle);
                return new FeatureResult(0, new byte[0]);
            }
            byte[] payload = async ? poll(handle, timeoutMs, label)
                    : blockingUpdate(handle, timeoutMs, label);
            CeeEngine.nativeDisposeFeature(handle);
            return new FeatureResult(handle, payload);
        }
        return new FeatureResult(0, new byte[0]);
    }

    private static byte[] blockingUpdate(int handle, int timeoutMs, String label) {
        byte[] buffer = new byte[UPDATE_BUFFER];
        int written = CeeEngine.nativeUpdate(handle, buffer, false);
        String error = CeeEngine.nativeLastError();
        CheesseyInit.i("cee " + label + " blocking update=" + written + " error=" + error);
        if (written < 0 && error != null && error.contains("unable to get engine")) {
            return new byte[0];
        }
        if (written >= 0) {
            byte[] payload = new byte[Math.min(written, buffer.length)];
            System.arraycopy(buffer, 0, payload, 0, payload.length);
            return payload;
        }
        return poll(handle, timeoutMs, label);
    }

    private static byte[] poll(int handle, int timeoutMs, String label) {
        byte[] buffer = new byte[UPDATE_BUFFER];
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        long deadline = System.currentTimeMillis() + timeoutMs;
        int pending = 0;
        while (System.currentTimeMillis() < deadline) {
            int written = CeeEngine.nativeUpdate(handle, buffer, true);
            if (written >= 0) {
                sink.write(buffer, 0, Math.min(written, buffer.length));
                return sink.toByteArray();
            }
            if (written < -64) {
                CheesseyInit.e("cee " + label + " update fault " + written + " " + CeeEngine.nativeLastError());
                return sink.toByteArray();
            }
            pending++;
            if (pending == 1 || pending % PROGRESS_POLLS == 0) {
                CheesseyInit.d("cee " + label + " pending " + written + " polls=" + pending
                        + " elapsed=" + (pending * 50) + "ms");
            }
            sleep(50L);
        }
        CheesseyInit.w("cee " + label + " timeout after " + timeoutMs + "ms error=" + CeeEngine.nativeLastError());
        return sink.toByteArray();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
