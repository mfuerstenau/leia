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
 */
public record AnalysisTokens(long list, int offset, int size, int selected, List<Token> tokens) {}
