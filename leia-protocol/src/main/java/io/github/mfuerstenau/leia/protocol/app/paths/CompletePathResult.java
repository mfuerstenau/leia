package io.github.mfuerstenau.leia.protocol.app.paths;

import java.util.List;

/**
 * Result of {@code completePath} (ADR 0147).
 *
 * @param input the path completed: to the one match, a directory with its separator; to the common
 *     prefix of several; as typed without one
 * @param base the directory part of the path, up to and including its last separator, which a
 *     candidate's {@code text} goes after
 * @param candidates the directories and files that match the last component, by name, if more than
 *     one does; hidden ones only for a component that starts with {@code .}
 */
public record CompletePathResult(String input, String base, List<PathCandidate> candidates) {}
