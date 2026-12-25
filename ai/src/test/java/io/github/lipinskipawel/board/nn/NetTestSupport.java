package io.github.lipinskipawel.board.nn;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

final class NetTestSupport {

    static final String WEIGHTS = "/nn/256_32_32_net4";

    private static ValueNetwork net;

    private NetTestSupport() {
    }

    static synchronized ValueNetwork net() {
        if (net == null) {
            try (InputStream in = NetTestSupport.class.getResourceAsStream(WEIGHTS)) {
                if (in == null) throw new IllegalStateException("Missing test resource " + WEIGHTS);
                net = ValueNetwork.load(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return net;
    }
}
