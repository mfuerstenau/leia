package io.github.mfuerstenau.leia.i18n;

/**
 * A language, by its code: the primary subtag of a language tag, such as {@code de} (ADR 0155 §9).
 *
 * @param code the code, in lower case
 */
public record Lang(String code) {

    /** English, the source language, which every other falls back to. */
    public static final Lang EN = new Lang("en");

    /** The primary subtag of a language tag, in ASCII lower case: {@code de} of {@code de-AT}, {@code de_AT} or {@code DE}. */
    public static String primary(String tag) {
        String code = tag.strip();
        int end = 0;
        while (end < code.length() && code.charAt(end) != '-' && code.charAt(end) != '_') {
            end++;
        }
        StringBuilder primary = new StringBuilder(end);
        for (int i = 0; i < end; i++) {
            char c = code.charAt(i);
            primary.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return primary.toString();
    }
}
