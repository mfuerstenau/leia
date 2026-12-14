package io.github.mfuerstenau.leia.server.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTermEncoding;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/**
 * A field's terms in one segment un-inverted into a value per document, as Lucene's {@code
 * FieldCache} did at search time (ADR 0166): one pass over the terms and their postings, in which a
 * document's later term overwrites its earlier one, so that a document with several terms keeps the
 * last in term order.
 */
final class TermValues {

    private TermValues() {}

    /**
     * What a field's un-inversion found, its deleted documents left out.
     *
     * @param documents the documents that got a value
     * @param several the documents with several terms
     * @param skipped the terms that weren't numbers of the kind asked for
     */
    record Counts(long documents, long several, long skipped) {

        static final Counts NONE = new Counts(0, 0, 0);

        Counts plus(Counts other) {
            return new Counts(documents + other.documents, several + other.several, skipped + other.skipped);
        }
    }

    /** A segment's {@code SORTED} doc values: a term ordinal per document, -1 for none, and the terms. */
    static final class Sorted {
        private final int[] ords;
        private final List<byte[]> terms;
        private final Counts counts;

        private Sorted(int[] ords, List<byte[]> terms, Counts counts) {
            this.ords = ords;
            this.terms = terms;
            this.counts = counts;
        }

        Counts counts() {
            return counts;
        }

        /** A new cursor over the values, before the first document. */
        SegmentSource.SortedCursor cursor() {
            return new SegmentSource.SortedCursor() {
                private int doc = -1;

                @Override
                public int nextDoc() {
                    do {
                        doc++;
                    } while (doc < ords.length && ords[doc] < 0);
                    if (doc >= ords.length) {
                        doc = SegmentSource.NO_MORE_DOCS;
                    }
                    return doc;
                }

                @Override
                public int ordValue() {
                    return ords[doc];
                }

                @Override
                public int valueCount() {
                    return terms.size();
                }

                @Override
                public byte[] lookupOrd(int ord) {
                    return terms.get(ord).clone();
                }
            };
        }
    }

    /** A segment's {@code NUMERIC} doc values: a number per document that has one. */
    static final class Numbers {
        private final long[] values;
        private final BitSet has;
        private final Counts counts;

        private Numbers(long[] values, BitSet has, Counts counts) {
            this.values = values;
            this.has = has;
            this.counts = counts;
        }

        Counts counts() {
            return counts;
        }

        /** A new cursor over the values, before the first document. */
        SegmentSource.NumericCursor cursor() {
            return new SegmentSource.NumericCursor() {
                private int doc = -1;

                @Override
                public int nextDoc() {
                    int next = has.nextSetBit(doc + 1);
                    doc = next < 0 ? SegmentSource.NO_MORE_DOCS : next;
                    return doc;
                }

                @Override
                public long longValue() {
                    return values[doc];
                }
            };
        }
    }

    /**
     * The terms of {@code field} as {@code SORTED} doc values: each document's last term. The terms are
     * those some document keeps, so that the ordinals have no holes, which {@code CheckIndex} refuses.
     *
     * @param progress gets the terms read so far; it throws to stop
     */
    static Sorted sorted(SegmentSource source, String field, ScanProgress progress) throws IOException {
        int[] termOf = new int[source.maxDoc()];
        Arrays.fill(termOf, -1);
        BitSet several = new BitSet();
        List<byte[]> terms = new ArrayList<>();
        SegmentSource.TermsCursor cursor = source.terms(field);
        long read = 0;
        if (cursor != null) {
            for (byte[] term = cursor.next(); term != null; term = cursor.next()) {
                int index = terms.size();
                terms.add(term);
                SegmentSource.PostingsCursor postings = cursor.postings();
                for (int doc = postings.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = postings.nextDoc()) {
                    if (termOf[doc] >= 0) {
                        several.set(doc);
                    }
                    termOf[doc] = index;
                }
                read = step(progress, read);
            }
        }
        progress.scanned(read);
        int[] ordOf = new int[terms.size()];
        Arrays.fill(ordOf, -1);
        BitSet seen = new BitSet();
        for (int doc = 0; doc < termOf.length; doc++) {
            if (termOf[doc] >= 0) {
                ordOf[termOf[doc]] = 0;
                seen.set(doc);
            }
        }
        List<byte[]> kept = new ArrayList<>();
        for (int index = 0; index < ordOf.length; index++) {
            if (ordOf[index] == 0) {
                ordOf[index] = kept.size();
                kept.add(terms.get(index));
            }
        }
        for (int doc = 0; doc < termOf.length; doc++) {
            if (termOf[doc] >= 0) {
                termOf[doc] = ordOf[termOf[doc]];
            }
        }
        return new Sorted(termOf, List.copyOf(kept), counts(source, seen, several, 0));
    }

    /**
     * The terms of {@code field} as {@code NUMERIC} doc values of {@code kind}: each document's last
     * term that is a number. A segment whose first term is a trie term reads the full-precision terms
     * alone, which sort first; another reads decimal text.
     *
     * @param kind a numeric kind, not {@code SORTED}
     * @param progress gets the terms read so far; it throws to stop
     * @throws IllegalArgumentException if the segment's terms are trie terms of the other width
     */
    static Numbers numbers(SegmentSource source, String field, ConvertDocValuesKind kind, ScanProgress progress)
            throws IOException {
        long[] values = new long[source.maxDoc()];
        BitSet has = new BitSet();
        BitSet several = new BitSet();
        long skipped = 0;
        long read = 0;
        SegmentSource.TermsCursor cursor = source.terms(field);
        byte[] term = cursor == null ? null : cursor.next();
        if (cursor != null && term != null) {
            ConvertTermEncoding encoding = TrieTerms.encoding(term);
            if (!DocValuesDerivation.fits(kind, encoding)) {
                throw new IllegalArgumentException(
                        field + " in " + source.name() + " holds " + encoding + ", not " + kind);
            }
            for (; term != null; term = cursor.next()) {
                long value;
                if (encoding == ConvertTermEncoding.TEXT) {
                    try {
                        value = parse(new String(term, StandardCharsets.UTF_8), kind);
                    } catch (NumberFormatException _) {
                        skipped++;
                        read = step(progress, read);
                        continue;
                    }
                } else if (TrieTerms.fullPrecision(term, encoding)) {
                    value = trie(term, kind);
                } else {
                    break;
                }
                SegmentSource.PostingsCursor postings = cursor.postings();
                for (int doc = postings.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = postings.nextDoc()) {
                    if (has.get(doc)) {
                        several.set(doc);
                    }
                    has.set(doc);
                    values[doc] = value;
                }
                read = step(progress, read);
            }
        }
        progress.scanned(read);
        return new Numbers(values, has, counts(source, has, several, skipped));
    }

    /** One more term read, reported every {@link Writer#PROGRESS_INTERVAL} terms. */
    private static long step(ScanProgress progress, long read) {
        long next = read + 1;
        if (next % Writer.PROGRESS_INTERVAL == 0) {
            progress.scanned(next);
        }
        return next;
    }

    /** Decimal text as {@code FieldCache}'s default parsers read it, as its doc values store it. */
    private static long parse(String text, ConvertDocValuesKind kind) {
        return switch (kind) {
            case INT -> Integer.parseInt(text);
            case LONG -> Long.parseLong(text);
            case FLOAT -> Float.floatToRawIntBits(Float.parseFloat(text));
            case DOUBLE -> Double.doubleToRawLongBits(Double.parseDouble(text));
            case SORTED -> throw new IllegalArgumentException("SORTED is no number");
        };
    }

    /** A full-precision trie term, as its doc values store it. */
    private static long trie(byte[] term, ConvertDocValuesKind kind) {
        return switch (kind) {
            case INT -> TrieTerms.decodeInt(term);
            case LONG -> TrieTerms.decodeLong(term);
            case FLOAT -> Float.floatToRawIntBits(TrieTerms.sortableToFloat(TrieTerms.decodeInt(term)));
            case DOUBLE -> Double.doubleToRawLongBits(TrieTerms.sortableToDouble(TrieTerms.decodeLong(term)));
            case SORTED -> throw new IllegalArgumentException("SORTED is no number");
        };
    }

    /** The documents of {@code seen} and {@code several} that aren't deleted. */
    private static Counts counts(SegmentSource source, BitSet seen, BitSet several, long skipped) throws IOException {
        BitSet liveSeen = (BitSet) seen.clone();
        BitSet liveSeveral = (BitSet) several.clone();
        for (int doc : source.deletedDocs()) {
            liveSeen.clear(doc);
            liveSeveral.clear(doc);
        }
        return new Counts(liveSeen.cardinality(), liveSeveral.cardinality(), skipped);
    }
}
