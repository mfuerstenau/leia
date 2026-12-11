package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesParams;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.FieldUnion;
import io.github.mfuerstenau.leia.server.MethodHandler;
import io.github.mfuerstenau.leia.server.index.CurrentIndex;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import jakarta.inject.Inject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code getSchemaDifferences}: where a field's schema differs between the segments of each index
 * directory of the open path, as the converter's plan would unify it without a target (ADR 0160).
 * It reads only the segments' field infos and index sorts, so it is a plain call.
 */
public final class GetSchemaDifferencesHandler
        implements MethodHandler<GetSchemaDifferencesParams, GetSchemaDifferencesResult> {

    private final CurrentIndex currentIndex;

    @Inject
    GetSchemaDifferencesHandler(CurrentIndex currentIndex) {
        this.currentIndex = currentIndex;
    }

    @Override
    public RpcMethod<GetSchemaDifferencesParams, GetSchemaDifferencesResult> method() {
        return Methods.GET_SCHEMA_DIFFERENCES;
    }

    @Override
    public GetSchemaDifferencesResult handle(GetSchemaDifferencesParams params) throws RpcException {
        OpenRuntime open = currentIndex.runtime();
        RuntimeIndex index = open.index();
        Copy copy = index.copy().orElseThrow(open::notSupported);
        try {
            List<RuntimeIndex.IndexStats> directories = index.stats().indexes();
            List<IndexSchemaDifferences> differences = new ArrayList<>(directories.size());
            int first = 0;
            for (int i = 0; i < directories.size(); i++) {
                // The reader's segments run on across the directories; the last takes what is left,
                // should the counts not add up.
                int end = i == directories.size() - 1
                        ? copy.segments()
                        : Math.min(
                                copy.segments(),
                                first + directories.get(i).segments().size());
                List<SegmentSource> segments = new ArrayList<>(end - first);
                for (int segment = first; segment < end; segment++) {
                    segments.add(copy.segment(segment));
                }
                first = end;
                differences.add(differences(directories.get(i).path().toString(), FieldUnion.planSources(segments)));
            }
            return new GetSchemaDifferencesResult(differences);
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the index: " + e.getMessage(), e);
        } catch (LinkageError e) {
            throw Conversion.notSupported(open, e);
        }
    }

    private static IndexSchemaDifferences differences(String path, Writer.Plan plan) {
        return new IndexSchemaDifferences(
                path,
                plan.changes().stream().map(Conversion::change).toList(),
                plan.warnings().stream().map(Conversion::warning).toList(),
                plan.errors().stream().map(Conversion::error).toList());
    }
}
