package io.github.mfuerstenau.leia.protocol.app.convert;

/**
 * Params of {@code writeConvertCopy} (ADR 0147).
 *
 * @param session the convert window's session
 * @param folder the folder to write the copy to, as typed: {@code ~} stands for the client's home, a
 *     relative path is resolved against the client's working directory
 */
public record ConvertWriteParams(long session, String folder) {}
