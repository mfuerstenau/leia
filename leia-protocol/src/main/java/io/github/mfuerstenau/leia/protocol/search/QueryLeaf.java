package io.github.mfuerstenau.leia.protocol.search;

import java.util.List;

/**
 * A leaf of a query (ADR 0162).
 *
 * @param field the field
 * @param kind what it is
 * @param terms the term of a {@code TERM}, the terms of a {@code PHRASE} in order, as text; empty for a
 *     {@code PATTERN}
 * @param text the leaf as Lucene writes it, its field included
 * @param required whether a document without it can't match: every clause above it is required, or
 *     the only optional one its boolean needs
 */
public record QueryLeaf(String field, QueryLeafKind kind, List<String> terms, String text, boolean required) {}
