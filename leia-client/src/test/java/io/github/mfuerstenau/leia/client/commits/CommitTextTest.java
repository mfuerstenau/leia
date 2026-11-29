package io.github.mfuerstenau.leia.client.commits;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.FieldFormats;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/** How a commit and its segments are worded in any frontend (ADR 0136). */
class CommitTextTest {

    @Test
    void comparesLuceneVersions() {
        assertThat(CommitText.atLeast("9.10.0", 9, 10)).isTrue();
        assertThat(CommitText.atLeast("9.9.2", 9, 10)).isFalse();
        assertThat(CommitText.atLeast("10.0.0", 9, 10)).isTrue();
        assertThat(CommitText.atLeast("2.x", 6, 2)).isFalse();
        assertThat(CommitText.atLeast("unknown", 6, 2)).isTrue();
    }

    @Test
    void theUserDataInOneLineSortedAndEscaped() {
        assertThat(CommitText.userData(Map.of("b", "2", "a", "x\ny"))).isEqualTo("a=x\\ny, b=2");
        assertThat(CommitText.userData(Map.of("k", "v".repeat(50)))).isEqualTo("k=" + "v".repeat(40) + "…");
    }

    @Test
    void aTimestampDiagnosticAlsoAsUtc() {
        assertThat(CommitText.diagnostic("timestamp", "1000000000000"))
                .isEqualTo("1000000000000 (2001-09-09 01:46:40 UTC)");
        assertThat(CommitText.diagnostic("timestamp", "soon")).isEqualTo("soon");
        assertThat(CommitText.diagnostic("source", "flush")).isEqualTo("flush");
    }

    @Test
    void theDocumentsOfASegment() {
        assertThat(CommitText.documents(0, 0)).isEqualTo("No documents");
        assertThat(CommitText.documents(400, 1)).isEqualTo("Document 400");
        assertThat(CommitText.documents(400, 100)).isEqualTo("Documents 400–499");
    }

    @Test
    void theOverlaysOfASegment() {
        assertThat(CommitText.overlays(0, 0)).isEqualTo("–");
        assertThat(CommitText.overlays(1, 1)).isEqualTo("1 field, 1 layer");
        assertThat(CommitText.overlays(2, 4)).isEqualTo("2 fields, 4 layers");
    }

    @Test
    void theTotalSizeOfFilesIsKnownIfEachSizeIs() {
        CommitFile a = new CommitFile("_0.cfs", Optional.of("_0"), OptionalLong.of(1024));
        CommitFile b = new CommitFile("_0.si", Optional.of("_0"), OptionalLong.of(512));
        CommitFile missing = new CommitFile("_1.fdt", Optional.of("_1"), OptionalLong.empty());

        assertThat(CommitText.totalSize(List.of(a, b))).isEqualTo(1536L);
        assertThat(CommitText.totalSize(List.of(a, missing))).isNull();
    }

    @Test
    void theFieldsOfEachFormatByKind() {
        List<FieldFormats> fields = List.of(
                new FieldFormats("id", Optional.of("FST50"), Optional.empty(), Optional.empty()),
                new FieldFormats("body", Optional.of("Lucene104"), Optional.empty(), Optional.empty()),
                new FieldFormats("category", Optional.of("Lucene104"), Optional.of("Lucene90"), Optional.empty()));

        assertThat(CommitText.fieldFormats(fields))
                .isEqualTo(Map.of(
                        "postings", Map.of("FST50", List.of("id"), "Lucene104", List.of("body", "category")),
                        "doc values", Map.of("Lucene90", List.of("category"))));
        assertThat(CommitText.fieldFormats(fields).keySet()).containsExactly("postings", "doc values");
    }
}
