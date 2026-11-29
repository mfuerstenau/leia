package io.github.mfuerstenau.leia.protocol.convert;

import java.util.Optional;

/**
 * Params of {@code planConvert} (ADR 0134).
 *
 * @param runtime the folder of the runtime to plan the copy for, such as {@code lucene10}; absent
 *     to list the targets only
 */
public record PlanConvertParams(Optional<String> runtime) {

    /** The targets only. */
    public PlanConvertParams() {
        this(Optional.empty());
    }

    /** The plan of a copy by {@code runtime}. */
    public PlanConvertParams(String runtime) {
        this(Optional.of(runtime));
    }
}
