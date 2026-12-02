package io.github.mfuerstenau.leia.protocol.app.open;

import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.util.Optional;

/**
 * Params of {@code setOpenOptions} (ADR 0150): each option absolute, an absent one unchanged.
 *
 * @param session the open window's session
 * @param directory the {@code Directory} to open with (ADR 0020)
 * @param mode with a reader, or without one (ADR 0021)
 */
public record OpenOptionsParams(long session, Optional<DirectoryImpl> directory, Optional<OpenMode> mode) {

    /** Both options. */
    public OpenOptionsParams(long session, DirectoryImpl directory, OpenMode mode) {
        this(session, Optional.of(directory), Optional.of(mode));
    }
}
