package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import java.util.concurrent.ExecutionException;

/** The server's {@code getIndexStats}, which a client's handler waits for. */
final class IndexStats {

    private IndexStats() {}

    /**
     * The statistics of the open index, waited for on the client's thread, which the server never
     * waits for, so this can't deadlock.
     *
     * @throws RpcException as {@code getIndexStats} fails
     */
    static GetIndexStatsResult of(Backend server) throws RpcException {
        try {
            return server.call(Methods.GET_INDEX_STATS, new GetIndexStatsParams())
                    .get();
        } catch (ExecutionException e) {
            RpcException expected = Errors.expected(e);
            if (expected != null) {
                throw expected;
            }
            throw new IllegalStateException("getIndexStats failed", Errors.cause(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "Interrupted", e);
        }
    }
}
