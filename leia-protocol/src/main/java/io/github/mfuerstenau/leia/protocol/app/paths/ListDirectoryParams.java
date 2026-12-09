package io.github.mfuerstenau.leia.protocol.app.paths;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code listDirectory} (ADR 0156).
 *
 * @param path the folder to list, as typed; {@code ~} stands for the client's home, and a blank one
 *     is the home. A path that is no folder lists the folder it is in, else the home
 * @param files the files listed besides the folders; absent for folders alone
 * @param hidden whether hidden entries are listed too
 */
public record ListDirectoryParams(String path, Optional<PathFileKind> files, boolean hidden) {

    /** Folders alone, without the hidden ones. */
    public ListDirectoryParams(String path) {
        this(path, Optional.empty(), false);
    }

    /** With {@code files}, or folders alone if null. */
    public ListDirectoryParams(String path, @Nullable PathFileKind files, boolean hidden) {
        this(path, Optional.ofNullable(files), hidden);
    }
}
