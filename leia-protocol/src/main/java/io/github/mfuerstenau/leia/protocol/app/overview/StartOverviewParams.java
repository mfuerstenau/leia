package io.github.mfuerstenau.leia.protocol.app.overview;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startOverview}.
 *
 * @param topN how many top terms to show, and scan for, from 1 to {@code MAX_TOP_N}; 50 if empty, as
 *     in Luke
 */
public record StartOverviewParams(OptionalInt topN) {

    /** The top N that the overview shows unless asked for another. */
    public static final int DEFAULT_TOP_N = 50;

    /** The largest top N: the server's. */
    public static final int MAX_TOP_N = 1000;

    /** With the default top N. */
    public StartOverviewParams() {
        this(OptionalInt.empty());
    }

    /** With {@code topN}, or the default if null. */
    public StartOverviewParams(@Nullable Integer topN) {
        this(topN == null ? OptionalInt.empty() : OptionalInt.of(topN));
    }
}
