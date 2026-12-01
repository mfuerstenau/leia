package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;

/**
 * Params of {@code filterDocuments} (ADR 0031): {@code stepDocument} goes through the documents a
 * query or pattern matches from now on, once the server has built the filter.
 *
 * @param session the documents screen's session
 * @param label the query as typed, for the title
 * @param filter what to build the filter from
 * @param startDoc the document to show once it is built, if it matches, else the first match after
 *     it, else the last match
 */
public record DocumentsFilterParams(long session, String label, StartFilterParams filter, int startDoc) {}
