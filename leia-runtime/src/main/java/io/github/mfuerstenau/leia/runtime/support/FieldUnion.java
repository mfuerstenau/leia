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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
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
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, List<Occurrence>> entry : byName.entrySet()) {
            fields.add(union(entry.getKey(), fields.size(), entry.getValue(), changes, errors));
        }
        single(fields, FieldSpec::softDeletes, "soft-deletes", errors);
        single(fields, FieldSpec::parent, "parent", errors);
        List<String> warnings = new ArrayList<>();
        List<SortSpec> indexSort = indexSort(segments, warnings, errors);
        return new Writer.Plan(
                List.copyOf(fields), indexSort, List.copyOf(changes), List.copyOf(warnings), List.copyOf(errors));
    }

    private record Occurrence(String segment, FieldSpec field) {}

    private static FieldSpec union(
            String name, int number, List<Occurrence> occurrences, List<Writer.Change> changes, List<String> errors) {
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
                changes.add(new Writer.Change(
                        name,
                        dropped(o.field(), options) + " dropped in " + o.segment() + " (only " + what(options) + " in "
                                + least.segment() + ")"));
            }
        }
        Occurrence omits =
                indexed.stream().filter(o -> !o.field().hasNorms()).findFirst().orElse(null);
        boolean norms = !indexed.isEmpty() && omits == null;
        if (omits != null) {
            for (Occurrence o : indexed) {
                if (o.field().hasNorms()) {
                    changes.add(new Writer.Change(
                            name, "norms dropped in " + o.segment() + " (omitted in " + omits.segment() + ")"));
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
                "doc values",
                DocValuesType::name,
                errors);
        PointShape points = agree(
                name,
                occurrences,
                o -> o.pointDimensionCount() == 0
                        ? null
                        : new PointShape(o.pointDimensionCount(), o.pointIndexDimensionCount(), o.pointNumBytes()),
                "points",
                PointShape::toString,
                errors);
        VectorFormat vectors = agree(
                name,
                occurrences,
                FieldSpec::vectors,
                "vectors of",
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
        @Override
        public String toString() {
            String shape = dimensions + "×" + bytes + " bytes";
            return indexDimensions == dimensions ? shape : shape + ", " + indexDimensions + " indexed";
        }
    }

    /** What the segments that have a property of the field say of it, the first; an error if two differ. */
    private static <T> @Nullable T agree(
            String name,
            List<Occurrence> occurrences,
            Function<FieldSpec, @Nullable T> property,
            String kind,
            Function<T, String> describe,
            List<String> errors) {
        T first = null;
        String firstSegment = null;
        for (Occurrence o : occurrences) {
            T value = property.apply(o.field());
            if (value == null) {
                continue;
            }
            if (first == null) {
                first = value;
                firstSegment = o.segment();
            } else if (!first.equals(value)) {
                errors.add(name + ": " + kind + " " + describe.apply(first) + " in " + firstSegment + " but "
                        + describe.apply(value) + " in " + o.segment());
                break;
            }
        }
        return first;
    }

    /** What a segment that indexes {@code field} loses when its postings hold only {@code options}. */
    private static String dropped(FieldSpec field, IndexOptions options) {
        IndexOptions from = field.indexOptions();
        List<String> parts = new ArrayList<>();
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS)) {
            parts.add("freqs");
        }
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)) {
            parts.add("positions");
        }
        if (lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS)) {
            parts.add("offsets");
        }
        if (field.hasPayloads() && lost(from, options, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)) {
            parts.add("payloads");
        }
        return words(parts);
    }

    private static boolean lost(IndexOptions from, IndexOptions to, IndexOptions level) {
        return from.compareTo(level) >= 0 && to.compareTo(level) < 0;
    }

    private static String what(IndexOptions options) {
        return switch (options) {
            case DOCS -> "docs";
            case DOCS_AND_FREQS -> "freqs";
            case DOCS_AND_FREQS_AND_POSITIONS -> "positions";
            case NONE, DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> options.name();
        };
    }

    /** {@code a}, {@code a and b}, {@code a, b and c}. */
    private static String words(List<String> parts) {
        if (parts.size() <= 1) {
            return String.join("", parts);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    /** An error if more than one field has {@code flag}. */
    private static void single(List<FieldSpec> fields, Predicate<FieldSpec> flag, String what, List<String> errors) {
        List<String> names = fields.stream().filter(flag).map(FieldSpec::name).toList();
        if (names.size() > 1) {
            errors.add("two " + what + " fields: " + words(names));
        }
    }

    private static List<SortSpec> indexSort(List<Segment> segments, List<String> warnings, List<String> errors) {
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
                errors.add("index sort " + sorted.indexSort() + " in " + sorted.name() + " but " + segment.indexSort()
                        + " in " + segment.name());
                return List.of();
            }
        }
        for (String segment : unsorted) {
            warnings.add(segment + " isn't sorted by the index sort and is sorted on write");
        }
        return sorted.indexSort();
    }
}
