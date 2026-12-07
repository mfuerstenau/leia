package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;

/**
 * A runtime the install takes on.
 *
 * @param folder such as {@code lucene9}
 * @param failure why it failed, once it did
 * @param jars its Lucene jars, in the list's order
 */
public record InstallRuntimeProgress(String folder, Optional<Message> failure, List<InstallJarProgress> jars) {}
