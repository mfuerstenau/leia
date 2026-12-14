package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;
import java.util.Optional;

/**
 * Params of {@code startConvert} (ADR 0134).
 *
 * @param path the absolute path of the folder to write the copy to: one that doesn't exist, in a
 *     folder that does, or an empty one; outside every index folder of the open path, and holding
 *     none
 * @param runtime the folder of the runtime that writes the copy, such as {@code lucene10}
 * @param segments how the segments become the copy's; absent means {@link ConvertSegments#KEEP}
 * @param norms what becomes of the norms; absent means the plan's default
 * @param docValues the doc values to derive from indexed fields' terms (ADR 0166); empty for none
 */
public record StartConvertParams(
        String path,
        String runtime,
        Optional<ConvertSegments> segments,
        Optional<ConvertNorms> norms,
        List<ConvertDocValues> docValues) {

    public StartConvertParams {
        docValues = List.copyOf(docValues);
    }

    /** A copy without derived doc values. */
    public StartConvertParams(
            String path, String runtime, Optional<ConvertSegments> segments, Optional<ConvertNorms> norms) {
        this(path, runtime, segments, norms, List.of());
    }

    /** A copy by {@code runtime} at {@code path}, with the segments kept and the plan's norms. */
    public StartConvertParams(String path, String runtime) {
        this(path, runtime, Optional.empty(), Optional.empty(), List.of());
    }
}
