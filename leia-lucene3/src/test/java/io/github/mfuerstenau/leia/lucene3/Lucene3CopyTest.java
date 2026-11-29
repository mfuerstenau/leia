package io.github.mfuerstenau.leia.lucene3;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.DirectoryKind;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.lucene.analysis.WhitespaceAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Version;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Lucene3CopyTest {

    @TempDir
    Path temp;

    @Test
    void termsComeInTheOrderOfTheirUtf8BytesNotOfTheirUtf16Units() throws IOException {
        // U+E000 sorts after a surrogate pair in UTF-16 (0xE000 > 0xD83D), before it in UTF-8 (EE < F0).
        String privateUse = "a";
        String emoji = "a😀";
        String[] words = {"b", emoji, privateUse, "a", "c😀", "c"};
        try (FSDirectory dir = FSDirectory.open(temp.toFile());
                IndexWriter writer = new IndexWriter(
                        dir, new IndexWriterConfig(Version.LUCENE_36, new WhitespaceAnalyzer(Version.LUCENE_36)))) {
            Document doc = new Document();
            doc.add(new Field("body", String.join(" ", words), Field.Store.NO, Field.Index.ANALYZED));
            writer.addDocument(doc);
        }

        List<String> terms = new ArrayList<>();
        try (RuntimeIndex index = new Lucene3Runtime().open(List.of(temp), DirectoryKind.FS)) {
            SegmentSource segment = index.copy().orElseThrow().segment(0);
            SegmentSource.TermsCursor cursor = segment.terms("body");
            for (byte[] term = cursor.next(); term != null; term = cursor.next()) {
                terms.add(new String(term, StandardCharsets.UTF_8));
                SegmentSource.PostingsCursor postings = cursor.postings();
                assertThat(postings.nextDoc()).isZero();
                assertThat(postings.freq()).isEqualTo(1);
            }
        }

        assertThat(terms).containsExactly("a", privateUse, emoji, "b", "c", "c😀");
    }
}
