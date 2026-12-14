package io.github.mfuerstenau.leia.runtime.support;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;

/**
 * A source cursor as Lucene iterates documents: {@code nextDoc}, {@code advance} and {@code
 * advanceExact}, with {@link SegmentSource#NO_MORE_DOCS}, which is Lucene's {@code NO_MORE_DOCS} in
 * every version. A cursor reads forward only, so going back opens a new one.
 *
 * @param <C> the cursor
 */
public final class CursorDocs<C extends SegmentSource.DocCursor> {

    /** Opens a cursor anew. */
    @FunctionalInterface
    public interface Opener<C> {
        /** A new cursor, before its first document. */
        C open() throws IOException;
    }

    private final Opener<C> open;
    private C cursor;
    private int doc = -1;

    /** The documents from it up to {@link #doc} have no value: the cursor went past them. */
    private int passedFrom = 0;

    /** The documents of the cursors that {@code open} opens; opens the first. */
    public CursorDocs(Opener<C> open) throws IOException {
        this.open = open;
        this.cursor = open.open();
    }

    /** The cursor, on {@link #docID()}. */
    public C cursor() {
        return cursor;
    }

    /** The current document, -1 before the first. */
    public int docID() {
        return doc;
    }

    /** The next document, or {@link SegmentSource#NO_MORE_DOCS}. */
    public int nextDoc() throws IOException {
        passedFrom = doc + 1;
        doc = cursor.nextDoc();
        return doc;
    }

    /** The first document from {@code target} on, or {@link SegmentSource#NO_MORE_DOCS}. */
    public int advance(int target) throws IOException {
        passedFrom = doc + 1;
        while (doc < target) {
            doc = cursor.nextDoc();
        }
        return doc;
    }

    /** Whether {@code target} has a value; a target the cursor may have gone past opens a new one. */
    public boolean advanceExact(int target) throws IOException {
        if (target == doc) {
            return true;
        }
        if (target < doc) {
            if (target >= passedFrom) {
                return false;
            }
            cursor = open.open();
            doc = -1;
        }
        return advance(target) == target;
    }
}
