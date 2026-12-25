package io.github.lipinskipawel.board.nn;

import java.util.Arrays;

/**
 * Minimal board state in {@link PitchGeometry} numbering: drawn playable lines, ball node and side to move.
 * Walls are implicit (see {@link PitchGeometry}).
 *
 * <p>Player ONE defends goal {@code 99..101} (y = -1) and attacks {@code 102..104} (y = 11); TWO the opposite.
 */
public final class Position {

    public enum Side {
        ONE, TWO;

        public Side opponent() {
            return this == ONE ? TWO : ONE;
        }
    }

    private final boolean[] drawn = new boolean[PitchGeometry.LINES];
    private final int[] drawnAtNode = new int[PitchGeometry.NODES];
    private int lineCount;
    private int ball;
    private Side sideToMove;

    public Position(int ball, Side sideToMove) {
        setBall(ball);
        this.sideToMove = sideToMove;
    }

    /** Starting position: empty pitch, ball in the centre (node 49), ONE to move. */
    public static Position initial() {
        return new Position(PitchGeometry.nodeAt(4, 5), Side.ONE);
    }

    public void drawLine(int a, int b) {
        int line = PitchGeometry.lineIndex(a, b);
        if (line < 0) throw new IllegalArgumentException(a + "-" + b + " is not a playable line");
        drawLine(line);
    }

    public void drawLine(int line) {
        if (drawn[line]) throw new IllegalArgumentException("Line " + line + " is already drawn");
        drawn[line] = true;
        drawnAtNode[PitchGeometry.lineA(line)]++;
        drawnAtNode[PitchGeometry.lineB(line)]++;
        lineCount++;
    }

    public boolean isDrawn(int line) {
        return drawn[line];
    }

    /** Whether the line a–b is drawn; walls count as drawn. */
    public boolean isDrawn(int a, int b) {
        if (PitchGeometry.isWall(a, b)) return true;
        int line = PitchGeometry.lineIndex(a, b);
        return line >= 0 && drawn[line];
    }

    /** Number of drawn playable lines (walls excluded). */
    public int lineCount() {
        return lineCount;
    }

    /** Whether the node has at least one drawn line, walls included. */
    public boolean isTouched(int node) {
        return PitchGeometry.walls(node) > 0 || drawnAtNode[node] > 0;
    }

    /**
     * Free-line count as the network was trained with it: undrawn adjacent lines, with the quirk that the goal
     * centres 100 and 103 start with an extra -2.
     */
    public int freeCount(int node) {
        int free = PitchGeometry.degree(node) - PitchGeometry.walls(node) - drawnAtNode[node];
        if (node == 100 || node == 103) free -= 2;
        return free;
    }

    public int ball() {
        return ball;
    }

    public void setBall(int ball) {
        if (ball < 0 || ball >= PitchGeometry.NODES) throw new IllegalArgumentException("Ball out of range: " + ball);
        this.ball = ball;
    }

    public Side sideToMove() {
        return sideToMove;
    }

    public void setSideToMove(Side sideToMove) {
        this.sideToMove = sideToMove;
    }

    @Override
    public String toString() {
        int[] lines = new int[lineCount];
        for (int i = 0, k = 0; i < drawn.length; i++) if (drawn[i]) lines[k++] = i;
        return "Position{ball=" + ball + ", sideToMove=" + sideToMove + ", lines=" + Arrays.toString(lines) + '}';
    }
}
