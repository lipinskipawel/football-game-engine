package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;
import org.assertj.core.api.WithAssertions;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Compares the network with reference values. Each line of {@code nn/golden.tsv} holds a game in move-digit notation,
 * the side to move, the number of drawn lines, the expected value and the expected sorted active inputs.
 *
 * <p>Each position is replayed step by step on a {@link FootballBitBoard}. So this also checks {@link FootballBitBoardAdapter},
 * and that {@code FootballBitBoard} ends turns where the notation does.
 */
final class GoldenTest implements WithAssertions {

    private static final String GOLDEN = "/nn/golden.tsv";

    private static final class Golden {
        private final int lineNo;
        private final String notation;
        private final Position.Side side;
        private final int lineCount;
        private final float value;
        private final int[] active;

        Golden(int lineNo, String notation, Position.Side side, int lineCount, float value, int[] active) {
            this.lineNo = lineNo;
            this.notation = notation;
            this.side = side;
            this.lineCount = lineCount;
            this.value = value;
            this.active = active;
        }

        int lineNo() {
            return lineNo;
        }

        String notation() {
            return notation;
        }

        Position.Side side() {
            return side;
        }

        int lineCount() {
            return lineCount;
        }

        float value() {
            return value;
        }

        int[] active() {
            return active;
        }
    }

    @TestFactory
    List<DynamicTest> network_matches_reference_values() throws IOException {
        List<Golden> golden = readGolden();
        assertThat(golden).hasSizeGreaterThanOrEqualTo(20);
        assertThat(golden).extracting(Golden::side).contains(Position.Side.ONE, Position.Side.TWO);
        assertThat(golden).extracting(g -> ValueNetwork.bucketOf(g.lineCount())).contains(0, 1, 2);

        List<DynamicTest> tests = new ArrayList<>();
        for (Golden g : golden) {
            tests.add(DynamicTest.dynamicTest("line " + g.lineNo() + " (" + g.lineCount() + " lines, " + g.side() + ")",
                () -> check(g)));
        }
        return tests;
    }

    private void check(Golden g) {
        FootballBitBoard board = replayFootballBitBoard(g.notation());
        Position position = FootballBitBoardAdapter.toPosition(board);
        assertThat(position.sideToMove()).isEqualTo(g.side());
        assertThat(position.lineCount()).isEqualTo(g.lineCount());

        FeatureEncoder.Features features = FeatureEncoder.encode(position);
        int[] active = features.active();
        Arrays.sort(active);
        assertThat(active).containsExactly(g.active());
        assertThat(features.lineCount()).isEqualTo(g.lineCount());

        ValueNetwork net = NetTestSupport.net();
        assertThat(net.evaluate(board)).isCloseTo(g.value(), Offset.offset(1e-4f));
        assertThat(net.evaluate(g.active(), g.lineCount())).isCloseTo(g.value(), Offset.offset(1e-4f));
    }

    /**
     * Replays the notation on a {@link FootballBitBoard}: steps with {@link FootballBitBoard#executeMove(Integer)}, then
     * {@link FootballBitBoard#switchPlayer()} at each ',' (what {@link FootballBitBoard#executePlayerMoveInt} does). FootballBitBoard's own
     * turn rule (7 or 0 open directions at the ball) must agree with the turn boundaries in the notation.
     */
    private FootballBitBoard replayFootballBitBoard(String notation) {
        FootballBitBoard board = new FootballBitBoard();
        board.initBoard();
        board.switchPlayer(); // the reference games start with ONE, which is FootballBitBoard's second player
        if (notation.equals("-")) return board;
        for (int i = 0; i < notation.length(); i++) {
            char c = notation.charAt(i);
            if (c == ',') {
                board.switchPlayer();
                continue;
            }
            board.executeMove(c - '0');
            int open = openDirections(board);
            boolean turnEnded = i + 1 < notation.length() && notation.charAt(i + 1) == ',';
            assertThat(open == 7 || open == 0)
                .as("FootballBitBoard turn end after step %d of %s", i, notation)
                .isEqualTo(turnEnded);
        }
        return board;
    }

    private static int openDirections(FootballBitBoard board) {
        int open = 0;
        for (FootballBitBoard.Direction d : FootballBitBoard.Direction.values()) {
            if (board.isDirectionOpen(board.getBallPosition(), d)) open++;
        }
        return open;
    }

    private static List<Golden> readGolden() throws IOException {
        List<Golden> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            Objects.requireNonNull(GoldenTest.class.getResourceAsStream(GOLDEN), GOLDEN), StandardCharsets.UTF_8))) {
            String line;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.isBlank()) continue;
                String[] f = line.split("\t", -1);
                int[] active = Arrays.stream(f[4].split(",")).mapToInt(Integer::parseInt).toArray();
                result.add(new Golden(lineNo, f[0], f[1].equals("1") ? Position.Side.ONE : Position.Side.TWO,
                    Integer.parseInt(f[2]), Float.parseFloat(f[3]), active));
            }
        }
        return result;
    }
}
