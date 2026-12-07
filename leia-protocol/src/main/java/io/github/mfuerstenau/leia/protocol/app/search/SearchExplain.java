package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import java.util.Optional;

/**
 * The explanation of the selected hit for the search shown: it runs while it has neither {@code
 * explanation} nor {@code error}.
 *
 * @param docId the hit's document
 * @param explanation the explanation, once it is in
 * @param error why it could not be explained
 */
public record SearchExplain(int docId, Optional<Explanation> explanation, Optional<Message> error) {}
