package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchLike;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/**
 * The More-Like-This settings of the search screen (ADR 0013, ADR 0028): the fields to take terms
 * from, Lucene's term and document frequency limits, how many terms the query has, whether they are
 * boosted, and which words are left out by length or as stop words. {@link LikeForm} edits a copy.
 */
public final class LikeSettings {

    /** Lucene's defaults. */
    public static final int DEFAULT_MIN_TERM_FREQ = 2;

    public static final int DEFAULT_MIN_DOC_FREQ = 5;
    public static final int DEFAULT_MAX_QUERY_TERMS = 25;

    /** Where the terms of a More-Like-This query come from. */
    public sealed interface LikeSource {
        /** A document of the index, by its id. */
        record Doc(int docId) implements LikeSource {}

        /** A text, analyzed for each field. */
        record Text(String text) implements LikeSource {}
    }

    /** The indexed fields, in field number order. */
    private final List<String> names;

    private final List<Boolean> chosen;
    private int minTermFreq = DEFAULT_MIN_TERM_FREQ;
    private int minDocFreq = DEFAULT_MIN_DOC_FREQ;

    /** 0 for no limit. */
    private int maxDocFreq;

    private int maxQueryTerms = DEFAULT_MAX_QUERY_TERMS;
    private boolean boost;

    /** 0 for no limit. */
    private int minWordLen;

    /** 0 for no limit. */
    private int maxWordLen;

    private List<String> stopWords = List.of();

    public List<String> names() {
        return names;
    }

    public List<Boolean> chosen() {
        return chosen;
    }

    public int minTermFreq() {
        return minTermFreq;
    }

    public void setMinTermFreq(int minTermFreq) {
        this.minTermFreq = minTermFreq;
    }

    public int minDocFreq() {
        return minDocFreq;
    }

    public void setMinDocFreq(int minDocFreq) {
        this.minDocFreq = minDocFreq;
    }

    public int maxDocFreq() {
        return maxDocFreq;
    }

    public void setMaxDocFreq(int maxDocFreq) {
        this.maxDocFreq = maxDocFreq;
    }

    public int maxQueryTerms() {
        return maxQueryTerms;
    }

    public void setMaxQueryTerms(int maxQueryTerms) {
        this.maxQueryTerms = maxQueryTerms;
    }

    public boolean boost() {
        return boost;
    }

    public void setBoost(boolean boost) {
        this.boost = boost;
    }

    public int minWordLen() {
        return minWordLen;
    }

    public void setMinWordLen(int minWordLen) {
        this.minWordLen = minWordLen;
    }

    public int maxWordLen() {
        return maxWordLen;
    }

    public void setMaxWordLen(int maxWordLen) {
        this.maxWordLen = maxWordLen;
    }

    public List<String> stopWords() {
        return stopWords;
    }

    public void setStopWords(List<String> stopWords) {
        this.stopWords = stopWords;
    }

    private LikeSettings(List<String> names, List<Boolean> chosen) {
        this.names = List.copyOf(names);
        this.chosen = new ArrayList<>(chosen);
    }

    /**
     * Lucene's defaults, with the fields that have positions, which are most likely text; the first
     * indexed field if none has.
     */
    public static LikeSettings of(List<IndexField> fields) {
        List<IndexField> indexed = fields.stream()
                .filter(field -> field.indexOptions() != IndexOptions.NONE)
                .toList();
        List<Boolean> chosen = new ArrayList<>(indexed.stream()
                .map(field -> field.indexOptions() == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS
                        || field.indexOptions() == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS)
                .toList());
        if (!chosen.contains(true) && !chosen.isEmpty()) {
            chosen.set(0, true);
        }
        return new LikeSettings(indexed.stream().map(IndexField::name).toList(), chosen);
    }

    /**
     * The settings that {@code record} holds, with {@code names} as the fields it can take terms from
     * (ADR 0143 §3).
     *
     * @throws IllegalArgumentException for a field of {@code record} not in {@code names}
     */
    public static LikeSettings of(SearchLike record, List<String> names) {
        for (String field : record.fields()) {
            if (!names.contains(field)) {
                throw new IllegalArgumentException("Cannot take terms from " + ControlChars.escape(field));
            }
        }
        LikeSettings settings = new LikeSettings(
                names,
                names.stream().map(name -> record.fields().contains(name)).toList());
        settings.minTermFreq = record.minTermFreq();
        settings.minDocFreq = record.minDocFreq();
        settings.maxDocFreq = record.maxDocFreq();
        settings.maxQueryTerms = record.maxQueryTerms();
        settings.boost = record.boost();
        settings.minWordLen = record.minWordLen();
        settings.maxWordLen = record.maxWordLen();
        settings.stopWords = List.copyOf(record.stopWords());
        return settings;
    }

    /** These settings as a record, as the search screen's view carries them (ADR 0143 §3). */
    public SearchLike toRecord() {
        return new SearchLike(
                fields(), minTermFreq, minDocFreq, maxDocFreq, maxQueryTerms, boost, minWordLen, maxWordLen, stopWords);
    }

    /** A copy that can be changed without changing this one. */
    public LikeSettings copy() {
        LikeSettings copy = new LikeSettings(names, chosen);
        copy.minTermFreq = minTermFreq;
        copy.minDocFreq = minDocFreq;
        copy.maxDocFreq = maxDocFreq;
        copy.maxQueryTerms = maxQueryTerms;
        copy.boost = boost;
        copy.minWordLen = minWordLen;
        copy.maxWordLen = maxWordLen;
        copy.stopWords = stopWords;
        return copy;
    }

    private List<String> fields() {
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            if (chosen.get(i).booleanValue()) {
                fields.add(names.get(i));
            }
        }
        return fields;
    }

    /**
     * The query for documents like {@code source}, whose stored text or text {@code analyzer}
     * analyzes; empty without a field to take terms from.
     */
    public Optional<MoreLikeThisQuery> query(LikeSource source, Analyzer analyzer) {
        List<String> fields = fields();
        if (fields.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new MoreLikeThisQuery(
                source instanceof LikeSource.Doc doc ? OptionalInt.of(doc.docId()) : OptionalInt.empty(),
                source instanceof LikeSource.Text text ? Optional.of(text.text()) : Optional.empty(),
                fields,
                minTermFreq,
                minDocFreq,
                maxDocFreq > 0 ? OptionalInt.of(maxDocFreq) : OptionalInt.empty(),
                maxQueryTerms,
                boost,
                analyzer,
                minWordLen,
                maxWordLen > 0 ? OptionalInt.of(maxWordLen) : OptionalInt.empty(),
                stopWords));
    }

    /** The chosen fields, such as {@code fields title · body}, or how many of them there are. */
    public Message fieldsText() {
        List<String> fields = fields();
        Arg shown = Arg.text("fields", fields.stream().map(ControlChars::escape).collect(Collectors.joining(" · ")));
        return switch (fields.size()) {
            case 0 -> Messages.of("client-like-no-field");
            case 1 -> Messages.of("client-like-field", shown);
            case 2, 3 -> Messages.of("client-like-fields", shown);
            default -> Messages.of("client-like-field-count", Arg.number("count", fields.size()));
        };
    }

    /**
     * The limits, each a part, such as {@code term freq ≥ 2 · doc freq 5 to 100 · 25 terms · boost ·
     * words 3 to 20 · stop words a with}.
     */
    public List<Message> limitsText() {
        List<Message> parts = new ArrayList<>();
        parts.add(Messages.of("client-like-term-freq", Arg.number("min", minTermFreq)));
        parts.add(
                maxDocFreq > 0
                        ? Messages.of(
                                "client-like-doc-freq-range",
                                Arg.number("min", minDocFreq),
                                Arg.number("max", maxDocFreq))
                        : Messages.of("client-like-doc-freq", Arg.number("min", minDocFreq)));
        parts.add(Messages.of("client-like-terms", Arg.number("terms", maxQueryTerms)));
        if (boost) {
            parts.add(Messages.of("client-like-boost"));
        }
        if (minWordLen > 0 && maxWordLen > 0) {
            parts.add(Messages.of("client-like-words", Arg.number("min", minWordLen), Arg.number("max", maxWordLen)));
        } else if (minWordLen > 0) {
            parts.add(Messages.of("client-like-words-min", Arg.number("min", minWordLen)));
        } else if (maxWordLen > 0) {
            parts.add(Messages.of("client-like-words-max", Arg.number("max", maxWordLen)));
        }
        if (!stopWords.isEmpty()) {
            parts.add(stopWordsText(stopWords));
        }
        return parts;
    }

    /** The stop words, such as {@code stop words a with}, or how many there are. */
    public static Message stopWordsText(List<String> words) {
        if (words.size() <= 4) {
            return Messages.of(
                    "client-like-stop-words",
                    Arg.text("words", words.stream().map(ControlChars::escape).collect(Collectors.joining(" "))));
        }
        return Messages.of("client-like-stop-word-count", Arg.number("count", words.size()));
    }

    /** The stop words typed in a line, split on whitespace and commas, each once. */
    public static List<String> splitStopWords(String line) {
        List<String> words = new ArrayList<>();
        for (String word : line.split("[\\s\\p{Z},]+", -1)) {
            if (!word.isEmpty() && !words.contains(word)) {
                words.add(word);
            }
        }
        return words;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LikeSettings that
                && names.equals(that.names)
                && chosen.equals(that.chosen)
                && minTermFreq == that.minTermFreq
                && minDocFreq == that.minDocFreq
                && maxDocFreq == that.maxDocFreq
                && maxQueryTerms == that.maxQueryTerms
                && boost == that.boost
                && minWordLen == that.minWordLen
                && maxWordLen == that.maxWordLen
                && stopWords.equals(that.stopWords);
    }

    @Override
    public int hashCode() {
        return Objects.hash(names, chosen, minTermFreq, minDocFreq, maxDocFreq, maxQueryTerms, stopWords);
    }

    @Override
    public String toString() {
        List<Message> parts = new ArrayList<>(List.of(fieldsText()));
        parts.addAll(limitsText());
        return parts.stream().map(Messages::english).collect(Collectors.joining(" · "));
    }
}
