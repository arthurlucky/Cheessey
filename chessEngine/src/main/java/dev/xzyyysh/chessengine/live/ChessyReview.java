package dev.xzyyysh.chessengine.live;

import dev.xzyyysh.chessengine.ChessySettings;

/**
 * One move-review classification rendered on the destination square/piece.
 *
 * <p>The classes mirror the ChessHv3 / Chess.com move-review vocabulary so an "All" filter can
 * show everything, or the user can narrow the board icons to mistakes, good moves or book moves.
 * The icon is deliberately independent of arrow suggestions: arrows predict the next move, while
 * this badge reviews the move that was just played.</p>
 */
public final class ChessyReview {

    public static final int BRILLIANT = 0;
    public static final int GREAT = 1;
    public static final int BEST = 2;
    public static final int EXCELLENT = 3;
    public static final int GOOD = 4;
    public static final int BOOK = 5;
    public static final int INACCURACY = 6;
    public static final int MISTAKE = 7;
    public static final int MISS = 8;
    public static final int BLUNDER = 9;
    public static final int FORCED = 10;
    public static final int COUNT = 11;

    public final String move;
    public final String from;
    public final String to;
    public final int classification;
    /** Win-probability drop for search engines, or policy drop percent for Maia. */
    public final int lossPercent;
    public final int beforeWin;
    public final int afterWin;
    public final char mover;

    public ChessyReview(String move, String from, String to, int classification,
                        int lossPercent, int beforeWin, int afterWin, char mover) {
        this.move = move;
        this.from = from;
        this.to = to;
        this.classification = classification < 0 || classification >= COUNT
                ? GOOD : classification;
        this.lossPercent = Math.max(0, lossPercent);
        this.beforeWin = beforeWin;
        this.afterWin = afterWin;
        this.mover = mover == 'b' ? 'b' : 'w';
    }

    public static String icon(int classification) {
        switch (classification) {
            case BRILLIANT:
                return "!!";
            case GREAT:
                return "!";
            case BEST:
                return "\u2605";
            case EXCELLENT:
                return "\u2713";
            case GOOD:
                return "\u2714";
            case BOOK:
                return "B";
            case INACCURACY:
                return "?!";
            case MISTAKE:
                return "?";
            case MISS:
                return "X";
            case BLUNDER:
                return "??";
            case FORCED:
            default:
                return "\u2192";
        }
    }

    public static String label(int classification) {
        switch (classification) {
            case BRILLIANT:
                return "Brilliant";
            case GREAT:
                return "Great";
            case BEST:
                return "Best";
            case EXCELLENT:
                return "Excellent";
            case GOOD:
                return "Good";
            case BOOK:
                return "Book";
            case INACCURACY:
                return "Inaccuracy";
            case MISTAKE:
                return "Mistake";
            case MISS:
                return "Miss";
            case BLUNDER:
                return "Blunder";
            case FORCED:
            default:
                return "Forced";
        }
    }

    public static int color(int classification) {
        switch (classification) {
            case BRILLIANT:
                return 0xFF1BACA6;
            case GREAT:
                return 0xFF749BBF;
            case EXCELLENT:
                return 0xFF81B64C;
            case GOOD:
                return 0xFF95B776;
            case BOOK:
                return 0xFFD5A47D;
            case INACCURACY:
                return 0xFFF7C631;
            case MISTAKE:
                return 0xFFFFA459;
            case MISS:
                return 0xFFFF7769;
            case BLUNDER:
                return 0xFFFA412D;
            case FORCED:
                return 0xFF96AF8B;
            case BEST:
            default:
                return 0xFF81B64C;
        }
    }

    public static boolean visible(int filter, int classification) {
        switch (filter) {
            case ChessySettings.REVIEW_ALL:
                return true;
            case ChessySettings.REVIEW_MISTAKES:
                return classification == INACCURACY || classification == MISTAKE
                        || classification == MISS || classification == BLUNDER;
            case ChessySettings.REVIEW_GOOD:
                return classification == BRILLIANT || classification == GREAT
                        || classification == BEST || classification == EXCELLENT
                        || classification == GOOD;
            case ChessySettings.REVIEW_BOOK:
                return classification == BOOK;
            case ChessySettings.REVIEW_OFF:
            default:
                return false;
        }
    }

    public boolean visible(int filter) {
        return visible(filter, classification);
    }

    public String describe() {
        return label(classification) + " " + move + " loss=" + lossPercent
                + "% win=" + beforeWin + "->" + afterWin;
    }
}
