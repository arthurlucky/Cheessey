package dev.xzyyysh.chessengine.live;

/**
 * One suggestion arrow with the information rendered on the board.
 *
 * <p>The percentage is a winning-chance estimate for normal engine evaluations, or the Maia
 * policy probability when the humanlike engine is selected. The quality is a small game-review
 * badge: best, good, inaccuracy, mistake or blunder.</p>
 */
public final class ChessyArrow {

    public static final int BEST = 0;
    public static final int GOOD = 1;
    public static final int INACCURACY = 2;
    public static final int MISTAKE = 3;
    public static final int BLUNDER = 4;

    public final String move;
    public final int percent;
    public final int quality;

    public ChessyArrow(String move, int percent, int quality) {
        this.move = move;
        this.percent = percent < 0 ? 0 : (percent > 100 ? 100 : percent);
        this.quality = quality < BEST || quality > BLUNDER ? GOOD : quality;
    }

    public static String icon(int quality) {
        switch (quality) {
            case BEST:
                return "\u2605"; // star
            case GOOD:
                return "\u2713"; // check
            case INACCURACY:
                return "?!";
            case MISTAKE:
                return "?";
            case BLUNDER:
            default:
                return "??";
        }
    }
}
