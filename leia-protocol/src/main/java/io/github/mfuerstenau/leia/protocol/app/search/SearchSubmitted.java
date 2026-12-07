package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The search that was submitted, and what came of it: its first page is fetched while it has neither
 * {@code error} nor {@code hits}.
 *
 * @param error why the first page could not be fetched
 * @param hits the hits, once the first page is in
 * @param moreLikeThis whether it is a More-Like-This query, of a document or a text (ADR 0028)
 * @param likeSource the document a More-Like-This query looks for documents like, which its hits mark
 */
public record SearchSubmitted(
        Optional<Message> error, Optional<SearchHitList> hits, boolean moreLikeThis, OptionalInt likeSource) {}
