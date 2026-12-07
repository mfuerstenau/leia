package io.github.mfuerstenau.leia.i18n;

/**
 * A language's file left out whole, as a broken theme is (ADR 0155 §8).
 *
 * @param path the file, or the folder of {@link Reason#BAD_CODE}; a bundled one as its resource
 * @param code the language it was for, the folder's name
 * @param origin where it comes from
 * @param line the line, from 1, where the entry starts in which the problem is; 0 if none
 * @param reason why it is left out
 */
public record BrokenFile(String path, String code, Origin origin, int line, Reason reason) {}
