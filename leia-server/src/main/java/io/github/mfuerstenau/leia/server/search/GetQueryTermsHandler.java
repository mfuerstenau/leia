package io.github.mfuerstenau.leia.server.search;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsParams;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.runtime.RuntimeResults;
import jakarta.inject.Inject;

/** {@code getQueryTerms}: the terms, phrases and patterns of a query per field (ADR 0162). */
public final class GetQueryTermsHandler implements MethodHandler<GetQueryTermsParams, GetQueryTermsResult> {

    private final CurrentIndex currentIndex;

    @Inject
    GetQueryTermsHandler(CurrentIndex currentIndex) {
        this.currentIndex = currentIndex;
    }

    @Override
    public RpcMethod<GetQueryTermsParams, GetQueryTermsResult> method() {
        return Methods.GET_QUERY_TERMS;
    }

    @Override
    public GetQueryTermsResult handle(GetQueryTermsParams params) throws RpcException {
        return RuntimeResults.queryTerms(currentIndex.runtime(), params);
    }
}
