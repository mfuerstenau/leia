package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.List;

/**
 * A runtime's folder as {@code leia.jar} has it, and what of it needs downloading.
 *
 * @param folder such as {@code lucene9}
 * @param name such as {@code Lucene 9}
 * @param indexMajors the major versions of the Lucene indexes it reads
 * @param ownJars leia's own jars, which come from {@code leia.jar}: the adapter first
 * @param downloads the Lucene jars that aren't there or don't match
 * @param kept the Lucene jars that are there and match
 * @param downloadSize the bytes to download: the jars that no local cache has
 */
public record RuntimePlanInfo(
        String folder,
        String name,
        List<Integer> indexMajors,
        List<String> ownJars,
        List<PlannedDownload> downloads,
        List<String> kept,
        long downloadSize) {}
