package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The hits of the search shown, as a window around the selected one (ADR 0141 §1).
 *
 * @param query the query as parsed
 * @param rewrittenQuery the query as rewritten
 * @param total the total hit count, such as {@code 12 hits} or {@code at least 1000 hits}
 * @param tookMillis how long the first page took
 * @param likeTerms the terms a More-Like-This query chose, best first; none for other queries
 * @param more whether more hits may follow
 * @param capped whether no more follow because the hits fetched are as many as a search goes to
 * @param error why the last page could not be fetched; no more are fetched then
 * @param list the id of the list: new with each search, kept when a page is added
 * @param offset the place of the window's first hit among the hits
 * @param size how many hits are fetched
 * @param selected the selected hit, among all of them; none before the first page is in
 * @param hits the hits of the window, with their stored fields and highlights
 */
public record SearchHitList(
        String query,
        String rewrittenQuery,
        Message total,
        long tookMillis,
        Optional<List<LikeTerm>> likeTerms,
        boolean more,
        boolean capped,
        Optional<Message> error,
        long list,
        int offset,
        int size,
        OptionalInt selected,
        List<Hit> hits) {}
