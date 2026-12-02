package io.github.mfuerstenau.leia.protocol.app.runtimes;

/**
 * Params of {@code checkRuntimesSection} (ADR 0148).
 *
 * @param session the runtimes window's session
 * @param row a row of the section: the runtimes to download, or the unused files
 * @param checked whether to check every row of it, or to uncheck it
 */
public record RuntimesSectionParams(long session, int row, boolean checked) {}
