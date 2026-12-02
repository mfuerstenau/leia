package io.github.mfuerstenau.leia.protocol.app.open;

import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startOpenWindow} (ADR 0150).
 *
 * @param path the path to start from; absent: the path whose open failed in the open window closed
 *     last, else the open index's, else none
 * @param mode with a reader or without one; absent means {@link OpenMode#READER}
 */
public record StartOpenWindowParams(Optional<String> path, Optional<OpenMode> mode) {

    /** Starts from where the client says. */
    public StartOpenWindowParams() {
        this(Optional.empty(), Optional.empty());
    }

    /** Starts from {@code path}, if given, with {@code mode}, if given. */
    public static StartOpenWindowParams of(@Nullable String path, @Nullable OpenMode mode) {
        return new StartOpenWindowParams(Optional.ofNullable(path), Optional.ofNullable(mode));
    }
}
