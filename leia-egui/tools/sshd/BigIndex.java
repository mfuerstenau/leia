import java.nio.file.Path;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.FSDirectory;

/**
 * Writes the remote checks' big index (ADR 0158): a field {@code key} with a unique term per
 * document, so that its terms' export is tens of MiB and its fetch over ssh many parts of
 * {@code readExport}. Run with Lucene 10's jars from leia's {@code runtimes/lucene10/}:
 *
 * <pre>java -cp '/opt/leia/runtimes/lucene10/*' BigIndex.java /data/big [documents]</pre>
 */
public class BigIndex {
    public static void main(String[] args) throws Exception {
        Path path = Path.of(args[0]);
        int documents = args.length > 1 ? Integer.parseInt(args[1]) : 2_000_000;
        try (var dir = FSDirectory.open(path);
                var writer = new IndexWriter(dir, new IndexWriterConfig().setRAMBufferSizeMB(256))) {
            for (int i = 0; i < documents; i++) {
                var doc = new Document();
                doc.add(new StringField("key", String.format("key-%08d-%08x", i, i * 0x9E3779B1), Field.Store.NO));
                doc.add(new StringField("bucket", "b" + (i % 1000), Field.Store.YES));
                writer.addDocument(doc);
            }
            writer.forceMerge(1);
        }
        System.out.println("wrote " + documents + " documents to " + path);
    }
}
