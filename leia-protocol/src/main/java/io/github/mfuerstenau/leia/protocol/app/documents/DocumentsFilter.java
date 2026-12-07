package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.OptionalLong;

/**
 * The filter that {@code stepDocument} steps through (ADR 0031, ADR 0032).
 *
 * @param title what the title says about it, such as {@code filter title:x: 3 of 12}
 * @param error whether building it failed: the title says why, and every document is stepped through
 * @param building whether it is being built, which {@code cancelDocuments} stops
 * @param id the filter the server keeps, once it is built, which the terms screen marks its postings
 *     with
 */
public record DocumentsFilter(Message title, boolean error, boolean building, OptionalLong id) {}
