package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * Params of {@code showTermsNode}.
 *
 * @param session the terms screen's session
 * @param field the vector field
 * @param docId the document whose node to show with its neighbours
 */
public record TermsNodeParams(long session, String field, int docId) {}
