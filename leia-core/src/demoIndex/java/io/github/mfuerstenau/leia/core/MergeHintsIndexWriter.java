package io.github.mfuerstenau.leia.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.NoMergePolicy;
import org.apache.lucene.index.Term;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

/**
 * An index whose commit gets every merge hint of the commits screen (CO-4): {@value #SEGMENTS}
 * segments of {@value #SEGMENT_SIZE} documents in one commit, more than Lucene's {@code
 * TieredMergePolicy} keeps for their size, with {@value #DELETED_IN_ONE} documents deleted of
 * segment {@code _1} and {@value #DELETED_IN_OTHERS} of each other one, more than the 20 % it allows
 * of the commit and of {@code _1}. Written without merges, so that its segments stay.
 */
public final class MergeHintsIndexWriter {

    private static final int SEGMENTS = 12;
    private static final int SEGMENT_SIZE = 50;
    private static final int DELETED_IN_ONE = 45;
    private static final int DELETED_IN_OTHERS = 8;

    private MergeHintsIndexWriter() {}

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args[0]);
        // Start empty, so every run writes the same index.
        Files.createDirectories(dir);
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
        try (Directory directory = FSDirectory.open(dir);
                IndexWriter writer = new IndexWriter(
                        directory,
                        new IndexWriterConfig(new StandardAnalyzer())
                                .setMergePolicy(NoMergePolicy.INSTANCE)
                                .setUseCompoundFile(false))) {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                for (int i = 0; i < SEGMENT_SIZE; i++) {
                    int id = segment * SEGMENT_SIZE + i;
                    Document doc = new Document();
                    doc.add(new StringField("id", Integer.toString(id), Field.Store.YES));
                    doc.add(new TextField("body", "document " + id + " of segment " + segment, Field.Store.YES));
                    writer.addDocument(doc);
                }
                // A segment each.
                writer.flush();
            }
            for (int segment = 0; segment < SEGMENTS; segment++) {
                int deleted = segment == 1 ? DELETED_IN_ONE : DELETED_IN_OTHERS;
                for (int i = 0; i < deleted; i++) {
                    writer.deleteDocuments(new Term("id", Integer.toString(segment * SEGMENT_SIZE + i)));
                }
            }
            writer.commit();
        }
    }
}
