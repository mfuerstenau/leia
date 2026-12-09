package io.github.mfuerstenau.leia.protocol.app.export;

/**
 * Result of {@code readExport} (ADR 0158).
 *
 * @param data the bytes read, in base64 (RFC 4648, with padding); empty at the end
 * @param size the size of the whole export, in bytes
 * @param end whether these bytes reach the end of the export
 */
public record ExportReadResult(String data, long size, boolean end) {}
