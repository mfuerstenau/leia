package io.github.mfuerstenau.leia.client.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@link DocValuesRows#summary}: a comparison of doc values with the terms in one message (ADR 0167). */
class DocValuesRowsTest {

    private static DocValuesComparison comparison(
            long both,
            long onlyDocValues,
            long onlyTerms,
            long lowercaseChecked,
            long lowercaseTerms,
            long termsLowercaseChecked,
            long lowercaseValues) {
        return new DocValuesComparison(
                "f",
                both,
                onlyDocValues,
                onlyTerms,
                List.of(),
                List.of(),
                lowercaseChecked,
                lowercaseTerms,
                termsLowercaseChecked,
                lowercaseValues);
    }

    private static String key(DocValuesComparison comparison) {
        return DocValuesRows.summary(comparison).key();
    }

    private static List<String> args(DocValuesComparison comparison) {
        Message message = DocValuesRows.summary(comparison);
        return message.args().stream()
                .map(arg -> arg.name() + "=" + arg.value())
                .toList();
    }

    @Test
    void theSameAndNoTerms() {
        assertThat(key(comparison(6, 0, 0, 0, 0, 0, 0))).isEqualTo("client-terms-doc-values-same");
        assertThat(key(comparison(0, 6, 0, 6, 0, 0, 0))).isEqualTo("client-terms-doc-values-no-terms");
    }

    @Test
    void theTermsAreTheDocValuesLowercased() {
        assertThat(key(comparison(1, 3, 3, 3, 3, 3, 0))).isEqualTo("client-terms-doc-values-lowercased");
    }

    /** The demo's {@code city}: the terms as written, the sort key lowercased in the doc values. */
    @Test
    void theDocValuesAreTheTermsLowercased() {
        assertThat(key(comparison(0, 6, 6, 6, 0, 6, 6))).isEqualTo("client-terms-doc-values-values-lowercased");
    }

    @Test
    void someOfEitherSideSaysHowMany() {
        DocValuesComparison someTerms = comparison(0, 4, 4, 4, 1, 4, 0);
        assertThat(key(someTerms)).isEqualTo("client-terms-doc-values-lowercased-some");
        assertThat(args(someTerms)).containsExactly("lower=1", "checked=4");

        DocValuesComparison someValues = comparison(0, 4, 5, 4, 0, 5, 2);
        assertThat(key(someValues)).isEqualTo("client-terms-doc-values-values-lowercased-some");
        assertThat(args(someValues)).containsExactly("lower=2", "checked=5");

        // Both sides partly: the side with more of them.
        assertThat(key(comparison(0, 4, 5, 4, 1, 5, 2))).isEqualTo("client-terms-doc-values-values-lowercased-some");
    }

    @Test
    void otherwiseTheyDiffer() {
        assertThat(key(comparison(1, 2, 2, 2, 0, 2, 0))).isEqualTo("client-terms-doc-values-differ");
    }
}
