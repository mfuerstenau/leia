package io.github.mfuerstenau.leia.server.terms;

import io.github.mfuerstenau.leia.runtime.Terms;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The terms just before a term (ADR 0164), or a sorted field's doc values just before a value (ADR
 * 0167), which a runtime can't give: it reads them forward only. They are read forward from ever
 * shorter starts of the sought one, each read stopping where the one before began, until enough are
 * found or the read began at the field's first. A read past the cap stops the look with what the reads
 * before found, so that {@code getTerms} and {@code getDocValues} stay short.
 */
public final class TermsBefore {

    /** The most terms the look reads. */
    static final int CAP = 10_000;

    /** How many terms one read of the runtime asks for. */
    private static final int PAGE = 1000;

    private TermsBefore() {}

    /** A page of entries in byte order from a start on, as {@link Terms#terms} reads them. */
    public record Page<E>(List<E> entries, byte @Nullable [] next) {}

    /** Reads entries forward, a page at a time. */
    @FunctionalInterface
    public interface PageReader<E> {
        /** Up to {@code limit} entries from {@code from} on, or from the first if it is null. */
        Page<E> read(byte @Nullable [] from, int limit) throws IOException;
    }

    /** Up to {@code count} of the terms of {@code field} just before {@code target}, in term order. */
    public static List<Terms.TermEntry> find(Terms terms, String field, byte[] target, int count) throws IOException {
        return find(terms, field, target, count, CAP);
    }

    static List<Terms.TermEntry> find(Terms terms, String field, byte[] target, int count, int cap) throws IOException {
        return find(
                (from, limit) -> {
                    Terms.TermsPage page = terms.terms(field, from, limit);
                    return new Page<>(page.terms(), page.next());
                },
                Terms.TermEntry::term,
                target,
                count,
                cap);
    }

    /**
     * Up to {@code count} of the entries that {@code reader} reads just before {@code target}, in byte
     * order, such as the values of a sorted field's doc values (ADR 0167).
     */
    public static <E> List<E> find(PageReader<E> reader, Function<E, byte[]> key, byte[] target, int count)
            throws IOException {
        return find(reader, key, target, count, CAP);
    }

    static <E> List<E> find(PageReader<E> reader, Function<E, byte[]> key, byte[] target, int count, int cap)
            throws IOException {
        List<E> found = new ArrayList<>();
        if (count <= 0) {
            return found;
        }
        byte[] upper = target;
        int read = 0;
        for (int length = previousStart(target, target.length); length >= 0; length = previousStart(target, length)) {
            byte[] from = Arrays.copyOf(target, length);
            List<E> run = new ArrayList<>();
            int left = cap - read;
            if (!readUpTo(reader, key, from, upper, run, left)) {
                return found;
            }
            read += run.size();
            run.addAll(found);
            found = new ArrayList<>(run.subList(Math.max(run.size() - count, 0), run.size()));
            if (found.size() >= count || length == 0) {
                return found;
            }
            upper = from;
        }
        return found;
    }

    /**
     * Adds the entries from {@code from} up to {@code upper}, excluded, to {@code run}.
     *
     * @return false if there were more than {@code left} of them
     */
    private static <E> boolean readUpTo(
            PageReader<E> reader, Function<E, byte[]> key, byte[] from, byte[] upper, List<E> run, int left)
            throws IOException {
        byte @Nullable [] next = from;
        while (next != null) {
            Page<E> page = reader.read(next.length == 0 ? null : next, Math.min(PAGE, left - run.size() + 1));
            for (E entry : page.entries()) {
                if (Arrays.compareUnsigned(key.apply(entry), upper) >= 0) {
                    return true;
                }
                if (run.size() == left) {
                    return false;
                }
                run.add(entry);
            }
            next = page.next();
        }
        return true;
    }

    /**
     * The length of the longest start of {@code term} shorter than {@code length} that ends between
     * two characters of its UTF-8, never inside one; -1 below 0. A binary term is cut the same way.
     */
    private static int previousStart(byte[] term, int length) {
        int start = length - 1;
        while (start > 0 && (term[start] & 0xC0) == 0x80) {
            start--;
        }
        return start;
    }
}
