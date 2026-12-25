package io.github.lipinskipawel.board.nn;

/**
 * Static geometry of the pitch (8×10 squares, 9×11 field points plus two goals of 3 nodes) used by the network.
 *
 * <p>Nodes: field points {@code x ∈ 0..8, y ∈ 0..10} have id {@code 11·x + y} (0..98). Goal nodes are
 * {@code 99..101 = (3..5, -1)} (player ONE's own goal) and {@code 102..104 = (3..5, 11)} (player TWO's own goal).
 *
 * <p>Lines: the 316 playable (non-wall) lines, numbered by {@code i = 1..104}, {@code j = 0..i-1}: the order of the
 * network's line inputs.
 */
public final class PitchGeometry {

    public static final int NODES = 105;
    public static final int LINES = 316;
    public static final int GOAL_ONE_LEFT = 99;
    public static final int GOAL_TWO_LEFT = 102;

    private static final int[] X = new int[NODES];
    private static final int[] Y = new int[NODES];
    private static final boolean[][] ADJACENT = new boolean[NODES][NODES];
    private static final boolean[][] WALL = new boolean[NODES][NODES];
    /** Number of adjacent nodes ("degree"). */
    private static final int[] DEGREE = new int[NODES];
    /** Number of wall lines at a node. */
    private static final int[] WALLS = new int[NODES];
    /** Adjacency lists (after removing the goal-corner diagonals). */
    private static final int[][] NEIGHBOURS = new int[NODES][];
    private static final int[] LINE_A = new int[LINES];
    private static final int[] LINE_B = new int[LINES];
    /** {@code LINE_INDEX[a][b]} is the line index of a–b, or -1 if a–b is not a playable line. */
    private static final int[][] LINE_INDEX = new int[NODES][NODES];
    /** Playable lines at each node. */
    private static final int[][] NODE_LINES = new int[NODES][];
    private static final int[] ROTATED_NODE = new int[NODES];
    private static final int[] ROTATED_LINE = new int[LINES];

    static {
        for (int i = 0; i < 99; i++) {
            X[i] = i / 11;
            Y[i] = i % 11;
        }
        for (int g = 0; g < 3; g++) {
            X[GOAL_ONE_LEFT + g] = 3 + g;
            Y[GOAL_ONE_LEFT + g] = -1;
            X[GOAL_TWO_LEFT + g] = 3 + g;
            Y[GOAL_TWO_LEFT + g] = 11;
        }

        for (int a = 0; a < NODES; a++) {
            for (int b = 0; b < NODES; b++) {
                ADJACENT[a][b] = a != b && Math.abs(X[a] - X[b]) <= 1 && Math.abs(Y[a] - Y[b]) <= 1;
            }
        }
        // no diagonals from a goal corner into the field
        removeAdjacency(99, 22);
        removeAdjacency(101, 66);
        removeAdjacency(102, 32);
        removeAdjacency(104, 76);

        // walls of the field
        for (int i = 0; i < 98; i++) {
            for (int j = i + 1; j < 99; j++) {
                if (!ADJACENT[i][j]) continue;
                boolean straight = X[i] == X[j] || Y[i] == Y[j];
                if (!straight) continue; // walls run only between straight neighbours
                if (X[i] == 0 && X[j] == 0) {
                    addWall(i, j);
                } else if (X[i] == 8 && X[j] == 8) {
                    addWall(i, j);
                } else if ((Y[i] == 0 && Y[j] == 0) || (Y[i] == 10 && Y[j] == 10)) {
                    if (X[i] < 3 || X[i] >= 5) addWall(i, j);
                }
            }
        }
        // goal outlines
        addWall(99, 100);
        addWall(100, 101);
        addWall(99, 33);
        addWall(101, 55);
        addWall(102, 103);
        addWall(103, 104);
        addWall(102, 43);
        addWall(104, 65);

        for (int a = 0; a < NODES; a++) {
            int degree = 0;
            for (int b = 0; b < NODES; b++) if (ADJACENT[a][b]) degree++;
            DEGREE[a] = degree;
            NEIGHBOURS[a] = new int[degree];
            for (int b = 0, k = 0; b < NODES; b++) if (ADJACENT[a][b]) NEIGHBOURS[a][k++] = b;
            java.util.Arrays.fill(LINE_INDEX[a], -1);
        }

        // line order: i = 1..104, j = 0..i-1, adjacent and not a wall
        int k = 0;
        for (int i = 1; i < NODES; i++) {
            for (int j = 0; j < i; j++) {
                if (ADJACENT[i][j] && !WALL[i][j]) {
                    if (k >= LINES) throw new IllegalStateException("More than " + LINES + " playable lines");
                    LINE_A[k] = i;
                    LINE_B[k] = j;
                    LINE_INDEX[i][j] = k;
                    LINE_INDEX[j][i] = k;
                    k++;
                }
            }
        }
        if (k != LINES) throw new IllegalStateException("Expected " + LINES + " playable lines, got " + k);

        for (int a = 0; a < NODES; a++) {
            int count = 0;
            for (int b : NEIGHBOURS[a]) if (LINE_INDEX[a][b] >= 0) count++;
            NODE_LINES[a] = new int[count];
            int c = 0;
            for (int b : NEIGHBOURS[a]) if (LINE_INDEX[a][b] >= 0) NODE_LINES[a][c++] = LINE_INDEX[a][b];
        }

        for (int n = 0; n < NODES; n++) ROTATED_NODE[n] = nodeAt(8 - X[n], 10 - Y[n]);
        for (int line = 0; line < LINES; line++) {
            int rotated = LINE_INDEX[ROTATED_NODE[LINE_A[line]]][ROTATED_NODE[LINE_B[line]]];
            if (rotated < 0) throw new IllegalStateException("Rotated line of " + line + " is not playable");
            ROTATED_LINE[line] = rotated;
        }
    }

    private PitchGeometry() {
    }

    private static void removeAdjacency(int a, int b) {
        ADJACENT[a][b] = false;
        ADJACENT[b][a] = false;
    }

    private static void addWall(int a, int b) {
        if (!ADJACENT[a][b]) throw new IllegalStateException("Wall between non-adjacent nodes " + a + " and " + b);
        WALL[a][b] = true;
        WALL[b][a] = true;
        WALLS[a]++;
        WALLS[b]++;
    }

    /** Node id at coordinates, or -1 if there is no node there. */
    public static int nodeAt(int x, int y) {
        if (x < 0 || x > 8 || y < -1 || y > 11) return -1;
        if (y == -1) return x >= 3 && x <= 5 ? GOAL_ONE_LEFT + x - 3 : -1;
        if (y == 11) return x >= 3 && x <= 5 ? GOAL_TWO_LEFT + x - 3 : -1;
        return 11 * x + y;
    }

    public static int x(int node) {
        return X[node];
    }

    public static int y(int node) {
        return Y[node];
    }

    public static boolean isGoal(int node) {
        return node >= GOAL_ONE_LEFT;
    }

    public static boolean adjacent(int a, int b) {
        return ADJACENT[a][b];
    }

    public static boolean isWall(int a, int b) {
        return WALL[a][b];
    }

    public static int degree(int node) {
        return DEGREE[node];
    }

    public static int walls(int node) {
        return WALLS[node];
    }

    static int[] neighbours(int node) {
        return NEIGHBOURS[node];
    }

    static int[] nodeLines(int node) {
        return NODE_LINES[node];
    }

    public static int lineA(int line) {
        return LINE_A[line];
    }

    public static int lineB(int line) {
        return LINE_B[line];
    }

    /** Index of the playable line a–b, or -1 if a–b is a wall or not a line at all. */
    public static int lineIndex(int a, int b) {
        return LINE_INDEX[a][b];
    }

    /** 180° rotation {@code (x, y) -> (8 - x, 10 - y)}. */
    public static int rotateNode(int node) {
        return ROTATED_NODE[node];
    }

    /** Line index of the 180° rotated line. */
    public static int rotateLine(int line) {
        return ROTATED_LINE[line];
    }
}
