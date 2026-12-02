package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;

/**
 * The term that a search from the terms screen looks for (ADR 0052): the postings' on the postings
 * column, otherwise the selected one.
 */
public record TermsSearch(String field, BytesValue term) {}
