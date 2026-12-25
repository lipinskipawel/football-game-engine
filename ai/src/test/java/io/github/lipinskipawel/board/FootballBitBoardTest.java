package io.github.lipinskipawel.board;

import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.lipinskipawel.board.FootballBitBoard.Direction.E;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.N;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.NE;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.NW;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.S;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.SE;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.SW;
import static io.github.lipinskipawel.board.FootballBitBoard.Direction.W;

class FootballBitBoardTest implements WithAssertions {

    @Test
    void move_and_undo_the_same() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.executePlayerMove(List.of(N));

        // when
        myFootball.undoPlayerMove(List.of(N));

        // then
        assertThat(myFootball).isEqualTo(new FootballBitBoard());
    }

    @Test
    void move_and_undo_the_same_complex_move() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.executePlayerMove(List.of(N, E, SW, SW));

        // when
        myFootball.undoPlayerMove(List.of(N, E, SW, SW));

        // then
        assertThat(myFootball).isEqualTo(new FootballBitBoard());
    }

    @Test
    void legal_moves_does_not_change_state() {
        // given
        final var myFootball = new FootballBitBoard();

        // when
        myFootball.legalMoves();
        myFootball.legalMoves();

        // then
        assertThat(myFootball).isEqualTo(new FootballBitBoard());
    }

    @Test
    void legal_moves_at_start() {
        // given
        final var myFootball = new FootballBitBoard();

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(N.index),
            List.of(NE.index),
            List.of(E.index),
            List.of(SE.index),
            List.of(S.index),
            List.of(SW.index),
            List.of(W.index),
            List.of(NW.index)
        ));
        assertThat(myFootball).isEqualTo(new FootballBitBoard());
    }

    @Test
    void legal_moves_after_N() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.executeMove(N);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(N.index),
            List.of(NE.index),
            List.of(E.index),
            List.of(SE.index),
            List.of(SW.index),
            List.of(W.index),
            List.of(NW.index)
        ));
    }

    @Test
    void legal_moves_after_E() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.executeMove(E);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(N.index),
            List.of(NE.index),
            List.of(E.index),
            List.of(SE.index),
            List.of(S.index),
            List.of(SW.index),
            List.of(NW.index)
        ));
    }

    @Test
    void both_board_are_symmetric() {
        // given
        final var first = new FootballBitBoard();
        final var second = new FootballBitBoard();

        // when
        first.executeMove(NE);
        first.executeMove(NW);
        first.executeMove(SW);
        first.executeMove(SE);

        second.executeMove(NW);
        second.executeMove(NE);
        second.executeMove(SE);
        second.executeMove(SW);

        // then
        assertThat(first).isEqualTo(second);
    }

    @Test
    void legal_moves_after_N_and_E() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.executeMove(N);
        myFootball.executeMove(E);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(NE.index),
            List.of(E.index),
            List.of(N.index),
            List.of(NW.index),
            List.of(S.index),
            List.of(SE.index),
            List.of(SW.index, E.index),
            List.of(SW.index, SW.index),
            List.of(SW.index, NW.index),
            List.of(SW.index, W.index),
            List.of(SW.index, S.index),
            List.of(SW.index, SE.index)
        ));
    }

    @Test
    void draw_board_correctly_and_computes_legal_move_when_close_to_W_wall() {
        // given
        final var myFootball = new FootballBitBoard();

        // and init board
        myFootball.initBoard();

        // move to left edge
        List.of(NW, NW, W).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(N.index),
            List.of(NE.index),
            List.of(SE.index),
            List.of(S.index),
            List.of(SW.index, E.index),
            List.of(SW.index, SE.index),
            List.of(W.index, NE.index),
            List.of(W.index, SE.index),
            List.of(NW.index, NE.index),
            List.of(NW.index, E.index)
        ));
    }

    @Test
    void draw_board_correctly_and_computes_legal_move_when_on_W_wall() {
        // given
        final var myFootball = new FootballBitBoard();

        // and init board
        myFootball.initBoard();

        // move to left edge
        List.of(W, W, W, W).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(NE.index),
            List.of(SE.index)
        ));
    }

    @Test
    void draw_board_correctly_and_computes_legal_move_when_close_to_E_wall() {
        // given
        final var myFootball = new FootballBitBoard();

        // and init board
        myFootball.initBoard();

        // move to left edge
        List.of(SE, SE, E).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
            List.of(NW.index),
            List.of(N.index),
            List.of(S.index),
            List.of(SW.index),
            List.of(NE.index, NW.index),
            List.of(NE.index, W.index),
            List.of(E.index, NW.index),
            List.of(E.index, SW.index),
            List.of(SE.index, W.index),
            List.of(SE.index, SW.index)
        ));
    }

    @Test
    void corner_NW_have_0_moves() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.initBoard();

        // and
        List.of(NW, NW, NW, N, NW).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).hasSize(0);
    }

    @Test
    void corner_NE_have_0_moves() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.initBoard();

        // and
        List.of(NE, NE, NE, N, NE).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).hasSize(0);
    }

    @Test
    void corner_SE_have_0_moves() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.initBoard();

        // and
        List.of(SE, SE, SE, S, SE).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).hasSize(0);
    }

    @Test
    void corner_SW_have_0_moves() {
        // given
        final var myFootball = new FootballBitBoard();
        myFootball.initBoard();

        // and
        List.of(SW, SW, SW, S, SW).forEach(myFootball::executeMove);

        // when
        final var legalMoves = myFootball.legalMoves();

        // then
        assertThat(legalMoves).hasSize(0);
    }

    @Test
    void make_N_goal() {
        // given
        final var left = new FootballBitBoard();
        final var center = new FootballBitBoard();
        final var right = new FootballBitBoard();
        left.initBoard();
        center.initBoard();
        right.initBoard();

        // and
        List.of(N, N, N, N, N).forEach(left::executeMove);
        left.executeMove(NW);
        List.of(N, N, N, N, N).forEach(center::executeMove);
        center.executeMove(N);
        List.of(N, N, N, N, N).forEach(right::executeMove);
        right.executeMove(NE);

        // when
        final var leftMoves = left.legalMoves();
        final var centerMoves = center.legalMoves();
        final var rightMoves = right.legalMoves();

        // then
        assertThat(leftMoves).hasSize(0);
        assertThat(centerMoves).hasSize(0);
        assertThat(rightMoves).hasSize(0);
    }

    @Test
    void make_S_goal() {
        // given
        final var left = new FootballBitBoard();
        final var center = new FootballBitBoard();
        final var right = new FootballBitBoard();
        left.initBoard();
        center.initBoard();
        right.initBoard();

        // and
        List.of(S, S, S, S, S).forEach(left::executeMove);
        left.executeMove(SW);
        List.of(S, S, S, S, S).forEach(center::executeMove);
        center.executeMove(S);
        List.of(S, S, S, S, S).forEach(right::executeMove);
        right.executeMove(SE);

        // when
        final var leftMoves = left.legalMoves();
        final var centerMoves = center.legalMoves();
        final var rightMoves = right.legalMoves();

        // then
        assertThat(leftMoves).hasSize(0);
        assertThat(centerMoves).hasSize(0);
        assertThat(rightMoves).hasSize(0);
    }

    @Test
    void close_to_bottom_left_goal() {
        // given
        final var board = new FootballBitBoard();
        board.initBoard();
        System.out.println(board.isFirstToMove());

        // and
        List.of(SW, S, S, S).forEach(board::executeMove);
        System.out.println("Player BEFORE goal: " + board.isFirstToMove());
        List.of(S, SE).forEach(board::executeMove);
        System.out.println("Player BEFORE goal: " + board.isFirstToMove());
        System.out.println(board.isGameOver());
        System.out.println(board.isTopGoal());
        System.out.println(board.isBottomGoal());

        // when
        final var legalMoves = board.legalMoves();

        // then
        System.out.println(legalMoves.size());
//        assertThat(legalMoves).containsExactlyInAnyOrderElementsOf(List.of(
//            List.of(NE.index),
//            List.of(E.index),
//            List.of(SE.index),
//            List.of(S.index, NE.index),
//            List.of(S.index, E.index),
//            List.of(S.index, SE.index),
//            List.of(S.index, NW.index),
//            List.of(SW.index, N.index),
//            List.of(SW.index, NW.index),
//            List.of(W.index),
//            List.of(NW.index)
//        ));
    }

    @Test
    void undo_of_a_goal_keeps_the_goal_closed() {
        var myFootball = new FootballBitBoard();
        myFootball.initBoard();
        myFootball.executePlayerMove(List.of(S));
        myFootball.executePlayerMove(List.of(NE));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(W));
        myFootball.executePlayerMove(List.of(N)); // ball in front of the top goal
        var before = myFootball.copy();

        myFootball.executeMove(N); // goal
        myFootball.undoMove(N.index);

        assertThat(myFootball).isEqualTo(before);
    }

    @Test
    void legal_moves_never_continue_out_of_a_goal() {
        var myFootball = new FootballBitBoard();
        myFootball.initBoard();
        myFootball.executePlayerMove(List.of(S));
        myFootball.executePlayerMove(List.of(NE));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(N));
        myFootball.executePlayerMove(List.of(W));
        myFootball.executePlayerMove(List.of(N)); // ball in front of the top goal

        for (var move : myFootball.legalMoves()) {
            var board = myFootball.copy();
            for (int i = 0; i < move.size() - 1; i++) {
                board.executeMove(move.get(i));
                assertThat(board.isTopGoal() || board.isBottomGoal()).as("move %s passes through a goal", move).isFalse();
            }
        }
    }
}
