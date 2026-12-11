package io.github.mfuerstenau.leia.client.commits;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.commits.DiskGroup;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskShare;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskUsage;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A commit's and a segment's bytes, grouped by what their files hold (CO-5). */
class DiskUsagesTest {

    private static Segment segment(String name, boolean compound) {
        return new Segment(
                name,
                Optional.empty(),
                100,
                0,
                0,
                0,
                OptionalLong.empty(),
                OptionalLong.empty(),
                OptionalLong.empty(),
                0,
                0,
                "10.6.0",
                Optional.empty(),
                Optional.of("Lucene104"),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                compound,
                false,
                Optional.empty(),
                OptionalLong.empty(),
                Map.of(),
                Map.of());
    }

    private static CommitFile file(String name, @Nullable Long size) {
        Optional<String> segment = name.startsWith("segments")
                ? Optional.empty()
                : Optional.of(name.substring(0, name.indexOf('_', 1) > 0 ? name.indexOf('_', 1) : name.indexOf('.')));
        return new CommitFile(name, segment, size == null ? OptionalLong.empty() : OptionalLong.of(size));
    }

    private static GetCommitResult commit(List<Segment> segments, CommitFile... files) {
        return new GetCommitResult(
                new Commit(1, "segments_1", true, 1, segments.size(), 100 * segments.size(), 0, "10.6.0", Map.of()),
                segments,
                Arrays.asList(files));
    }

    private static List<DiskGroup> groups(DiskUsage usage) {
        return usage.groups().stream().map(DiskShare::group).toList();
    }

    private static DiskShare share(DiskUsage usage, DiskGroup group) {
        return usage.groups().stream()
                .filter(share -> share.group() == group)
                .findFirst()
                .orElseThrow();
    }

    private static List<String> keys(List<Message> messages) {
        return messages.stream().map(Message::key).toList();
    }

    @ParameterizedTest
    @CsvSource({
        // Lucene 10's postings, with Lucene104's metadata, and those before Lucene 4.
        "_0.tim, POSTINGS",
        "_0_Lucene104_0.tip, POSTINGS",
        "_0_Lucene104_0.tmd, POSTINGS",
        "_0_Lucene104_0.doc, POSTINGS",
        "_0_Lucene104_0.pos, POSTINGS",
        "_0_Lucene104_0.pay, POSTINGS",
        "_0_Lucene104_0.psm, POSTINGS",
        "_0.frq, POSTINGS",
        "_0.prx, POSTINGS",
        "_0.tis, POSTINGS",
        "_0.tii, POSTINGS",
        // The completion postings of the suggester.
        "_0_completion_0.lkp, POSTINGS",
        "_0_completion_0.cmp, POSTINGS",
        // Doc values, with Lucene90's skip index and DISI, an update, and Lucene 4.0's compound.
        "_0_Lucene90_0.dvd, DOC_VALUES",
        "_0_Lucene90_0.dvm, DOC_VALUES",
        "_0_Lucene90_0.dvs, DOC_VALUES",
        "_0_Lucene90_0.dvp, DOC_VALUES",
        "_0_1_Lucene90_0.dvd, DOC_VALUES",
        "_0_dv.cfs, DOC_VALUES",
        "_0_dv.cfe, DOC_VALUES",
        "_0.fdt, STORED_FIELDS",
        "_0.fdx, STORED_FIELDS",
        "_0.fdm, STORED_FIELDS",
        // Norms, those before Lucene 4.2, Lucene 4.0's compound, and Lucene 2.x and 3.x's separate ones.
        "_0.nvd, NORMS",
        "_0.nvm, NORMS",
        "_0.nrm, NORMS",
        "_0_nrm.cfs, NORMS",
        "_0_nrm.cfe, NORMS",
        "_0_1.s0, NORMS",
        "_0_2.s12, NORMS",
        "_0.f3, NORMS",
        "_0.kdd, POINTS",
        "_0.kdi, POINTS",
        "_0.kdm, POINTS",
        "_0.dii, POINTS",
        "_0.dim, POINTS",
        // Vectors: flat, HNSW, scalar and binary quantized.
        "_0_Lucene99HnswVectorsFormat_0.vec, VECTORS",
        "_0_Lucene99HnswVectorsFormat_0.vex, VECTORS",
        "_0_Lucene99HnswVectorsFormat_0.vem, VECTORS",
        "_0_Lucene99HnswVectorsFormat_0.vemf, VECTORS",
        "_0_Lucene104HnswScalarQuantizedVectorsFormat_0.veq, VECTORS",
        "_0_Lucene104HnswScalarQuantizedVectorsFormat_0.vemq, VECTORS",
        "_0_Lucene102HnswBinaryQuantizedVectorsFormat_0.veb, VECTORS",
        "_0_Lucene102HnswBinaryQuantizedVectorsFormat_0.vemb, VECTORS",
        "_0.tvd, TERM_VECTORS",
        "_0.tvx, TERM_VECTORS",
        "_0.tvm, TERM_VECTORS",
        "_0.tvf, TERM_VECTORS",
        "_0_1.liv, DELETIONS",
        "_0_1.del, DELETIONS",
        "_0.cfs, COMPOUND",
        "_0.cfe, COMPOUND",
        "_0.cfx, COMPOUND",
        "segments_4, OTHER",
        "segments.gen, OTHER",
        "_0.si, OTHER",
        "_0.fnm, OTHER",
        "_0_1.fnm, OTHER",
        // A codec of a jar or a server's, which leia doesn't know.
        "_0_ES87BloomFilter_0.bfi, OTHER",
        "_0, OTHER",
    })
    void groupsByExtension(String name, DiskGroup group) {
        assertThat(DiskUsages.group(name)).isEqualTo(group);
    }

    @Test
    void groupsACommitLargestFirstAndOtherLast() {
        GetCommitResult commit = commit(
                List.of(segment("_0", false)),
                file("_0.fdt", 600L),
                file("_0.fdx", 100L),
                file("_0.tim", 200L),
                file("_0.doc", 50L),
                file("_0.si", 30L),
                file("_0.fnm", 15L),
                file("segments_1", 5L));

        DiskUsage usage = DiskUsages.ofCommit(commit);

        assertThat(usage.bytes()).isEqualTo(1000);
        assertThat(usage.files()).isEqualTo(7);
        assertThat(groups(usage)).containsExactly(DiskGroup.STORED_FIELDS, DiskGroup.POSTINGS, DiskGroup.OTHER);
        DiskShare stored = share(usage, DiskGroup.STORED_FIELDS);
        assertThat(stored.bytes()).isEqualTo(700);
        assertThat(stored.files()).isEqualTo(2);
        assertThat(stored.name().fallback()).isEqualTo("stored fields");
        assertThat(stored.share().fallback()).isEqualTo("70%");
        assertThat(share(usage, DiskGroup.POSTINGS).share().fallback()).isEqualTo("25%");
        assertThat(share(usage, DiskGroup.OTHER).bytes()).isEqualTo(50);
        assertThat(share(usage, DiskGroup.OTHER).files()).isEqualTo(3);
        assertThat(usage.notes()).isEmpty();
    }

    @Test
    void otherStaysLastWhenItIsTheLargest() {
        GetCommitResult commit =
                commit(List.of(segment("_0", false)), file("_0.fdt", 10L), file("_0_X_0.unknown", 990L));

        assertThat(groups(DiskUsages.ofCommit(commit))).containsExactly(DiskGroup.STORED_FIELDS, DiskGroup.OTHER);
    }

    @Test
    void equalGroupsGoInTheirOrder() {
        GetCommitResult commit =
                commit(List.of(segment("_0", false)), file("_0.nvd", 100L), file("_0.tim", 100L), file("_0.fdt", 100L));

        assertThat(groups(DiskUsages.ofCommit(commit)))
                .containsExactly(DiskGroup.POSTINGS, DiskGroup.STORED_FIELDS, DiskGroup.NORMS);
    }

    @Test
    void aGroupBelowHalfAPercentIsTiny() {
        GetCommitResult commit = commit(List.of(segment("_0", false)), file("_0.fdt", 9_996L), file("_0_1.liv", 4L));

        DiskUsage usage = DiskUsages.ofCommit(commit);

        assertThat(share(usage, DiskGroup.DELETIONS).share().key()).isEqualTo("client-commits-disk-share-tiny");
        assertThat(share(usage, DiskGroup.DELETIONS).share().fallback()).isEqualTo("<1%");
        assertThat(share(usage, DiskGroup.STORED_FIELDS).share().fallback()).isEqualTo("100%");
    }

    @Test
    void filesWithoutASizeAreLeftOutAndNoted() {
        GetCommitResult commit =
                commit(List.of(segment("_0", false)), file("_0.fdt", 300L), file("_0.fdx", null), file("_0.tim", null));

        DiskUsage usage = DiskUsages.ofCommit(commit);

        assertThat(usage.bytes()).isEqualTo(300);
        assertThat(usage.files()).isEqualTo(1);
        assertThat(groups(usage)).containsExactly(DiskGroup.STORED_FIELDS);
        assertThat(share(usage, DiskGroup.STORED_FIELDS).files()).isEqualTo(1);
        assertThat(keys(usage.notes())).containsExactly("client-commits-disk-unsized");
        assertThat(usage.notes().getFirst().fallback()).isEqualTo("2 files without a size, left out");
    }

    @Test
    void compoundSegmentsAreNotedOnTheCommit() {
        GetCommitResult commit = commit(
                List.of(segment("_0", true), segment("_1", false), segment("_2", true)),
                file("_0.cfs", 500L),
                file("_0.cfe", 10L),
                file("_0.si", 5L),
                file("_1.tim", 400L),
                file("_1.si", 5L),
                file("_2.cfs", 70L),
                file("_2.cfe", 10L),
                file("segments_1", 0L));

        DiskUsage usage = DiskUsages.ofCommit(commit);

        assertThat(groups(usage)).containsExactly(DiskGroup.COMPOUND, DiskGroup.POSTINGS, DiskGroup.OTHER);
        assertThat(share(usage, DiskGroup.COMPOUND).bytes()).isEqualTo(590);
        assertThat(keys(usage.notes())).containsExactly("client-commits-disk-compound-segments");
        assertThat(usage.notes().getFirst().fallback())
                .isEqualTo("2 of 3 segments in compound files, whose parts can't be told apart");
    }

    @Test
    void aSegmentHasItsOwnFiles() {
        Segment compound = segment("_0", true);
        Segment plain = segment("_1", false);
        GetCommitResult commit = commit(
                List.of(compound, plain),
                file("_0.cfs", 500L),
                file("_0.cfe", 10L),
                file("_0.si", 5L),
                file("_0_1.liv", 5L),
                file("_1.tim", 400L),
                file("_1.fdt", 100L),
                file("_1.si", 5L),
                file("segments_1", 50L));

        DiskUsage ofCompound = DiskUsages.ofSegment(compound, commit);
        DiskUsage ofPlain = DiskUsages.ofSegment(plain, commit);

        assertThat(ofCompound.bytes()).isEqualTo(520);
        assertThat(groups(ofCompound)).containsExactly(DiskGroup.COMPOUND, DiskGroup.DELETIONS, DiskGroup.OTHER);
        assertThat(keys(ofCompound.notes())).containsExactly("client-commits-disk-compound-segment");
        assertThat(ofPlain.bytes()).isEqualTo(505);
        assertThat(groups(ofPlain)).containsExactly(DiskGroup.POSTINGS, DiskGroup.STORED_FIELDS, DiskGroup.OTHER);
        assertThat(ofPlain.notes()).isEmpty();
    }

    @Test
    void anEmptyCommitHasNoGroups() {
        DiskUsage usage = DiskUsages.ofCommit(commit(List.of(), file("segments_1", null)));

        assertThat(usage.bytes()).isZero();
        assertThat(usage.files()).isZero();
        assertThat(usage.groups()).isEmpty();
        assertThat(keys(usage.notes())).containsExactly("client-commits-disk-unsized");
    }

    @Test
    void aGroupOfEmptyFilesIsKept() {
        DiskUsage usage = DiskUsages.ofCommit(commit(List.of(), file("segments_1", 0L)));

        assertThat(groups(usage)).containsExactly(DiskGroup.OTHER);
        assertThat(share(usage, DiskGroup.OTHER).share().fallback()).isEqualTo("0%");
    }
}
