package io.github.mfuerstenau.leia.client.commits;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArg;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The merge hints of a commit and of its segments (CO-4), measured against the defaults of Lucene's
 * {@code TieredMergePolicy}: a deleted share above 20 %, and more segments than its tiers keep.
 */
class MergeHintsTest {

    private static final long KB = 1024;
    private static final long MB = 1024 * KB;
    private static final long GB = 1024 * MB;

    static Segment segment(String name, int maxDoc, int deleted, int softDeleted, @Nullable Long size) {
        return new Segment(
                name,
                Optional.empty(),
                maxDoc,
                0,
                deleted,
                softDeleted,
                OptionalLong.empty(),
                OptionalLong.empty(),
                OptionalLong.empty(),
                0,
                0,
                "10.5.2",
                Optional.empty(),
                Optional.of("Lucene104"),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty(),
                size == null ? OptionalLong.empty() : OptionalLong.of(size),
                Map.of(),
                Map.of());
    }

    private static Segment segment(String name, int maxDoc, int deleted, @Nullable Long size) {
        return segment(name, maxDoc, deleted, 0, size);
    }

    private static GetCommitResult commit(String lucene, Segment... segments) {
        int maxDoc = 0;
        int deleted = 0;
        for (Segment segment : segments) {
            maxDoc += segment.maxDoc();
            deleted += segment.delCount();
        }
        return new GetCommitResult(
                new Commit(4, "segments_4", true, 12, segments.length, maxDoc, deleted, lucene, Map.of()),
                List.of(segments),
                List.of());
    }

    private static GetCommitResult commit(Segment... segments) {
        return commit("10.5.2", segments);
    }

    /** {@code count} segments of {@code size} bytes and 100 documents each, without deletions. */
    private static Segment[] small(int count, long size) {
        return IntStream.range(0, count)
                .mapToObj(i -> segment("_" + i, 100, 0, size))
                .toArray(Segment[]::new);
    }

    private static List<String> keys(List<Message> hints) {
        return hints.stream().map(Message::key).toList();
    }

    private static Map<String, String> args(Message hint) {
        Map<String, String> args = new LinkedHashMap<>();
        for (MessageArg arg : hint.args()) {
            args.put(arg.name(), arg.value());
        }
        return args;
    }

    @Test
    void aCommitOfOneSegmentGetsNoHints() {
        GetCommitResult commit = commit(segment("_0", 100, 90, 10 * KB));

        assertThat(MergeHints.ofCommit(commit)).isEmpty();
        assertThat(MergeHints.ofSegment(commit.segments().getFirst(), commit)).isEmpty();
    }

    @Test
    void aCommitWithoutDocumentsGetsNoHints() {
        assertThat(MergeHints.ofCommit(commit(segment("_0", 0, 0, 0L), segment("_1", 0, 0, 0L))))
                .isEmpty();
    }

    @Test
    void fewSegmentsWithFewDeletionsGetNoHints() {
        // The demo index: 3 segments, 13 of 500 deleted.
        GetCommitResult commit =
                commit(segment("_0", 200, 6, 40 * KB), segment("_1", 200, 5, 40 * KB), segment("_2", 100, 2, 20 * KB));

        assertThat(MergeHints.ofCommit(commit)).isEmpty();
        commit.segments()
                .forEach(s -> assertThat(MergeHints.ofSegment(s, commit)).isEmpty());
    }

    @Test
    void aDeletedShareOfExactlyTwentyPercentIsAllowed() {
        GetCommitResult commit = commit(segment("_0", 100, 20, MB), segment("_1", 100, 20, MB));

        assertThat(MergeHints.ofCommit(commit)).isEmpty();
        assertThat(MergeHints.ofSegment(commit.segments().getFirst(), commit)).isEmpty();
    }

    @Test
    void aCommitAboveTwentyPercentDeletedSaysWhatAMergeFrees() {
        // 25 of 100 deleted: of _0 20 of 50 (40 %), of _1 5 of 50 (10 %).
        GetCommitResult commit = commit(segment("_0", 50, 20, 0, 100 * KB), segment("_1", 50, 5, 0, 100 * KB));

        List<Message> hints = MergeHints.ofCommit(commit);

        assertThat(keys(hints))
                .containsExactly("client-commits-merge-deletes-reclaim", "client-commits-merge-segments-deletes");
        assertThat(args(hints.getFirst()))
                .containsEntry("deleted", "25")
                .containsEntry("docs", "100")
                .containsEntry("percent", "25")
                .containsEntry("soft", "0")
                .containsEntry("allowed", "20")
                // 100 KB × 20/50 + 100 KB × 5/50
                .containsEntry("reclaim", Long.toString(40 * KB + 10 * KB));
        assertThat(hints.getFirst().fallback())
                .isEqualTo("25 of 100 documents deleted (25%), more than the 20% TieredMergePolicy allows by default:"
                        + " a merge would free about 50.0 KiB");
        assertThat(args(hints.get(1))).containsEntry("count", "1").containsEntry("allowed", "20");
    }

    @Test
    void withoutEverySizeTheDeletedShareSaysNoSize() {
        GetCommitResult commit = commit(segment("_0", 50, 20, null), segment("_1", 50, 5, 100 * KB));

        assertThat(keys(MergeHints.ofCommit(commit)))
                .containsExactly("client-commits-merge-deletes", "client-commits-merge-segments-deletes");
    }

    @Test
    void theShareIsRoundedUp() {
        // 21 of 99 is 21.2 %.
        GetCommitResult commit = commit(segment("_0", 50, 11, MB), segment("_1", 49, 10, MB));

        assertThat(args(MergeHints.ofCommit(commit).getFirst())).containsEntry("percent", "22");
    }

    @Test
    void softDeletesCountAndAreNamed() {
        // Elasticsearch deletes softly: 30 of 100, 10 of them hard.
        GetCommitResult commit = commit(segment("_0", 50, 5, 15, MB), segment("_1", 50, 5, 5, MB));

        List<Message> hints = MergeHints.ofCommit(commit);

        assertThat(args(hints.getFirst()))
                .containsEntry("deleted", "30")
                .containsEntry("soft", "20")
                .containsEntry("percent", "30");
        assertThat(hints.getFirst().fallback()).startsWith("30 of 100 documents deleted (30%, 20 soft-deleted)");
    }

    @Test
    void aSegmentAboveTwentyPercentDeletedSaysSo() {
        GetCommitResult commit = commit(segment("_0", 900, 0, MB), segment("_1", 100, 40, 2, MB));

        assertThat(MergeHints.ofSegment(commit.segments().getFirst(), commit)).isEmpty();
        List<Message> hints = MergeHints.ofSegment(commit.segments().get(1), commit);
        assertThat(keys(hints)).containsExactly("client-commits-merge-segment-deletes");
        assertThat(args(hints.getFirst()))
                .containsEntry("deleted", "42")
                .containsEntry("docs", "100")
                .containsEntry("percent", "42")
                .containsEntry("soft", "2")
                .containsEntry("allowed", "20");
        // The commit, 4.2 % deleted, only counts the segment.
        assertThat(keys(MergeHints.ofCommit(commit))).containsExactly("client-commits-merge-segments-deletes");
    }

    @Test
    void manySmallSegmentsAreMoreThanTheTiersKeep() {
        // Lucene 10.3 on: 8 segments per tier, so 9 small ones are too many.
        GetCommitResult commit = commit(small(9, 100 * KB));

        List<Message> hints = MergeHints.ofCommit(commit);

        assertThat(keys(hints)).containsExactly("client-commits-merge-too-many");
        assertThat(args(hints.getFirst()))
                .containsEntry("count", "9")
                .containsEntry("allowed", "8")
                .containsEntry("size", Long.toString(900 * KB))
                .containsEntry("small", "9")
                .containsEntry("floor", Long.toString(16 * MB));
        assertThat(MergeHints.ofCommit(commit(small(8, 100 * KB)))).isEmpty();
    }

    @Test
    void beforeLucene10_3ATierHoldsTenSegments() {
        // Lucene 9: 10 segments per tier and a floor of 2 MiB.
        assertThat(MergeHints.ofCommit(commit("9.12.3", small(10, 100 * KB)))).isEmpty();
        List<Message> hints = MergeHints.ofCommit(commit("9.12.3", small(12, 100 * KB)));
        assertThat(keys(hints)).containsExactly("client-commits-merge-too-many");
        assertThat(args(hints.getFirst())).containsEntry("allowed", "10").containsEntry("floor", Long.toString(2 * MB));
    }

    @Test
    void theFloorGrewInLucene10_2() {
        assertThat(MergeHints.allowedSegments(List.of(small(1, 100 * KB)), "10.1.0"))
                .isEqualTo(10);
        assertThat(MergeHints.floor("10.1.0")).isEqualTo(2 * MB);
        assertThat(MergeHints.floor("10.2.0")).isEqualTo(16 * MB);
        assertThat(MergeHints.allowedSegments(List.of(small(1, 100 * KB)), "10.2.0"))
                .isEqualTo(10);
        assertThat(MergeHints.allowedSegments(List.of(small(1, 100 * KB)), "10.3.0"))
                .isEqualTo(8);
    }

    @Test
    void largerSegmentsGoIntoHigherTiers() {
        // 20 segments of 100 MiB on Lucene 10.5: a tier of 8 at 100 MiB, then 1,200 MiB left at 800 MiB.
        List<Segment> segments = List.of(small(20, 100 * MB));

        assertThat(MergeHints.allowedSegments(segments, "10.5.2")).isEqualTo(10);
        assertThat(args(MergeHints.ofCommit(commit(small(20, 100 * MB))).getFirst()))
                .containsEntry("allowed", "10")
                .containsEntry("small", "0");
    }

    @Test
    void aSegmentAboveHalfTheMaximumIsLeftAlone() {
        // A 3 GiB segment with few deletions isn't merged, so it is allowed besides the tiers of the rest.
        List<Segment> segments = new ArrayList<>(List.of(small(8, MB)));
        segments.add(segment("_big", 1000, 10, 3 * GB));

        assertThat(MergeHints.allowedSegments(segments, "10.5.2")).isEqualTo(9);
        assertThat(MergeHints.ofCommit(commit(segments.toArray(Segment[]::new))))
                .isEmpty();
    }

    @Test
    void aSegmentWithoutASizeLeavesTheCountOut() {
        List<Segment> segments = new ArrayList<>(List.of(small(11, MB)));
        segments.add(segment("_x", 100, 0, null));

        assertThat(MergeHints.ofCommit(commit(segments.toArray(Segment[]::new))))
                .isEmpty();
    }
}
