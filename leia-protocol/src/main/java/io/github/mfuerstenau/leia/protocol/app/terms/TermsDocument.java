package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * The document that the focused selection points at, which Enter or {@code g} shows on the documents
 * screen.
 *
 * @param kind what points at it
 * @param field the field of the posting, point or vector
 * @param docId the document
 */
public record TermsDocument(TermsDocumentKind kind, String field, int docId) {}
