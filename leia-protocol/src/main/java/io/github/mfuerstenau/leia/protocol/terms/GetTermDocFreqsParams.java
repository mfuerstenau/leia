package io.github.mfuerstenau.leia.protocol.terms;

import java.util.List;

/**
 * Params of {@code getTermDocFreqs} (ADR 0159).
 *
 * @param field the field
 * @param terms the terms to look up, as text, at most {@code MAX_TERMS}
 */
public record GetTermDocFreqsParams(String field, List<String> terms) {

    /** The most terms the server looks up in one call. */
    public static final int MAX_TERMS = 1000;
}
