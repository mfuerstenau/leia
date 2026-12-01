package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;
import java.util.Optional;

/**
 * The search screen's settings, what its popups offer to choose from, and how its details panel sums
 * them up (ADR 0143 §3).
 *
 * @param parser the query parser's options
 * @param dateFields the fields a date resolution of their own fits
 * @param scoring the similarity and the sort
 * @param sortable the fields the hits can be sorted by
 * @param like the More-Like-This settings
 * @param likeFields the fields More-Like-This can take terms from
 * @param hitFields the stored fields the hits can show
 * @param shownHitFields those of {@code hitFields} they show
 * @param parserChanged the parser's options that differ from Lucene's defaults, for the mode shown
 * @param points the point fields and their types, on one line
 * @param likeFieldsText the fields More-Like-This takes terms from, on one line
 * @param likeLimits the More-Like-This limits, on one line
 * @param similarityText the similarity, unless it is Lucene's default
 * @param sortText the sort levels, unless the hits are sorted by score
 * @param hitFieldsText the fields the hits show, unless it is all of them
 * @param analyzer the analyzer of the analysis screen, unless it is the standard one
 */
public record SearchSettings(
        SearchParser parser,
        List<String> dateFields,
        SearchScoring scoring,
        List<SearchSortable> sortable,
        SearchLike like,
        List<String> likeFields,
        List<String> hitFields,
        List<String> shownHitFields,
        List<String> parserChanged,
        String points,
        String likeFieldsText,
        String likeLimits,
        Optional<String> similarityText,
        Optional<String> sortText,
        Optional<String> hitFieldsText,
        Optional<String> analyzer) {}
