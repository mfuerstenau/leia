package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertErrorKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The plan's side of the doc values a copy derives from indexed fields' terms (ADR 0166): the fields
 * that can be derived, the checks of what is asked, the warnings about the application's writer, and
 * the source segments that derive them. Cheap: it reads the field specs, the term statistics and each
 * field's first term in each segment.
 */
final class DocValuesDerivation {

    /** The first major whose {@code IndexWriter} refuses a field without the doc values the index gave it. */
    private static final int FIXED_SCHEMA_MAJOR = 9;

    private DocValuesDerivation() {}

    /** What {@link #check} found. */
    record Checked(List<ConvertError> errors, List<ConvertWarning> warnings) {}

    /** Whether doc values of {@code kind} can come from terms of {@code encoding}. */
    static boolean fits(ConvertDocValuesKind kind, ConvertTermEncoding encoding) {
        return switch (kind) {
            case SORTED -> encoding == ConvertTermEncoding.TEXT;
            case INT, FLOAT -> encoding != ConvertTermEncoding.TRIE_LONG;
            case LONG, DOUBLE -> encoding != ConvertTermEncoding.TRIE_INT;
        };
    }

    /**
     * The fields of {@code sources} that doc values can be derived from: indexed in some segment, with no
     * doc values in any, in the order they first appear.
     */
    static List<ConvertDerivable> derivable(List<SegmentSource> sources) throws IOException {
        Map<String, Boolean> candidates = new LinkedHashMap<>();
        for (SegmentSource source : sources) {
            for (SegmentSource.FieldSpec spec : source.fields()) {
                boolean fits = spec.docValuesType() == RuntimeIndex.DocValuesType.NONE;
                candidates.merge(spec.name(), fits, Boolean::logicalAnd);
            }
        }
        List<ConvertDerivable> derivable = new ArrayList<>();
        for (Map.Entry<String, Boolean> candidate : candidates.entrySet()) {
            String field = candidate.getKey();
            if (candidate.getValue() && indexed(sources, field)) {
                Map<String, ConvertTermEncoding> encodings = encodings(sources, field);
                ConvertTermEncoding encoding = encodings.isEmpty()
                        ? ConvertTermEncoding.TEXT
                        : encodings.values().iterator().next();
                derivable.add(new ConvertDerivable(field, encoding, values(sources, field, encodings)));
            }
        }
        return List.copyOf(derivable);
    }

    /**
     * The errors and warnings of {@code requests} for a copy by a Lucene of {@code targetMajor}. Each
     * request has at most one error, and warnings only without one.
     */
    static Checked check(List<SegmentSource> sources, List<ConvertDocValues> requests, int targetMajor)
            throws IOException {
        List<ConvertError> errors = new ArrayList<>();
        List<ConvertWarning> warnings = new ArrayList<>();
        Map<String, Integer> written = new HashMap<>();
        for (ConvertDocValues request : requests) {
            written.merge(request.written(), 1, Integer::sum);
        }
        Set<String> twice = new LinkedHashSet<>();
        for (ConvertDocValues request : requests) {
            String field = request.field();
            String into = request.written();
            if (!indexed(sources, field)) {
                errors.add(error(ConvertErrorKind.DOC_VALUES_NOT_INDEXED, field));
                continue;
            }
            if (hasDocValues(sources, field)) {
                errors.add(error(ConvertErrorKind.DOC_VALUES_PRESENT, field));
                continue;
            }
            if (!into.equals(field) && exists(sources, into)) {
                errors.add(error(ConvertErrorKind.DOC_VALUES_NAME_TAKEN, into));
                continue;
            }
            Map<String, ConvertTermEncoding> encodings = encodings(sources, field);
            ConvertError unfit = unfit(request, encodings);
            if (unfit != null) {
                errors.add(unfit);
                continue;
            }
            if (written.getOrDefault(into, 0) > 1) {
                if (twice.add(into)) {
                    errors.add(new ConvertError(
                            ConvertErrorKind.DOC_VALUES_TWICE,
                            Optional.empty(),
                            List.of(into),
                            Optional.empty(),
                            Optional.empty(),
                            Optional.empty(),
                            Optional.empty(),
                            OptionalInt.empty(),
                            OptionalInt.empty()));
                }
                continue;
            }
            switch (values(sources, field, encodings)) {
                case SEVERAL -> warnings.add(warning(ConvertWarningKind.DOC_VALUES_SEVERAL, field));
                case UNKNOWN -> warnings.add(warning(ConvertWarningKind.DOC_VALUES_UNCHECKED, field));
                case SINGLE -> {}
            }
            if (into.equals(field) && targetMajor >= FIXED_SCHEMA_MAJOR) {
                warnings.add(warning(ConvertWarningKind.DOC_VALUES_FIXED_SCHEMA, field));
            } else {
                warnings.add(warning(ConvertWarningKind.DOC_VALUES_LATER_DOCS, into));
            }
        }
        return new Checked(List.copyOf(errors), List.copyOf(warnings));
    }

    /**
     * {@code sources} with the doc values of {@code requests}, which {@link #check} found no error in;
     * {@code sources} themselves without requests.
     *
     * @param tally gets what each field's un-inversion found
     * @param progress gets the terms read; it throws to stop
     */
    static List<SegmentSource> derive(
            List<SegmentSource> sources,
            List<ConvertDocValues> requests,
            DerivingSegment.Tally tally,
            ScanProgress progress) {
        if (requests.isEmpty()) {
            return sources;
        }
        List<DerivingSegment.Derivation> derivations = requests.stream()
                .map(request -> new DerivingSegment.Derivation(request.field(), request.kind(), request.written()))
                .toList();
        return sources.stream()
                .<SegmentSource>map(source -> new DerivingSegment(source, derivations, tally, progress))
                .toList();
    }

    private static @Nullable ConvertError unfit(ConvertDocValues request, Map<String, ConvertTermEncoding> encodings) {
        for (Map.Entry<String, ConvertTermEncoding> segment : encodings.entrySet()) {
            if (!fits(request.kind(), segment.getValue())) {
                return new ConvertError(
                        ConvertErrorKind.DOC_VALUES_KIND,
                        Optional.of(request.field()),
                        List.of(),
                        Optional.of(segment.getKey()),
                        Optional.empty(),
                        Optional.of(segment.getValue().name()),
                        Optional.of(request.kind().name()),
                        OptionalInt.empty(),
                        OptionalInt.empty());
            }
        }
        return null;
    }

    /** Whether a segment indexes {@code field}. */
    private static boolean indexed(List<SegmentSource> sources, String field) {
        return sources.stream()
                .flatMap(source -> source.fields().stream())
                .anyMatch(spec -> spec.name().equals(field) && spec.indexOptions() != RuntimeIndex.IndexOptions.NONE);
    }

    /** Whether a segment has doc values for {@code field}. */
    private static boolean hasDocValues(List<SegmentSource> sources, String field) {
        return sources.stream()
                .flatMap(source -> source.fields().stream())
                .anyMatch(spec -> spec.name().equals(field) && spec.docValuesType() != RuntimeIndex.DocValuesType.NONE);
    }

    /** Whether a segment has {@code field}, in any role. */
    private static boolean exists(List<SegmentSource> sources, String field) {
        return sources.stream()
                .flatMap(source -> source.fields().stream())
                .anyMatch(spec -> spec.name().equals(field));
    }

    /** The encoding of {@code field}'s terms by segment, for the segments that have terms of it. */
    private static Map<String, ConvertTermEncoding> encodings(List<SegmentSource> sources, String field)
            throws IOException {
        Map<String, ConvertTermEncoding> encodings = new LinkedHashMap<>();
        for (SegmentSource source : sources) {
            SegmentSource.TermsCursor terms = source.terms(field);
            byte[] first = terms == null ? null : terms.next();
            if (first != null) {
                encodings.put(source.name(), TrieTerms.encoding(first));
            }
        }
        return encodings;
    }

    /**
     * How many terms {@code field} has in a document: several if a segment's statistics say so, unknown
     * if a segment keeps none or holds trie terms, whose lower precisions count too, else single.
     */
    private static ConvertTermValues values(
            List<SegmentSource> sources, String field, Map<String, ConvertTermEncoding> encodings) throws IOException {
        ConvertTermValues values = ConvertTermValues.SINGLE;
        for (SegmentSource source : sources) {
            ConvertTermEncoding encoding = encodings.get(source.name());
            if (encoding == null) {
                continue;
            }
            RuntimeIndex.TermStats stats = source.termStats(field);
            if (stats != null && encoding == ConvertTermEncoding.TEXT && stats.sumDocFreq() > stats.docCount()) {
                return ConvertTermValues.SEVERAL;
            }
            if (stats == null || encoding != ConvertTermEncoding.TEXT) {
                values = ConvertTermValues.UNKNOWN;
            }
        }
        return values;
    }

    private static ConvertError error(ConvertErrorKind kind, String field) {
        return new ConvertError(
                kind,
                Optional.of(field),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty());
    }

    private static ConvertWarning warning(ConvertWarningKind kind, String field) {
        return new ConvertWarning(kind, Optional.of(field), OptionalInt.empty());
    }
}
