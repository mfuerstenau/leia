package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import java.util.List;
import java.util.Optional;

/**
 * A row of the runtimes window (ADR 0148), with what its details show. The components that don't
 * belong to its kind are empty.
 *
 * @param kind what the row is
 * @param checked whether it is checked: an offered runtime to download, an unused file to remove; a
 *     present runtime is shown checked
 * @param folder the runtime's folder, or the folder an unused file is in
 * @param name the runtime's name, such as {@code Lucene 9}, or an unused file's label
 * @param indexMajors the majors of the indexes a runtime reads
 * @param state of a present runtime, how its row names its state, such as {@code loaded} or
 *     {@code loads on restart}
 * @param jars of an offered runtime, the jars to download, without the local copies
 * @param size of an offered runtime, the bytes to download; of an unused file, its size
 * @param downloads of an offered runtime, its jars to fetch, each from a local cache or a mirror
 * @param kept of an offered runtime, the jars that are there and match
 * @param listed of a present runtime, its Lucene jars, each with whether it is there and matches
 * @param ownJars of a runtime, the jars that come from {@code leia.jar}
 * @param runtime of a present runtime, its state as {@code getRuntimes} has it
 * @param unused of an unused file, the file
 */
public record RuntimesRow(
        RuntimesRowKind kind,
        boolean checked,
        String folder,
        String name,
        List<Integer> indexMajors,
        Optional<Message> state,
        int jars,
        long size,
        List<RuntimeJar> downloads,
        List<String> kept,
        List<RuntimeJar> listed,
        List<String> ownJars,
        Optional<RuntimeFolder> runtime,
        Optional<UnusedFile> unused) {}
