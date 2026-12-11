package io.github.mfuerstenau.leia.lucene7;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.FieldType;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.NoMergePolicy;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

/**
 * Writes a test index whose segments index two fields differently with Lucene 6.6 (build tooling,
 * not part of leia), which Lucene 9 and later refuse (OV-5, ADR 0160).
 *
 * <p>Compiled against and run with the unrelocated lucene-core 6.6.6 only (see {@code
 * leia-lucene7/build.gradle.kts}). Three commits under {@link NoMergePolicy}, a segment each, of two
 * documents each, with:
 *
 * <ul>
 *   <li>{@code id}, stored and not analyzed, alike in every segment;
 *   <li>{@code body}, with positions and offsets in {@code _0}, freqs only in {@code _1} and docs
 *       only in {@code _2};
 *   <li>{@code title}, with norms in {@code _0} and {@code _2}, without in {@code _1}.
 * </ul>
 */
public final class Lucene6SchemaIndexWriter {

    private Lucene6SchemaIndexWriter() {}

    public static void main(String[] args) throws IOException {
        Path dir = Path.of(args[0]);
        // Start empty, so every run writes the same files.
        Files.createDirectories(dir);
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
        IndexWriterConfig config = new IndexWriterConfig(new StandardAnalyzer())
                .setOpenMode(IndexWriterConfig.OpenMode.CREATE)
                .setUseCompoundFile(false)
                .setMergePolicy(NoMergePolicy.INSTANCE);
        IndexOptions[] body = {
            IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, IndexOptions.DOCS_AND_FREQS, IndexOptions.DOCS
        };
        boolean[] titleNorms = {true, false, true};
        try (Directory directory = FSDirectory.open(dir);
                IndexWriter writer = new IndexWriter(directory, config)) {
            int id = 0;
            for (int segment = 0; segment < body.length; segment++) {
                FieldType bodyType = new FieldType();
                bodyType.setTokenized(true);
                bodyType.setIndexOptions(body[segment]);
                bodyType.freeze();
                FieldType titleType = new FieldType();
                titleType.setTokenized(true);
                titleType.setStored(true);
                titleType.setIndexOptions(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS);
                titleType.setOmitNorms(!titleNorms[segment]);
                titleType.freeze();
                for (int i = 0; i < 2; i++) {
                    id++;
                    Document doc = new Document();
                    doc.add(new StringField("id", Integer.toString(id), Field.Store.YES));
                    doc.add(new Field("title", "title of document " + id, titleType));
                    doc.add(new Field("body", "the quick brown fox jumps over the lazy dog " + id, bodyType));
                    writer.addDocument(doc);
                }
                writer.commit();
            }
        }
        // Left behind by the writer; leia's tests check that reading writes none.
        Files.deleteIfExists(dir.resolve("write.lock"));
    }
}
