package io.github.mfuerstenau.leia.runtime;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Predicate;

/**
 * What the live documents of some segments hold, as sorted lines, numbered as a copy of them numbers
 * them (ADR 0134): through the runtime interface alone, so that an index read by one runtime can be
 * compared with its copy read by another.
 */
public final class SourceComparison {

    private SourceComparison() {}

    /** What to compare. */
    public record Options(boolean norms, Predicate<String> fields) {

        /** Everything but the norms, which a copy recomputes for an old index. */
        public static Options withoutNorms() {
            return new Options(false, _ -> true);
        }

        public static Options all() {
            return new Options(true, _ -> true);
        }
    }

    /** The segments of {@code copy}, in order. */
    public static List<SegmentSource> segments(Copy copy) throws IOException {
        List<SegmentSource> segments = new ArrayList<>();
        for (int i = 0; i < copy.segments(); i++) {
            segments.add(copy.segment(i));
        }
        return segments;
    }

    /** What the live documents of {@code segments} hold, as sorted lines. */
    public static List<String> describe(List<SegmentSource> segments, Options options) throws IOException {
        List<String> lines = new ArrayList<>();
        int newDoc = 0;
        for (SegmentSource segment : segments) {
            int[] map = new int[segment.maxDoc()];
            boolean[] deleted = new boolean[segment.maxDoc()];
            for (int doc : segment.deletedDocs()) {
                deleted[doc] = true;
            }
            for (int doc = 0; doc < map.length; doc++) {
                map[doc] = deleted[doc] ? -1 : newDoc++;
            }
            for (int doc = 0; doc < map.length; doc++) {
                if (map[doc] >= 0) {
                    stored(segment, doc, map[doc], lines, options);
                    termVectors(segment, doc, map[doc], lines, options);
                }
            }
            for (FieldSpec field : segment.fields()) {
                if (!options.fields().test(field.name())) {
                    continue;
                }
                if (field.indexOptions() != IndexOptions.NONE) {
                    postings(segment, field, map, lines);
                    if (options.norms() && field.hasNorms()) {
                        numbers("norm", field.name(), segment.norms(field.name()), map, lines);
                    }
                }
                docValues(segment, field, map, lines);
                if (field.pointDimensionCount() > 0) {
                    SegmentSource.PointsSource points = segment.points(field.name());
                    if (points != null) {
                        points.visit((doc, value) -> {
                            if (map[doc] >= 0) {
                                lines.add("point " + field.name() + " " + map[doc] + " " + hex(value));
                            }
                        });
                    }
                }
                if (field.vectors() != null) {
                    SegmentSource.VectorCursor vectors = segment.vectors(field.name());
                    if (vectors != null) {
                        for (int doc = vectors.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = vectors.nextDoc()) {
                            if (map[doc] >= 0) {
                                lines.add("vector " + field.name() + " " + map[doc] + " "
                                        + switch (vectors.vectorValue()) {
                                            case RuntimeIndex.Vector.Floats f -> Arrays.toString(f.values());
                                            case RuntimeIndex.Vector.Bytes b -> hex(b.values());
                                        });
                            }
                        }
                    }
                }
            }
        }
        lines.sort(null);
        return lines;
    }

    private static void stored(SegmentSource segment, int doc, int newDoc, List<String> lines, Options options)
            throws IOException {
        List<String> values = new ArrayList<>();
        segment.storedFields(doc, (field, value) -> {
            if (options.fields().test(field)) {
                values.add(field + "="
                        + switch (value) {
                            case RuntimeIndex.StoredValue.Text t -> t.text();
                            case RuntimeIndex.StoredValue.Binary b -> "bytes:" + hex(b.bytes());
                            case RuntimeIndex.StoredValue.Numeric n ->
                                n.number().getClass().getSimpleName() + ":" + n.number();
                        });
            }
        });
        lines.add("stored " + newDoc + " " + values);
    }

    private static void termVectors(SegmentSource segment, int doc, int newDoc, List<String> lines, Options options)
            throws IOException {
        for (SegmentSource.TermVectorField field : segment.termVectors(doc)) {
            if (!options.fields().test(field.field())) {
                continue;
            }
            for (Documents.VectorTerm term : field.terms()) {
                StringBuilder out = new StringBuilder(
                        "tv " + newDoc + " " + field.field() + " " + hex(term.term()) + " freq " + term.freq());
                for (Documents.Position at : term.positions()) {
                    out.append(" @").append(field.positions() ? at.position() : null);
                    if (field.offsets()) {
                        out.append('[')
                                .append(at.startOffset())
                                .append(',')
                                .append(at.endOffset())
                                .append(']');
                    }
                    if (field.payloads() && at.payload() != null && at.payload().length > 0) {
                        out.append(" p").append(hex(at.payload()));
                    }
                }
                lines.add(out.toString());
            }
        }
    }

    private static void postings(SegmentSource segment, FieldSpec field, int[] map, List<String> lines)
            throws IOException {
        SegmentSource.TermsCursor terms = segment.terms(field.name());
        if (terms == null) {
            return;
        }
        boolean freqs = field.indexOptions().compareTo(IndexOptions.DOCS_AND_FREQS) >= 0;
        boolean positions = field.indexOptions().compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
        boolean offsets = field.indexOptions() == IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS;
        for (byte[] term = terms.next(); term != null; term = terms.next()) {
            SegmentSource.PostingsCursor postings = terms.postings();
            for (int doc = postings.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = postings.nextDoc()) {
                StringBuilder out = new StringBuilder();
                if (freqs) {
                    out.append(" freq ").append(postings.freq());
                }
                if (positions) {
                    for (int i = 0; i < postings.freq(); i++) {
                        out.append(" @").append(postings.nextPosition());
                        if (offsets) {
                            out.append('[')
                                    .append(postings.startOffset())
                                    .append(',')
                                    .append(postings.endOffset())
                                    .append(']');
                        }
                        byte[] payload = field.hasPayloads() ? postings.payload() : null;
                        if (payload != null && payload.length > 0) {
                            out.append(" p").append(hex(payload));
                        }
                    }
                }
                if (map[doc] >= 0) {
                    lines.add("posting " + field.name() + " " + hex(term) + " " + map[doc] + out);
                }
            }
        }
    }

    private static void docValues(SegmentSource segment, FieldSpec field, int[] map, List<String> lines)
            throws IOException {
        String name = field.name();
        switch (field.docValuesType()) {
            case NUMERIC -> numbers("numeric", name, segment.numericDocValues(name), map, lines);
            case BINARY -> {
                SegmentSource.BinaryCursor values = segment.binaryDocValues(name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        if (map[doc] >= 0) {
                            lines.add("binary " + name + " " + map[doc] + " " + hex(values.binaryValue()));
                        }
                    }
                }
            }
            case SORTED -> {
                SegmentSource.SortedCursor values = segment.sortedDocValues(name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        if (map[doc] >= 0) {
                            lines.add(
                                    "sorted " + name + " " + map[doc] + " " + hex(values.lookupOrd(values.ordValue())));
                        }
                    }
                }
            }
            case SORTED_SET -> {
                SegmentSource.SortedSetCursor values = segment.sortedSetDocValues(name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        List<String> all = new ArrayList<>();
                        for (long ord : values.ords()) {
                            all.add(hex(values.lookupOrd(ord)));
                        }
                        if (map[doc] >= 0) {
                            lines.add("sortedSet " + name + " " + map[doc] + " " + all);
                        }
                    }
                }
            }
            case SORTED_NUMERIC -> {
                SegmentSource.SortedNumericCursor values = segment.sortedNumericDocValues(name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        long[] all = values.values();
                        if (map[doc] >= 0) {
                            lines.add("sortedNumeric " + name + " " + map[doc] + " " + Arrays.toString(all));
                        }
                    }
                }
            }
            case NONE -> {
                // No doc values.
            }
        }
    }

    private static void numbers(
            String kind,
            String field,
            SegmentSource.@org.jspecify.annotations.Nullable NumericCursor values,
            int[] map,
            List<String> lines)
            throws IOException {
        if (values == null) {
            return;
        }
        for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
            if (map[doc] >= 0) {
                lines.add(kind + " " + field + " " + map[doc] + " " + values.longValue());
            }
        }
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
