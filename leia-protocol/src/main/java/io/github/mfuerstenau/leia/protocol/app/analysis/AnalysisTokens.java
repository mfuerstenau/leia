package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.analysis.Token;
import java.util.List;

/**
 * The tokens after the selected step, as a window around the selected one (ADR 0141 §1).
 *
 * @param list the id of the list: new with each analysis and each step selected
 * @param offset the place of the window's first token among the tokens
 * @param size how many tokens there are after the step
 * @param selected the selected token, among all of them; 0 if there are none
 * @param tokens the tokens of the window, each with every attribute
 * @param docFreqs how many documents hold each token of the window in the shown field (ADR 0159), one
 *     per token, 0 for none; empty unless the step is the last and its terms were looked up
 */
public record AnalysisTokens(
        long list, int offset, int size, int selected, List<Token> tokens, List<Integer> docFreqs) {

    /** The tokens of a window without their documents. */
    public AnalysisTokens(long list, int offset, int size, int selected, List<Token> tokens) {
        this(list, offset, size, selected, tokens, List.of());
    }
}
