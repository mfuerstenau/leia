package io.github.mfuerstenau.leia.protocol.app.paths;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;

/**
 * Result of {@code createDirectory} (ADR 0156): the folder created, or why not.
 *
 * @param path the new folder, absolute; absent if it wasn't created
 * @param refused why it wasn't created: a name that is no folder's, one that is there, a folder in
 *     an index folder, which leia never changes, or the system's refusal
 */
public record CreateDirectoryResult(Optional<String> path, Optional<Message> refused) {

    /** The folder created. */
    public static CreateDirectoryResult created(String path) {
        return new CreateDirectoryResult(Optional.of(path), Optional.empty());
    }

    /** Not created, for this reason. */
    public static CreateDirectoryResult refused(Message why) {
        return new CreateDirectoryResult(Optional.empty(), Optional.of(why));
    }
}
