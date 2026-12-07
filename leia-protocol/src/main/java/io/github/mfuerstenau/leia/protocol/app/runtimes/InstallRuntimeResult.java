package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * How a runtime's install ended.
 *
 * @param folder such as {@code lucene9}
 * @param result how
 * @param message why it failed, for {@link InstallResultKind#FAILED}
 */
public record InstallRuntimeResult(String folder, InstallResultKind result, Optional<Message> message) {}
