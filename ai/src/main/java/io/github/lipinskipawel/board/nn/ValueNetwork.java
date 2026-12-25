package io.github.lipinskipawel.board.nn;

import io.github.lipinskipawel.board.FootballBitBoard;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Value network with 6301 inputs, layers of 256, 32 and 32 units and 3 output buckets
 * (weight file {@code 256_32_32_net4}).
 *
 * <pre>
 * h   = max(b1 + Σ W1[active], 0)²              256 units, squared ReLU
 * b   = lineCount &lt; 60 ? 0 : lineCount &lt; 100 ? 1 : 2
 * a2  = leaky(h · W2_b + b2_b)                    32 units
 * a3  = a2 · W3_b + b3_b                          32 units
 * v   = fastTanh(Σ Wout_b · leaky(a3))           no output bias
 * </pre>
 *
 * The value is from the point of view of the side to move, in [-1, 1] (1 = side to move is winning), so a search
 * scores the move that led to a position as {@code -v}. {@code GoldenTest} checks the output against reference values.
 *
 * <p>Only positions like those the network was trained on are meaningful: right after a complete turn, game not
 * over, and the side to move cannot score this turn. A search should score the other positions by the rules and not
 * ask the network, because its output there is arbitrary. The network is also weak at short tactics (forced wins a
 * couple of turns ahead), which a search has to find. Use it as a leaf evaluator, not as a replacement for search.
 *
 * <p>Instances are immutable and thread safe.
 */
public final class ValueNetwork {

    public static final int INPUTS = FeatureEncoder.INPUTS;
    public static final int HIDDEN = 256;
    public static final int HIDDEN2 = 32;
    public static final int HIDDEN3 = 32;
    public static final int BUCKETS = 3;
    private static final int[] BUCKET_EDGES = {60, 100};

    public static final long FILE_FLOATS = (long) INPUTS * HIDDEN + HIDDEN
        + BUCKETS * ((long) HIDDEN * HIDDEN2 + (long) HIDDEN2 * HIDDEN3 + HIDDEN3 + HIDDEN2 + HIDDEN3);
    public static final long FILE_BYTES = FILE_FLOATS * Float.BYTES;

    private final float[] w1;
    private final float[] b1;
    private final float[][] w2 = new float[BUCKETS][];
    private final float[][] w3 = new float[BUCKETS][];
    private final float[][] wOut = new float[BUCKETS][];
    private final float[][] b2 = new float[BUCKETS][];
    private final float[][] b3 = new float[BUCKETS][];

    private ValueNetwork(FloatBuffer data) {
        w1 = take(data, INPUTS * HIDDEN);
        b1 = take(data, HIDDEN);
        for (int b = 0; b < BUCKETS; b++) {
            w2[b] = take(data, HIDDEN * HIDDEN2);   // [in * 32 + out], as stored in the file
            w3[b] = take(data, HIDDEN2 * HIDDEN3);  // [in * 32 + out]
            wOut[b] = take(data, HIDDEN3);
            b2[b] = take(data, HIDDEN2);
            b3[b] = take(data, HIDDEN3);
        }
        if (data.hasRemaining()) throw new IllegalStateException("Unread floats: " + data.remaining());
    }

    private static float[] take(FloatBuffer data, int n) {
        float[] out = new float[n];
        data.get(out);
        return out;
    }

    public static ValueNetwork load(Path file) {
        try {
            return fromBytes(Files.readAllBytes(file), file.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    public static ValueNetwork load(InputStream in) {
        try {
            return fromBytes(in.readAllBytes(), "stream");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read network weights", e);
        }
    }

    private static ValueNetwork fromBytes(byte[] bytes, String source) {
        if (bytes.length != FILE_BYTES) {
            throw new IllegalArgumentException(source + " has " + bytes.length + " bytes, a " + INPUTS + "x" + HIDDEN
                + "x" + HIDDEN2 + "x" + HIDDEN3 + " net with " + BUCKETS + " buckets needs " + FILE_BYTES);
        }
        return new ValueNetwork(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer());
    }

    /** Value of the position for the side to move, in [-1, 1]. See the class documentation. */
    public float evaluate(Position position) {
        FeatureEncoder.Features features = FeatureEncoder.encode(position);
        return evaluateUnchecked(features.activeUnsafe(), features.lineCount());
    }

    /**
     * Value of a {@link FootballBitBoard} after a complete turn ({@link FootballBitBoard#executePlayerMove}) for the player to
     * move, in [-1, 1]. See {@link FootballBitBoardAdapter} for the player mapping.
     *
     * @throws IllegalArgumentException if the game is already over (goal or blocked ball)
     */
    public float evaluate(FootballBitBoard board) {
        if (board.isGameOver()) throw new IllegalArgumentException("Game is over, the position is decided by the rules");
        return evaluate(FootballBitBoardAdapter.toPosition(board));
    }

    /**
     * The network output for a list of active inputs.
     *
     * @param active    active input indices (each in {@code 0..6300}), see {@link FeatureEncoder}
     * @param lineCount number of line features ({@code index < 316}) in {@code active}; selects the bucket
     */
    public float evaluate(int[] active, int lineCount) {
        for (int a : active) {
            if (a < 0 || a >= INPUTS) throw new IllegalArgumentException("Input index out of range: " + a);
        }
        return evaluateUnchecked(active, lineCount);
    }

    private float evaluateUnchecked(int[] active, int lineCount) {
        final float[] h = b1.clone();
        for (int a : active) {
            final int row = a * HIDDEN;
            for (int u = 0; u < HIDDEN; u++) h[u] += w1[row + u];
        }
        for (int u = 0; u < HIDDEN; u++) {
            float r = Math.max(h[u], 0.0f);
            h[u] = r * r;
        }

        final int b = bucketOf(lineCount);
        final float[] w2b = w2[b];
        final float[] w3b = w3[b];
        final float[] a2 = new float[HIDDEN2];
        for (int o = 0; o < HIDDEN2; o++) {
            float s = 0;
            for (int j = 0; j < HIDDEN; j++) s += h[j] * w2b[j * HIDDEN2 + o];
            a2[o] = leaky(s + b2[b][o]);
        }
        final float[] a3 = b3[b].clone();
        for (int j = 0; j < HIDDEN2; j++) {
            for (int o = 0; o < HIDDEN3; o++) a3[o] += a2[j] * w3b[j * HIDDEN3 + o];
        }
        float out = 0;
        for (int o = 0; o < HIDDEN3; o++) out += wOut[b][o] * leaky(a3[o]);
        return fastTanh(out);
    }

    static int bucketOf(int lineCount) {
        int b = 0;
        for (int e : BUCKET_EDGES) if (lineCount >= e) b++;
        return b;
    }

    private static float leaky(float x) {
        return x < 0 ? 0.01f * x : x;
    }

    static float fastTanh(float x) {
        if (x > 4.95f) return 1;
        if (x < -4.95f) return -1;
        float x2 = x * x;
        float a = x * (135135.0f + x2 * (17325.0f + x2 * (378.0f + x2)));
        float b = 135135.0f + x2 * (62370.0f + x2 * (3150.0f + x2 * 28.0f));
        return a / b;
    }
}
