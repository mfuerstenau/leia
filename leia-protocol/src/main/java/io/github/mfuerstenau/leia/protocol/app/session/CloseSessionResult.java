package io.github.mfuerstenau.leia.protocol.app.session;

/**
 * Result of {@code closeSession}.
 *
 * @param closed whether a session was closed; false if the id is unknown, such as a session that
 *     ended already
 */
public record CloseSessionResult(boolean closed) {}
