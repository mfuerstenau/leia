package io.github.mfuerstenau.leia.protocol.app.paths;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Optional;

/**
 * Result of {@code listDirectory} (ADR 0156): a folder of the client's machine.
 *
 * @param path the folder listed, absolute and normalized: the one asked for if it is a folder, else
 *     the folder it is in, else the home
 * @param name the last component of the path asked for, when it was no folder and the folder it is
 *     in was listed: the name a file to write is proposed under
 * @param parent the folder above, absent at a root
 * @param entries the folders, then the files asked for, each by name
 * @param truncated whether there were more entries than those listed
 * @param roots the roots of the file system: {@code /}, or a drive each on Windows
 * @param home the client's home, which {@code ~} stands for; absent if it has none
 * @param error why the folder couldn't be listed; the entries are empty then
 */
public record ListDirectoryResult(
        String path,
        Optional<String> name,
        Optional<String> parent,
        List<DirectoryEntry> entries,
        boolean truncated,
        List<String> roots,
        Optional<String> home,
        Optional<Message> error) {

    public ListDirectoryResult {
        entries = List.copyOf(entries);
        roots = List.copyOf(roots);
    }
}
