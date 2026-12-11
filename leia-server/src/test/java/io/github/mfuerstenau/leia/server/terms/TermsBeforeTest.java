package io.github.mfuerstenau.leia.server.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.Terms;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.LongConsumer;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The terms just before a term, read forward from shorter starts of it (ADR 0164). */
class TermsBeforeTest {

    private static final List<String> LAMPS = List.of("apple", "lamp", "lamps", "large", "lazy");

    @Test
    void findsTheTermsBeforeOneInNoneThroughShorterStartsOfIt() throws Exception {
        SortedTerms terms = new SortedTerms(LAMPS);

        assertThat(before(terms, "lampshade", 2)).containsExactly("lamp", "lamps");
        // "lampshad" to "lampsh" find nothing, "lamps" finds "lamps" and "lamp" "lamp", which makes two.
        assertThat(terms.froms).containsExactly("lampshad", "lampsha", "lampsh", "lamps", "lamp");
    }

    @Test
    void takesAsManyAsThereAreUpToTheFirstTerm() throws Exception {
        SortedTerms terms = new SortedTerms(LAMPS);

        assertThat(before(terms, "lampshade", 10)).containsExactly("apple", "lamp", "lamps");
        assertThat(terms.froms).contains("");
    }

    @Test
    void findsNoneBeforeTheFirstTerm() throws Exception {
        assertThat(before(new SortedTerms(LAMPS), "aardvark", 5)).isEmpty();
        assertThat(before(new SortedTerms(LAMPS), "a", 5)).isEmpty();
        assertThat(before(new SortedTerms(List.of()), "lamp", 5)).isEmpty();
    }

    @Test
    void leavesOutATermThatIsThere() throws Exception {
        assertThat(before(new SortedTerms(LAMPS), "large", 2)).containsExactly("lamp", "lamps");
        assertThat(before(new SortedTerms(LAMPS), "lazy", 1)).containsExactly("large");
    }

    @Test
    void cutsAtCharactersNeverInsideOne() throws Exception {
        SortedTerms terms = new SortedTerms(List.of("apple", "zebra", "äb", "äpfel"));

        // "ä" is two bytes in UTF-8, after "z"; its first byte alone is no start of a character.
        assertThat(before(terms, "äz", 5)).containsExactly("apple", "zebra", "äb", "äpfel");
        assertThat(terms.froms).containsExactly("ä", "");
    }

    @Test
    void readsPageByPage() throws Exception {
        SortedTerms terms = new SortedTerms(
                IntStream.range(0, 2500).mapToObj(i -> "t%04d".formatted(i)).toList());

        assertThat(before(terms, "t2499x", 3)).containsExactly("t2497", "t2498", "t2499");
        assertThat(before(terms, "u", 1)).containsExactly("t2499");
    }

    @Test
    void stopsAtItsCapWithWhatItFoundBefore() throws Exception {
        List<String> many = new ArrayList<>(
                IntStream.range(0, 1000).mapToObj(i -> "a%03d".formatted(i)).toList());
        many.addAll(List.of("bx1", "bx2"));
        SortedTerms terms = new SortedTerms(many);

        // "bx" finds two, "b" none, and "" reads past the cap of 100 before it reaches "b".
        assertThat(TermsBefore.find(terms, "f", bytes("bx3"), 5, 100))
                .extracting(TermsBeforeTest::text)
                .containsExactly("bx1", "bx2");
        assertThat(TermsBefore.find(terms, "f", bytes("b"), 5, 100)).isEmpty();
        assertThat(TermsBefore.find(terms, "f", bytes("b"), 5, 2000))
                .extracting(TermsBeforeTest::text)
                .containsExactly("a995", "a996", "a997", "a998", "a999");
    }

    @Test
    void asksForNoneWithoutACount() throws Exception {
        SortedTerms terms = new SortedTerms(LAMPS);

        assertThat(before(terms, "large", 0)).isEmpty();
        assertThat(terms.froms).isEmpty();
    }

    private static List<String> before(SortedTerms terms, String target, int count) throws Exception {
        return TermsBefore.find(terms, "f", bytes(target), count).stream()
                .map(TermsBeforeTest::text)
                .toList();
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(Terms.TermEntry entry) {
        return new String(entry.term(), StandardCharsets.UTF_8);
    }

    /** Sorted terms read forward, as a runtime reads them; records where each page starts. */
    private static final class SortedTerms implements Terms {

        private final List<String> terms;
        final List<String> froms = new ArrayList<>();

        SortedTerms(List<String> terms) {
            this.terms = terms;
        }

        @Override
        public TermsPage terms(String field, byte @Nullable [] from, int limit) {
            String start = from == null ? "" : new String(from, StandardCharsets.UTF_8);
            froms.add(start);
            int first = 0;
            while (first < terms.size() && terms.get(first).compareTo(start) < 0) {
                first++;
            }
            List<TermEntry> page = new ArrayList<>();
            for (int i = first; i < Math.min(first + limit, terms.size()); i++) {
                page.add(new TermEntry(bytes(terms.get(i)), 1, 1));
            }
            int next = first + limit;
            return new TermsPage(page, next < terms.size() ? bytes(terms.get(next)) : null);
        }

        @Override
        public PostingsPage postings(String field, byte[] term, int fromDoc, int limit, int maxPositions) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<List<Documents.Position>> positions(int docId, String field, byte[] term) {
            throw new UnsupportedOperationException();
        }

        @Override
        public FieldTerms topTerms(String field, int topN, LongConsumer progress) {
            throw new UnsupportedOperationException();
        }
    }
}
