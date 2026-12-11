package io.github.mfuerstenau.leia.server.terms;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.runtime.RuntimeResults;
import jakarta.inject.Inject;

/** {@code getTermDocFreqs}: how many documents hold each of some terms of a field (ADR 0159). */
public final class GetTermDocFreqsHandler implements MethodHandler<GetTermDocFreqsParams, GetTermDocFreqsResult> {

    private final CurrentIndex currentIndex;

    @Inject
    GetTermDocFreqsHandler(CurrentIndex currentIndex) {
        this.currentIndex = currentIndex;
    }

    @Override
    public RpcMethod<GetTermDocFreqsParams, GetTermDocFreqsResult> method() {
        return Methods.GET_TERM_DOC_FREQS;
    }

    @Override
    public GetTermDocFreqsResult handle(GetTermDocFreqsParams params) throws RpcException {
        return RuntimeResults.termDocFreqs(currentIndex.runtime(), params);
    }
}
