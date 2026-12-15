package io.github.mfuerstenau.leia.protocol.app.session;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A sort of a list that isn't done (ADR 0170): the list loads whole first, a page at a time, or it
 * can't be sorted, and keeps its own order.
 *
 * @param loaded the rows loaded so far
 * @param total the rows the list has, if that is known
 * @param refused why the list can't be sorted, such as too many rows; it no longer loads then
 */
public record ListSorting(long loaded, OptionalLong total, Optional<Message> refused) {}
