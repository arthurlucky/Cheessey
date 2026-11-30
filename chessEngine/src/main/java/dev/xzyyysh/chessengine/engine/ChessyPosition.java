package dev.xzyyysh.chessengine.engine;

public final class ChessyPosition {

    private static final int COLOR_WHITE = 1;
    private static final int COLOR_BLACK = 2;

    private ChessyPosition() {
    }

    public static byte[] fromFen(String fen) {
        String[] parts = fen.trim().split("\\s+");
        String board = parts.length > 0 ? parts[0] : "";
        String active = parts.length > 1 ? parts[1] : "w";
        String castling = parts.length > 2 ? parts[2] : "-";
        String enPassant = parts.length > 3 ? parts[3] : "-";
        int halfmove = parts.length > 4 ? number(parts[4]) : 0;
        int fullmove = parts.length > 5 ? number(parts[5]) : 1;

        ChessyProto.Writer position = new ChessyProto.Writer();
        int rank = 7;
        int file = 0;
        for (int index = 0; index < board.length(); index++) {
            char symbol = board.charAt(index);
            if (symbol == '/') {
                rank--;
                file = 0;
                continue;
            }
            if (symbol >= '1' && symbol <= '8') {
                file += symbol - '0';
                continue;
            }
            int type = pieceType(symbol);
            if (type == 0 || file > 7 || rank < 0) {
                continue;
            }
            int color = Character.isUpperCase(symbol) ? COLOR_WHITE : COLOR_BLACK;
            byte[] piece = new ChessyProto.Writer().int32(1, color).int32(2, type).toByteArray();
            byte[] placement = new ChessyProto.Writer()
                    .message(1, piece)
                    .int32(2, square(file, rank))
                    .toByteArray();
            position.message(1, placement);
            file++;
        }

        position.int32(2, "b".equals(active) ? COLOR_BLACK : COLOR_WHITE);

        for (int index = 0; index < castling.length(); index++) {
            char right = castling.charAt(index);
            int color = Character.isUpperCase(right) ? COLOR_WHITE : COLOR_BLACK;
            char lower = Character.toLowerCase(right);
            if (lower != 'k' && lower != 'q') {
                continue;
            }
            byte[] value = new ChessyProto.Writer()
                    .int32(1, color)
                    .int32(2, lower == 'k' ? 8 : 1)
                    .toByteArray();
            position.message(3, value);
        }

        if (!"-".equals(enPassant) && enPassant.length() == 2) {
            int ef = enPassant.charAt(0) - 'a';
            int er = enPassant.charAt(1) - '1';
            if (ef >= 0 && ef < 8 && er >= 0 && er < 8) {
                position.int32(4, 1 + ef + er * 8);
            }
        }

        position.int32(5, halfmove).int32(6, fullmove);
        return position.toByteArray();
    }

    private static int pieceType(char symbol) {
        switch (Character.toLowerCase(symbol)) {
            case 'p':
                return 1;
            case 'n':
                return 2;
            case 'b':
                return 3;
            case 'r':
                return 4;
            case 'q':
                return 5;
            case 'k':
                return 6;
            default:
                return 0;
        }
    }

    private static int square(int file, int rank) {
        return 1 + file + rank * 8;
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }
}
