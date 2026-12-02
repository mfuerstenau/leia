package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.Optional;

/**
 * A Lucene jar that isn't there or doesn't match.
 *
 * @param name the jar's file name
 * @param size its size, as the adapter's list has it
 * @param sha256 its SHA-256, as the list has it
 * @param url where it is downloaded from, from the first mirror
 * @param localCopy the file in a local cache that matches, which is copied instead (ADR 0125);
 *     absent if no cache has one
 */
public record PlannedDownload(String name, long size, String sha256, String url, Optional<String> localCopy) {}
