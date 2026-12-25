package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

final class ValueNetworkTest implements WithAssertions {

    @Test
    void weight_file_has_the_expected_size() throws IOException {
        assertThat(ValueNetwork.FILE_FLOATS).isEqualTo(1_641_248L);
        assertThat(ValueNetwork.FILE_BYTES).isEqualTo(6_564_992L);
        try (InputStream in = getClass().getResourceAsStream(NetTestSupport.WEIGHTS)) {
            assertThat(in.readAllBytes()).hasSize(6_564_992);
        }
        assertThatThrownBy(() -> ValueNetwork.load(new ByteArrayInputStream(new byte[100])))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void encoder_produces_one_feature_per_line_and_per_node() {
        Random rnd = new Random(5);
        for (int game = 0; game < 20; game++) {
            FootballBitBoard board = NetPlay.newGame();
            if (rnd.nextBoolean()) board.switchPlayer();
            for (int turn = 0; turn < 60 && !board.isGameOver(); turn++) {
                FeatureEncoder.Features f = FeatureEncoder.encode(FootballBitBoardAdapter.toPosition(board));
                int[] active = f.active();
                assertThat(active).hasSize(f.lineCount() + PitchGeometry.NODES);
                int lines = 0;
                int[] perNode = new int[PitchGeometry.NODES];
                for (int a : active) {
                    assertThat(a).isBetween(0, FeatureEncoder.INPUTS - 1);
                    if (a < PitchGeometry.LINES) lines++;
                    else perNode[(a - PitchGeometry.LINES) / FeatureEncoder.NODE_BLOCK]++;
                }
                assertThat(lines).isEqualTo(f.lineCount());
                assertThat(perNode).containsOnly(1);
                float v = NetTestSupport.net().evaluate(board);
                assertThat(v).isBetween(-1.0f, 1.0f);
                board = NetPlay.play(board, NetPlay.randomTurn(board, rnd));
            }
        }
    }

    @Test
    void evaluating_a_finished_game_is_rejected() {
        // Straight down into the bottom goal: S from (4,6) five times reaches (4,11), then S scores.
        FootballBitBoard board = NetPlay.play("4,4,4,4,4,4");
        assertThat(board.isBottomGoal()).isTrue();
        assertThatThrownBy(() -> NetTestSupport.net().evaluate(board)).isInstanceOf(IllegalArgumentException.class);
    }
}
