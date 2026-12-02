package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import java.util.List;

/**
 * The query parser's options, as the search screen's popup edits them (ADR 0011, ADR 0143 §3).
 *
 * @param options the options both parsers take
 * @param fuzzyMaxEdits the edit distance of fuzzy terms that give none, classic only
 * @param splitOnWhitespace whether the classic parser splits on whitespace before analyzing
 * @param autoGeneratePhraseQueries whether the classic parser makes phrases of terms that analyze to
 *     several, which needs {@code splitOnWhitespace}
 * @param points the one-dimensional point fields of the index and their types, in field order; the
 *     fields and their bytes are the index's
 */
public record SearchParser(
        ParserOptions options,
        int fuzzyMaxEdits,
        boolean splitOnWhitespace,
        boolean autoGeneratePhraseQueries,
        List<SearchPoint> points) {}
