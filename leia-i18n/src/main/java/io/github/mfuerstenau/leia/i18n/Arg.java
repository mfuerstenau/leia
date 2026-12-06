package io.github.mfuerstenau.leia.i18n;

/**
 * An argument of a message: {@code { $name }} in its text.
 *
 * @param name the variable's name, without {@code $}
 * @param kind how it is shown and selected by
 * @param value its value as a string; a number that isn't an integer is shown verbatim
 */
public record Arg(String name, ArgKind kind, String value) {

    /** Shown verbatim. */
    public static Arg text(String name, String value) {
        return new Arg(name, ArgKind.TEXT, value);
    }

    /** An integer, such as a count. */
    public static Arg number(String name, long value) {
        return new Arg(name, ArgKind.NUMBER, Long.toString(value));
    }

    /** A size in bytes. */
    public static Arg size(String name, long bytes) {
        return new Arg(name, ArgKind.SIZE, Long.toString(bytes));
    }

    /** A time, in milliseconds since the epoch. */
    public static Arg date(String name, long millis) {
        return new Arg(name, ArgKind.DATE, Long.toString(millis));
    }

    /** Another message, by its key. */
    public static Arg key(String name, String key) {
        return new Arg(name, ArgKind.KEY, key);
    }
}
