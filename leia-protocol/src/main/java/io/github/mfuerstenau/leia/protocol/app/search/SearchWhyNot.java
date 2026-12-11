package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Why the explained document doesn't match the search (SE-15, ADR 0162): the hints the session found
 * from the query's terms, the index's fields, the terms' documents and the document's own terms.
 *
 * @param running whether the session is still looking
 * @param scanned the terms the rebuild of the document's terms went through so far; 0 without one
 * @param total the terms the rebuild goes through, once known
 * @param hints the hints found, in the query's order; empty while running, and when none was found
 * @param error why it could not look; the hints found before stay
 */
public record SearchWhyNot(
        boolean running, long scanned, OptionalLong total, List<SearchHint> hints, Optional<Message> error) {}
