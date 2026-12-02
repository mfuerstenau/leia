package io.github.mfuerstenau.leia.protocol.app.runtimes;

/**
 * A mirror of Maven Central (ADR 0124).
 *
 * @param uri its base, ending in {@code /}
 * @param name what leia calls it, such as {@code Google Cloud, EU}
 * @param origin where leia learnt of it
 */
public record MirrorInfo(String uri, String name, MirrorOrigin origin) {}
