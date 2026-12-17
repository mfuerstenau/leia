package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisInIndex;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Whether the terms of the analysis shown are in the shown field (ADR 0159): the last stage's distinct
 * terms, at most {@link GetTermDocFreqsParams#MAX_TERMS} of them, looked up in the field's term
 * dictionary. A term in no document hints that the index was analyzed otherwise. Each lookup has an
 * id, and a reply to an older one is dropped.
 *
 * <p>Not thread-safe: on the client's thread.
 */
final class TermsInIndex {

    /** A lookup asked for, which {@link #found} or {@link #failed} reports back under {@code id}. */
    record Lookup(long id, GetTermDocFreqsParams params) {}

    /** What a lookup is for: an analysis, each one apart even if alike, its field, and the index it was asked of. */
    private record Key(AnalysisModel.Shown shown, String field, long index) {
        // Each analysis is apart, even if alike: a repeat looks its terms up again.
        @SuppressWarnings("ReferenceEquality")
        boolean same(@Nullable Key other) {
            return other != null && other.shown == shown && other.field.equals(field) && other.index == index;
        }
    }

    private long nextId = 1;

    /** The index's epoch: a new index, or the same reopened, asks again. */
    private long index;

    private @Nullable Key key;
    private long id;
    private int terms;
    private boolean partial;

    /** The documents of each term looked up, once found; null while checking or after a failure. */
    private @Nullable Map<String, Integer> docFreqs;

    private @Nullable Message error;

    /** Whether the last lookup is to show nothing, such as in an index without terms. */
    private boolean hidden;

    /** Another index is open, or the same reopened: its terms are looked up anew. */
    void indexChanged() {
        index++;
    }

    /**
     * The lookup for {@code shown} in {@code field}, if it is another than the last one; none for the
     * default analyzer, without an analysis or without a term, which drops the last one.
     */
    Optional<Lookup> check(AnalysisModel.@Nullable Shown shown, @Nullable String field) {
        List<String> distinct = shown == null ? List.of() : distinct(shown.result());
        if (shown == null || field == null || distinct.isEmpty()) {
            key = null;
            hidden = false;
            return Optional.empty();
        }
        Key next = new Key(shown, field, index);
        if (next.same(key)) {
            return Optional.empty();
        }
        key = next;
        id = nextId++;
        hidden = false;
        partial = distinct.size() > GetTermDocFreqsParams.MAX_TERMS;
        List<String> asked = partial ? distinct.subList(0, GetTermDocFreqsParams.MAX_TERMS) : distinct;
        terms = asked.size();
        docFreqs = null;
        error = null;
        return Optional.of(new Lookup(id, new GetTermDocFreqsParams(field, List.copyOf(asked))));
    }

    /** The documents of each term of lookup {@code lookup}, unless another was asked since. */
    void found(long lookup, GetTermDocFreqsResult result) {
        if (lookup != id || key == null) {
            return;
        }
        Map<String, Integer> found = new HashMap<>();
        for (TermDocFreq term : result.terms()) {
            found.put(term.term(), term.docFreq());
        }
        docFreqs = found;
    }

    /** Lookup {@code lookup} failed: {@code why}, or nothing to show for null, such as an index without terms. */
    void failed(long lookup, @Nullable Message why) {
        if (lookup != id || key == null) {
            return;
        }
        if (why == null) {
            hidden = true;
        } else {
            error = why;
        }
    }

    /** The documents of each of {@code tokens}, -1 for a term not looked up; empty until found. */
    List<Integer> docFreqs(List<Token> tokens) {
        Map<String, Integer> found = docFreqs;
        if (found == null || key == null || hidden) {
            return List.of();
        }
        List<Integer> all = new ArrayList<>(tokens.size());
        for (Token token : tokens) {
            all.add(found.getOrDefault(token.term(), -1));
        }
        return List.copyOf(all);
    }

    /** The check as the view shows it; empty without one. */
    Optional<AnalysisInIndex> view() {
        Key shownKey = key;
        if (shownKey == null || hidden) {
            return Optional.empty();
        }
        Map<String, Integer> found = docFreqs;
        int missing = found == null
                ? 0
                : (int) found.values().stream().filter(count -> count == 0).count();
        Optional<Message> summary = found == null ? Optional.empty() : Optional.of(summary(shownKey.field(), missing));
        return Optional.of(new AnalysisInIndex(
                shownKey.field(),
                found == null && error == null,
                terms,
                missing,
                partial,
                summary,
                Optional.ofNullable(error)));
    }

    private Message summary(String field, int missing) {
        String state = missing == 0 ? "all" : missing == terms ? "none" : "some";
        return Messages.of(
                "client-analysis-in-index",
                Arg.text("state", state),
                Arg.number("missing", missing),
                Arg.number("terms", terms),
                Arg.text("field", field),
                Arg.text("partial", partial ? "yes" : "no"),
                Arg.number("max", GetTermDocFreqsParams.MAX_TERMS));
    }

    /** The last stage's terms, each once, in the order they first come. */
    private static List<String> distinct(AnalyzeResult result) {
        if (result.stages().isEmpty()) {
            return List.of();
        }
        TokenStage last = result.stages().getLast();
        Set<String> terms = new LinkedHashSet<>();
        for (Token token : last.tokens()) {
            terms.add(token.term());
        }
        return List.copyOf(terms);
    }
}
