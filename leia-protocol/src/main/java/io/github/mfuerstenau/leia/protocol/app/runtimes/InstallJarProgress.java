package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;

/**
 * A Lucene jar of a runtime the install takes on.
 *
 * @param folder the runtime's folder
 * @param name the jar's file name
 * @param size its size, as the list has it
 * @param bytes the bytes of its download so far; a retry starts at 0
 * @param state where it is
 * @param source the mirror it was downloaded from, or the cache it was copied from; absent before
 * @param failures a line per failed download, such as {@code Google Cloud, EU: HTTP 404}
 */
public record InstallJarProgress(
        String folder,
        String name,
        long size,
        long bytes,
        InstallJarState state,
        Optional<String> source,
        List<Message> failures) {}
