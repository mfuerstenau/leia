package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.FieldAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The analysis that the analysis screen tries and the search screen parses and likes with (ADR
 * 0039): the default analyzer, the fields with an analyzer of their own, and the auto stop words of
 * fields, which belong to the index they were found in. Immutable; each change makes a new one.
 *
 * @param defaultAnalyzer the analyzer of every field without one of its own
 * @param fields the fields with their own analyzer, by name
 * @param stopWords the auto stop words; null for none
 * @param stopWordsBeforeReopen whether the stop words were found before the index was reopened
 */
public record AnalysisSettings(
        AnalyzerSettings defaultAnalyzer,
        Map<String, AnalyzerSettings> fields,
        @Nullable AutoStopWords stopWords,
        boolean stopWordsBeforeReopen) {

    public AnalysisSettings {
        fields = Collections.unmodifiableMap(new TreeMap<>(fields));
    }

    /** The standard analyzer for every field, and no stop words. */
    public AnalysisSettings() {
        this(new AnalyzerSettings(), Map.of(), null, false);
    }

    /** The analyzer of {@code field}: its own, or the default one; the default one for no field. */
    public AnalyzerSettings analyzer(@Nullable String field) {
        AnalyzerSettings own = field == null ? null : fields.get(field);
        return own != null ? own : defaultAnalyzer;
    }

    /** Whether {@code field} has an analyzer of its own. */
    public boolean hasOwn(String field) {
        return fields.containsKey(field);
    }

    /** With {@code analyzer} for {@code field}, or as the default for no field. */
    public AnalysisSettings withAnalyzer(@Nullable String field, AnalyzerSettings analyzer) {
        if (field == null) {
            return new AnalysisSettings(analyzer, fields, stopWords, stopWordsBeforeReopen);
        }
        Map<String, AnalyzerSettings> changed = new TreeMap<>(fields);
        changed.put(field, analyzer);
        return new AnalysisSettings(defaultAnalyzer, changed, stopWords, stopWordsBeforeReopen);
    }

    /** Without the own analyzer of {@code field}, which then has the default one. */
    public AnalysisSettings withoutAnalyzer(String field) {
        Map<String, AnalyzerSettings> changed = new TreeMap<>(fields);
        changed.remove(field);
        return new AnalysisSettings(defaultAnalyzer, changed, stopWords, stopWordsBeforeReopen);
    }

    /** With these stop words, just found; null for none. */
    public AnalysisSettings withStopWords(@Nullable AutoStopWords found) {
        return new AnalysisSettings(defaultAnalyzer, fields, found, false);
    }

    /**
     * After the index changed: another index drops the stop words, which belong to the old one; a
     * reopen keeps them and marks them as found before it.
     */
    public AnalysisSettings forIndex(boolean reopen) {
        if (stopWords == null) {
            return this;
        }
        return reopen
                ? new AnalysisSettings(defaultAnalyzer, fields, stopWords, true)
                : new AnalysisSettings(defaultAnalyzer, fields, null, false);
    }

    /** The stop words of {@code field}; none if it has none. */
    public List<String> stopWords(String field) {
        if (stopWords == null) {
            return List.of();
        }
        return stopWords.fields().stream()
                .filter(words -> words.field().equals(field))
                .findFirst()
                .map(FieldStopWords::words)
                .orElse(List.of());
    }

    /** The fields that have stop words, and those words. */
    private List<FieldStopWords> fieldsWithStopWords() {
        if (stopWords == null) {
            return List.of();
        }
        return stopWords.fields().stream()
                .filter(words -> !words.words().isEmpty())
                .toList();
    }

    /** The analysis as a request sends it. */
    public Analyzer analyzer() {
        Analyzer base = defaultAnalyzer.analyzer();
        return new Analyzer(
                base.standard(),
                base.preset(),
                base.custom(),
                base.shingles(),
                base.limitTokenCount(),
                fields.entrySet().stream()
                        .map(entry -> new FieldAnalyzer(
                                entry.getKey(), entry.getValue().analyzer()))
                        .toList(),
                fieldsWithStopWords());
    }

    /** Whether this is the default: the standard analyzer for every field, without wrappers or stop words. */
    public boolean isStandard() {
        return defaultAnalyzer.isStandard()
                && fields.isEmpty()
                && fieldsWithStopWords().isEmpty();
    }

    /**
     * The analysis on one line: the default analyzer, then how many fields have their own and how many
     * stop words there are, in parts that a frontend joins with {@code  · }, such as {@code EnglishAnalyzer · 2 fields own · 14 auto stop words in 2
     * fields}.
     */
    public List<Message> parts() {
        List<Message> parts = new ArrayList<>(defaultAnalyzer.parts());
        if (!fields.isEmpty()) {
            parts.add(Messages.of("client-analysis-fields-own", Arg.number("count", fields.size())));
        }
        stopWordsMessage().ifPresent(parts::add);
        return parts;
    }

    /** {@link #parts()} in English, joined, for the log and the tests. */
    public String text() {
        return parts().stream().map(Messages::english).collect(Collectors.joining(" · "));
    }

    /** {@code 14 auto stop words in 2 fields}, and whether they are from before a reopen; empty for none. */
    public Optional<Message> stopWordsMessage() {
        List<FieldStopWords> withWords = fieldsWithStopWords();
        if (withWords.isEmpty()) {
            return Optional.empty();
        }
        int words = withWords.stream().mapToInt(field -> field.words().size()).sum();
        return Optional.of(Messages.of(
                "client-analysis-stop-words",
                Arg.number("words", words),
                Arg.number("fields", withWords.size()),
                Arg.text("before-reopen", stopWordsBeforeReopen ? "yes" : "no")));
    }

    /** The fields with an analyzer of their own, each with it, one per line. */
    public List<String> fieldLines() {
        return fields.entrySet().stream()
                .map(entry -> ControlChars.escape(entry.getKey()) + ": "
                        + entry.getValue().text())
                .toList();
    }

    /**
     * The search for auto stop words of {@code fields}, none for every indexed field (ADR 0039): for
     * the terms in more than {@code percent} percent of their documents if {@code byShare}, else in more
     * than {@code docFreq} documents.
     */
    public static StartAutoStopWordsParams autoStopWords(
            List<String> fields, boolean byShare, int percent, int docFreq) {
        return byShare
                ? new StartAutoStopWordsParams(
                        List.copyOf(fields), OptionalInt.empty(), OptionalDouble.of(percent / 100.0))
                : new StartAutoStopWordsParams(List.copyOf(fields), OptionalInt.of(docFreq), OptionalDouble.empty());
    }

    public static String count(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }

    @Override
    public String toString() {
        return text();
    }
}
