package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * A search for auto stop words (ADR 0039, ADR 0144 §5): the job that finds the terms of fields in
 * more documents than a threshold, as Lucene's {@code QueryAutoStopWordAnalyzer} finds them, and how
 * far it is. The words it finds become the client's analysis, which the {@link AnalysisModel} keeps;
 * the model starts it and takes the replies, and a frontend's popup chooses the threshold and the
 * fields and draws it.
 */
final class AutoStopWordsSearch {

    private boolean running;

    private @Nullable Long jobId;

    private long scanned;

    private @Nullable Message message;

    /** Whether the job runs, started or not. */
    boolean running() {
        return running;
    }

    /** The job, once the backend has started it, while it runs. */
    OptionalLong jobId() {
        return Optionals.optionalLong(jobId);
    }

    /** How many terms the job has scanned. */
    long scanned() {
        return scanned;
    }

    /** Why the search failed, stopped or can't run; or null. */
    @Nullable
    Message message() {
        return message;
    }

    /**
     * Starts the search, unless it runs or the index can't, which {@code unsupported} says why.
     *
     * @return whether it started
     */
    boolean start(@Nullable Message unsupported) {
        if (running) {
            return false;
        }
        if (unsupported != null) {
            message = Messages.embedding("client-stop-words-unsupported", unsupported);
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

    /** How far the job got; the words it found once it is done. */
    Optional<AutoStopWords> progress(GetAutoStopWordsResult result) {
        scanned = result.termsScanned();
        if (result.stopWords().isPresent()) {
            running = false;
            jobId = null;
            message = null;
        }
        return result.stopWords();
    }

    void failed(Message error) {
        running = false;
        jobId = null;
        message = error;
    }

    /** The index changed: a running search stops, since the server stopped its job. */
    void indexChanged() {
        if (running) {
            failed(Messages.of("client-stop-words-index-changed"));
        }
    }

    /** Stops the search. Returns its job to cancel, once it has one. */
    OptionalLong stop() {
        if (!running || jobId == null) {
            return OptionalLong.empty();
        }
        long job = jobId;
        failed(Messages.of("client-stop-words-stopped"));
        return OptionalLong.of(job);
    }
}
