package io.github.mfuerstenau.leia.protocol.app.paths;

import java.util.OptionalLong;

/**
 * An entry of a folder that {@code listDirectory} lists (ADR 0156).
 *
 * @param name its name
 * @param directory whether it is a folder; a link to one is one
 * @param hidden whether it is hidden
 * @param size a file's size in bytes; absent for a folder
 * @param modified when it was last modified, in milliseconds since the epoch; absent if unknown
 */
public record DirectoryEntry(
        String name, boolean directory, boolean hidden, OptionalLong size, OptionalLong modified) {}
