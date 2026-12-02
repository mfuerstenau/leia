package io.github.mfuerstenau.leia.protocol.app.export;

/**
 * Params of {@code writeExport} (ADR 0149).
 *
 * @param session the export window's session
 * @param file the file to write, as typed: {@code ~} stands for the client's home, a relative path is
 *     resolved against the client's working directory
 */
public record ExportWriteParams(long session, String file) {}
