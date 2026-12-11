package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskGroup;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskShare;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskUsage;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A commit's and a segment's bytes grouped by what their files hold (CO-5), told by the files'
 * extensions, as the codecs of Lucene 2 to 10 name them. A compound file's parts can't be told apart
 * without reading it, so its bytes are {@link DiskGroup#COMPOUND}'s; a file without a size is left
 * out and noted.
 */
final class DiskUsages {

    /** The groups of the extensions, from Lucene 2.x's {@code .frq} to Lucene 10's {@code .psm}. */
    private static final Map<String, DiskGroup> EXTENSIONS = Map.ofEntries(
            // Postings, with the terms dictionary; the completion postings of the suggester.
            Map.entry("tim", DiskGroup.POSTINGS),
            Map.entry("tip", DiskGroup.POSTINGS),
            Map.entry("tmd", DiskGroup.POSTINGS),
            Map.entry("doc", DiskGroup.POSTINGS),
            Map.entry("pos", DiskGroup.POSTINGS),
            Map.entry("pay", DiskGroup.POSTINGS),
            Map.entry("psm", DiskGroup.POSTINGS),
            Map.entry("frq", DiskGroup.POSTINGS),
            Map.entry("prx", DiskGroup.POSTINGS),
            Map.entry("tis", DiskGroup.POSTINGS),
            Map.entry("tii", DiskGroup.POSTINGS),
            Map.entry("lkp", DiskGroup.POSTINGS),
            Map.entry("cmp", DiskGroup.POSTINGS),
            // Lucene90's doc values: data, metadata, skip index and DISI.
            Map.entry("dvd", DiskGroup.DOC_VALUES),
            Map.entry("dvm", DiskGroup.DOC_VALUES),
            Map.entry("dvs", DiskGroup.DOC_VALUES),
            Map.entry("dvp", DiskGroup.DOC_VALUES),
            Map.entry("fdt", DiskGroup.STORED_FIELDS),
            Map.entry("fdx", DiskGroup.STORED_FIELDS),
            Map.entry("fdm", DiskGroup.STORED_FIELDS),
            Map.entry("nvd", DiskGroup.NORMS),
            Map.entry("nvm", DiskGroup.NORMS),
            Map.entry("nrm", DiskGroup.NORMS),
            Map.entry("kdd", DiskGroup.POINTS),
            Map.entry("kdi", DiskGroup.POINTS),
            Map.entry("kdm", DiskGroup.POINTS),
            Map.entry("dii", DiskGroup.POINTS),
            Map.entry("dim", DiskGroup.POINTS),
            // Flat, HNSW, scalar and binary quantized vectors.
            Map.entry("vec", DiskGroup.VECTORS),
            Map.entry("vex", DiskGroup.VECTORS),
            Map.entry("vem", DiskGroup.VECTORS),
            Map.entry("vemf", DiskGroup.VECTORS),
            Map.entry("veq", DiskGroup.VECTORS),
            Map.entry("vemq", DiskGroup.VECTORS),
            Map.entry("veb", DiskGroup.VECTORS),
            Map.entry("vemb", DiskGroup.VECTORS),
            Map.entry("tvd", DiskGroup.TERM_VECTORS),
            Map.entry("tvx", DiskGroup.TERM_VECTORS),
            Map.entry("tvm", DiskGroup.TERM_VECTORS),
            Map.entry("tvf", DiskGroup.TERM_VECTORS),
            Map.entry("liv", DiskGroup.DELETIONS),
            Map.entry("del", DiskGroup.DELETIONS),
            Map.entry("cfs", DiskGroup.COMPOUND),
            Map.entry("cfe", DiskGroup.COMPOUND),
            Map.entry("cfx", DiskGroup.COMPOUND));

    /** The separate norms of Lucene 2.x and 3.x: {@code .s0}, {@code .f3}, a field's number. */
    private static final Pattern SEPARATE_NORMS = Pattern.compile("[sf]\\d+");

    /** The groups first by their bytes, then in their order, and {@link DiskGroup#OTHER} last. */
    private static final Comparator<DiskShare> ORDER = Comparator.<DiskShare, Boolean>comparing(
                    share -> share.group() == DiskGroup.OTHER)
            .thenComparing(DiskShare::bytes, Comparator.reverseOrder())
            .thenComparing(DiskShare::group);

    private DiskUsages() {}

    /** The group of the file {@code name}. */
    static DiskGroup group(String name) {
        int dot = name.lastIndexOf('.');
        if (name.startsWith("segments") || dot < 0) {
            return DiskGroup.OTHER;
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String stem = name.substring(0, dot);
        // Lucene 4.0 and 4.1 wrote doc values and norms each into a compound file of their own.
        if (extension.equals("cfs") || extension.equals("cfe")) {
            if (stem.endsWith("_dv")) {
                return DiskGroup.DOC_VALUES;
            }
            if (stem.endsWith("_nrm")) {
                return DiskGroup.NORMS;
            }
        }
        if (SEPARATE_NORMS.matcher(extension).matches()) {
            return DiskGroup.NORMS;
        }
        return EXTENSIONS.getOrDefault(extension, DiskGroup.OTHER);
    }

    /** The bytes of {@code details}' commit: every file, {@code segments_N} included. */
    static DiskUsage ofCommit(GetCommitResult details) {
        List<Message> notes = new ArrayList<>();
        long compound = details.segments().stream().filter(Segment::compound).count();
        if (compound > 0) {
            notes.add(Messages.of(
                    "client-commits-disk-compound-segments",
                    Arg.number("count", compound),
                    Arg.number("segments", details.segments().size())));
        }
        return of(details.files(), notes);
    }

    /** The bytes of {@code segment} of {@code details}' commit: the files that belong to it. */
    static DiskUsage ofSegment(Segment segment, GetCommitResult details) {
        List<CommitFile> files = details.files().stream()
                .filter(file -> file.segment().filter(segment.name()::equals).isPresent())
                .toList();
        List<Message> notes = new ArrayList<>();
        if (segment.compound()) {
            notes.add(Messages.of("client-commits-disk-compound-segment"));
        }
        return of(files, notes);
    }

    private static DiskUsage of(List<CommitFile> files, List<Message> notes) {
        Map<DiskGroup, long[]> groups = new EnumMap<>(DiskGroup.class);
        long bytes = 0;
        int sized = 0;
        for (CommitFile file : files) {
            if (file.size().isEmpty()) {
                continue;
            }
            long size = file.size().getAsLong();
            long[] group = groups.computeIfAbsent(group(file.name()), _ -> new long[2]);
            group[0] += size;
            group[1]++;
            bytes += size;
            sized++;
        }
        long total = bytes;
        List<DiskShare> shares = groups.entrySet().stream()
                .map(entry -> new DiskShare(
                        entry.getKey(),
                        Messages.of(nameKey(entry.getKey())),
                        entry.getValue()[0],
                        (int) entry.getValue()[1],
                        share(entry.getValue()[0], total)))
                .sorted(ORDER)
                .toList();
        int unsized = files.size() - sized;
        if (unsized > 0) {
            notes.add(Messages.of("client-commits-disk-unsized", Arg.number("count", unsized)));
        }
        return new DiskUsage(bytes, sized, shares, List.copyOf(notes));
    }

    /** The share of {@code bytes} in {@code total}, rounded; {@code <1%} for one that rounds to none. */
    private static Message share(long bytes, long total) {
        long percent = total == 0 ? 0 : Math.round(bytes * 100.0 / total);
        if (percent == 0 && bytes > 0) {
            return Messages.of("client-commits-disk-share-tiny");
        }
        return Messages.of("client-commits-disk-share", Arg.number("percent", percent));
    }

    /** The key of {@code group}'s name. */
    private static String nameKey(DiskGroup group) {
        return switch (group) {
            case POSTINGS -> "client-commits-disk-postings";
            case DOC_VALUES -> "client-commits-disk-doc-values";
            case STORED_FIELDS -> "client-commits-disk-stored-fields";
            case NORMS -> "client-commits-disk-norms";
            case POINTS -> "client-commits-disk-points";
            case VECTORS -> "client-commits-disk-vectors";
            case TERM_VECTORS -> "client-commits-disk-term-vectors";
            case DELETIONS -> "client-commits-disk-deletions";
            case COMPOUND -> "client-commits-disk-compound";
            case OTHER -> "client-commits-disk-other";
        };
    }
}
