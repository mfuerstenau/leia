package io.github.mfuerstenau.leia.server.docvalues;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** {@link TermsWalk}: doc values and terms side by side, over sides in memory (ADR 0167). */
class TermsWalkTest {

    /** A side over sorted values, read a page at a time as a runtime pages them. */
    private static final class Side implements TermsWalk.Side, TermsWalk.Lookup {
        private final List<byte[]> values;
        int reads;

        Side(List<String> values) {
            this.values =
                    new TreeSet<>(values).stream().map(v -> v.getBytes(UTF_8)).toList();
        }

        @Override
        public TermsWalk.Page read(byte[] from, int limit) {
            reads++;
            int start = 0;
            while (from != null && start < values.size() && Arrays.compareUnsigned(values.get(start), from) < 0) {
                start++;
            }
            int end = Math.min(start + limit, values.size());
            return new TermsWalk.Page(values.subList(start, end), end < values.size() ? values.get(end) : null);
        }

        @Override
        public boolean contains(byte[] entry) {
            return values.stream().anyMatch(v -> Arrays.equals(v, entry));
        }
    }

    private static TermsWalk.Outcome walk(List<String> docValues, List<String> terms, int sample) throws IOException {
        Side values = new Side(docValues);
        Side words = new Side(terms);
        return new TermsWalk(values, words, words, values, sample, 10_000).walk(ScanProgress.NONE);
    }

    private static List<String> texts(List<byte[]> values) {
        return values.stream().map(v -> new String(v, UTF_8)).toList();
    }

    @Test
    void aSortKeyOfTheTermsLowercasedIsNamed() throws IOException {
        TermsWalk.Outcome outcome =
                walk(List.of("Acme", "Bolt", "Cyan", "zeta"), List.of("acme", "bolt", "cyan", "zeta"), 2);

        assertThat(outcome.both()).isEqualTo(1);
        assertThat(outcome.onlyDocValues()).isEqualTo(3);
        assertThat(outcome.onlyTerms()).isEqualTo(3);
        assertThat(texts(outcome.firstOnlyDocValues())).containsExactly("Acme", "Bolt");
        assertThat(texts(outcome.firstOnlyTerms())).containsExactly("acme", "bolt");
        assertThat(outcome.lowercaseChecked()).isEqualTo(3);
        assertThat(outcome.lowercaseTerms()).isEqualTo(3);
        // The terms are lowercase already: none of them lowercases to another value.
        assertThat(outcome.termsLowercaseChecked()).isEqualTo(3);
        assertThat(outcome.lowercaseValues()).isZero();
    }

    /** The other way round, as the demo's {@code city}: the terms as written, the sort key lowercased. */
    @Test
    void aSortKeyLowercasedInTheDocValuesIsNamed() throws IOException {
        TermsWalk.Outcome outcome =
                walk(List.of("berlin", "köln", "zürich"), List.of("Berlin", "Köln", "Zürich", "unsorted"), 10);

        assertThat(outcome.both()).isZero();
        assertThat(outcome.onlyDocValues()).isEqualTo(3);
        assertThat(outcome.onlyTerms()).isEqualTo(4);
        assertThat(outcome.lowercaseChecked()).isEqualTo(3);
        assertThat(outcome.lowercaseTerms()).isZero();
        assertThat(outcome.termsLowercaseChecked()).isEqualTo(4);
        assertThat(outcome.lowercaseValues()).isEqualTo(3);
    }

    @Test
    void analyzedTermsAreNoLowercasedValues() throws IOException {
        TermsWalk.Outcome outcome = walk(List.of("Red Car", "blue"), List.of("blue", "car", "red"), 10);

        assertThat(outcome.both()).isEqualTo(1);
        assertThat(texts(outcome.firstOnlyDocValues())).containsExactly("Red Car");
        assertThat(texts(outcome.firstOnlyTerms())).containsExactly("car", "red");
        assertThat(outcome.lowercaseChecked()).isEqualTo(1);
        assertThat(outcome.lowercaseTerms()).isZero();
        assertThat(outcome.termsLowercaseChecked()).isEqualTo(2);
        assertThat(outcome.lowercaseValues()).isZero();
    }

    @Test
    void sidesThatAreEqualOrEmpty() throws IOException {
        assertThat(walk(List.of("a", "b"), List.of("a", "b"), 10))
                .isEqualTo(new TermsWalk.Outcome(2, 0, 0, List.of(), List.of(), 0, 0, 0, 0));
        TermsWalk.Outcome noTerms = walk(List.of("a", "b"), List.of(), 10);
        assertThat(noTerms.onlyDocValues()).isEqualTo(2);
        assertThat(noTerms.both()).isZero();
        TermsWalk.Outcome noValues = walk(List.of(), List.of("a"), 0);
        assertThat(noValues.onlyTerms()).isEqualTo(1);
        assertThat(noValues.firstOnlyTerms()).isEmpty();
    }

    @Test
    void readsPageByPageAndReportsTheEntriesRead() throws IOException {
        List<String> many = IntStream.range(0, 2500)
                .mapToObj(i -> String.format("v%05d", i))
                .toList();
        Side docValues = new Side(many);
        Side terms = new Side(many.subList(1000, 2500));
        List<Long> reported = new ArrayList<>();

        TermsWalk.Outcome outcome = new TermsWalk(terms, docValues, docValues, terms, 1, 10).walk(reported::add);

        assertThat(outcome.both()).isEqualTo(1500);
        assertThat(outcome.onlyTerms()).isEqualTo(1000);
        assertThat(outcome.termsLowercaseChecked()).as("capped").isEqualTo(10);
        assertThat(outcome.lowercaseChecked()).isZero();
        assertThat(docValues.reads).as("the terms' side, read by the page").isEqualTo(3);
        assertThat(reported).isSorted().last().isEqualTo(4000L);
    }

    @Test
    void stopsOnceCancelled() {
        List<String> many = IntStream.range(0, 2500).mapToObj(i -> "v" + i).toList();
        Side side = new Side(many);
        TermsWalk walk = new TermsWalk(side, new Side(many), side, side, 0, 0);

        assertThatThrownBy(() -> walk.walk(read -> {
                    throw new CancellationException();
                }))
                .isInstanceOf(CancellationException.class);
    }

    @Test
    void lowercasesOnlyUtf8ThatChanges() {
        assertThat(TermsWalk.lowercase("ÄB".getBytes(UTF_8))).isEqualTo("äb".getBytes(UTF_8));
        assertThat(TermsWalk.lowercase("ab".getBytes(UTF_8))).isNull();
        assertThat(TermsWalk.lowercase(new byte[] {(byte) 0xff, 0x41})).isNull();
    }
}
