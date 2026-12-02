package io.github.mfuerstenau.leia.protocol.app.runtimes;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * A Lucene jar of a runtime's folder, as the runtimes window shows it (ADR 0148).
 *
 * @param name the jar's name, such as {@code lucene-core-9.12.3.jar}
 * @param size its size in bytes, as the runtime's list has it
 * @param url where it comes from: the first mirror now, so that it follows a mirror chosen since
 * @param sha256 its SHA-256, as the runtime's list has it
 * @param localFile a matching copy in a local cache, which is copied instead of downloaded (ADR 0125)
 * @param localCache the name of that cache, such as {@code Maven}
 * @param mismatched of a present runtime: not there, or doesn't match the list
 */
public record RuntimeJar(
        String name,
        long size,
        String url,
        String sha256,
        Optional<String> localFile,
        Optional<String> localCache,
        boolean mismatched) {

    public RuntimeJar(
            String name,
            long size,
            String url,
            String sha256,
            @Nullable String localFile,
            @Nullable String localCache,
            boolean mismatched) {
        this(name, size, url, sha256, Optional.ofNullable(localFile), Optional.ofNullable(localCache), mismatched);
    }
}
