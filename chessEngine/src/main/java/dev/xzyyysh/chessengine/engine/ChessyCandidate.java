package dev.xzyyysh.chessengine.engine;

public final class ChessyCandidate {

    public final int rank;
    public final String move;
    public final String pv;
    public final int cp;
    public final int mate;
    public final int depth;

    public ChessyCandidate(int rank, String move, String pv, int cp, int mate, int depth) {
        this.rank = rank;
        this.move = move;
        this.pv = pv;
        this.cp = cp;
        this.mate = mate;
        this.depth = depth;
    }

    public String describe() {
        return rank + ":" + move + " cp=" + cp + " mate=" + mate + " d=" + depth;
    }
}
