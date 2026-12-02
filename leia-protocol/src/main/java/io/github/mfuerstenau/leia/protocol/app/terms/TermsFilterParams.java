package io.github.mfuerstenau.leia.protocol.app.terms;

import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code filterTerms}.
 *
 * @param session the terms screen's session
 * @param filter the filter of the documents screen to read the postings through (ADR 0032); none if
 *     empty
 * @param onlyFiltered whether to show only the postings in the filter, rather than all of them
 *     marked; false without a filter
 */
public record TermsFilterParams(long session, OptionalLong filter, boolean onlyFiltered) {

    /** With {@code filter}, or none if null. */
    public TermsFilterParams(long session, @Nullable Long filter, boolean onlyFiltered) {
        this(session, filter == null ? OptionalLong.empty() : OptionalLong.of(filter), onlyFiltered);
    }
}
