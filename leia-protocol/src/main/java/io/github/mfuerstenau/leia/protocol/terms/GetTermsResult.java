package io.github.mfuerstenau.leia.protocol.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.List;
import java.util.Optional;

/**
 * Result of {@code getTerms}: a page of the terms of a field, in term order (ADR 0007).
 *
 * @param terms the terms of the page, after the terms before {@code from} if they were asked for;
 *     empty if the field has no postings or no term from {@code from} on and none before it
 * @param next the term after the page, the {@code from} of the next page; absent after the last
 *     term
 * @param before how many of {@code terms} come before {@code from} (ADR 0164); 0 unless they were
 *     asked for. Fewer than asked for if the field has fewer, or if the look for them stopped at its
 *     cap.
 */
public record GetTermsResult(List<TermEntry> terms, Optional<BytesValue> next, int before) {

    /** A page without the terms before its {@code from}. */
    public GetTermsResult(List<TermEntry> terms, Optional<BytesValue> next) {
        this(terms, next, 0);
    }
}
