package io.github.mfuerstenau.leia.protocol.app.i18n;

/**
 * A user's or a system's file of a language, which leia read and parsed, for a frontend that
 * doesn't read the config folders (ADR 0155 §8).
 *
 * @param code the language's code, its folder's name
 * @param origin {@code USER} or {@code SYSTEM}
 * @param path where the file is
 * @param text the file's text
 */
public record UserLocaleFile(String code, LocaleOrigin origin, String path, String text) {}
