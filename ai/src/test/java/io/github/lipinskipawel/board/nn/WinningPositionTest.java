package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;
import org.assertj.core.api.WithAssertions;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

import java.util.Random;

/**
 * Checks that the network rates a won position close to 1.
 *
 * <p>The position is deliberately a late, lopsided game. The current net ({@code 256_32_32_net4}) is confident only in
 * positions like that. On short forced wins (a win in two of the side to move's turns) it is about ±0.3 and often has
 * the wrong sign. A better net should also rate those positions correctly.
 */
final class WinningPositionTest implements WithAssertions {

    /**
     * A late game (109 lines drawn), side ONE (FootballBitBoard's second player) moves first. Move digits: 0 = N, 1 = NE, ..., 7 = NW; ',' ends a turn.
     * Taken from network self-play; the first player (attacking the top goal) is to move afterwards.
     */
    private static final String GAME = "5,2,7,5,207,5,71,1,7,5332,3607,02,5661,0053344,10,02,57644,12563605253,13,"
        + "07474,121,4455,2,7,47613242,0,01,1,6,52727,47202,2,3,17,03652,360074,74,";

    @Test
    void network_values_a_winning_position_close_to_one() {
        ValueNetwork net = NetTestSupport.net();
        FootballBitBoard board = NetPlay.play(GAME);

        // A position the network is meant for: turn complete, game on, no goal available this turn.
        assertThat(board.isGameOver()).isFalse();
        assertThat(board.isFirstToMove()).isTrue();
        assertThat(NetPlay.scoringTurn(board)).isNull();

        float value = net.evaluate(board);
        assertThat(value).isCloseTo(1.0f, Offset.offset(0.1f));

        // It really is winning: the first player, playing on with the network, beats a network opponent and ten random
        // ones (the random opponent always takes a goal when it has one).
        assertThat(NetPlay.turns(board)).as("all first player turns enumerable, so the network picks the move").isNotNull();
        assertThat(playOut(board, net, null)).isTrue();
        for (int seed = 0; seed < 10; seed++) {
            assertThat(playOut(board, net, new Random(100 + seed))).as("random opponent %d", seed).isTrue();
        }
    }

    /**
     * The first player plays the 1-ply network player; the second plays the same, or randomly if given a Random.
     * Returns whether the first player won, or null if the game did not end.
     */
    private static Boolean playOut(FootballBitBoard board, ValueNetwork net, Random secondRandom) {
        Random fallback = new Random(0);
        for (int turn = 0; turn < 200; turn++) {
            Boolean winner = NetPlay.winner(board);
            if (winner != null) return winner;
            var move = board.isFirstToMove() || secondRandom == null
                ? NetPlay.netTurn(board, net, fallback)
                : randomOrGoal(board, secondRandom);
            board = NetPlay.play(board, move);
        }
        return null;
    }

    private static java.util.List<FootballBitBoard.Direction> randomOrGoal(FootballBitBoard board, Random rnd) {
        var goal = NetPlay.scoringTurn(board);
        return goal != null ? goal : NetPlay.randomTurn(board, rnd);
    }
}
