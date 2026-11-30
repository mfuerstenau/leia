package io.github.mfuerstenau.leia.protocol.app.session;

/**
 * Params of the notification {@code sessionChanged} (ADR 0140).
 *
 * @param session the screen session whose view changed
 * @param version the version of its view now; a frontend that has this one or a newer one needn't
 *     fetch
 * @param closed whether the session ended, such as because another index was opened; its id is
 *     unknown from now on
 */
public record SessionChanged(long session, long version, boolean closed) {}
