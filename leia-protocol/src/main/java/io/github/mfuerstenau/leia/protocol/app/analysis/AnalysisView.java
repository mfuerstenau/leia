package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the analysis screen shows (ADR 0014, ADR 0039, ADR 0140, ADR 0144): the result of {@code
 * startAnalysisScreen}, {@code getAnalysisScreen} and each of the analysis screen's operations. The
 * selected step's tokens come as a window around the selected token (ADR 0141).
 *
 * @param session the analysis screen's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param fields the indexed fields of the open index, in field number order; none without an index
 *     or without a reader
 * @param field the field the text is analyzed for; none for the default analyzer
 * @param analyzer the analyzer of {@code field}, its own or the default one, as the form edits it
 * @param analyzerText the analyzer of {@code field} on one line, in parts that a frontend joins with
 *     {@code  · }, such as {@code EnglishAnalyzer} and {@code stop words none} (ADR 0155 §6)
 * @param own whether {@code field} has an analyzer of its own, which {@code
 *     dropAnalysisFieldAnalyzer} drops
 * @param fieldStopWords how many auto stop words {@code field} has
 * @param othersOwn how many fields other than {@code field} have an analyzer of their own
 * @param stopWordsText the auto stop words of every field, such as {@code 14 auto stop words in 2
 *     fields}; none for none
 * @param components what the form chooses analyzers and components from
 * @param stopWordsUnsupported why the open index can't find auto stop words; none if it can
 * @param line the text that is analyzed, as last submitted
 * @param origin where {@code line} came from, such as {@code doc 3 · title}; none for typed text
 * @param running whether an analysis is under way, whose result comes with a {@code sessionChanged}
 * @param error why the last analysis failed; none otherwise
 * @param analyzedText the text of the analysis shown; none without one
 * @param steps the steps of the analysis shown, the char filters first; none without one
 * @param step the selected step, as an index into {@code steps}; none without an analysis
 * @param charFilterText the text after the selected step, if it is a char filter
 * @param tokens the tokens after the selected step, if it isn't a char filter
 * @param tried how the last try of an analyzer went; none before the first
 * @param stopWords the search for auto stop words
 * @param inIndex whether the terms of the analysis shown are in the shown field (ADR 0159); none for
 *     the default analyzer, without an analysis, or without an index whose terms can be read
 */
public record AnalysisView(
        long session,
        long version,
        List<String> fields,
        Optional<String> field,
        AnalysisAnalyzer analyzer,
        List<Message> analyzerText,
        boolean own,
        int fieldStopWords,
        int othersOwn,
        Optional<Message> stopWordsText,
        AnalysisComponents components,
        Optional<Message> stopWordsUnsupported,
        String line,
        Optional<Message> origin,
        boolean running,
        Optional<Message> error,
        Optional<String> analyzedText,
        List<AnalysisStep> steps,
        OptionalInt step,
        Optional<String> charFilterText,
        Optional<AnalysisTokens> tokens,
        Optional<AnalysisTried> tried,
        AnalysisStopWords stopWords,
        Optional<AnalysisInIndex> inIndex)
        implements SessionView {}
