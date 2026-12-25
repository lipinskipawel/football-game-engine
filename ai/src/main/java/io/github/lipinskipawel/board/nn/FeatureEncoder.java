package io.github.lipinskipawel.board.nn;

/**
 * Input encoding of a {@link Position} for {@link ValueNetwork}.
 *
 * <p>Active inputs (all 0/1, 6301 in total), seen from the side to move (the board is rotated 180° when TWO moves):
 * <ul>
 *     <li>{@code 0..315}: drawn playable lines;</li>
 *     <li>{@code 316 + 57·slot + t}: one per node slot, {@code t = 56} if the node is 7+ turns away,
 *     else {@code 8·distance + max(freeCount - 1, 0)}.</li>
 * </ul>
 */
public final class FeatureEncoder {

    public static final int INPUTS = 6301;
    public static final int NODE_BLOCK = 57;
    /** Turn distances of 7 and more are all encoded as 7. */
    static final int DISTANCE_CAP = 7;

    private FeatureEncoder() {
    }

    public static final class Features {
        private final int[] active;
        private final int lineCount;

        Features(int[] active, int lineCount) {
            this.active = active;
            this.lineCount = lineCount;
        }

        /** Active input indices: line features first (ascending source line), then the 105 node features. */
        public int[] active() {
            return active.clone();
        }

        int[] activeUnsafe() {
            return active;
        }

        /** Number of line features; selects the output bucket. */
        public int lineCount() {
            return lineCount;
        }
    }

    public static Features encode(Position position) {
        final boolean one = position.sideToMove() == Position.Side.ONE;
        final int lineCount = position.lineCount();
        final int[] active = new int[lineCount + PitchGeometry.NODES];
        int k = 0;
        for (int line = 0; line < PitchGeometry.LINES; line++) {
            if (position.isDrawn(line)) active[k++] = one ? line : PitchGeometry.rotateLine(line);
        }

        final int[] dist = turnDistances(position);
        for (int slot = 0; slot < PitchGeometry.NODES; slot++) {
            int node = one ? slot : PitchGeometry.rotateNode(slot);
            int d = dist[node];
            int t = d == DISTANCE_CAP ? 56 : 8 * d + Math.max(position.freeCount(node) - 1, 0);
            active[k++] = PitchGeometry.LINES + NODE_BLOCK * slot + t;
        }
        return new Features(active, lineCount);
    }

    /**
     * Number of turns the side to move needs to bring the ball to each node, capped at 7, on the real (unrotated)
     * board. The ball's own node gets 0.
     */
    static int[] turnDistances(Position position) {
        final int n = PitchGeometry.NODES;
        final int[] dist = new int[n];
        java.util.Arrays.fill(dist, DISTANCE_CAP);

        final boolean[] visited = new boolean[n];
        boolean[] seeds = new boolean[n];
        final int ball = position.ball();
        visited[ball] = true;
        seeds[ball] = true;
        boolean anySeed = true;

        for (int level = 1; level < DISTANCE_CAP && anySeed; level++) {
            boolean[] all = seeds.clone();
            boolean[] frontier = new boolean[n];
            boolean anyFrontier = false;
            for (int i = 0; i < n; i++) {
                if (seeds[i] && position.isTouched(i)) {
                    frontier[i] = true;
                    anyFrontier = true;
                }
            }
            while (anyFrontier) {
                boolean[] next = freeNeighbours(position, frontier);
                anyFrontier = false;
                for (int i = 0; i < n; i++) {
                    if (next[i] && !visited[i]) {
                        visited[i] = true;
                        all[i] = true;
                        if (position.isTouched(i)) {
                            frontier[i] = true;
                            anyFrontier = true;
                        } else {
                            frontier[i] = false;
                        }
                    } else {
                        frontier[i] = false;
                    }
                }
            }
            for (int i = 0; i < n; i++) if (all[i]) dist[i] = level;

            boolean[] fresh = new boolean[n];
            for (int i = 0; i < n; i++) fresh[i] = all[i] && !position.isTouched(i);
            boolean[] next = freeNeighbours(position, fresh);
            seeds = new boolean[n];
            anySeed = false;
            for (int i = 0; i < n; i++) {
                if (next[i] && !visited[i]) {
                    seeds[i] = true;
                    visited[i] = true;
                    anySeed = true;
                }
            }
        }
        dist[ball] = 0;
        return dist;
    }

    private static boolean[] freeNeighbours(Position position, boolean[] from) {
        final boolean[] result = new boolean[PitchGeometry.NODES];
        for (int a = 0; a < from.length; a++) {
            if (!from[a]) continue;
            for (int b : PitchGeometry.neighbours(a)) {
                if (!position.isDrawn(a, b)) result[b] = true;
            }
        }
        return result;
    }
}
