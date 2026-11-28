package org.apache.lucene.index;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.jspecify.annotations.NullMarked;

/**
 * The files of a segment, for leia's cache of which fields its documents store (ADR 0113), and its
 * version and diagnostics, for a copy (ADR 0134). A segment reader's {@link SegmentInfo} is
 * package-private in Lucene 3.6, so this class lives in Lucene's package, as {@link RawPostings}
 * does.
 */
@NullMarked
public final class SegmentFiles {

    private SegmentFiles() {}

    /** The files of {@code segment}, sorted, without its deletions file. */
    public static List<String> files(SegmentReader segment) throws IOException {
        SegmentInfo info = segment.getSegmentInfo();
        TreeSet<String> files = new TreeSet<>(info.files());
        String deletions = info.getDelFileName();
        if (deletions != null) {
            files.remove(deletions);
        }
        return List.copyOf(files);
    }

    /** The Lucene version that wrote {@code segment}, such as {@code 3.6.2}; {@code 2.x} before 3.0. */
    public static String version(SegmentReader segment) {
        String version = segment.getSegmentInfo().getVersion();
        return version == null ? "2.x" : version;
    }

    /** The diagnostics of {@code segment}. */
    public static Map<String, String> diagnostics(SegmentReader segment) {
        Map<String, String> diagnostics = segment.getSegmentInfo().getDiagnostics();
        return diagnostics == null ? Map.of() : Map.copyOf(diagnostics);
    }
}
