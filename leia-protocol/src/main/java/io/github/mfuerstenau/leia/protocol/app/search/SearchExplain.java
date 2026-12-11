package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The explanation of a document for the search shown: of the selected hit, or of a document asked for
 * by its id (SE-10). It runs while it has neither {@code explanation} nor {@code error}.
 *
 * @param docId the document
 * @param asked whether the document was asked for by its id, rather than explained as the selected hit
 * @param rank where the document is among the hits fetched, from 1; absent if it isn't among them,
 *     whether it doesn't match (the explanation says so) or matches beyond them
 * @param explanation the explanation, once it is in
 * @param error why it could not be explained
 * @param whyNot why it doesn't match (SE-15, ADR 0162): present once an explanation that doesn't match
 *     is in, in the modes with terms, for the explanation shown and not for the pinned one
 */
public record SearchExplain(
        int docId,
        boolean asked,
        OptionalInt rank,
        Optional<Explanation> explanation,
        Optional<Message> error,
        Optional<SearchWhyNot> whyNot) {}
