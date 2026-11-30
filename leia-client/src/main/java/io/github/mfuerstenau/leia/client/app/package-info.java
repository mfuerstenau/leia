/**
 * The client's methods (ADR 0137): {@link io.github.mfuerstenau.leia.client.app.AppBackend}, the
 * {@code Backend} that handles {@code AppMethods} itself and hands every other method to the server's,
 * and the client's jobs, whose ids are negative.
 */
@NullMarked
package io.github.mfuerstenau.leia.client.app;

import org.jspecify.annotations.NullMarked;
