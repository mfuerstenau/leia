package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * What {@code runtimes/} holds that no runtime of this leia uses, to propose to remove (ADR 0133).
 *
 * @param path the file, or for {@link UnusedKind#FOLDER} the folder; what {@code startInstall}'s
 *     {@code remove} names
 * @param folder the runtime's folder it is in, or for a folder its own name
 * @param kind what it is
 * @param size the bytes of the file, or of the folder's files
 * @param files how many files: 1 for a file
 * @param names the file names: the folder's files, in order, or the file's own name
 * @param reason why it is unused
 * @param proposed whether to propose it checked: every one but the folder of a Lucene newer than
 *     leia's latest, probably a newer leia's (ADR 0098)
 * @param label such as {@code lucene9/lucene-core-9.11.1.jar}, or {@code lucene8/}
 */
public record UnusedFile(
        String path,
        String folder,
        UnusedKind kind,
        long size,
        int files,
        List<String> names,
        Message reason,
        boolean proposed,
        String label) {}
