package dev.xzyyysh.chessengine.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Self-contained legal move generator that returns UCI strings.
 *
 * <p>Maia only needs the legal move set to mask its policy logits. Keeping the generator here
 * means the neural engine no longer needs Stockfish (or any external process) to run.</p>
 */
public final class ChessyMoves {

    private static final int[][] KNIGHT = {
            {1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}
    };
    private static final int[][] KING = {
            {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}
    };
    private static final int[][] BISHOP = {
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] ROOK = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };

    private ChessyMoves() {
    }

    public static List<String> legalMoves(String fen) {
        Position position = Position.parse(fen);
        if (position == null) {
            return new ArrayList<>();
        }
        return position.legalMoves();
    }

    private static final class Move {
        final int from;
        final int to;
        final char promo;
        final boolean enPassant;
        final boolean castle;

        Move(int from, int to, char promo, boolean enPassant, boolean castle) {
            this.from = from;
            this.to = to;
            this.promo = promo;
            this.enPassant = enPassant;
            this.castle = castle;
        }
    }

    private static final class Position {
        final char[] board = new char[64];
        boolean white;
        boolean castleWK;
        boolean castleWQ;
        boolean castleBK;
        boolean castleBQ;
        int ep = -1;

        static Position parse(String fen) {
            if (fen == null) {
                return null;
            }
            String[] parts = fen.trim().split("\\s+");
            if (parts.length < 2) {
                return null;
            }
            String[] ranks = parts[0].split("/");
            if (ranks.length != 8) {
                return null;
            }
            Position position = new Position();
            for (int row = 0; row < 8; row++) {
                int rank = 7 - row;
                int file = 0;
                String text = ranks[row];
                for (int i = 0; i < text.length(); i++) {
                    char c = text.charAt(i);
                    if (c >= '1' && c <= '8') {
                        file += c - '0';
                        continue;
                    }
                    if (file > 7) {
                        return null;
                    }
                    position.board[rank * 8 + file] = c;
                    file++;
                }
            }
            position.white = !parts[1].startsWith("b");
            String rights = parts.length > 2 ? parts[2] : "-";
            position.castleWK = rights.indexOf('K') >= 0;
            position.castleWQ = rights.indexOf('Q') >= 0;
            position.castleBK = rights.indexOf('k') >= 0;
            position.castleBQ = rights.indexOf('q') >= 0;
            if (parts.length > 3 && parts[3].length() >= 2 && !parts[3].startsWith("-")) {
                int file = parts[3].charAt(0) - 'a';
                int rank = parts[3].charAt(1) - '1';
                if (file >= 0 && file < 8 && rank >= 0 && rank < 8) {
                    position.ep = rank * 8 + file;
                }
            }
            return position;
        }

        List<String> legalMoves() {
            if (findKing(board, 'K') < 0 || findKing(board, 'k') < 0) {
                return new ArrayList<>();
            }
            List<Move> moves = new ArrayList<>(64);
            boolean mineWhite = white;
            for (int square = 0; square < 64; square++) {
                char piece = board[square];
                if (piece == 0) {
                    continue;
                }
                boolean isWhite = Character.isUpperCase(piece);
                if (isWhite != mineWhite) {
                    continue;
                }
                switch (Character.toLowerCase(piece)) {
                    case 'p':
                        pawn(square, isWhite, moves);
                        break;
                    case 'n':
                        steps(square, isWhite, KNIGHT, moves);
                        break;
                    case 'b':
                        slides(square, isWhite, BISHOP, moves);
                        break;
                    case 'r':
                        slides(square, isWhite, ROOK, moves);
                        break;
                    case 'q':
                        slides(square, isWhite, BISHOP, moves);
                        slides(square, isWhite, ROOK, moves);
                        break;
                    case 'k':
                        steps(square, isWhite, KING, moves);
                        castles(square, isWhite, moves);
                        break;
                    default:
                        break;
                }
            }
            List<String> legal = new ArrayList<>(moves.size());
            for (Move move : moves) {
                char[] next = apply(move, mineWhite);
                int king = findKing(next, mineWhite ? 'K' : 'k');
                if (king < 0) {
                    continue;
                }
                if (!attacked(next, king, !mineWhite)) {
                    legal.add(uci(move));
                }
            }
            return legal;
        }

        private void pawn(int from, boolean isWhite, List<Move> out) {
            int file = from % 8;
            int rank = from / 8;
            int direction = isWhite ? 1 : -1;
            int startRank = isWhite ? 1 : 6;
            int promoRank = isWhite ? 7 : 0;
            int oneRank = rank + direction;
            if (oneRank >= 0 && oneRank < 8) {
                int one = oneRank * 8 + file;
                if (board[one] == 0) {
                    if (oneRank == promoRank) {
                        promotions(from, one, out);
                    } else {
                        out.add(new Move(from, one, (char) 0, false, false));
                        if (rank == startRank) {
                            int two = (rank + 2 * direction) * 8 + file;
                            if (board[two] == 0) {
                                out.add(new Move(from, two, (char) 0, false, false));
                            }
                        }
                    }
                }
            }
            for (int df = -1; df <= 1; df += 2) {
                int captureFile = file + df;
                if (captureFile < 0 || captureFile > 7) {
                    continue;
                }
                int captureRank = rank + direction;
                if (captureRank < 0 || captureRank > 7) {
                    continue;
                }
                int to = captureRank * 8 + captureFile;
                char target = board[to];
                if (target != 0 && Character.isUpperCase(target) != isWhite) {
                    if (captureRank == promoRank) {
                        promotions(from, to, out);
                    } else {
                        out.add(new Move(from, to, (char) 0, false, false));
                    }
                } else if (to == ep) {
                    int captured = to + (isWhite ? -8 : 8);
                    char victim = captured >= 0 && captured < 64 ? board[captured] : 0;
                    if (victim != 0 && Character.isUpperCase(victim) != isWhite) {
                        out.add(new Move(from, to, (char) 0, true, false));
                    }
                }
            }
        }

        private void promotions(int from, int to, List<Move> out) {
            out.add(new Move(from, to, 'q', false, false));
            out.add(new Move(from, to, 'r', false, false));
            out.add(new Move(from, to, 'b', false, false));
            out.add(new Move(from, to, 'n', false, false));
        }

        private void steps(int from, boolean isWhite, int[][] offsets, List<Move> out) {
            int file = from % 8;
            int rank = from / 8;
            for (int[] offset : offsets) {
                int f = file + offset[0];
                int r = rank + offset[1];
                if (f < 0 || f > 7 || r < 0 || r > 7) {
                    continue;
                }
                int to = r * 8 + f;
                char target = board[to];
                if (target == 0 || Character.isUpperCase(target) != isWhite) {
                    out.add(new Move(from, to, (char) 0, false, false));
                }
            }
        }

        private void slides(int from, boolean isWhite, int[][] directions, List<Move> out) {
            int file = from % 8;
            int rank = from / 8;
            for (int[] direction : directions) {
                int f = file + direction[0];
                int r = rank + direction[1];
                while (f >= 0 && f < 8 && r >= 0 && r < 8) {
                    int to = r * 8 + f;
                    char target = board[to];
                    if (target == 0) {
                        out.add(new Move(from, to, (char) 0, false, false));
                    } else {
                        if (Character.isUpperCase(target) != isWhite) {
                            out.add(new Move(from, to, (char) 0, false, false));
                        }
                        break;
                    }
                    f += direction[0];
                    r += direction[1];
                }
            }
        }

        private void castles(int from, boolean isWhite, List<Move> out) {
            if (isWhite) {
                if (from != 4) {
                    return;
                }
                if (castleWK && board[5] == 0 && board[6] == 0 && board[7] == 'R'
                        && !attacked(board, 4, false) && !attacked(board, 5, false)
                        && !attacked(board, 6, false)) {
                    out.add(new Move(4, 6, (char) 0, false, true));
                }
                if (castleWQ && board[3] == 0 && board[2] == 0 && board[1] == 0
                        && board[0] == 'R' && !attacked(board, 4, false)
                        && !attacked(board, 3, false) && !attacked(board, 2, false)) {
                    out.add(new Move(4, 2, (char) 0, false, true));
                }
            } else {
                if (from != 60) {
                    return;
                }
                if (castleBK && board[61] == 0 && board[62] == 0 && board[63] == 'r'
                        && !attacked(board, 60, true) && !attacked(board, 61, true)
                        && !attacked(board, 62, true)) {
                    out.add(new Move(60, 62, (char) 0, false, true));
                }
                if (castleBQ && board[59] == 0 && board[58] == 0 && board[57] == 0
                        && board[56] == 'r' && !attacked(board, 60, true)
                        && !attacked(board, 59, true) && !attacked(board, 58, true)) {
                    out.add(new Move(60, 58, (char) 0, false, true));
                }
            }
        }

        private char[] apply(Move move, boolean isWhite) {
            char[] next = board.clone();
            char piece = next[move.from];
            next[move.from] = 0;
            if (move.enPassant) {
                int captured = move.to + (isWhite ? -8 : 8);
                next[captured] = 0;
            }
            if (move.castle) {
                int rank = isWhite ? 0 : 7;
                if (move.to % 8 == 6) {
                    next[rank * 8 + 5] = next[rank * 8 + 7];
                    next[rank * 8 + 7] = 0;
                } else {
                    next[rank * 8 + 3] = next[rank * 8 + 0];
                    next[rank * 8 + 0] = 0;
                }
            }
            if (move.promo != 0) {
                next[move.to] = isWhite
                        ? Character.toUpperCase(move.promo)
                        : Character.toLowerCase(move.promo);
            } else {
                next[move.to] = piece;
            }
            return next;
        }

        private static int findKing(char[] squares, char king) {
            for (int i = 0; i < 64; i++) {
                if (squares[i] == king) {
                    return i;
                }
            }
            return -1;
        }

        private static boolean attacked(char[] squares, int square, boolean byWhite) {
            int file = square % 8;
            int rank = square / 8;

            // Pawns attack diagonally forward. A white attacker sits one rank below the target.
            int pawnRank = rank + (byWhite ? -1 : 1);
            if (pawnRank >= 0 && pawnRank < 8) {
                char pawn = byWhite ? 'P' : 'p';
                for (int df = -1; df <= 1; df += 2) {
                    int f = file + df;
                    if (f >= 0 && f < 8 && squares[pawnRank * 8 + f] == pawn) {
                        return true;
                    }
                }
            }

            char knight = byWhite ? 'N' : 'n';
            for (int[] offset : KNIGHT) {
                int f = file + offset[0];
                int r = rank + offset[1];
                if (f >= 0 && f < 8 && r >= 0 && r < 8 && squares[r * 8 + f] == knight) {
                    return true;
                }
            }

            char king = byWhite ? 'K' : 'k';
            for (int[] offset : KING) {
                int f = file + offset[0];
                int r = rank + offset[1];
                if (f >= 0 && f < 8 && r >= 0 && r < 8 && squares[r * 8 + f] == king) {
                    return true;
                }
            }

            char rook = byWhite ? 'R' : 'r';
            char queen = byWhite ? 'Q' : 'q';
            for (int[] direction : ROOK) {
                int f = file + direction[0];
                int r = rank + direction[1];
                while (f >= 0 && f < 8 && r >= 0 && r < 8) {
                    char target = squares[r * 8 + f];
                    if (target != 0) {
                        if (target == rook || target == queen) {
                            return true;
                        }
                        break;
                    }
                    f += direction[0];
                    r += direction[1];
                }
            }

            char bishop = byWhite ? 'B' : 'b';
            for (int[] direction : BISHOP) {
                int f = file + direction[0];
                int r = rank + direction[1];
                while (f >= 0 && f < 8 && r >= 0 && r < 8) {
                    char target = squares[r * 8 + f];
                    if (target != 0) {
                        if (target == bishop || target == queen) {
                            return true;
                        }
                        break;
                    }
                    f += direction[0];
                    r += direction[1];
                }
            }
            return false;
        }

        private static String uci(Move move) {
            String text = square(move.from) + square(move.to);
            return move.promo == 0 ? text : text + move.promo;
        }

        private static String square(int index) {
            return "" + (char) ('a' + index % 8) + (char) ('1' + index / 8);
        }
    }
}
