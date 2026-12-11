package io.github.mfuerstenau.leia.client.commits;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import java.util.ArrayList;
import java.util.List;

/**
 * What a commit's segments suggest (CO-4), measured against the defaults of Lucene's {@code
 * TieredMergePolicy}: a deleted share above what it allows, and more segments than its tiers keep for
 * their sizes. Only hints: leia never merges (hard rule 1). A commit of one segment gets none.
 *
 * <p>A segment's deleted documents are its deleted and its soft-deleted ones: {@code
 * TieredMergePolicy} counts the soft-deleted ones a retention policy lets go, which leia can't see.
 */
final class MergeHints {

    /** {@code TieredMergePolicy}'s {@code deletesPctAllowed}, the same from Lucene 8 to 10. */
    static final int DELETES_PCT_ALLOWED = 20;

    /** {@code TieredMergePolicy}'s {@code maxMergedSegmentBytes}. */
    private static final long MAX_MERGED_SEGMENT_BYTES = 5L * 1024 * 1024 * 1024;

    /** {@code TieredMergePolicy}'s {@code maxMergeAtOnce}. */
    private static final int MAX_MERGE_AT_ONCE = 10;

    private MergeHints() {}

    /** {@code TieredMergePolicy}'s {@code floorSegmentBytes} in Lucene {@code version}: 16 MiB from 10.2 on. */
    static long floor(String version) {
        return (CommitText.atLeast(version, 10, 2) ? 16L : 2L) * 1024 * 1024;
    }

    /** {@code TieredMergePolicy}'s {@code segsPerTier} in Lucene {@code version}: 8 from 10.3 on. */
    static int segmentsPerTier(String version) {
        return CommitText.atLeast(version, 10, 3) ? 8 : 10;
    }

    /** The hints of {@code details}' commit as a whole. */
    static List<Message> ofCommit(GetCommitResult details) {
        List<Segment> segments = details.segments();
        long maxDoc = segments.stream().mapToLong(Segment::maxDoc).sum();
        if (segments.size() < 2 || maxDoc == 0) {
            return List.of();
        }
        List<Message> hints = new ArrayList<>();
        long deleted = segments.stream().mapToLong(MergeHints::deleted).sum();
        if (aboveAllowed(deleted, maxDoc)) {
            long soft = segments.stream().mapToLong(Segment::softDelCount).sum();
            List<Arg> args = new ArrayList<>(deletedArgs(deleted, soft, maxDoc));
            if (allSized(segments)) {
                long reclaim = segments.stream()
                        .filter(segment -> segment.maxDoc() > 0)
                        .mapToLong(segment -> Math.round(
                                (double) segment.sizeInBytes().getAsLong() * deleted(segment) / segment.maxDoc()))
                        .sum();
                args.add(Arg.size("reclaim", reclaim));
                hints.add(Messages.of("client-commits-merge-deletes-reclaim", args));
            } else {
                hints.add(Messages.of("client-commits-merge-deletes", args));
            }
        }
        long withDeletes = segments.stream()
                .filter(segment -> aboveAllowed(deleted(segment), segment.maxDoc()))
                .count();
        if (withDeletes > 0) {
            hints.add(Messages.of(
                    "client-commits-merge-segments-deletes",
                    Arg.number("count", withDeletes),
                    Arg.number("allowed", DELETES_PCT_ALLOWED)));
        }
        String version = details.commit().luceneVersion();
        if (allSized(segments)) {
            int allowed = allowedSegments(segments, version);
            if (segments.size() > allowed) {
                long floor = floor(version);
                hints.add(Messages.of(
                        "client-commits-merge-too-many",
                        Arg.number("count", segments.size()),
                        Arg.number("allowed", allowed),
                        Arg.size(
                                "size",
                                segments.stream()
                                        .mapToLong(
                                                segment -> segment.sizeInBytes().getAsLong())
                                        .sum()),
                        Arg.number(
                                "small",
                                segments.stream()
                                        .filter(segment -> segment.sizeInBytes().getAsLong() < floor)
                                        .count()),
                        Arg.size("floor", floor)));
            }
        }
        return List.copyOf(hints);
    }

    /** The hints of {@code segment} of {@code details}' commit. */
    static List<Message> ofSegment(Segment segment, GetCommitResult details) {
        long deleted = deleted(segment);
        if (details.segments().size() < 2 || !aboveAllowed(deleted, segment.maxDoc())) {
            return List.of();
        }
        return List.of(Messages.of(
                "client-commits-merge-segment-deletes",
                deletedArgs(deleted, segment.softDelCount(), segment.maxDoc())));
    }

    /**
     * How many segments {@code TieredMergePolicy} keeps for the sizes of {@code segments}, each with a
     * size, as its {@code findMerges} counts them for Lucene {@code version}'s defaults (with {@code
     * targetSearchConcurrency} 1): those above half the largest merged segment it leaves alone, unless
     * they and the commit have too many deletions; the rest in tiers of {@code segsPerTier} segments,
     * each tier's segments {@code min(maxMergeAtOnce, segsPerTier)} times as large as the one's below,
     * from the smallest segment's size, or the floor, up to the largest merged segment.
     */
    static int allowedSegments(List<Segment> segments, String version) {
        long maxDoc = segments.stream().mapToLong(Segment::maxDoc).sum();
        long deleted = segments.stream().mapToLong(MergeHints::deleted).sum();
        boolean commitDeletesAllowed = !aboveAllowed(deleted, maxDoc);
        int tooBig = 0;
        long bytes = 0;
        long smallest = Long.MAX_VALUE;
        for (Segment segment : segments) {
            long size = segment.sizeInBytes().orElse(0);
            if (size > MAX_MERGED_SEGMENT_BYTES / 2
                    && (commitDeletesAllowed || !aboveAllowed(deleted(segment), segment.maxDoc()))) {
                tooBig++;
            } else {
                bytes += size;
                smallest = Math.min(smallest, size);
            }
        }
        int perTier = segmentsPerTier(version);
        int mergeFactor = Math.min(MAX_MERGE_AT_ONCE, perTier);
        long levelSize = Math.max(smallest == Long.MAX_VALUE ? 0 : smallest, floor(version));
        double allowed = 0;
        long bytesLeft = bytes;
        while (true) {
            double segmentsOfLevel = bytesLeft / (double) levelSize;
            if (segmentsOfLevel < perTier || levelSize == MAX_MERGED_SEGMENT_BYTES) {
                allowed += Math.ceil(segmentsOfLevel);
                break;
            }
            allowed += perTier;
            bytesLeft -= perTier * levelSize;
            levelSize = Math.min(MAX_MERGED_SEGMENT_BYTES, levelSize * mergeFactor);
        }
        return (int) Math.max(allowed, perTier) + tooBig;
    }

    /** The deleted documents of {@code segment}: the deleted and the soft-deleted ones. */
    private static long deleted(Segment segment) {
        return (long) segment.delCount() + segment.softDelCount();
    }

    /** Whether {@code deleted} of {@code maxDoc} documents are more than {@code TieredMergePolicy} allows. */
    private static boolean aboveAllowed(long deleted, long maxDoc) {
        return maxDoc > 0 && deleted * 100 > DELETES_PCT_ALLOWED * maxDoc;
    }

    private static boolean allSized(List<Segment> segments) {
        return segments.stream().allMatch(segment -> segment.sizeInBytes().isPresent());
    }

    /** The arguments of a deleted share: the share rounded up, so that it never reads as allowed. */
    private static List<Arg> deletedArgs(long deleted, long soft, long maxDoc) {
        return List.of(
                Arg.number("deleted", deleted),
                Arg.number("docs", maxDoc),
                Arg.number("percent", Math.ceilDiv(deleted * 100, maxDoc)),
                Arg.number("soft", soft),
                Arg.number("allowed", DELETES_PCT_ALLOWED));
    }
}
