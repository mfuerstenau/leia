package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import jakarta.inject.Inject;

/** {@code getDocValues}: a page of a sorted field's doc values (ADR 0167). */
public final class GetDocValuesHandler implements MethodHandler<GetDocValuesParams, GetDocValuesResult> {

    private final CurrentIndex currentIndex;

    @Inject
    GetDocValuesHandler(CurrentIndex currentIndex) {
        this.currentIndex = currentIndex;
    }

    @Override
    public RpcMethod<GetDocValuesParams, GetDocValuesResult> method() {
        return Methods.GET_DOC_VALUES;
    }

    @Override
    public GetDocValuesResult handle(GetDocValuesParams params) throws RpcException {
        return DocValuesReads.values(currentIndex.runtime(), params);
    }
}
