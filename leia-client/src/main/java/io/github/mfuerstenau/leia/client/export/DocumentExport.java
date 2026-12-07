package io.github.mfuerstenau.leia.client.export;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.KnnVector;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.core.util.Separators;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exporting a document as JSON (ADR 0030): everything leia knows about it, put together in the
 * client from {@code getDocument}, {@code getStoredValue}, {@code getTermVector} and the rebuild job
 * of ADR 0029, which rebuilds the points too (ADR 0041). The format is versioned and leia's own; its
 * leaf values are the protocol records, binary as hex. The client writes the file, so it checks the
 * path as the backend checks a terms export (ADR 0022): never into an index directory (rule 1).
 * {@link DocumentExporter} runs the whole export (ADR 0126).
 */
public final class DocumentExport {

    /** The {@code format} of an export. */
    public static final String FORMAT = "leia-document";

    /** The {@code version} of the format; a change to it, or to a protocol record in it, bumps it. */
    public static final int VERSION = 3;

    /**
     * A document as leia exports it.
     *
     * @param index the path that was opened
     * @param indexDirectory the index directory the document is in, as shown; null with only one
     * @param indexedTerms whether the indexed terms and points were rebuilt; if not, no field has
     *     {@code indexed} or {@code points}
     * @param fields the fields in which the document has something, in field number order
     */
    public record ExportedDocument(
            String format,
            int version,
            String index,
            @Nullable String indexDirectory,
            int docId,
            boolean deleted,
            boolean indexedTerms,
            List<ExportedField> fields) {}

    /**
     * What the document has in one field.
     *
     * @param number the field number; null if the index doesn't know the field
     * @param flags as the documents screen shows them
     * @param indexOptions what the postings of the field hold, over the whole index
     * @param norm the norm; null if the document has none in the field
     * @param stored the stored values, in the order they were added, whole
     * @param docValues the doc values; null if the document has none in the field
     * @param vector the KNN vector; null if the document has none in the field (version 2, ADR 0040)
     * @param termVector the term vector, in term order; null if the document has none in the field
     * @param indexed the terms the field was indexed with; null if the field has no postings or the
     *     terms weren't rebuilt
     * @param points the points the field was indexed with, as bytes per dimension in hex; null if the
     *     field has no points or they weren't rebuilt (version 3, ADR 0041)
     */
    public record ExportedField(
            String name,
            @Nullable Integer number,
            String flags,
            IndexOptions indexOptions,
            @Nullable Long norm,
            List<StoredValue> stored,
            @Nullable DocValues docValues,
            @Nullable KnnVector vector,
            @Nullable List<TermVectorTerm> termVector,
            @Nullable IndexedTerms indexed,
            @Nullable List<PointValue> points) {}

    /** The rebuilt terms of a field (ADR 0029), in term order, with their occurrences in the document. */
    public record IndexedTerms(ReconstructSource source, List<TermVectorTerm> terms) {}

    /**
     * What the backend says about a document, with every stored value whole: all of an export but
     * the rebuilt terms.
     *
     * @param termVectors the term vectors, by field name
     */
    public record DocumentData(GetDocumentResult document, Map<String, List<TermVectorTerm>> termVectors) {}

    /** Where {@link #load} gets a document from: the backend, or a test's data. */
    public interface Fetch {

        /** {@code getDocument}. */
        CompletionStage<GetDocumentResult> document(int docId);

        /** {@code getStoredValue}. */
        CompletionStage<StoredValue> storedValue(int docId, String field, int index);

        /** {@code getTermVector}. */
        CompletionStage<List<TermVectorTerm>> termVector(int docId, String field);
    }

    /**
     * serde's {@code to_string_pretty}, as the Rust TUI wrote the format: two spaces, {@code ": "},
     * {@code []} for an empty array, {@code \n} on every platform, and lowercase hex in
     * the escape of a control character (the mapper's part).
     */
    private static final DefaultPrettyPrinter PRETTY = new DefaultPrettyPrinter(Separators.createDefaultInstance()
                    .withObjectNameValueSpacing(Separators.Spacing.AFTER)
                    .withArrayEmptySeparator("")
                    .withObjectEmptySeparator(""))
            .withObjectIndenter(new DefaultIndenter("  ", "\n"))
            .withArrayIndenter(new DefaultIndenter("  ", "\n"));

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .disable(JsonWriteFeature.WRITE_HEX_UPPER_CASE)
            .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_ABSENT))
            .build();

    private static final ObjectWriter WRITER = MAPPER.writer().with(PRETTY);

    private DocumentExport() {}

    /**
     * Document {@code docId}, with every stored value that {@code getDocument} cuts fetched whole,
     * and, {@code withTermVectors}, the term vector of every field that has one; an index that an old
     * Lucene reads may lack them (ADR 0044). The calls are made one after the other, and the first
     * that fails fails the load.
     */
    public static CompletionStage<DocumentData> load(Fetch fetch, int docId, boolean withTermVectors) {
        return fetch.document(docId).thenCompose(document -> {
            List<DocumentField> fields = new ArrayList<>(document.fields());
            Map<String, List<TermVectorTerm>> termVectors = new HashMap<>();
            CompletionStage<Void> chain = CompletableFuture.completedFuture(null);
            for (int at = 0; at < fields.size(); at++) {
                DocumentField field = fields.get(at);
                List<StoredValue> stored = new ArrayList<>(field.stored());
                for (int index = 0; index < stored.size(); index++) {
                    if (stored.get(index).fullLength().isPresent()) {
                        int i = index;
                        chain = chain.thenCompose(_ -> fetch.storedValue(docId, field.name(), i))
                                .thenAccept(value -> stored.set(i, value));
                    }
                }
                int f = at;
                chain = chain.thenRun(() -> fields.set(
                        f,
                        new DocumentField(
                                field.name(),
                                field.norm(),
                                List.copyOf(stored),
                                field.docValues(),
                                field.hasTermVector(),
                                field.vector())));
                if (withTermVectors && field.hasTermVector()) {
                    chain = chain.thenCompose(_ -> fetch.termVector(docId, field.name()))
                            .thenAccept(terms -> termVectors.put(field.name(), terms));
                }
            }
            return chain.thenApply(_ -> new DocumentData(
                    new GetDocumentResult(document.docId(), document.deleted(), List.copyOf(fields)),
                    Map.copyOf(termVectors)));
        });
    }

    /**
     * The export of {@code data}, with the fields {@code schema} describes. {@code rebuilt} holds
     * the indexed terms and points, or is null if they weren't rebuilt; {@code indexDirectory} is the
     * index directory the document is in, or null with only one.
     */
    public static ExportedDocument assemble(
            DocumentData data,
            @Nullable List<ReconstructedField> rebuilt,
            Function<String, Optional<IndexField>> schema,
            String index,
            @Nullable String indexDirectory) {
        Map<String, ReconstructedField> byField = new LinkedHashMap<>();
        if (rebuilt != null) {
            rebuilt.forEach(field -> byField.put(field.field(), field));
        }
        List<ExportedField> fields = new ArrayList<>();
        for (DocumentField field : data.document().fields()) {
            Optional<ReconstructedField> indexed = Optional.ofNullable(byField.remove(field.name()));
            boolean hasTerms = indexed.filter(f -> !f.terms().isEmpty()).isPresent();
            boolean hasPoints = indexed.filter(f -> !f.points().isEmpty()).isPresent();
            if (FieldFlags.isEmpty(field) && !hasTerms && !hasPoints) {
                continue;
            }
            Optional<IndexField> info = schema.apply(field.name());
            boolean postings =
                    info.map(f -> f.indexOptions() != IndexOptions.NONE).orElse(true);
            boolean points = info.map(f -> f.pointDimensionCount() > 0).orElse(hasPoints);
            fields.add(new ExportedField(
                    field.name(),
                    info.map(IndexField::number).orElse(null),
                    FieldFlags.of(info.orElse(null), field),
                    info.map(IndexField::indexOptions).orElse(IndexOptions.NONE),
                    field.norm().isPresent() ? field.norm().getAsLong() : null,
                    field.stored(),
                    field.docValues().orElse(null),
                    field.vector().orElse(null),
                    data.termVectors().get(field.name()),
                    indexed.filter(_ -> postings)
                            .map(f -> new IndexedTerms(f.source(), f.terms()))
                            .orElse(null),
                    indexed.filter(_ -> points).map(ReconstructedField::points).orElse(null)));
        }
        return new ExportedDocument(
                FORMAT,
                VERSION,
                index,
                indexDirectory,
                data.document().docId(),
                data.document().deleted(),
                rebuilt != null,
                List.copyOf(fields));
    }

    /** {@code document} as pretty-printed JSON, ending in a line break. */
    public static String toJson(ExportedDocument document) {
        return WRITER.writeValueAsString(document) + "\n";
    }

    /** An export read back; anything it doesn't know fails. */
    public static ExportedDocument fromJson(String json) {
        return MAPPER.readValue(json, ExportedDocument.class);
    }

    /** The file an export is offered to: {@code doc-<id>.json}. */
    public static String defaultFile(int docId) {
        return "doc-" + docId + ".json";
    }

    /**
     * Checks that an export may write {@code path}, as the backend checks a terms export (ADR 0022):
     * an absolute path whose directory exists, outside and not below every index directory in {@code
     * indexDirs}, not a directory or a symbolic link, and not there yet unless {@code overwrite}.
     * Real paths are compared, so a link into an index directory is caught. Returns why not.
     */
    public static Optional<Message> checkTarget(Path path, boolean overwrite, List<String> indexDirs) {
        if (!path.isAbsolute()) {
            return Optional.of(Messages.of("client-export-not-absolute", Arg.text("path", path.toString())));
        }
        Path parent = path.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            return Optional.of(Messages.of(
                    "client-export-no-directory", Arg.text("path", String.valueOf(parent == null ? path : parent))));
        }
        Path realParent;
        try {
            realParent = parent.toRealPath();
        } catch (IOException e) {
            return Optional.of(
                    Messages.of("client-export-cannot-resolve", Arg.text("path", parent.toString()), reason(e)));
        }
        for (String dir : indexDirs) {
            Path realDir;
            try {
                realDir = Path.of(dir).toRealPath();
            } catch (IOException _) {
                realDir = Path.of(dir);
            }
            if (realParent.startsWith(realDir)) {
                return Optional.of(Messages.of("client-export-index-directory", Arg.text("path", dir)));
            }
        }
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        } catch (IOException _) {
            return Optional.empty();
        }
        if (attributes.isSymbolicLink()) {
            return Optional.of(Messages.of("client-export-symbolic-link", Arg.text("path", path.toString())));
        }
        if (attributes.isDirectory()) {
            return Optional.of(Messages.of("client-export-is-directory", Arg.text("path", path.toString())));
        }
        return overwrite ? Optional.empty() : Optional.of(fileExists(path.toString()));
    }

    /**
     * Writes {@code text} to {@code path} after {@link #checkTarget}. If writing fails, what was
     * written is deleted. Returns why it wasn't written.
     */
    public static Optional<Message> writeFile(Path path, String text, boolean overwrite, List<String> indexDirs) {
        Optional<Message> refused = checkTarget(path, overwrite, indexDirs);
        if (refused.isPresent()) {
            return refused;
        }
        OpenOption[] options = overwrite
                ? new OpenOption[] {
                    StandardOpenOption.WRITE, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING
                }
                : new OpenOption[] {StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW};
        FileChannel channel;
        try {
            channel = FileChannel.open(path, options);
        } catch (FileAlreadyExistsException _) {
            return Optional.of(fileExists(path.toString()));
        } catch (IOException e) {
            return Optional.of(
                    Messages.of("client-export-cannot-create", Arg.text("path", path.toString()), reason(e)));
        }
        try (channel) {
            ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
            channel.force(true);
            return Optional.empty();
        } catch (IOException e) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException _) {
                // What was written stays; the error says the export failed.
            }
            return Optional.of(Messages.of("client-export-cannot-write", Arg.text("path", path.toString()), reason(e)));
        }
    }

    /** Why {@code path} isn't written: it is there already. */
    public static Message fileExists(String path) {
        return Messages.of("client-export-file-exists", Arg.text("path", path));
    }

    /** What went wrong, without the path that the message names anyway: the OS's words, or leia's. */
    private static Arg reason(IOException e) {
        if (e instanceof NoSuchFileException) {
            return Arg.key("reason", "client-export-no-such-file");
        }
        if (e instanceof FileSystemException fs && fs.getReason() != null) {
            return Arg.text("reason", fs.getReason());
        }
        if (e instanceof FileSystemException) {
            return Arg.text("reason", e.getClass().getSimpleName());
        }
        return Arg.text(
                "reason", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
    }
}
