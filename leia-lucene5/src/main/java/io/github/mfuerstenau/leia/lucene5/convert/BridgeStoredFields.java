package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex.StoredValue;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.apache.lucene.codecs.StoredFieldsReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.StoredFieldVisitor;

/** The stored fields of a source segment as Lucene 5's {@link StoredFieldsReader}. */
final class BridgeStoredFields extends StoredFieldsReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final WriteTracker tracker;

    BridgeStoredFields(SegmentSource source, FieldInfos infos, WriteTracker tracker) {
        this.source = source;
        this.infos = infos;
        this.tracker = tracker;
    }

    /** Thrown to stop at a field the visitor says {@code STOP} to. */
    private static final class Stop extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Stop() {
            super(null, null, false, false);
        }
    }

    @Override
    public void visitDocument(int docID, StoredFieldVisitor visitor) throws IOException {
        tracker.step(Writer.Phase.STORED_FIELDS);
        try {
            source.storedFields(docID, (field, value) -> {
                try {
                    visit(visitor, field, value);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (Stop _) {
            // The visitor needs no more fields.
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private void visit(StoredFieldVisitor visitor, String field, StoredValue value) throws IOException {
        FieldInfo info = infos.fieldInfo(field);
        if (info == null) {
            throw new IllegalStateException("a stored value of " + field + ", which " + source.name() + " hasn't");
        }
        switch (visitor.needsField(info)) {
            case STOP -> throw new Stop();
            case NO -> {
                // Skipped.
            }
            case YES -> {
                switch (value) {
                    case StoredValue.Text text ->
                        visitor.stringField(info, text.text().getBytes(StandardCharsets.UTF_8));
                    case StoredValue.Binary binary -> visitor.binaryField(info, binary.bytes());
                    case StoredValue.Numeric(Integer i) -> visitor.intField(info, i);
                    case StoredValue.Numeric(Long l) -> visitor.longField(info, l);
                    case StoredValue.Numeric(Float f) -> visitor.floatField(info, f);
                    case StoredValue.Numeric(Double d) -> visitor.doubleField(info, d);
                    case StoredValue.Numeric(Number other) -> visitor.longField(info, other.longValue());
                }
            }
        }
    }

    @Override
    public StoredFieldsReader clone() {
        return new BridgeStoredFields(source, infos, tracker);
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    @Override
    public long ramBytesUsed() {
        return 0;
    }

    @Override
    public java.util.Collection<org.apache.lucene.util.Accountable> getChildResources() {
        return java.util.List.of();
    }
}
