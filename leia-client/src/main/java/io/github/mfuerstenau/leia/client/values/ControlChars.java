package io.github.mfuerstenau.leia.client.values;

/**
 * Text from the index with its control characters escaped, so that they can't break a frontend's
 * layout or a line of text (ADR 0136).
 */
public final class ControlChars {

    private ControlChars() {}

    /** {@code text} with control characters, line breaks included, escaped as Rust's {@code escape_default} does. */
    public static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        text.codePoints().forEach(c -> {
            if (!Character.isISOControl(c)) {
                escaped.appendCodePoint(c);
                return;
            }
            switch (c) {
                case '\t' -> escaped.append("\\t");
                case '\r' -> escaped.append("\\r");
                case '\n' -> escaped.append("\\n");
                default -> escaped.append("\\u{").append(Integer.toHexString(c)).append('}');
            }
        });
        return escaped.toString();
    }
}
