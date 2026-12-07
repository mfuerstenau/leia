package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoring;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSimilarityKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSortLevel;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSortTarget;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSortable;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.BooleanSimilarity;
import io.github.mfuerstenau.leia.protocol.search.ClassicSimilarity;
import io.github.mfuerstenau.leia.protocol.search.DocSort;
import io.github.mfuerstenau.leia.protocol.search.FieldSort;
import io.github.mfuerstenau.leia.protocol.search.ScoreSort;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import io.github.mfuerstenau.leia.protocol.search.SortKey;
import io.github.mfuerstenau.leia.protocol.search.SortMissing;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import io.github.mfuerstenau.leia.protocol.search.SortType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The similarity and the sort of the search screen (ADR 0012, ADR 0025): BM25 with its {@code k1}
 * and {@code b}, classic TF-IDF or boolean, and up to two sort levels, each by the score, the
 * document id or a field with doc values, with a selector for multi-valued fields and a place for
 * documents without a value. {@link ScoringForm} edits a copy.
 */
public final class ScoringSettings {

    /** How many sort levels the popup offers, as Luke does. */
    public static final int MAX_LEVELS = 2;

    /** BM25's defaults in hundredths. */
    public static final int DEFAULT_K1 = 120;

    public static final int DEFAULT_B = 75;

    public enum SimilarityKind {
        BM25,
        CLASSIC,
        BOOLEAN
    }

    /**
     * A field that can be sorted by: one with doc values other than binary.
     *
     * @param docValues numeric, sorted numeric, sorted or sorted set
     */
    public record SortableField(String name, DocValuesType docValues) {

        /** Numeric or sorted numeric doc values; otherwise sorted or sorted set. */
        public boolean numeric() {
            return docValues == DocValuesType.NUMERIC || docValues == DocValuesType.SORTED_NUMERIC;
        }

        /** The selectors its doc values take: only {@code MIN} for single-valued ones. */
        public List<SortSelector> selectors() {
            return switch (docValues) {
                case SORTED_NUMERIC -> List.of(SortSelector.MIN, SortSelector.MAX);
                case SORTED_SET -> List.of(SortSelector.values());
                default -> List.of(SortSelector.MIN);
            };
        }
    }

    /** What a sort level sorts by. */
    public sealed interface Target {
        record Score() implements Target {}

        record Doc() implements Target {}

        /** A field of {@link ScoringSettings#fields}, by its index. */
        record Field(int index) implements Target {}
    }

    /** One sort level: what it sorts by and, for a field, how to read it. */
    public record SortLevel(
            Target target, SortType sortType, boolean reverse, SortSelector selector, SortMissing missing) {}

    private SimilarityKind kind = SimilarityKind.BM25;

    /** BM25's {@code k1} and {@code b} in hundredths, so that the popup edits them as whole numbers. */
    private int k1 = DEFAULT_K1;

    private int b = DEFAULT_B;
    private final List<SortableField> fields;

    /** The sort levels; null for none. The second level only with the first. */
    private final SortLevel[] levels = new SortLevel[MAX_LEVELS];

    public SimilarityKind kind() {
        return kind;
    }

    public void setKind(SimilarityKind kind) {
        this.kind = kind;
    }

    public int k1() {
        return k1;
    }

    public void setK1(int k1) {
        this.k1 = k1;
    }

    public int b() {
        return b;
    }

    public void setB(int b) {
        this.b = b;
    }

    public List<SortableField> fields() {
        return fields;
    }

    public SortLevel[] levels() {
        return levels;
    }

    private ScoringSettings(List<SortableField> fields) {
        this.fields = fields;
    }

    /** BM25 with Lucene's defaults, sorted by score. */
    public static ScoringSettings of(List<IndexField> fields) {
        return new ScoringSettings(fields.stream()
                .filter(field ->
                        field.docValuesType() != DocValuesType.NONE && field.docValuesType() != DocValuesType.BINARY)
                .map(field -> new SortableField(field.name(), field.docValuesType()))
                .toList());
    }

    /**
     * The settings that {@code record} holds, with {@code fields} as the fields that can be sorted by
     * (ADR 0143 §3).
     *
     * @throws IllegalArgumentException for a level of a field not in {@code fields}, or more levels than
     *     {@link #MAX_LEVELS}
     */
    public static ScoringSettings of(SearchScoring record, List<SortableField> fields) {
        if (record.levels().size() > MAX_LEVELS) {
            throw new IllegalArgumentException("At most " + MAX_LEVELS + " sort levels, not "
                    + record.levels().size());
        }
        ScoringSettings settings = new ScoringSettings(List.copyOf(fields));
        settings.kind = SimilarityKind.valueOf(record.similarity().name());
        settings.k1 = record.k1();
        settings.b = record.b();
        for (int i = 0; i < record.levels().size(); i++) {
            SearchSortLevel level = record.levels().get(i);
            Target target = switch (level.target()) {
                case SCORE -> new Target.Score();
                case DOC -> new Target.Doc();
                case FIELD -> new Target.Field(fieldIndex(fields, level.field().orElse("")));
            };
            settings.levels[i] =
                    new SortLevel(target, level.sortType(), level.reverse(), level.selector(), level.missing());
        }
        return settings;
    }

    private static int fieldIndex(List<SortableField> fields, String name) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).name().equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Cannot sort by " + ControlChars.escape(name));
    }

    /** The fields that can be sorted by, as the search screen's view carries them. */
    public static List<SortableField> fields(List<SearchSortable> sortable) {
        return sortable.stream()
                .map(field -> new SortableField(field.field(), field.docValues()))
                .toList();
    }

    /** The fields that can be sorted by, with their selectors, as the search screen's view carries them. */
    public List<SearchSortable> sortable() {
        return fields.stream()
                .map(field -> new SearchSortable(field.name(), field.docValues(), field.selectors()))
                .toList();
    }

    /** These settings as a record, as the search screen's view carries them (ADR 0143 §3). */
    public SearchScoring toRecord() {
        List<SearchSortLevel> records = new ArrayList<>();
        for (SortLevel level : levels) {
            if (level == null) {
                continue;
            }
            records.add(
                    switch (level.target()) {
                        case Target.Score _ ->
                            new SearchSortLevel(
                                    SearchSortTarget.SCORE,
                                    (String) null,
                                    level.sortType(),
                                    level.reverse(),
                                    level.selector(),
                                    level.missing());
                        case Target.Doc _ ->
                            new SearchSortLevel(
                                    SearchSortTarget.DOC,
                                    (String) null,
                                    level.sortType(),
                                    level.reverse(),
                                    level.selector(),
                                    level.missing());
                        case Target.Field field ->
                            new SearchSortLevel(
                                    SearchSortTarget.FIELD,
                                    fields.get(field.index()).name(),
                                    level.sortType(),
                                    level.reverse(),
                                    level.selector(),
                                    level.missing());
                    });
        }
        return new SearchScoring(SearchSimilarityKind.valueOf(kind.name()), k1, b, records);
    }

    /** A copy that can be changed without changing this one. */
    public ScoringSettings copy() {
        ScoringSettings copy = new ScoringSettings(fields);
        copy.kind = kind;
        copy.k1 = k1;
        copy.b = b;
        System.arraycopy(levels, 0, copy.levels, 0, MAX_LEVELS);
        return copy;
    }

    /**
     * A copy with the first sort level reversed, as {@code S} on the search screen asks for (ADR
     * 0120); without a sort, the score with the worst hits first.
     */
    public ScoringSettings withFirstLevelReversed() {
        ScoringSettings copy = copy();
        SortLevel first = levels[0];
        copy.levels[0] = first == null
                ? new SortLevel(new Target.Score(), SortType.LONG, true, SortSelector.MIN, SortMissing.DEFAULT)
                : new SortLevel(first.target(), first.sortType(), !first.reverse(), first.selector(), first.missing());
        return copy;
    }

    public Similarity similarity() {
        return switch (kind) {
            case BM25 ->
                new Similarity(
                        Optional.of(new Bm25Similarity(k1 / 100f, b / 100f)), Optional.empty(), Optional.empty());
            case CLASSIC -> new Similarity(Optional.empty(), Optional.of(new ClassicSimilarity()), Optional.empty());
            case BOOLEAN -> new Similarity(Optional.empty(), Optional.empty(), Optional.of(new BooleanSimilarity()));
        };
    }

    /** The sort keys, as {@code startSearch} takes them; empty to sort by score. */
    public List<SortKey> sortKeys() {
        List<SortKey> keys = new ArrayList<>();
        for (SortLevel level : levels) {
            if (level == null) {
                continue;
            }
            keys.add(
                    switch (level.target()) {
                        case Target.Score _ ->
                            new SortKey(
                                    Optional.empty(), Optional.of(new ScoreSort(level.reverse())), Optional.empty());
                        case Target.Doc _ ->
                            new SortKey(Optional.empty(), Optional.empty(), Optional.of(new DocSort(level.reverse())));
                        case Target.Field field ->
                            new SortKey(
                                    Optional.of(new FieldSort(
                                            fields.get(field.index()).name(),
                                            level.sortType(),
                                            level.reverse(),
                                            level.selector(),
                                            level.missing())),
                                    Optional.empty(),
                                    Optional.empty());
                    });
        }
        return keys;
    }

    /** The similarity, unless it is Lucene's default, for the details panel. */
    public Optional<Message> similarityText() {
        return switch (kind) {
            case BM25 ->
                k1 == DEFAULT_K1 && b == DEFAULT_B
                        ? Optional.empty()
                        : Optional.of(Messages.of(
                                "client-similarity-bm25",
                                Arg.text("k1", String.valueOf(k1 / 100)),
                                Arg.text("k1-hundredths", String.format(Locale.ROOT, "%02d", k1 % 100)),
                                Arg.text("b", String.valueOf(b / 100)),
                                Arg.text("b-hundredths", String.format(Locale.ROOT, "%02d", b % 100))));
            case CLASSIC -> Optional.of(Messages.of("client-similarity-classic"));
            case BOOLEAN -> Optional.of(Messages.of("client-similarity-boolean"));
        };
    }

    /**
     * The sort levels, such as {@code tags MAX last ↑ · price DOUBLE ↓ · score}; empty to sort by
     * score. A string sort and the guessed {@code LONG} leave the type out, {@code MIN} and Lucene's
     * missing values are left out too. The score comes best first, or {@code ↑} for the worst first.
     */
    public List<Message> sortText() {
        List<Message> texts = new ArrayList<>();
        for (SortLevel level : levels) {
            if (level == null) {
                continue;
            }
            String arrow = level.reverse() ? "↓" : "↑";
            switch (level.target()) {
                case Target.Score _ ->
                    texts.add(Messages.of(level.reverse() ? "client-sort-score-worst" : "client-sort-score"));
                case Target.Doc _ -> texts.add(Messages.of("client-sort-doc", Arg.text("arrow", arrow)));
                case Target.Field field -> texts.add(fieldText(level, field, arrow));
            }
        }
        return texts;
    }

    /** A level that sorts by a field: its name, and what isn't the default of its type, selector and missing values. */
    private Message fieldText(SortLevel level, Target.Field field, String arrow) {
        StringBuilder extra = new StringBuilder();
        if (level.sortType() != SortType.STRING && level.sortType() != SortType.LONG) {
            extra.append(' ').append(level.sortType().name());
        }
        if (level.selector() != SortSelector.MIN) {
            extra.append(' ').append(level.selector().name());
        }
        String missing = switch (level.missing()) {
            case FIRST -> "first";
            case LAST -> "last";
            case DEFAULT -> "default";
        };
        return Messages.of(
                "client-sort-field",
                Arg.text("field", ControlChars.escape(fields.get(field.index()).name())),
                Arg.text("extra", extra.toString()),
                Arg.text("missing", missing),
                Arg.text("arrow", arrow));
    }

    /** Hundredths as a decimal with two places: {@code 120} is {@code 1.20}. */
    public static String hundredths(int n) {
        return n / 100 + "." + String.format("%02d", n % 100);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ScoringSettings that
                && kind == that.kind
                && k1 == that.k1
                && b == that.b
                && fields.equals(that.fields)
                && Arrays.equals(levels, that.levels);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, k1, b, fields, Arrays.hashCode(levels));
    }
}
