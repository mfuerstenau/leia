package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;

/**
 * Params of {@code showDocumentsHit}: shows the document of a posting of the terms screen, with the
 * posting's field selected and where its term occurs in it; {@code [} and {@code ]} step through the
 * term's postings then.
 *
 * @param session the documents screen's session
 * @param hit the posting
 */
public record DocumentsHitParams(long session, TermsHit hit) {}
