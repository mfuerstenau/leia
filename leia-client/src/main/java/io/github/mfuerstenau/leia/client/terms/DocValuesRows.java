package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * What the terms screen's doc values rows show (ADR 0167), which {@link TermsModel} holds: the values
 * of the selected sorted field as far as they are fetched, and for each field the count of its doc
 * values and their comparison with its terms, each a job, kept while the model lives.
 */
public final class DocValuesRows {

    /** The values of a sorted field, as far as they are fetched. */
    public static final class ValueList {

        final String field;

        /** The list's id: another list has another (ADR 0141). */
        final long list;

        final @Nullable BytesValue from;

        final List<DocValueEntry> entries;

        /** Where the next page starts; null after the last value. */
        @Nullable
        BytesValue next;

        /** Why the last page could not be fetched; no more pages are fetched then. Null if it could. */
        @Nullable
        Message error;

        int selected;

        /** Where the frontend scrolled the values to (ADR 0153). */
        final ScrollAnchor anchor = new ScrollAnchor();

        ValueList(
                String field,
                long list,
                @Nullable BytesValue from,
                List<DocValueEntry> entries,
                @Nullable BytesValue next) {
            this.field = field;
            this.list = list;
            this.from = from;
            this.entries = new ArrayList<>(entries);
            this.next = next;
        }

        public String field() {
            return field;
        }

        /** The list's id: another list has another (ADR 0141). */
        public long list() {
            return list;
        }

        /** The value the list starts from, if it was sought; null from the first. */
        public @Nullable BytesValue from() {
            return from;
        }

        public List<DocValueEntry> entries() {
            return Collections.unmodifiableList(entries);
        }

        /** Where the next page starts; null after the last value. */
        public @Nullable BytesValue next() {
            return next;
        }

        /** Why the last page could not be fetched; null if it could. */
        public @Nullable Message error() {
            return error;
        }

        public int selected() {
            return selected;
        }

        /** The selected value, if there is one. */
        public Optional<BytesValue> selectedValue() {
            return selected < entries.size() ? Optional.of(entries.get(selected).value()) : Optional.empty();
        }
    }

    /**
     * A job of a field: running, done or failed.
     *
     * @param <R> its outcome
     */
    public static final class Job<R> {

        final String field;

        /** Tells this start from another of the same field, whose replies are dropped. */
        final long serial;

        /** The job's id once it started; null before. */
        @Nullable
        Long jobId;

        long progress;

        @Nullable
        R outcome;

        @Nullable
        Message error;

        Job(String field, long serial) {
            this.field = field;
            this.serial = serial;
        }

        public String field() {
            return field;
        }

        /** Whether it runs: until its outcome or error is in. */
        public boolean running() {
            return outcome == null && error == null;
        }

        /** How far it got: documents, or values and terms, read. */
        public long progress() {
            return progress;
        }

        /** The outcome, once it is done; null before. */
        public @Nullable R outcome() {
            return outcome;
        }

        /** Why it failed; null if it didn't. */
        public @Nullable Message error() {
            return error;
        }
    }

    /** A job to poll: a count of the doc values if {@code stats}, else a comparison with the terms. */
    public record Poll(String field, long serial, long jobId, boolean stats) {}

    private final Map<String, Job<DocValuesStats>> stats = new HashMap<>();
    private final Map<String, Job<DocValuesComparison>> comparisons = new HashMap<>();
    private long nextSerial = 1;

    /** How the numbers of a numeric field are shown. */
    DocValuesNumber number = DocValuesNumber.LONG;

    /** The values of the sorted field shown; null before the first page. */
    @Nullable
    ValueList values;

    /** How a numeric field's numbers are shown. */
    public DocValuesNumber number() {
        return number;
    }

    /** The values shown; null before the first page. */
    public @Nullable ValueList values() {
        return values;
    }

    /** The count of {@code field}'s doc values, if it was asked for. */
    public @Nullable Job<DocValuesStats> stats(String field) {
        return stats.get(field);
    }

    /** The comparison of {@code field}'s doc values with its terms, if it was asked for. */
    public @Nullable Job<DocValuesComparison> comparison(String field) {
        return comparisons.get(field);
    }

    /** A new count of {@code field}'s doc values; null while one runs. */
    @Nullable
    Job<DocValuesStats> startStats(String field) {
        return start(stats, field);
    }

    /** A new comparison of {@code field}'s doc values with its terms; null while one runs. */
    @Nullable
    Job<DocValuesComparison> startComparison(String field) {
        return start(comparisons, field);
    }

    private <R> @Nullable Job<R> start(Map<String, Job<R>> jobs, String field) {
        Job<R> running = jobs.get(field);
        if (running != null && running.running()) {
            return null;
        }
        Job<R> job = new Job<>(field, nextSerial++);
        jobs.put(field, job);
        return job;
    }

    /**
     * Drops the jobs of {@code field} that run, and returns the ids of those that started, to cancel.
     */
    List<Long> cancel(String field) {
        List<Long> started = new ArrayList<>();
        for (Map<String, ? extends Job<?>> jobs : List.of(stats, comparisons)) {
            Job<?> job = jobs.get(field);
            if (job != null && job.running()) {
                jobs.remove(field);
                if (job.jobId != null) {
                    started.add(job.jobId);
                }
            }
        }
        return started;
    }

    /** The ids of every job that runs and started, to cancel; the jobs are dropped. */
    List<Long> cancelAll() {
        List<Long> started = new ArrayList<>();
        for (String field : List.copyOf(stats.keySet())) {
            started.addAll(cancel(field));
        }
        for (String field : List.copyOf(comparisons.keySet())) {
            started.addAll(cancel(field));
        }
        return started;
    }

    /** The count {@code serial} of {@code field}, if it is still the one asked for. */
    private <R> @Nullable Job<R> current(Map<String, Job<R>> jobs, String field, long serial) {
        Job<R> job = jobs.get(field);
        return job != null && job.serial == serial ? job : null;
    }

    /**
     * The count {@code serial} of {@code field} started as job {@code jobId}.
     *
     * @return false if it is no longer wanted: cancel it then
     */
    boolean statsStarted(String field, long serial, long jobId) {
        return started(current(stats, field, serial), jobId);
    }

    /** As {@link #statsStarted}, for a comparison. */
    boolean comparisonStarted(String field, long serial, long jobId) {
        return started(current(comparisons, field, serial), jobId);
    }

    private static boolean started(@Nullable Job<?> job, long jobId) {
        if (job == null || !job.running()) {
            return false;
        }
        job.jobId = jobId;
        return true;
    }

    /** A poll of a count came back. */
    void statsPolled(String field, long serial, GetDocValuesStatsResult result) {
        Job<DocValuesStats> job = current(stats, field, serial);
        if (job != null && job.running()) {
            job.progress = result.documentsRead();
            job.outcome = result.stats().orElse(null);
        }
    }

    /** A poll of a comparison came back. */
    void comparisonPolled(String field, long serial, GetDocValuesComparisonResult result) {
        Job<DocValuesComparison> job = current(comparisons, field, serial);
        if (job != null && job.running()) {
            job.progress = result.read();
            job.outcome = result.comparison().orElse(null);
        }
    }

    /** A count failed to start or to finish. */
    void statsFailed(String field, long serial, Message error) {
        failed(current(stats, field, serial), error);
    }

    /** A comparison failed to start or to finish. */
    void comparisonFailed(String field, long serial, Message error) {
        failed(current(comparisons, field, serial), error);
    }

    private static void failed(@Nullable Job<?> job, Message error) {
        if (job != null && job.running()) {
            job.error = error;
        }
    }

    /** The jobs to poll now: those that run and started. */
    public List<Poll> polls() {
        List<Poll> polls = new ArrayList<>();
        stats.values().stream()
                .filter(job -> job.running() && job.jobId != null)
                .forEach(job -> polls.add(new Poll(job.field, job.serial, job.jobId, true)));
        comparisons.values().stream()
                .filter(job -> job.running() && job.jobId != null)
                .forEach(job -> polls.add(new Poll(job.field, job.serial, job.jobId, false)));
        polls.sort((a, b) -> Long.compare(a.jobId(), b.jobId()));
        return polls;
    }

    /** What a comparison's outcome says in a line. */
    public static Message summary(DocValuesComparison comparison) {
        if (comparison.onlyDocValues() == 0 && comparison.onlyTerms() == 0) {
            return Messages.of("client-terms-doc-values-same");
        }
        if (comparison.both() == 0 && comparison.onlyTerms() == 0) {
            return Messages.of("client-terms-doc-values-no-terms");
        }
        if (comparison.lowercaseChecked() > 0 && comparison.lowercaseTerms() == comparison.lowercaseChecked()) {
            return Messages.of("client-terms-doc-values-lowercased");
        }
        if (comparison.termsLowercaseChecked() > 0
                && comparison.lowercaseValues() == comparison.termsLowercaseChecked()) {
            return Messages.of("client-terms-doc-values-values-lowercased");
        }
        // Partly either way: the side with more of them found once lowercased.
        if (comparison.lowercaseValues() > comparison.lowercaseTerms()) {
            return Messages.of(
                    "client-terms-doc-values-values-lowercased-some",
                    Arg.number("lower", comparison.lowercaseValues()),
                    Arg.number("checked", comparison.termsLowercaseChecked()));
        }
        if (comparison.lowercaseTerms() > 0) {
            return Messages.of(
                    "client-terms-doc-values-lowercased-some",
                    Arg.number("lower", comparison.lowercaseTerms()),
                    Arg.number("checked", comparison.lowercaseChecked()));
        }
        return Messages.of("client-terms-doc-values-differ");
    }
}
