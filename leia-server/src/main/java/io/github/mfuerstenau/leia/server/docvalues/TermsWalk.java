package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * A sorted field's doc values and its terms read side by side in byte order (ADR 0167): what is in
 * both, what is in one only, and whether the values only in the doc values are terms once lowercased.
 * JDK-only, over two page readers, so that it needs no pass over the documents.
 */
public final class TermsWalk {

    /** How many entries one read asks for. */
    static final int PAGE = 1000;

    /** A page of entries in byte order, and the start of the next. */
    public record Page(List<byte[]> entries, byte @Nullable [] next) {}

    /** Reads one side forward, a page at a time. */
    @FunctionalInterface
    public interface Side {
        /** Up to {@code limit} entries from {@code from} on, or from the first if it is null. */
        Page read(byte @Nullable [] from, int limit) throws IOException;
    }

    /** Whether a term is in the field, for the lowercase check. */
    @FunctionalInterface
    public interface Lookup {
        boolean isTerm(byte[] term) throws IOException;
    }

    /**
     * What the walk found.
     *
     * @param lowercaseChecked of the values only in the doc values, how many were looked up lowercased
     * @param lowercaseTerms of those, how many are a term once lowercased
     */
    public record Outcome(
            long both,
            long onlyDocValues,
            long onlyTerms,
            List<byte[]> firstOnlyDocValues,
            List<byte[]> firstOnlyTerms,
            long lowercaseChecked,
            long lowercaseTerms) {}

    private final Side docValues;
    private final Side terms;
    private final Lookup lookup;
    private final int sample;
    private final int maxLowercase;

    /**
     * @param sample how many of the first values only in either side to keep
     * @param maxLowercase how many of the values only in the doc values to look up lowercased
     */
    public TermsWalk(Side docValues, Side terms, Lookup lookup, int sample, int maxLowercase) {
        this.docValues = docValues;
        this.terms = terms;
        this.lookup = lookup;
        this.sample = sample;
        this.maxLowercase = maxLowercase;
    }

    /** Walks both sides to their ends, telling {@code progress} the entries read after each page. */
    public Outcome walk(ScanProgress progress) throws IOException {
        Cursor values = new Cursor(docValues);
        Cursor words = new Cursor(terms);
        long both = 0;
        long onlyDocValues = 0;
        long onlyTerms = 0;
        List<byte[]> firstOnlyDocValues = new ArrayList<>();
        List<byte[]> firstOnlyTerms = new ArrayList<>();
        long lowercaseChecked = 0;
        long lowercaseTerms = 0;
        long reported = 0;
        while (values.current() != null || words.current() != null) {
            byte[] value = values.current();
            byte[] term = words.current();
            if (value != null && (term == null || Arrays.compareUnsigned(value, term) < 0)) {
                onlyDocValues++;
                if (firstOnlyDocValues.size() < sample) {
                    firstOnlyDocValues.add(value);
                }
                if (lowercaseChecked < maxLowercase) {
                    lowercaseChecked++;
                    byte @Nullable [] lower = lowercase(value);
                    if (lower != null && lookup.isTerm(lower)) {
                        lowercaseTerms++;
                    }
                }
                values.advance();
            } else if (term != null && (value == null || Arrays.compareUnsigned(value, term) > 0)) {
                onlyTerms++;
                if (firstOnlyTerms.size() < sample) {
                    firstOnlyTerms.add(term);
                }
                words.advance();
            } else {
                both++;
                values.advance();
                words.advance();
            }
            long read = values.read + words.read;
            if (read - reported >= PAGE) {
                progress.scanned(read);
                reported = read;
            }
        }
        progress.scanned(values.read + words.read);
        return new Outcome(
                both,
                onlyDocValues,
                onlyTerms,
                List.copyOf(firstOnlyDocValues),
                List.copyOf(firstOnlyTerms),
                lowercaseChecked,
                lowercaseTerms);
    }

    /** A value lowercased, if it is UTF-8 and lowercasing changes it; null otherwise. */
    static byte @Nullable [] lowercase(byte[] value) {
        String text;
        try {
            text = StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(value))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.equals(text) ? null : lower.getBytes(StandardCharsets.UTF_8);
    }

    /** One side, read a page at a time. */
    private static final class Cursor {
        private final Side side;
        private List<byte[]> page = List.of();
        private int at;
        private byte @Nullable [] next;
        long read;

        Cursor(Side side) throws IOException {
            this.side = side;
            fill(null);
        }

        private void fill(byte @Nullable [] from) throws IOException {
            Page read = side.read(from, PAGE);
            page = read.entries();
            next = read.next();
            at = 0;
        }

        byte @Nullable [] current() {
            return at < page.size() ? page.get(at) : null;
        }

        void advance() throws IOException {
            at++;
            read++;
            if (at == page.size() && next != null) {
                fill(next);
            }
        }
    }
}
