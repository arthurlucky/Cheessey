package dev.xzyyysh.chessengine.live;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.xzyyysh.chessengine.engine.ChessyCandidate;
import dev.xzyyysh.chessengine.engine.ChessyEngine;
import dev.xzyyysh.chessengine.engine.ChessyMoves;

/**
 * Live move-review classifier.
 *
 * <p>Chess.com does not expose its own review labels to us, so the last played move is rebuilt
 * from the previous/current FEN and scored against the engine line that was already shown for the
 * previous position. The result is the same kind of badge ChessHv3 paints on the destination
 * square: Brilliant, Great, Best, Excellent, Good, Book, Inaccuracy, Mistake, Miss, Blunder or
 * Forced.</p>
 */
public final class ChessyReviewer {

    private static final String START_FEN =
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    private static final Map<String, Set<String>> BOOK = new HashMap<>();

    private static final String[][] LINES = {
            // 1.e4
            {"e2e4", "e7e5", "g1f3", "b8c6", "f1b5"},
            {"e2e4", "e7e5", "g1f3", "b8c6", "f1c4"},
            {"e2e4", "e7e5", "g1f3", "b8c6", "d2d4"},
            {"e2e4", "e7e5", "g1f3", "g8f6", "f3e5"},
            {"e2e4", "e7e5", "g1f3", "d7d6", "d2d4"},
            {"e2e4", "c7c5", "g1f3", "d7d6", "d2d4"},
            {"e2e4", "c7c5", "g1f3", "b8c6", "d2d4"},
            {"e2e4", "c7c5", "g1f3", "e7e6", "d2d4"},
            {"e2e4", "e7e6", "d2d4", "d7d5", "b1c3"},
            {"e2e4", "c7c6", "d2d4", "d7d5", "b1c3"},
            {"e2e4", "d7d5", "e4d5", "d8d5", "b1c3"},
            {"e2e4", "d7d6", "d2d4", "g8f6", "b1c3"},
            {"e2e4", "g7g6", "d2d4", "f8g7", "b1c3"},
            // 1.d4
            {"d2d4", "d7d5", "c2c4", "e7e6", "b1c3"},
            {"d2d4", "d7d5", "c2c4", "c7c6", "g1f3"},
            {"d2d4", "d7d5", "c2c4", "d5c4", "g1f3"},
            {"d2d4", "g8f6", "c2c4", "e7e6", "b1c3"},
            {"d2d4", "g8f6", "c2c4", "g7g6", "b1c3"},
            {"d2d4", "g8f6", "c2c4", "c7c5", "d4d5"},
            {"d2d4", "g8f6", "c2c4", "e7e5", "d4e5"},
            {"d2d4", "c7c5", "d4d5", "e7e6", "b1c3"},
            {"d2d4", "f7f5", "c2c4", "g8f6", "b1c3"},
            // 1.c4 / 1.Nf3
            {"c2c4", "e7e5", "b1c3", "g8f6", "g2g3"},
            {"c2c4", "c7c5", "b1c3", "b8c6", "g2g3"},
            {"c2c4", "g8f6", "b1c3", "e7e6", "g2g3"},
            {"g1f3", "d7d5", "d2d4", "g8f6", "c2c4"},
            {"g1f3", "g8f6", "d2d4", "e7e6", "c2c4"},
            {"g1f3", "c7c5", "c2c4", "b8c6", "b1c3"},
            {"b2b3", "e7e5", "c1b2", "b8c6", "e2e3"},
            {"g2g3", "d7d5", "f1g2", "g8f6", "g1f3"}
    };

    static {
        for (String[] line : LINES) {
            Map<String, Character> board = board(START_FEN);
            char turn = 'w';
            for (String move : line) {
                String key = key(board, turn);
                BOOK.computeIfAbsent(key, ignored -> new HashSet<>()).add(move);
                board = apply(board, move, turn);
                turn = turn == 'w' ? 'b' : 'w';
            }
        }
    }

    private ChessyReviewer() {
    }

    /**
     * Classify the move between two FENs. {@code before} is the engine result for the pre-move
     * position; {@code after} is the result for the current position and may be null when the
     * engine failed.
     */
    public static ChessyReview classify(String beforeFen, String afterFen,
                                        ChessyEngine.Analysis before,
                                        ChessyEngine.Analysis after) {
        if (beforeFen == null || afterFen == null) {
            return null;
        }
        PlayedMove played = moveBetween(beforeFen, afterFen);
        if (played == null) {
            return null;
        }
        boolean book = BOOK.getOrDefault(key(board(beforeFen), turn(beforeFen)),
                java.util.Collections.emptySet()).contains(played.uci);
        if (book) {
            return review(ChessyReview.BOOK, played, 0, -1, -1);
        }
        List<String> legal = ChessyMoves.legalMoves(beforeFen);
        if (legal.size() == 1) {
            return review(ChessyReview.FORCED, played, 0, -1, -1);
        }
        boolean bestMove = before != null && sameMove(played.uci, before.move);
        if (before == null) {
            return null;
        }
        if (hasPolicy(before)) {
            double bestProbability = bestProbability(before);
            double playedProbability = probability(before, played.uci);
            if (bestMove) {
                return review(ChessyReview.BEST, played, 0, -1, -1);
            }
            if (bestProbability <= 0d || playedProbability <= 0d) {
                return review(ChessyReview.GOOD, played, 0, -1, -1);
            }
            double ratio = playedProbability / bestProbability;
            if (ratio >= 0.85d) {
                return review(ChessyReview.EXCELLENT, played, 0, -1, -1);
            }
            if (ratio >= 0.65d) {
                return review(ChessyReview.GOOD, played, 0, -1, -1);
            }
            if (ratio >= 0.45d) {
                return review(ChessyReview.INACCURACY, played, 0, -1, -1);
            }
            if (ratio >= 0.25d) {
                return review(ChessyReview.MISTAKE, played, 0, -1, -1);
            }
            return review(ChessyReview.BLUNDER, played, 0, -1, -1);
        }

        // If the current position was analysed by Maia but the previous one was not, its neutral
        // cp=0 is not a real evaluation. Do not turn that into a fake blunder.
        if (after != null && hasPolicy(after)) {
            return bestMove ? review(ChessyReview.BEST, played, 0, -1, -1) : null;
        }

        if (after == null || !after.ok) {
            if (bestMove) {
                return review(ChessyReview.BEST, played, 0, -1, -1);
            }
            return null;
        }

        int beforeWin = winPercent(before.cp, before.mate);
        int afterWin = 100 - winPercent(after.cp, after.mate);
        int loss = Math.max(0, beforeWin - afterWin);
        boolean sacrifice = isSacrifice(afterFen, played);
        if (bestMove) {
            if (sacrifice && afterWin >= 45 && beforeWin <= 75) {
                return review(ChessyReview.BRILLIANT, played, loss, beforeWin, afterWin);
            }
            if (after.mate < 0 || (beforeWin < 50 && afterWin >= 70)
                    || (afterWin - beforeWin >= 15)) {
                return review(ChessyReview.GREAT, played, loss, beforeWin, afterWin);
            }
            return review(ChessyReview.BEST, played, loss, beforeWin, afterWin);
        }

        if (beforeWin >= 70 && afterWin < 50 && (before.mate > 0 || loss >= 20)) {
            return review(ChessyReview.MISS, played, loss, beforeWin, afterWin);
        }
        if (loss <= 2) {
            return review(ChessyReview.EXCELLENT, played, loss, beforeWin, afterWin);
        }
        if (loss <= 5) {
            return review(ChessyReview.GOOD, played, loss, beforeWin, afterWin);
        }
        if (loss <= 10) {
            return review(ChessyReview.INACCURACY, played, loss, beforeWin, afterWin);
        }
        if (loss <= 20) {
            return review(ChessyReview.MISTAKE, played, loss, beforeWin, afterWin);
        }
        return review(ChessyReview.BLUNDER, played, loss, beforeWin, afterWin);
    }

    /**
     * A cheap but useful sacrifice test: a knight or higher-value piece ends on a square that the
     * opponent can legally capture. Quiet moves to safe squares are not labelled Brilliant.
     */
    private static boolean isSacrifice(String afterFen, PlayedMove played) {
        if (afterFen == null || played == null || played.to == null) {
            return false;
        }
        int movedValue = pieceValue(played.movedPiece);
        if (movedValue < 300 || movedValue > 900
                || movedValue <= pieceValue(played.capturedPiece)) {
            return false;
        }
        for (String reply : ChessyMoves.legalMoves(afterFen)) {
            if (reply != null && reply.length() >= 4
                    && reply.regionMatches(2, played.to, 0, 2)) {
                return true;
            }
        }
        return false;
    }

    private static ChessyReview review(int classification, PlayedMove played, int loss,
                                       int beforeWin, int afterWin) {
        return new ChessyReview(played.uci, played.from, played.to, classification, loss,
                beforeWin, afterWin, played.mover);
    }

    private static PlayedMove moveBetween(String beforeFen, String afterFen) {
        Map<String, Character> before = board(beforeFen);
        Map<String, Character> after = board(afterFen);
        if (before.isEmpty() || after.isEmpty()) {
            return null;
        }
        char turn = turn(beforeFen);
        List<String> legal = ChessyMoves.legalMoves(beforeFen);
        for (String uci : legal) {
            if (uci.length() < 4) {
                continue;
            }
            Map<String, Character> next = apply(before, uci, turn);
            if (sameBoard(next, after)) {
                return played(before, uci, turn);
            }
        }
        // Some Chess.com FENs omit castling rights or the legal generator is unavailable in an
        // unusual variant. Fall back to a board-diff search so the review icon still works. Only
        // accept a unique match: ambiguous matches are safer than a wrong badge on the board.
        PlayedMove found = null;
        String foundUci = null;
        for (Map.Entry<String, Character> entry : before.entrySet()) {
            if (!sameColor(entry.getValue(), turn)) {
                continue;
            }
            for (int index = 0; index < 64; index++) {
                String to = square(index);
                if (to.equals(entry.getKey())) {
                    continue;
                }
                char promotion = 0;
                char moved = entry.getValue();
                boolean pawnPromotion = Character.toLowerCase(moved) == 'p'
                        && (to.charAt(1) == '8' || to.charAt(1) == '1');
                if (pawnPromotion) {
                    Character promoted = after.get(to);
                    if (promoted != null && "qrbn".indexOf(Character.toLowerCase(promoted)) >= 0
                            && sameColor(promoted, turn)) {
                        promotion = Character.toLowerCase(promoted);
                    } else {
                        // The destination is empty in the after board; the promotion choice is
                        // not recoverable from the board diff, so let the caller bail out.
                        continue;
                    }
                }
                String uci = entry.getKey() + to + (promotion == 0 ? "" : Character.toString(promotion));
                Map<String, Character> next = apply(before, uci, turn);
                if (sameBoard(next, after)) {
                    if (found != null) {
                        if (foundUci != null && foundUci.equals(uci)) {
                            continue;
                        }
                        return null;
                    }
                    found = played(before, uci, turn);
                    foundUci = uci;
                }
            }
        }
        return found;
    }

    private static PlayedMove played(Map<String, Character> before, String uci, char turn) {
        String from = uci.substring(0, 2);
        String to = uci.substring(2, 4);
        char moved = before.get(from) == null ? 0 : before.get(from);
        char captured = capturedPiece(before, uci, turn);
        return new PlayedMove(uci, from, to, moved, captured, turn);
    }

    private static char capturedPiece(Map<String, Character> board, String uci, char turn) {
        if (uci.length() < 4) {
            return 0;
        }
        String to = uci.substring(2, 4);
        Character target = board.get(to);
        if (target != null && !sameColor(target, turn)) {
            return target;
        }
        char moved = board.get(uci.substring(0, 2)) == null ? 0 : board.get(uci.substring(0, 2));
        if (Character.toLowerCase(moved) == 'p' && uci.charAt(0) != uci.charAt(2)) {
            int rank = to.charAt(1) - '1';
            int file = to.charAt(0) - 'a';
            int behind = (turn == 'w' ? rank - 1 : rank + 1) * 8 + file;
            if (behind >= 0 && behind < 64) {
                String square = square(behind);
                Character victim = board.get(square);
                if (victim != null && !sameColor(victim, turn)) {
                    return victim;
                }
            }
        }
        return 0;
    }

    private static Map<String, Character> apply(Map<String, Character> source, String uci, char turn) {
        Map<String, Character> next = new LinkedHashMap<>(source);
        if (uci.length() < 4) {
            return next;
        }
        String from = uci.substring(0, 2);
        String to = uci.substring(2, 4);
        Character piece = next.remove(from);
        if (piece == null) {
            return next;
        }
        char moved = piece;
        Character target = next.get(to);
        if (target != null && !sameColor(target, turn)) {
            next.remove(to);
        } else if (Character.toLowerCase(moved) == 'p' && uci.charAt(0) != uci.charAt(2)) {
            int rank = to.charAt(1) - '1';
            int file = to.charAt(0) - 'a';
            int behind = (turn == 'w' ? rank - 1 : rank + 1) * 8 + file;
            if (behind >= 0 && behind < 64) {
                Character victim = next.get(square(behind));
                if (victim != null && !sameColor(victim, turn)) {
                    next.remove(square(behind));
                }
            }
        }
        if (Character.toLowerCase(moved) == 'k' && Math.abs(uci.charAt(0) - uci.charAt(2)) == 2) {
            int rank = to.charAt(1) - '1';
            if (uci.charAt(2) == 'g') {
                move(next, square(rank * 8 + 7), square(rank * 8 + 5));
            } else if (uci.charAt(2) == 'c') {
                move(next, square(rank * 8 + 0), square(rank * 8 + 3));
            }
        }
        if (Character.toLowerCase(moved) == 'p' && (to.charAt(1) == '8' || to.charAt(1) == '1')) {
            char promotion = uci.length() > 4 ? uci.charAt(4) : 'q';
            moved = turn == 'w' ? Character.toUpperCase(promotion) : Character.toLowerCase(promotion);
        }
        next.put(to, moved);
        return next;
    }

    private static void move(Map<String, Character> board, String from, String to) {
        Character piece = board.remove(from);
        if (piece != null) {
            board.put(to, piece);
        }
    }

    private static boolean sameBoard(Map<String, Character> left, Map<String, Character> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<String, Character> entry : left.entrySet()) {
            if (!entry.getValue().equals(right.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Character> board(String fen) {
        Map<String, Character> squares = new LinkedHashMap<>();
        if (fen == null) {
            return squares;
        }
        String[] parts = fen.trim().split("\\s+");
        if (parts.length == 0) {
            return squares;
        }
        String[] ranks = parts[0].split("/");
        if (ranks.length != 8) {
            return squares;
        }
        for (int row = 0; row < 8; row++) {
            int rank = 7 - row;
            int file = 0;
            String text = ranks[row];
            for (int index = 0; index < text.length(); index++) {
                char symbol = text.charAt(index);
                if (symbol >= '1' && symbol <= '8') {
                    file += symbol - '0';
                    continue;
                }
                if (file >= 0 && file < 8) {
                    squares.put((char) ('a' + file) + Integer.toString(rank + 1), symbol);
                }
                file++;
            }
        }
        return squares;
    }

    private static String key(Map<String, Character> board, char turn) {
        StringBuilder builder = new StringBuilder(80);
        for (int rank = 7; rank >= 0; rank--) {
            int empty = 0;
            for (int file = 0; file < 8; file++) {
                Character piece = board.get((char) ('a' + file) + Integer.toString(rank + 1));
                if (piece == null) {
                    empty++;
                } else {
                    if (empty > 0) {
                        builder.append(empty);
                        empty = 0;
                    }
                    builder.append(piece);
                }
            }
            if (empty > 0) {
                builder.append(empty);
            }
            if (rank > 0) {
                builder.append('/');
            }
        }
        return builder.append(' ').append(turn).toString();
    }

    private static String square(int index) {
        return (char) ('a' + index % 8) + Integer.toString(index / 8 + 1);
    }

    private static char turn(String fen) {
        if (fen == null) {
            return 'w';
        }
        String[] parts = fen.trim().split("\\s+");
        return parts.length > 1 && parts[1].startsWith("b") ? 'b' : 'w';
    }

    private static boolean sameColor(char piece, char turn) {
        return piece != 0 && Character.isUpperCase(piece) == (turn == 'w');
    }

    private static boolean sameMove(String left, String right) {
        if (left == null || right == null || left.length() < 4 || right.length() < 4) {
            return false;
        }
        return left.regionMatches(0, right, 0, 4);
    }

    private static boolean hasPolicy(ChessyEngine.Analysis analysis) {
        if (analysis == null || analysis.lines == null) {
            return false;
        }
        for (ChessyCandidate line : analysis.lines) {
            if (line != null && line.probability > 0d) {
                return true;
            }
        }
        return false;
    }

    private static double bestProbability(ChessyEngine.Analysis analysis) {
        double best = 0d;
        if (analysis == null || analysis.lines == null) {
            return best;
        }
        for (ChessyCandidate line : analysis.lines) {
            if (line != null && line.probability > best) {
                best = line.probability;
            }
        }
        return best;
    }

    private static double probability(ChessyEngine.Analysis analysis, String move) {
        if (analysis == null || analysis.lines == null) {
            return 0d;
        }
        for (ChessyCandidate line : analysis.lines) {
            if (line != null && sameMove(line.move, move)) {
                return line.probability;
            }
        }
        return 0d;
    }

    private static int winPercent(int cp, int mate) {
        if (mate > 0) {
            return 100;
        }
        if (mate < 0) {
            return 0;
        }
        return (int) Math.round(100d / (1d + Math.exp(-0.00368208d * cp)));
    }

    private static int pieceValue(char piece) {
        switch (Character.toLowerCase(piece)) {
            case 'p':
                return 100;
            case 'n':
                return 320;
            case 'b':
                return 330;
            case 'r':
                return 500;
            case 'q':
                return 900;
            case 'k':
                return 20000;
            default:
                return 0;
        }
    }

    private static final class PlayedMove {
        private final String uci;
        private final String from;
        private final String to;
        private final char movedPiece;
        private final char capturedPiece;
        private final char mover;

        private PlayedMove(String uci, String from, String to, char movedPiece,
                           char capturedPiece, char mover) {
            this.uci = uci;
            this.from = from;
            this.to = to;
            this.movedPiece = movedPiece;
            this.capturedPiece = capturedPiece;
            this.mover = mover;
        }
    }
}
