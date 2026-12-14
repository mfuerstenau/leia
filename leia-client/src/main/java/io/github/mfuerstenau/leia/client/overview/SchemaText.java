package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertError;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * How the overview words where the schema differs across segments (ADR 0160), as messages (ADR
 * 0155 §6), from the converter's records: a field's changes grouped by what they say, with their
 * segments listed, and what isn't one field's as the index's.
 */
public final class SchemaText {

    /** How many segments a finding lists before it says how many more there are. */
    static final int SEGMENTS_SHOWN = 3;

    private SchemaText() {}

    /**
     * The findings.
     *
     * @param fields each field's findings, by name, in the order the fields first differ
     * @param index what isn't one field's: two index sorts, unsorted segments, two soft-deletes or
     *     parent fields
     */
    public record Words(Map<String, List<Message>> fields, List<Message> index) {

        public Words {
            fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
            index = List.copyOf(index);
        }

        /** How many fields differ. */
        public int count() {
            return fields.size();
        }

        /** The findings of {@code field}; none if it agrees. */
        public List<Message> field(String field) {
            return fields.getOrDefault(field, List.of());
        }
    }

    /** The findings of {@code result}, for the index opened at {@code path}. */
    public static Words of(GetSchemaDifferencesResult result, String path) {
        boolean several = result.indexes().size() > 1;
        Map<String, List<Message>> fields = new LinkedHashMap<>();
        List<Message> index = new ArrayList<>();
        for (IndexSchemaDifferences differences : result.indexes()) {
            String dir = several ? relative(path, differences.path()) : null;
            Words words = of(differences, dir == null ? "" : dir + "/", dir);
            words.fields()
                    .forEach((field, found) -> fields.computeIfAbsent(field, _ -> new ArrayList<>())
                            .addAll(found));
            index.addAll(words.index());
        }
        return new Words(fields, index);
    }

    /** {@code dir} relative to {@code path}, as {@code /} separates it; itself if it isn't below. */
    static String relative(String path, String dir) {
        try {
            Path base = Path.of(path);
            Path child = Path.of(dir);
            if (!child.startsWith(base) || child.equals(base)) {
                return dir;
            }
            List<String> names = new ArrayList<>();
            base.relativize(child).forEach(name -> names.add(name.toString()));
            return String.join("/", names);
        } catch (InvalidPathException _) {
            return dir;
        }
    }

    /** A group of changes that say the same of a field, but of other segments. */
    private record Group(ConvertChangeKind kind, List<ConvertPart> dropped, IndexOptions kept, String other) {}

    private static Words of(IndexSchemaDifferences differences, String prefix, @Nullable String dir) {
        Map<String, Map<Group, List<String>>> changes = new LinkedHashMap<>();
        for (ConvertChange change : differences.changes()) {
            Group group = new Group(change.kind(), change.dropped(), change.kept(), change.other());
            changes.computeIfAbsent(change.field(), _ -> new LinkedHashMap<>())
                    .computeIfAbsent(group, _ -> new ArrayList<>())
                    .add(change.segment());
        }
        Map<String, List<Message>> fields = new LinkedHashMap<>();
        changes.forEach((field, groups) -> {
            List<Message> found = fields.computeIfAbsent(field, _ -> new ArrayList<>());
            // The postings before the norms, each in the order the segments first lose them.
            groups.forEach((group, segments) -> {
                if (group.kind() == ConvertChangeKind.POSTINGS) {
                    found.add(postings(group, segments, prefix));
                }
            });
            groups.forEach((group, segments) -> {
                if (group.kind() == ConvertChangeKind.NORMS) {
                    List<Arg> args = new ArrayList<>(segments(segments, prefix));
                    args.add(Arg.text("other", prefix + group.other()));
                    found.add(Messages.of("client-schema-norms", args));
                }
            });
        });
        List<Message> index = new ArrayList<>();
        for (ConvertError error : differences.errors()) {
            Message message = error(error, prefix, dir);
            if (error.field().isPresent()) {
                fields.computeIfAbsent(error.field().get(), _ -> new ArrayList<>())
                        .add(message);
            } else {
                index.add(message);
            }
        }
        List<String> unsorted = differences.warnings().stream()
                .filter(warning -> warning.kind() == ConvertWarningKind.UNSORTED_SEGMENT)
                .map(ConvertWarning::subject)
                .flatMap(Optional::stream)
                .toList();
        if (!unsorted.isEmpty()) {
            index.add(Messages.of("client-schema-unsorted", segments(unsorted, prefix)));
        }
        return new Words(fields, index);
    }

    private static Message postings(Group group, List<String> segments, String prefix) {
        List<Arg> args = new ArrayList<>();
        args.add(Arg.text(
                "dropped",
                group.dropped().stream()
                        .map(part -> part.name().toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining("-"))));
        args.addAll(segments(segments, prefix));
        args.add(Arg.text("kept", kept(group.kept())));
        args.add(Arg.text("other", prefix + group.other()));
        return Messages.of("client-schema-postings", args);
    }

    /** The postings kept as the code that {@code client-convert-kept} selects by. */
    private static String kept(IndexOptions kept) {
        return switch (kept) {
            case DOCS -> "docs";
            case DOCS_AND_FREQS -> "freqs";
            case DOCS_AND_FREQS_AND_POSITIONS -> "positions";
            case NONE, DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, DOCS_AND_CUSTOM_FREQS -> kept.name();
        };
    }

    /**
     * The first {@link #SEGMENTS_SHOWN} of {@code segments} as {@code segments}, and how many more as
     * {@code more}, which {@code client-schema-segments} words.
     */
    private static List<Arg> segments(List<String> segments, String prefix) {
        List<String> shown = segments.subList(0, Math.min(segments.size(), SEGMENTS_SHOWN));
        return List.of(
                Arg.text(
                        "segments",
                        shown.stream().map(segment -> prefix + segment).collect(Collectors.joining(", "))),
                Arg.number("more", segments.size() - shown.size()));
    }

    private static Message error(ConvertError error, String prefix, @Nullable String dir) {
        List<Arg> args = new ArrayList<>();
        error.segment().ifPresent(segment -> args.add(Arg.text("segment", prefix + segment)));
        error.other().ifPresent(other -> args.add(Arg.text("other", prefix + other)));
        error.value().ifPresent(value -> args.add(Arg.text("value", value)));
        error.otherValue().ifPresent(value -> args.add(Arg.text("other-value", value)));
        if (!error.fields().isEmpty()) {
            args.add(Arg.text("fields", String.join(", ", error.fields())));
        }
        if (dir != null) {
            args.add(Arg.text("index", dir));
        }
        String key = switch (error.kind()) {
            case DOC_VALUES_DIFFER -> "client-schema-doc-values";
            case POINTS_DIFFER -> "client-schema-points";
            case VECTORS_DIFFER -> "client-schema-vectors";
            case INDEX_SORT_DIFFERS -> "client-schema-index-sort";
            case TWO_SOFT_DELETES_FIELDS ->
                dir == null ? "client-schema-two-soft-deletes" : "client-schema-two-soft-deletes-in";
            case TWO_PARENT_FIELDS -> dir == null ? "client-schema-two-parents" : "client-schema-two-parents-in";
            // A writer's own checks against its Lucene, and those of the doc values a copy derives,
            // which the index alone never gives.
            case POINTS_UNSUPPORTED,
                    VECTORS_UNSUPPORTED,
                    SOFT_DELETES_UNSUPPORTED,
                    PARENT_UNSUPPORTED,
                    INDEX_SORT_UNSUPPORTED,
                    TOO_MANY_POINT_DIMENSIONS,
                    TOO_MANY_VECTOR_DIMENSIONS,
                    DOC_VALUES_NOT_INDEXED,
                    DOC_VALUES_PRESENT,
                    DOC_VALUES_NAME_TAKEN,
                    DOC_VALUES_TWICE,
                    DOC_VALUES_KIND -> null;
        };
        return key == null ? Messages.verbatim(error.kind().name()) : Messages.of(key, args);
    }
}
