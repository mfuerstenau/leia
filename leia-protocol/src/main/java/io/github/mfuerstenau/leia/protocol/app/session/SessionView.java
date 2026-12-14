package io.github.mfuerstenau.leia.protocol.app.session;

/**
 * The view of a screen session (ADR 0140), whatever its screen: the session it is of, and its
 * version, which {@code sessionChanged} announces newer ones of.
 */
public interface SessionView {

    /** The session's id. */
    long session();

    /** The view's version. */
    long version();
}
