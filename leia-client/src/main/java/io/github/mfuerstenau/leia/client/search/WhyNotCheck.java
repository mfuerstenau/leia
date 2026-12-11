package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchWhyNot;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The look for why an explained document doesn't match (SE-15, ADR 0162), one per explanation: the
 * query's leaves, then how many documents hold their terms, then the document's own terms, rebuilt in a
 * job, then the hints of {@link WhyNot}. Each step answers the requests of the next; the search's
 * model hands them to its session, and the replies back.
 *
 * <p>Not thread-safe: on the client's thread.
 */
final class WhyNotCheck {

    private final long explainId;
    private final int docId;
    private final List<IndexField> fields;

    /** Whether the runtime rebuilds a document's terms; without it, the fields are not checked. */
    private final boolean rebuilds;

    private WhyNot.@Nullable Plan plan;
    private final Map<String, Map<String, Integer>> docFreqs = new LinkedHashMap<>();
    private int lookupsLeft;

    private List<String> rebuildFields = List.of();
    private boolean rebuildAsked;
    private @Nullable Long rebuildJob;
    private long scanned;
    private @Nullable Long total;
    private final Map<String, Set<String>> known = new LinkedHashMap<>();
    private final Map<String, Long> unchecked = new LinkedHashMap<>();

    /** Null while running. */
    private @Nullable List<SearchHint> hints;

    private @Nullable Message error;

    WhyNotCheck(long explainId, int docId, List<IndexField> fields, boolean rebuilds) {
        this.explainId = explainId;
        this.docId = docId;
        this.fields = fields;
        this.rebuilds = rebuilds;
    }

    boolean running() {
        return hints == null;
    }

    /** The rebuild's job, while it runs. */
    Optional<Long> job() {
        return running() ? Optional.ofNullable(rebuildJob) : Optional.empty();
    }

    /** The query's leaves are in: their terms to look up, or the next step. */
    List<Request> leaves(GetQueryTermsResult result) {
        if (!running() || plan != null) {
            return List.of();
        }
        WhyNot.Plan planned = WhyNot.plan(result.leaves(), fields);
        plan = planned;
        Map<String, List<String>> lookups = planned.lookups();
        if (lookups.isEmpty()) {
            return afterLookups();
        }
        lookupsLeft = lookups.size();
        return lookups.entrySet().stream()
                .<Request>map(lookup -> new Request.WhyNotDocFreqs(
                        explainId, new GetTermDocFreqsParams(lookup.getKey(), lookup.getValue())))
                .toList();
    }

    /** The documents of a field's terms are in; after the last field's, the next step. */
    List<Request> docFreqs(GetTermDocFreqsParams params, GetTermDocFreqsResult result) {
        if (!running() || plan == null || docFreqs.containsKey(params.field())) {
            return List.of();
        }
        Map<String, Integer> found = new LinkedHashMap<>();
        for (TermDocFreq term : result.terms()) {
            found.put(term.term(), term.docFreq());
        }
        docFreqs.put(params.field(), found);
        return lookedUp();
    }

    /** A field's lookup failed: its terms count as unknown, and the error shows with the hints. */
    List<Request> docFreqsFailed(GetTermDocFreqsParams params, Message failure) {
        if (!running() || plan == null || docFreqs.containsKey(params.field())) {
            return List.of();
        }
        docFreqs.put(params.field(), Map.of());
        error = failure;
        return lookedUp();
    }

    private List<Request> lookedUp() {
        lookupsLeft--;
        return lookupsLeft > 0 ? List.of() : afterLookups();
    }

    /** The document's terms in the fields that need them, or the hints. */
    private List<Request> afterLookups() {
        List<String> needed = Objects.requireNonNull(plan).docFields(docFreqs);
        if (needed.isEmpty()) {
            finish();
            return List.of();
        }
        rebuildFields = needed;
        if (!rebuilds) {
            needed.forEach(field -> unchecked.put(field, -1L));
            finish();
            return List.of();
        }
        rebuildAsked = true;
        return List.of(new Request.WhyNotRebuild(explainId, new StartReconstructParams(docId, Optional.of(needed))));
    }

    /** The rebuild's job started: the job to cancel if the look stopped meanwhile. */
    OptionalLong rebuildStarted(long jobId) {
        if (!running() || !rebuildAsked) {
            return OptionalLong.of(jobId);
        }
        rebuildJob = jobId;
        return OptionalLong.empty();
    }

    /**
     * The rebuild's progress, or its outcome: the hints once it is in. A rebuild that would go
     * through more than {@link WhyNot#MAX_REBUILD_TERMS} terms is cancelled, and its fields are not
     * checked.
     */
    List<Request> rebuildProgress(GetReconstructResult result) {
        if (!running() || rebuildJob == null) {
            return List.of();
        }
        long job = rebuildJob;
        scanned = result.scanned();
        if (result.total().isPresent()) {
            total = result.total().getAsLong();
        }
        if (result.result().isPresent()) {
            for (ReconstructedField field : result.result().get().fields()) {
                Set<String> terms = new HashSet<>();
                for (TermVectorTerm term : field.terms()) {
                    if (!term.binary()) {
                        terms.add(term.term());
                    }
                }
                known.put(field.field(), terms);
            }
            finish();
            return List.of();
        }
        if (total != null && total > WhyNot.MAX_REBUILD_TERMS) {
            long terms = total;
            rebuildFields.forEach(field -> unchecked.put(field, terms));
            finish();
            return List.of(new Request.Cancel(List.of(job)));
        }
        return List.of();
    }

    /** The query's leaves, the rebuild or its start failed: the hints of what is known, and the error. */
    void failed(Message failure) {
        if (!running()) {
            return;
        }
        error = failure;
        rebuildFields.forEach(field -> unchecked.putIfAbsent(field, -1L));
        finish();
    }

    /** Stops the look, with the hints of what is known: the job to cancel, if it runs. */
    Optional<Long> cancel(Message cancelled) {
        Optional<Long> job = job();
        failed(cancelled);
        return job;
    }

    private void finish() {
        hints = plan == null ? List.of() : plan.hints(docFreqs, new WhyNot.DocTerms(known, unchecked));
    }

    SearchWhyNot view() {
        return new SearchWhyNot(
                running(),
                scanned,
                total == null ? OptionalLong.empty() : OptionalLong.of(total),
                hints == null ? List.of() : hints,
                Optional.ofNullable(error));
    }

    long explainId() {
        return explainId;
    }
}
