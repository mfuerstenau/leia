package io.github.mfuerstenau.leia.i18n;

/** How an argument of a message is shown, and how a select picks a variant by it (ADR 0155 §5, §6). */
public enum ArgKind {
    /** Shown verbatim: a name, a path, Lucene's or the OS's words; selects by the key equal to it. */
    TEXT,
    /** An integer, shown with the language's group separator; selects by its value, then its category. */
    NUMBER,
    /** A size in bytes, shown in B, KiB, MiB or GiB; selects as a number does. */
    SIZE,
    /** Milliseconds since the epoch, shown in UTC by the language's date pattern; selects as text. */
    DATE,
    /** Another message's key, shown as that message without arguments; selects as text. */
    KEY,
}
