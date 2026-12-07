package io.github.mfuerstenau.leia.protocol.app.i18n;

/** How a frontend shows an argument of a {@link Message}, and selects a variant by it (ADR 0155 §5, §6). */
public enum MessageArgKind {
    /** Shown verbatim: a name, a path, a document id, Lucene's or the OS's words. */
    TEXT,
    /** An integer, such as a count, shown with the language's group separator. */
    NUMBER,
    /** A size in bytes, shown in B, KiB, MiB or GiB. */
    SIZE,
    /** Milliseconds since the epoch, shown in UTC by the language's date pattern. */
    DATE,
    /** Another message's key, shown as that message without arguments. */
    KEY
}
