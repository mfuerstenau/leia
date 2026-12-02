package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.client.values.Texts;
import io.github.mfuerstenau.leia.client.values.Units;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.FieldFormats;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** How a commit and its segments are worded in any frontend (ADR 0009, ADR 0037, ADR 0136). */
public final class CommitText {

    /** What a segment written before Lucene 4 or 5 shows for its codec or id (ADR 0045). */
    public static final String NONE = "–";

    private CommitText() {}

    /**
     * Whether {@code version}, such as {@code 4.10.4} or {@code 2.x}, is {@code major.minor} or later;
     * true for one that doesn't parse, so that nothing is left out.
     */
    public static boolean atLeast(String version, int major, int minor) {
        String[] parts = version.split("\\.", 3);
        if (!parts[0].matches("\\d{1,4}")) {
            return true;
        }
        int itsMajor = Integer.parseInt(parts[0]);
        int itsMinor = parts.length > 1 && parts[1].matches("\\d{1,4}") ? Integer.parseInt(parts[1]) : 0;
        return itsMajor != major ? itsMajor > major : itsMinor >= minor;
    }

    /** The user data in one line: {@code key=value} pairs by key, escaped, each value cut to 40 characters. */
    public static String userData(Map<String, String> userData) {
        return new TreeMap<>(userData)
                .entrySet().stream()
                        .map(entry -> ControlChars.escape(entry.getKey()) + "="
                                + Texts.firstChars(ControlChars.escape(entry.getValue()), 40))
                        .collect(Collectors.joining(", "));
    }

    /** A diagnostic's value; Lucene's {@code timestamp} in milliseconds also as a UTC time. */
    public static String diagnostic(String key, String value) {
        if (!key.equals("timestamp")) {
            return value;
        }
        try {
            return value + " (" + Units.utcTime(Long.parseLong(value)) + ")";
        } catch (NumberFormatException _) {
            return value;
        }
    }

    /** The documents of a segment that starts at {@code docBase}: {@code Documents 400–499}. */
    public static String documents(int docBase, int maxDoc) {
        return switch (maxDoc) {
            case 0 -> "No documents";
            case 1 -> "Document " + docBase;
            default -> "Documents " + docBase + "–" + (docBase + maxDoc - 1);
        };
    }

    /** The doc values overlays of a segment (ADR 0132), such as {@code 2 fields, 4 layers}; a dash without. */
    public static String overlays(int fields, int layers) {
        if (fields == 0) {
            return NONE;
        }
        return fields + (fields == 1 ? " field, " : " fields, ") + layers + (layers == 1 ? " layer" : " layers");
    }

    /** The size of all of {@code files}; null if one's size is unknown. */
    public static @Nullable Long totalSize(List<CommitFile> files) {
        long total = 0;
        for (CommitFile file : files) {
            if (file.size().isEmpty()) {
                return null;
            }
            total += file.size().getAsLong();
        }
        return total;
    }

    /**
     * The formats the fields of a segment use (ADR 0037): for postings, doc values and KNN vectors,
     * in that order, each format by name with the fields that use it; a kind no field uses is left
     * out.
     */
    public static Map<String, Map<String, List<String>>> fieldFormats(List<FieldFormats> fields) {
        Map<String, Function<FieldFormats, Optional<String>>> kinds = new LinkedHashMap<>();
        kinds.put("postings", FieldFormats::postings);
        kinds.put("doc values", FieldFormats::docValues);
        kinds.put("KNN vectors", FieldFormats::knnVectors);
        Map<String, Map<String, List<String>>> formatsOfKind = new LinkedHashMap<>();
        kinds.forEach((kind, format) -> {
            Map<String, List<String>> fieldsOfFormat = new TreeMap<>();
            for (FieldFormats field : fields) {
                format.apply(field)
                        .ifPresent(name -> fieldsOfFormat
                                .computeIfAbsent(name, _ -> new ArrayList<>())
                                .add(field.field()));
            }
            if (!fieldsOfFormat.isEmpty()) {
                formatsOfKind.put(kind, fieldsOfFormat);
            }
        });
        return formatsOfKind;
    }
}
