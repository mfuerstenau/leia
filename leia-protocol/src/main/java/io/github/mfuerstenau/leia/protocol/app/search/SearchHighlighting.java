package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * The search for every match in the value that {@code viewSearchHit} views (ADR 0042): it runs while
 * it has no {@code error}.
 *
 * @param docId the hit's document
 * @param field the value's field
 * @param valueIndex the value's place among the field's values
 * @param error why the matches could not be found, or that it was stopped
 */
public record SearchHighlighting(int docId, String field, int valueIndex, Optional<Message> error) {}
