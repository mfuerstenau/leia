package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * Params of {@code seekDocumentsField}.
 *
 * @param session the documents screen's session
 * @param text selects the first row whose field's name starts with it, ignoring case, or else the
 *     first that contains it; an empty one finds nothing
 */
public record DocumentsSeekParams(long session, String text) {}
