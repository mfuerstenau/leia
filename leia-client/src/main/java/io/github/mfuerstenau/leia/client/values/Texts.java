package io.github.mfuerstenau.leia.client.values;

/** How text from the index is shown in any frontend (ADR 0136): cut to a length, and byte strings. */
public final class Texts {

    private Texts() {}

    /** At most the first {@code max} characters of {@code text}, and {@code …} if it is longer. */
    public static String firstChars(String text, int max) {
        if (text.codePointCount(0, text.length()) <= max) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, max)) + "…";
    }

    /** A byte string from the backend (ADR 0006): its text escaped, or {@code 0x} and the hex if {@code binary}. */
    public static String bytesText(String value, boolean binary) {
        return binary ? "0x" + value : ControlChars.escape(value);
    }
}
