package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** Where leia learnt of a mirror, in the order it tries them (ADR 0124). */
public enum MirrorOrigin {
    /** {@code -Dleia.download.url}. */
    PROPERTY,
    /** {@code --download-url}. */
    OPTION,
    /** The mirror chosen last. */
    SAVED,
    /** A line of a {@code mirrors} file. */
    FILE,
    /** leia's own list. */
    BUILT_IN,
    /** Given by {@code useMirror} or an answer, without being one of the others. */
    TYPED
}
