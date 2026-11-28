package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.IOSupplier;

/**
 * A source cursor as Lucene iterates documents: {@code nextDoc}, {@code advance} and {@code
 * advanceExact}. A cursor reads forward only, so going back opens a new one.
 */
final class Docs<C extends SegmentSource.DocCursor> {

    private final IOSupplier<C> open;
    private C cursor;
    private int doc = -1;
    /** The documents from it up to {@link #doc} have no value: the cursor went past them. */
    private int passedFrom = 0;

    Docs(IOSupplier<C> open) throws IOException {
        this.open = open;
        this.cursor = open.get();
    }

    /** The cursor, on {@link #docID()}. */
    C cursor() {
        return cursor;
    }

    int docID() {
        return doc;
    }

    int nextDoc() throws IOException {
        passedFrom = doc + 1;
        return step();
    }

    private int step() throws IOException {
        int next = cursor.nextDoc();
        doc = next == SegmentSource.NO_MORE_DOCS ? DocIdSetIterator.NO_MORE_DOCS : next;
        return doc;
    }

    int advance(int target) throws IOException {
        passedFrom = doc + 1;
        while (doc < target) {
            step();
        }
        return doc;
    }

    /** Whether {@code target} has a value; a target the cursor may have gone past opens a new one. */
    boolean advanceExact(int target) throws IOException {
        if (target == doc) {
            return true;
        }
        if (target < doc) {
            if (target >= passedFrom) {
                return false;
            }
            cursor = open.get();
            doc = -1;
        }
        return advance(target) == target;
    }
}
