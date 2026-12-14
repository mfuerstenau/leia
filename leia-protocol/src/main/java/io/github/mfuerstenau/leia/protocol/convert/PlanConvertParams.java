package io.github.mfuerstenau.leia.protocol.convert;

import java.util.List;
import java.util.Optional;

/**
 * Params of {@code planConvert} (ADR 0134).
 *
 * @param runtime the folder of the runtime to plan the copy for, such as {@code lucene10}; absent
 *     to list the targets only
 * @param docValues the doc values to derive from indexed fields' terms (ADR 0166); empty for none
 */
public record PlanConvertParams(Optional<String> runtime, List<ConvertDocValues> docValues) {

    public PlanConvertParams {
        docValues = List.copyOf(docValues);
    }

    /** The targets only. */
    public PlanConvertParams() {
        this(Optional.empty(), List.of());
    }

    /** The plan of a copy by {@code runtime}. */
    public PlanConvertParams(String runtime) {
        this(Optional.of(runtime), List.of());
    }

    /** The plan of a copy by {@code runtime} that derives {@code docValues}. */
    public PlanConvertParams(String runtime, List<ConvertDocValues> docValues) {
        this(Optional.of(runtime), docValues);
    }
}
