package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/**
 * A source segment with doc values derived from some of its fields' terms (ADR 0166). Its fields are the
 * source's, a derived field's spec given the doc values, or, under a new name, a field of the doc values
 * alone added after them; every other read is the source's. A writer's bridge asks for a field's doc
 * values more than once, field after field, so it keeps the last field it derived and forgets the one
 * before.
 */
final class DerivingSegment implements SegmentSource {

    /**
     * Doc values to derive.
     *
     * @param field the indexed field whose terms they come from
     * @param kind what they are
     * @param into the field they are written under, {@code field} itself or a new one
     */
    record Derivation(String field, ConvertDocValuesKind kind, String into) {

        RuntimeIndex.DocValuesType type() {
            return kind == ConvertDocValuesKind.SORTED
                    ? RuntimeIndex.DocValuesType.SORTED
                    : RuntimeIndex.DocValuesType.NUMERIC;
        }
    }

    /** What the segments derived, summed by the field written. */
    static final class Tally {
        private final Map<String, TermValues.Counts> counts = new LinkedHashMap<>();

        synchronized void add(String field, TermValues.Counts more) {
            counts.merge(field, more, TermValues.Counts::plus);
        }

        /** What was derived for {@code field}; none if nothing was. */
        synchronized TermValues.Counts counts(String field) {
            return counts.getOrDefault(field, TermValues.Counts.NONE);
        }
    }

    private final SegmentSource source;
    private final Map<String, Derivation> byInto = new LinkedHashMap<>();
    private final List<FieldSpec> fields;
    private final Tally tally;
    private final ScanProgress progress;
    private final Set<String> counted = new HashSet<>();
    private @Nullable String cachedField;
    private TermValues.@Nullable Sorted cachedSorted;
    private TermValues.@Nullable Numbers cachedNumbers;

    /**
     * @param derivations the doc values to derive; those of a field this segment doesn't index are left
     *     out
     * @param tally gets what each field's un-inversion found, once per field
     * @param progress gets the terms read; it throws to stop
     */
    DerivingSegment(SegmentSource source, List<Derivation> derivations, Tally tally, ScanProgress progress) {
        this.source = source;
        this.tally = tally;
        this.progress = progress;
        Map<String, FieldSpec> indexed = new LinkedHashMap<>();
        for (FieldSpec spec : source.fields()) {
            if (spec.indexOptions() != RuntimeIndex.IndexOptions.NONE) {
                indexed.put(spec.name(), spec);
            }
        }
        for (Derivation derivation : derivations) {
            if (indexed.containsKey(derivation.field())) {
                byInto.put(derivation.into(), derivation);
            }
        }
        this.fields = fields(source.fields(), byInto);
    }

    private static List<FieldSpec> fields(List<FieldSpec> sourceFields, Map<String, Derivation> byInto) {
        List<FieldSpec> fields = new ArrayList<>();
        int next = 0;
        for (FieldSpec spec : sourceFields) {
            Derivation same = byInto.get(spec.name());
            fields.add(same == null ? spec : withDocValues(spec, same.type()));
            next = Math.max(next, spec.number() + 1);
        }
        for (Derivation derivation : byInto.values()) {
            if (!derivation.into().equals(derivation.field())) {
                fields.add(new FieldSpec(
                        derivation.into(),
                        next++,
                        RuntimeIndex.IndexOptions.NONE,
                        false,
                        false,
                        false,
                        derivation.type()));
            }
        }
        return List.copyOf(fields);
    }

    private static FieldSpec withDocValues(FieldSpec spec, RuntimeIndex.DocValuesType type) {
        return new FieldSpec(
                spec.name(),
                spec.number(),
                spec.indexOptions(),
                spec.hasNorms(),
                spec.hasPayloads(),
                spec.hasTermVectors(),
                type,
                spec.pointDimensionCount(),
                spec.pointIndexDimensionCount(),
                spec.pointNumBytes(),
                spec.vectors(),
                spec.softDeletes(),
                spec.parent());
    }

    @Override
    public List<FieldSpec> fields() {
        return fields;
    }

    @Override
    public @Nullable SortedCursor sortedDocValues(String field) throws IOException {
        Derivation derivation = byInto.get(field);
        if (derivation == null) {
            return source.sortedDocValues(field);
        }
        if (derivation.kind() != ConvertDocValuesKind.SORTED) {
            return null;
        }
        TermValues.Sorted values = field.equals(cachedField) ? cachedSorted : null;
        if (values == null) {
            values = TermValues.sorted(source, derivation.field(), progress);
            remember(field, values.counts());
            cachedSorted = values;
            cachedNumbers = null;
        }
        return values.cursor();
    }

    @Override
    public @Nullable NumericCursor numericDocValues(String field) throws IOException {
        Derivation derivation = byInto.get(field);
        if (derivation == null) {
            return source.numericDocValues(field);
        }
        if (derivation.kind() == ConvertDocValuesKind.SORTED) {
            return null;
        }
        TermValues.Numbers values = field.equals(cachedField) ? cachedNumbers : null;
        if (values == null) {
            values = TermValues.numbers(source, derivation.field(), derivation.kind(), progress);
            remember(field, values.counts());
            cachedNumbers = values;
            cachedSorted = null;
        }
        return values.cursor();
    }

    /** Makes {@code field} the one derived last, and counts it the first time. */
    private void remember(String field, TermValues.Counts counts) {
        cachedField = field;
        if (counted.add(field)) {
            tally.add(field, counts);
        }
    }

    @Override
    public String name() {
        return source.name();
    }

    @Override
    public String luceneVersion() {
        return source.luceneVersion();
    }

    @Override
    public int maxDoc() {
        return source.maxDoc();
    }

    @Override
    public int[] deletedDocs() throws IOException {
        return source.deletedDocs();
    }

    @Override
    public List<SortSpec> indexSort() {
        return source.indexSort();
    }

    @Override
    public Map<String, String> diagnostics() {
        return source.diagnostics();
    }

    @Override
    public RuntimeIndex.@Nullable TermStats termStats(String field) throws IOException {
        return source.termStats(field);
    }

    @Override
    public @Nullable TermsCursor terms(String field) throws IOException {
        return source.terms(field);
    }

    @Override
    public @Nullable NumericCursor norms(String field) throws IOException {
        return source.norms(field);
    }

    @Override
    public @Nullable BinaryCursor binaryDocValues(String field) throws IOException {
        return source.binaryDocValues(field);
    }

    @Override
    public @Nullable SortedSetCursor sortedSetDocValues(String field) throws IOException {
        return source.sortedSetDocValues(field);
    }

    @Override
    public @Nullable SortedNumericCursor sortedNumericDocValues(String field) throws IOException {
        return source.sortedNumericDocValues(field);
    }

    @Override
    public @Nullable PointsSource points(String field) throws IOException {
        return source.points(field);
    }

    @Override
    public @Nullable VectorCursor vectors(String field) throws IOException {
        return source.vectors(field);
    }

    @Override
    public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException {
        source.storedFields(doc, sink);
    }

    @Override
    public List<TermVectorField> termVectors(int doc) throws IOException {
        return source.termVectors(doc);
    }
}
