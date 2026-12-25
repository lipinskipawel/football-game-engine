package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;

/**
 * Converts a {@link FootballBitBoard} into a network {@link Position}.
 *
 * <p>Mapping: {@code FootballBitBoard} uses a 9×13 grid (node {@code y * 9 + x}) where {@code y = 0} is the top goal and
 * {@code y = 12} the bottom goal. {@link PitchGeometry} uses {@code y = -1..11}. So {@code x} is kept,
 * {@code y_net = y_board - 1}, and the direction indices are N=0, NE=1, ..., NW=7 in both.
 *
 * <p>Players: {@code Evaluate} scores a top goal as a win for the first player ({@link FootballBitBoard#isFirstToMove()}),
 * so the first player attacks the top goal (goal nodes 99..101, ONE's own goal). The first player is TWO; the second
 * player is ONE.
 *
 * <p>{@code FootballBitBoard} does not track turns itself: the active player is only meaningful right after a complete
 * turn, i.e. after {@link FootballBitBoard#executePlayerMove} / {@link FootballBitBoard#executePlayerMoveInt}.
 */
public final class FootballBitBoardAdapter {

    private static final int GRID_WIDTH = 9;

    private FootballBitBoardAdapter() {
    }

    /** {@code FootballBitBoard} node index ({@code y * 9 + x}) of a {@link PitchGeometry} node. */
    public static int toBoardNode(int node) {
        return (PitchGeometry.y(node) + 1) * GRID_WIDTH + PitchGeometry.x(node);
    }

    /** {@link PitchGeometry} node of a {@code FootballBitBoard} node index, or -1 if there is no such node. */
    public static int fromBoardNode(int boardNode) {
        return PitchGeometry.nodeAt(boardNode % GRID_WIDTH, boardNode / GRID_WIDTH - 1);
    }

    /** Direction on the {@code FootballBitBoard} board from {@link PitchGeometry} node a to its neighbour b. */
    public static FootballBitBoard.Direction direction(int a, int b) {
        int dx = PitchGeometry.x(b) - PitchGeometry.x(a);
        int dy = PitchGeometry.y(b) - PitchGeometry.y(a);
        for (FootballBitBoard.Direction d : FootballBitBoard.Direction.values()) {
            if (d.dx == dx && d.dy == dy) return d;
        }
        throw new IllegalArgumentException(a + " and " + b + " are not neighbours");
    }

    public static Position.Side toSide(boolean firstToMove) {
        return firstToMove ? Position.Side.TWO : Position.Side.ONE;
    }

    public static Position toPosition(FootballBitBoard board) {
        int ball = fromBoardNode(board.getBallPosition());
        if (ball < 0) throw new IllegalArgumentException("Ball outside the pitch: " + board.getBallPosition());
        Position position = new Position(ball, toSide(board.isFirstToMove()));
        for (int line = 0; line < PitchGeometry.LINES; line++) {
            int a = PitchGeometry.lineA(line);
            int b = PitchGeometry.lineB(line);
            if (PitchGeometry.isGoal(a)) { // goal nodes are sinks in FootballBitBoard: read the line from the field end
                int t = a;
                a = b;
                b = t;
            }
            if (!board.isDirectionOpen(toBoardNode(a), direction(a, b))) position.drawLine(line);
        }
        return position;
    }
}
