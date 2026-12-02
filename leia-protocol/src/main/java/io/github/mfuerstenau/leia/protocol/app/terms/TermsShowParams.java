package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code showTermsField}.
 *
 * @param session the terms screen's session
 * @param field the field to show
 * @param kind which of its rows to show
 * @param term for a {@code TERMS} row, the term to show the terms from, with the focus on its
 *     postings; without it, the terms from the first one, with the focus on them
 */
public record TermsShowParams(long session, String field, TermsRowKind kind, Optional<BytesValue> term) {

    /** With {@code term}, or none if null. */
    public TermsShowParams(long session, String field, TermsRowKind kind, @Nullable BytesValue term) {
        this(session, field, kind, Optional.ofNullable(term));
    }
}
