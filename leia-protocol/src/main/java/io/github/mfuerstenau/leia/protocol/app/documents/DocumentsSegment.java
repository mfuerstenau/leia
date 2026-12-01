package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * A segment of the open reader (ADR 0051).
 *
 * @param index the position of its index directory among those opened
 * @param name its name, such as {@code _3}
 * @param docBase the document id it starts at in the opened path
 * @param maxDoc its documents, deleted ones included
 * @param numDocs its live documents
 */
public record DocumentsSegment(int index, String name, int docBase, int maxDoc, int numDocs) {}
