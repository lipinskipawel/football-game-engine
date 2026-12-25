package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;
import io.github.lipinskipawel.board.FootballBitBoard.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Small game-playing helpers for the network tests, on {@link FootballBitBoard}.
 *
 * <p>Players are identified by {@link FootballBitBoard#isFirstToMove()}: the first player (side TWO) scores in the top goal,
 * the second player (side ONE) in the bottom goal. Helpers never change the board they are given; {@link #step} returns
 * a new board and hands the turn over when the step ended it (but not after a goal: the scorer stays active).
 */
final class NetPlay {

    private static final int MAX_MOVES = 3_000;
    private static final int GOAL_SEARCH_BUDGET = 100_000;

    private NetPlay() {
    }

    /** A fresh board with side ONE (= FootballBitBoard's second player) to move, as in the reference games. */
    static FootballBitBoard newGame() {
        var board = new FootballBitBoard();
        board.initBoard();
        board.switchPlayer();
        return board;
    }

    /** The first player scores in the top goal, the second in the bottom goal. */
    static boolean scored(FootballBitBoard b, boolean first) {
        return first ? b.isTopGoal() : b.isBottomGoal();
    }

    /**
     * Winner of a finished game ({@code true} = first player), by the rules the network was trained with:
     * whoever scored, otherwise the player who moved the ball into a dead end loses. {@link #step} has already handed
     * the turn to the other player at that point, so the active player is the winner. {@code null} while the game is on.
     */
    static Boolean winner(FootballBitBoard b) {
        if (b.isTopGoal()) return true;
        if (b.isBottomGoal()) return false;
        if (b.isGameOver()) return b.isFirstToMove();
        return null;
    }

    static boolean isOpen(FootballBitBoard b, Direction d) {
        return b.isDirectionOpen(b.getBallPosition(), d);
    }

    private static int openDirections(FootballBitBoard b) {
        int open = 0;
        for (Direction d : Direction.values()) {
            if (isOpen(b, d)) open++;
        }
        return open;
    }

    /** Plays one line; the turn ends on a new node (7 open lines left) or a dead end / goal (0 open lines). */
    static FootballBitBoard step(FootballBitBoard b, Direction d) {
        FootballBitBoard n = b.copy();
        n.executeMove(d);
        int open = openDirections(n);
        boolean goal = n.isTopGoal() || n.isBottomGoal();
        if (!goal && (open == 7 || open == 0)) n.switchPlayer();
        return n;
    }

    /** Plays a sequence of lines (a turn, or several). */
    static FootballBitBoard play(FootballBitBoard b, List<Direction> steps) {
        for (Direction d : steps) b = step(b, d);
        return b;
    }

    /** Applies move digits ('0' = N ... '7' = NW) to a new game; commas (turn separators) are ignored. */
    static FootballBitBoard play(String notation) {
        FootballBitBoard board = newGame();
        for (char c : notation.toCharArray()) {
            if (c != ',') board = step(board, Direction.values()[c - '0']);
        }
        return board;
    }

    /** A turn of the active player that scores, or null if there is none (or the search budget ran out). */
    static List<Direction> scoringTurn(FootballBitBoard b) {
        int[] budget = {GOAL_SEARCH_BUDGET};
        try {
            return scoringTurn(b, b.isFirstToMove(), new ArrayList<>(), budget);
        } catch (BudgetExceeded e) {
            return null;
        }
    }

    /** Like {@link #scoringTurn} but answers "yes" when the search budget runs out, which is the safe side for filtering. */
    static boolean mayScore(FootballBitBoard b) {
        int[] budget = {GOAL_SEARCH_BUDGET};
        try {
            return scoringTurn(b, b.isFirstToMove(), new ArrayList<>(), budget) != null;
        } catch (BudgetExceeded e) {
            return true;
        }
    }

    private static List<Direction> scoringTurn(FootballBitBoard b, boolean p, List<Direction> path, int[] budget) {
        for (Direction d : Direction.values()) {
            if (!isOpen(b, d)) continue;
            if (--budget[0] < 0) throw new BudgetExceeded();
            FootballBitBoard n = step(b, d);
            path.add(d);
            if (scored(n, p)) return new ArrayList<>(path);
            if (!turnOver(n, p)) {
                List<Direction> r = scoringTurn(n, p, path, budget);
                if (r != null) return r;
            }
            path.remove(path.size() - 1);
        }
        return null;
    }

    /** All complete turns of the active player, or null if there are more than a few thousand. */
    static List<List<Direction>> turns(FootballBitBoard b) {
        List<List<Direction>> out = new ArrayList<>();
        try {
            turns(b, b.isFirstToMove(), new ArrayList<>(), out);
            return out;
        } catch (BudgetExceeded e) {
            return null;
        }
    }

    private static void turns(FootballBitBoard b, boolean p, List<Direction> path, List<List<Direction>> out) {
        for (Direction d : Direction.values()) {
            if (!isOpen(b, d)) continue;
            FootballBitBoard n = step(b, d);
            path.add(d);
            if (turnOver(n, p)) {
                out.add(new ArrayList<>(path));
                if (out.size() > MAX_MOVES) throw new BudgetExceeded();
            } else {
                turns(n, p, path, out);
            }
            path.remove(path.size() - 1);
        }
    }

    private static boolean turnOver(FootballBitBoard n, boolean p) {
        return n.isGameOver() || n.isFirstToMove() != p;
    }

    /** Random turn, one step at a time, avoiding steps that end the game when possible. */
    static List<Direction> randomTurn(FootballBitBoard b, Random rnd) {
        boolean p = b.isFirstToMove();
        List<Direction> turn = new ArrayList<>();
        while (!turnOver(b, p)) {
            List<Direction> safe = new ArrayList<>();
            List<Direction> all = new ArrayList<>();
            for (Direction d : Direction.values()) {
                if (!isOpen(b, d)) continue;
                all.add(d);
                if (!step(b, d).isGameOver()) safe.add(d);
            }
            List<Direction> pool = safe.isEmpty() ? all : safe;
            Direction d = pool.get(rnd.nextInt(pool.size()));
            b = step(b, d);
            turn.add(d);
        }
        return turn;
    }

    /**
     * One-ply network player: scores if it can, otherwise plays the turn that leaves the opponent the lowest
     * {@link ValueNetwork#evaluate} value, skipping turns that leave the opponent an immediate goal (positions
     * the network was not trained on). Falls back to a random turn when there are too many turns to enumerate.
     */
    static List<Direction> netTurn(FootballBitBoard b, ValueNetwork net, Random rnd) {
        return netTurn(b, net::evaluate, rnd);
    }

    /** {@link #netTurn} with any "value for the active player" function. */
    static List<Direction> netTurn(FootballBitBoard b, java.util.function.ToDoubleFunction<FootballBitBoard> valueForActive, Random rnd) {
        List<Direction> goal = scoringTurn(b);
        if (goal != null) return goal;
        List<List<Direction>> turns = turns(b);
        if (turns == null) return randomTurn(b, rnd);
        List<Direction> best = null;
        float bestScore = Float.NEGATIVE_INFINITY;
        List<Direction> fallback = null; // a turn that keeps the game going, if one exists
        for (List<Direction> t : turns) {
            FootballBitBoard n = play(b, t);
            if (n.isGameOver()) {
                if (fallback == null) fallback = t;
                continue;
            }
            if (fallback == null || play(b, fallback).isGameOver()) fallback = t;
            if (mayScore(n)) continue;
            float score = (float) -valueForActive.applyAsDouble(n);
            if (score > bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best != null ? best : fallback;
    }

    private static final class BudgetExceeded extends RuntimeException {
        BudgetExceeded() {
            super(null, null, false, false);
        }
    }
}
