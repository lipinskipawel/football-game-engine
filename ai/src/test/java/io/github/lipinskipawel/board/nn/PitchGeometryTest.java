package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

final class PitchGeometryTest implements WithAssertions {

    @Test
    void has_105_nodes_and_316_playable_lines() {
        Set<Integer> coordinates = new HashSet<>();
        for (int n = 0; n < PitchGeometry.NODES; n++) {
            assertThat(PitchGeometry.nodeAt(PitchGeometry.x(n), PitchGeometry.y(n))).isEqualTo(n);
            coordinates.add(100 * PitchGeometry.x(n) + PitchGeometry.y(n));
        }
        assertThat(coordinates).hasSize(105);

        Set<Integer> lines = new HashSet<>();
        for (int k = 0; k < PitchGeometry.LINES; k++) {
            int a = PitchGeometry.lineA(k);
            int b = PitchGeometry.lineB(k);
            assertThat(a).isGreaterThan(b);
            assertThat(PitchGeometry.adjacent(a, b)).isTrue();
            assertThat(PitchGeometry.isWall(a, b)).isFalse();
            assertThat(PitchGeometry.lineIndex(a, b)).isEqualTo(k);
            assertThat(PitchGeometry.lineIndex(b, a)).isEqualTo(k);
            lines.add(a * 105 + b);
        }
        assertThat(lines).hasSize(316);
    }

    @Test
    void rotation_is_an_involution_and_a_permutation() {
        Set<Integer> nodes = new HashSet<>();
        for (int n = 0; n < PitchGeometry.NODES; n++) {
            nodes.add(PitchGeometry.rotateNode(n));
            assertThat(PitchGeometry.rotateNode(PitchGeometry.rotateNode(n))).isEqualTo(n);
        }
        assertThat(nodes).hasSize(PitchGeometry.NODES);
        assertThat(PitchGeometry.rotateNode(99)).isEqualTo(104);
        assertThat(PitchGeometry.rotateNode(100)).isEqualTo(103);
        assertThat(PitchGeometry.rotateNode(101)).isEqualTo(102);

        Set<Integer> lines = new HashSet<>();
        for (int k = 0; k < PitchGeometry.LINES; k++) {
            lines.add(PitchGeometry.rotateLine(k));
            assertThat(PitchGeometry.rotateLine(PitchGeometry.rotateLine(k))).isEqualTo(k);
        }
        assertThat(lines).hasSize(PitchGeometry.LINES);
    }

    @Test
    void free_count_reproduces_the_goal_centre_quirk() {
        Position empty = Position.initial();
        assertThat(empty.freeCount(49)).isEqualTo(8);   // centre
        assertThat(empty.freeCount(0)).isEqualTo(1);    // corner (0,0)
        assertThat(empty.freeCount(99)).isEqualTo(1);   // goal post side: only 99-44 is free
        assertThat(empty.freeCount(100)).isEqualTo(1);  // 3 free lines, minus the -2 quirk
        assertThat(empty.freeCount(103)).isEqualTo(1);
    }

    @Test
    void my_football_has_exactly_the_same_playable_lines() {
        FootballBitBoard board = new FootballBitBoard();
        board.initBoard();
        int openDirections = 0;
        for (int node = 0; node < 9 * 13; node++) {
            int a = FootballBitBoardAdapter.fromBoardNode(node);
            if (a < 0) continue; // outside the pitch
            for (FootballBitBoard.Direction d : FootballBitBoard.Direction.values()) {
                if (!board.isDirectionOpen(node, d)) continue;
                assertThat(PitchGeometry.isGoal(a)).as("goal node %d is a sink", a).isFalse();
                int b = FootballBitBoardAdapter.fromBoardNode(node + d.dy * 9 + d.dx);
                assertThat(b).isNotNegative();
                assertThat(PitchGeometry.lineIndex(a, b)).as("line %d-%d", a, b).isNotNegative();
                openDirections++;
            }
        }
        // field-field lines are open from both ends, the 10 field-goal lines only from the field end
        assertThat(openDirections).isEqualTo(2 * PitchGeometry.LINES - 10);
        Position position = FootballBitBoardAdapter.toPosition(board);
        assertThat(position.lineCount()).isZero();
        assertThat(position.ball()).isEqualTo(49);
        assertThat(position.sideToMove()).isEqualTo(Position.Side.TWO); // FootballBitBoard's first player attacks the top goal
    }
}
