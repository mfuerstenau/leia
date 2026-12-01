package io.github.mfuerstenau.leia.protocol.app.documents;

import java.util.OptionalInt;

/**
 * What the last {@code seekDocumentsField} found, until another operation.
 *
 * @param text the text sought
 * @param row the row it selected; empty if it found none
 */
public record DocumentsSeek(String text, OptionalInt row) {}
