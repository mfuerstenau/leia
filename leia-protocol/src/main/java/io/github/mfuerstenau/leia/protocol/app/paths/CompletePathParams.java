package io.github.mfuerstenau.leia.protocol.app.paths;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code completePath} (ADR 0147).
 *
 * @param input the path as typed; {@code ~} stands for the client's home
 * @param files the files offered besides directories; absent for directories alone
 */
public record CompletePathParams(String input, Optional<PathFileKind> files) {

    /** Directories alone. */
    public CompletePathParams(String input) {
        this(input, Optional.empty());
    }

    /** With {@code files}, or directories alone if null. */
    public CompletePathParams(String input, @Nullable PathFileKind files) {
        this(input, Optional.ofNullable(files));
    }
}
