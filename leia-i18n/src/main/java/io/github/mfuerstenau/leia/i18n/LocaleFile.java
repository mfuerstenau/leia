package io.github.mfuerstenau.leia.i18n;

/**
 * A language's file, as read.
 *
 * @param code the language, the folder's name
 * @param origin where it comes from
 * @param path the file, a bundled one as its resource, to name it by
 * @param text its text
 */
public record LocaleFile(String code, Origin origin, String path, String text) {}
