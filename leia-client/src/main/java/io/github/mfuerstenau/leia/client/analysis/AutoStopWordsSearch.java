package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * A search for auto stop words (ADR 0039, ADR 0136): the job that finds the terms of fields in more
 * documents than a threshold, as Lucene's {@code QueryAutoStopWordAnalyzer} finds them, how far it
 * is, and the words it found. A frontend's popup chooses the threshold and the fields and draws it;
 * the {@link AnalysisModel} starts it and takes the replies.
 */
public final class AutoStopWordsSearch {

    private boolean running;

    private @Nullable Long jobId;

    private long scanned;

    private @Nullable AutoStopWords found;

    private @Nullable String message;

    /**
     * The search of {@code fields} for the terms in more than {@code percent} percent of their
     * documents if {@code byShare}, else in at least {@code docFreq} documents.
     */
    public static StartAutoStopWordsParams params(List<String> fields, boolean byShare, int percent, int docFreq) {
        return byShare
                ? new StartAutoStopWordsParams(
                        List.copyOf(fields), OptionalInt.empty(), OptionalDouble.of(percent / 100.0))
                : new StartAutoStopWordsParams(List.copyOf(fields), OptionalInt.of(docFreq), OptionalDouble.empty());
    }

    /** A search that shows {@code found}, the words found before, until it finds others. */
    AutoStopWordsSearch(@Nullable AutoStopWords found) {
        this.found = found;
    }

    /** Whether the job runs, started or not. */
    public boolean running() {
        return running;
    }

    /** The job, once the backend has started it, while it runs. */
    public OptionalLong jobId() {
        return Optionals.optionalLong(jobId);
    }

    /** How many terms the job has scanned. */
    public long scanned() {
        return scanned;
    }

    /** The words found, by this search or before; null for none. */
    public @Nullable AutoStopWords found() {
        return found;
    }

    /** Why the search failed, stopped or can't run; or null. */
    public @Nullable String message() {
        return message;
    }

    /**
     * Starts the search, unless it runs or the index can't, which {@code unsupported} says why.
     *
     * @return whether it started
     */
    boolean start(@Nullable String unsupported) {
        if (running) {
            return false;
        }
        if (unsupported != null) {
            message = "Auto stop words: " + unsupported;
            return false;
        }
        running = true;
        scanned = 0;
        message = null;
        return true;
    }

    void started(long jobId) {
        if (running) {
            this.jobId = jobId;
        }
    }

    void progress(GetAutoStopWordsResult result) {
        scanned = result.termsScanned();
        if (result.stopWords().isPresent()) {
            running = false;
            jobId = null;
            found = result.stopWords().orElse(null);
            message = null;
        }
    }

    void failed(String error) {
        running = false;
        jobId = null;
        message = error;
    }

    /** The index changed: a running search stops, and the words are those the index keeps. */
    void indexChanged(@Nullable AutoStopWords words) {
        if (running) {
            failed("Stopped: the index changed.");
        }
        found = words;
    }

    /** Stops the search. Returns its job to cancel, once it has one. */
    OptionalLong stop() {
        if (!running || jobId == null) {
            return OptionalLong.empty();
        }
        long job = jobId;
        failed("Stopped.");
        return OptionalLong.of(job);
    }

    /** Drops the words found, unless the search runs. Returns whether it did. */
    boolean clear() {
        if (running || found == null) {
            return false;
        }
        found = null;
        return true;
    }
}
