package io.github.mfuerstenau.leia.protocol.app.convert;

/**
 * Params of {@code chooseConvertTarget} (ADR 0147).
 *
 * @param session the convert window's session
 * @param runtime the runtime to write the copy with, one of the view's {@code targets}
 * @param folder the folder as the frontend shows it now: if it is the default of the runtime chosen
 *     before, it becomes the new runtime's default; else it stays as typed
 */
public record ConvertTargetParams(long session, String runtime, String folder) {}
