package dev.xzyyysh.chessengine.engine;

public final class ChessyCandidate {

    public final int rank;
    public final String move;
    public final String pv;
    public final int cp;
    public final int mate;
    public final int depth;
    /** Maia policy probability (0..1); 0 for search engines. */
    public final double probability;

    public ChessyCandidate(int rank, String move, String pv, int cp, int mate, int depth) {
        this(rank, move, pv, cp, mate, depth, 0d);
    }

    public ChessyCandidate(int rank, String move, String pv, int cp, int mate, int depth,
                           double probability) {
        this.rank = rank;
        this.move = move;
        this.pv = pv;
        this.cp = cp;
        this.mate = mate;
        this.depth = depth;
        this.probability = probability < 0d ? 0d : probability;
    }

    public String describe() {
        return rank + ":" + move + " cp=" + cp + " mate=" + mate + " d=" + depth
                + (probability > 0d ? " p=" + probability : "");
    }
}
