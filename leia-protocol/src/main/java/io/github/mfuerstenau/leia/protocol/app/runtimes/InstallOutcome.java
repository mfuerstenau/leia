package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;
import java.util.Optional;

/**
 * How an install ended. A runtime installed is loaded only by the server's {@code loadRuntimes}.
 *
 * @param runtimes how each runtime it took on ended, in the plan's order
 * @param removed what the removal did, if it was given files to remove and wasn't cancelled
 */
public record InstallOutcome(List<InstallRuntimeResult> runtimes, Optional<InstallRemoved> removed) {}
