package io.github.mfuerstenau.leia.protocol.app.export;

/**
 * Params of {@code readExport} (ADR 0158): a part of the export that {@code streamExport} wrote.
 *
 * @param session the export window's session
 * @param offset the first byte to read, from 0
 * @param length the most bytes to read; at most {@link #MAX_LENGTH}, a greater value reads that many
 */
public record ExportReadParams(long session, long offset, int length) {

    /** The most bytes one call reads: 1 MiB. */
    public static final int MAX_LENGTH = 1 << 20;
}
