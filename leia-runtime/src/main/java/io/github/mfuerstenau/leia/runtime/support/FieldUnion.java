package io.github.mfuerstenau.leia.runtime.support;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.VectorFormat;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortSpec;
import io.github.mfuerstenau.leia.runtime.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Makes the fields of several segments one schema, as a {@link Writer} writes them (ADR 0134 §4).
 * Lucene 9 and later refuse a field whose schema differs between segments, while an older index may
 * have indexed a field with positions in one segment and without in the next.
 *
 * <ul>
 *   <li>Fields are numbered anew, in the order they first appear, segment by segment.
 *   <li>The index options are the least of those of the segments that index the field; a segment
 *       that indexes more loses it, which is a {@link Writer.Change}.
 *   <li>Norms stay only if every segment that indexes the field has them.
 *   <li>Payloads and term vectors stay if any segment has them, payloads only with positions.
 *   <li>Doc values of two types, points or vectors of two shapes, two soft-deletes or parent fields
 *       and two index sorts are errors. A segment without the index sort is sorted on write.
 * </ul>
 */
public final class FieldUnion {

    private FieldUnion() {}

    /** The fields and index sort of a segment. */
    public record Segment(String name, List<FieldSpec> fields, List<SortSpec> indexSort) {

        /** What {@code source} says of its fields and sort. */
        public static Segment of(SegmentSource source) {
            return new Segment(source.name(), source.fields(), source.indexSort());
        }
    }

    /** The plan of {@code sources}, without warnings of a particular writer. */
    public static Writer.Plan planSources(List<SegmentSource> sources) {
        return plan(sources.stream().map(Segment::of).toList());
    }

    /** The plan of {@code segments}, without warnings of a particular writer. */
    public static Writer.Plan plan(List<Segment> segments) {
        Map<String, List<Occurrence>> byName = new LinkedHashMap<>();
        for (Segment segment : segments) {
            for (FieldSpec field : segment.fields()) {
                byName.computeIfAbsent(field.name(), _ -> new ArrayList<>()).add(new Occurrence(segment.name(), field));
            }
        }
        List<FieldSpec> fields = new ArrayList<>();
        List<Writer.Change> changes = new ArrayList<>();
        List<Writer.PlanError> errors = new ArrayList<>();
        for (Map.Entry<String, List<Occurrence>> entry : byName.entrySet()) {
            fields.add(union(entry.getKey(), fields.size(), entry.getValue(), changes, errors));
        }
        single(fields, FieldSpec::softDeletes, Writer.PlanErrorKind.TWO_SOFT_DELETES_FIELDS, errors);
        single(fields, FieldSpec::parent, Writer.PlanErrorKind.TWO_PARENT_FIELDS, errors);
        List<Writer.Warning> warnings = new ArrayList<>();
        List<SortSpec> indexSort = indexSort(segments, warnings, errors);
        return new Writer.Plan(
                List.copyOf(fields), indexSort, List.copyOf(changes), List.copyOf(warnings), List.copyOf(errors));
    }

    private record Occurrence(String segment, FieldSpec field) {}

    private static FieldSpec union(
            String name,
            int number,
            List<Occurrence> occurrences,
            List<Writer.Change> changes,
            List<Writer.PlanError> errors) {
        List<Occurrence> indexed = occurrences.stream()
                .filter(o -> o.field().indexOptions() != IndexOptions.NONE)
                .toList();
        Occurrence least = indexed.stream()
                .min((a, b) -> a.field().indexOptions().compareTo(b.field().indexOptions()))
                .orElse(null);
        IndexOptions options = least == null ? IndexOptions.NONE : least.field().indexOptions();
        boolean positions = options.compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
        for (Occurrence o : indexed) {
            if (least != null && o.field().indexOptions().compareTo(options) > 0) {
                changes.add(Writer.Change.postings(
                        name, o.segment(), least.segment(), dropped(o.field(), options), options));
            }
        }
        Occurrence omits =
                indexed.stream().filter(o -> !o.field().hasNorms()).findFirst().orElse(null);
        boolean norms = !indexed.isEmpty() && omits == null;
        if (omits != null) {
            for (Occurrence o : indexed) {
                if (o.field().hasNorms()) {
                    changes.add(Writer.Change.norms(name, o.segment(), omits.segment()));
                }
            }
        }
        boolean payloads = positions && indexed.stream().anyMatch(o -> o.field().hasPayloads());
        boolean termVectors = !indexed.isEmpty()
                && occurrences.stream().anyMatch(o -> o.field().hasTermVectors());
        DocValuesType docValues = agree(
                name,
                occurrences,
                o -> o.docValuesType() == DocValuesType.NONE ? null : o.docValuesType(),
                Writer.PlanErrorKind.DOC_VALUES_DIFFER,
                DocValuesType::name,
                errors);
        PointShape points = agree(
                name,
                occurrences,
                o -> o.pointDimensionCount() == 0
                        ? null
                        : new PointShape(o.pointDimensionCount(), o.pointIndexDimensionCount(), o.pointNumBytes()),
                Writer.PlanErrorKind.POINTS_DIFFER,
                PointShape::toString,
                errors);
        VectorFormat vectors = agree(
                name,
                occurrences,
                FieldSpec::vectors,
                Writer.PlanErrorKind.VECTORS_DIFFER,
                format -> format.dimension() + " " + format.encoding() + " " + format.similarity(),
                errors);
        return new FieldSpec(
                name,
                number,
                options,
                norms,
                payloads,
                termVectors,
                docValues == null ? DocValuesType.NONE : docValues,
                points == null ? 0 : points.dimensions(),
                points == null ? 0 : points.indexDimensions(),
                points == null ? 0 : points.bytes(),
                vectors,
                occurrences.stream().anyMatch(o -> o.field().softDeletes()),
                occurrences.stream().anyMatch(o -> o.field().parent()));
    }

    private record PointShape(int dimensions, int indexDimensions, int bytes) {
        /** Dimensions × bytes, such as {@code 2×4}, and {@code /1} when fewer are indexed. */
        @Override
        public String toString() {
            String shape = dimensions + "×" + bytes;
            return indexDimensions == dimensions ? shape : shape + "/" + indexDimensions;
        }
    }

    /** What the segments that have a property of the field say of it, the first; {@code kind} if two differ. */
    private static <T> @Nullable T agree(
            String name,
            List<Occurrence> occurrences,
            Function<FieldSpec, @Nullable T> property,
            Writer.PlanErrorKind kind,
            Function<T, String> describe,
            List<Writer.PlanError> errors) {
        T first = null;
        String firstSegment = "";
        for (Occurrence o : occurrences) {
            T value = property.apply(o.field());
            if (value == null) {
                continue;
            }
            if (first == null) {
                first = value;
                firstSegment = o.segment();
            } else if (!first.equals(value)) {
                errors.add(Writer.PlanError.differ(
                        kind, name, describe.apply(first), firstSegment, describe.apply(value), o.segment()));
                break;
            }
        }
        return first;
    }

    /** What a segment that indexes {@code field} loses when its postings hold only {@code options}. */
    private static List<Writer.Part> dropped(FieldSpec field, IndexOptions options) {
        IndexOptions from = field.indexOptions();
        List<Writer.Part> parts = new ArrayList<>();
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS)) {
            parts.add(Writer.Part.FREQS);
        }
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)) {
            parts.add(Writer.Part.POSITIONS);
        }
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS)) {
            parts.add(Writer.Part.OFFSETS);
        }
        if (field.hasPayloads() && lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)) {
            parts.add(Writer.Part.PAYLOADS);
        }
        return parts;
    }

    private static boolean lost(IndexOptions from, IndexOptions to, IndexOptions level) {
        return from.compareTo(level) >= 0 && to.compareTo(level) < 0;
    }

    /** An error of {@code kind} if more than one field has {@code flag}. */
    private static void single(
            List<FieldSpec> fields,
            Predicate<FieldSpec> flag,
            Writer.PlanErrorKind kind,
            List<Writer.PlanError> errors) {
        List<String> names = fields.stream().filter(flag).map(FieldSpec::name).toList();
        if (names.size() > 1) {
            errors.add(Writer.PlanError.twoFields(kind, names));
        }
    }

    private static List<SortSpec> indexSort(
            List<Segment> segments, List<Writer.Warning> warnings, List<Writer.PlanError> errors) {
        Segment sorted = segments.stream()
                .filter(s -> !s.indexSort().isEmpty())
                .findFirst()
                .orElse(null);
        if (sorted == null) {
            return List.of();
        }
        Set<String> unsorted = new LinkedHashSet<>();
        for (Segment segment : segments) {
            if (segment.indexSort().isEmpty()) {
                unsorted.add(segment.name());
            } else if (!Objects.equals(segment.indexSort(), sorted.indexSort())) {
                errors.add(Writer.PlanError.indexSortDiffers(
                        sortText(sorted.indexSort()), sorted.name(), sortText(segment.indexSort()), segment.name()));
                return List.of();
            }
        }
        for (String segment : unsorted) {
            warnings.add(new Writer.Warning(Writer.WarningKind.UNSORTED_SEGMENT, segment));
        }
        return sorted.indexSort();
    }

    /**
     * An index sort in Lucene's notation, such as {@code <long: "id">!} for a reverse sort, with its
     * selector, missing value and {@code missingLast} where they aren't the default; its fields
     * joined by {@code ,}.
     */
    static String sortText(List<SortSpec> sort) {
        return sort.stream().map(FieldUnion::sortText).collect(Collectors.joining(","));
    }

    private static String sortText(SortSpec spec) {
        StringBuilder text = new StringBuilder()
                .append('<')
                .append(spec.type().name().toLowerCase(Locale.ROOT))
                .append(": \"")
                .append(spec.field())
                .append("\">");
        if (spec.reverse()) {
            text.append('!');
        }
        if (spec.selector() != SegmentSource.Selector.NONE) {
            text.append(" selector=").append(spec.selector().name());
        }
        if (spec.missing() != null) {
            text.append(" missing=").append(spec.missing());
        }
        if (spec.missingLast()) {
            text.append(" missingLast");
        }
        return text.toString();
    }
}
