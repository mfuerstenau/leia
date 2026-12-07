package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;

/**
 * How a runtime's install ended.
 *
 * @param folder such as {@code lucene9}
 * @param result how
 * @param message why it failed, for {@link InstallResultKind#FAILED}
 * @param details each mirror's failure, a line each, when no mirror had a jar; else empty
 */
public record InstallRuntimeResult(
        String folder, InstallResultKind result, Optional<Message> message, List<Message> details) {

    public InstallRuntimeResult {
        details = List.copyOf(details);
    }

    /** A result without details. */
    public InstallRuntimeResult(String folder, InstallResultKind result, Optional<Message> message) {
        this(folder, result, message, List.of());
    }
}
