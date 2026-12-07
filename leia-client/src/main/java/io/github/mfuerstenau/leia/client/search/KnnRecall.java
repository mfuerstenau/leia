package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallMiss;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallTarget;
import io.github.mfuerstenau.leia.protocol.knn.StartKnnRecallParams;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The recall check of the search screen's KNN mode (ADR 0086, ADR 0136), run as a backend job: for the line's
 * target, the exact nearest documents the approximate search missed; for a sample of the field's
 * documents, the recall over all of them and the targets with the lowest. Its rows replace the hits
 * until the next search.
 */
public final class KnnRecall {

    private final StartKnnRecallParams params;

    /** Empty until the backend has started the job. */
    private @Nullable Long jobId;

    /** Whether the job runs: until its outcome, a failure or a cancel. */
    private boolean running = true;

    private long checked;
    private @Nullable KnnRecallResult result;

    /** Why the check could not start, failed, or was stopped; or null. */
    private @Nullable Message error;

    private int selected;

    /** A check with these params, about to start. */
    public KnnRecall(StartKnnRecallParams params) {
        this.params = params;
    }

    public StartKnnRecallParams params() {
        return params;
    }

    /** How many targets were checked so far. */
    public long checked() {
        return checked;
    }

    /** The outcome, once the check is done; or null. */
    public @Nullable KnnRecallResult result() {
        return result;
    }

    /** Why the check could not start, failed, or was stopped; or null. */
    public @Nullable Message error() {
        return error;
    }

    /** Whether it checks a sample of documents rather than the line's target. */
    public boolean sampled() {
        return params.sample().isPresent();
    }

    public void started(long jobId) {
        this.jobId = jobId;
    }

    /** The job to poll, while it runs. */
    public OptionalLong job() {
        return running ? Optionals.optionalLong(jobId) : OptionalLong.empty();
    }

    /** The job, started or not, while it runs: to cancel. */
    public boolean running() {
        return running;
    }

    /** Takes the progress, and the outcome once it is there. */
    public void progress(GetKnnRecallResult poll) {
        if (!running) {
            return;
        }
        checked = poll.targetsChecked();
        poll.recall().ifPresent(outcome -> {
            result = outcome;
            running = false;
        });
    }

    /** Shows why the check could not start or failed. */
    public void failed(Message error) {
        running = false;
        this.error = error;
    }

    /** Marks a running check as stopped. */
    public void cancelled() {
        if (running) {
            failed(Messages.of("client-search-stopped"));
        }
    }

    /** The rows: the missed documents of a single target, or the worst targets of a sample. */
    public int rowCount() {
        if (result == null) {
            return 0;
        }
        return sampled() ? result.worst().size() : missed().size();
    }

    public List<KnnRecallMiss> missed() {
        return result == null || result.worst().isEmpty()
                ? List.of()
                : result.worst().getFirst().missed();
    }

    /** The selected worst target of a sample. */
    public Optional<KnnRecallTarget> selectedTarget() {
        KnnRecallResult found = result;
        return found != null && sampled() && selected < rowCount()
                ? Optional.of(found.worst().get(selected))
                : Optional.empty();
    }

    /** The selected missed document of a single target. */
    public Optional<KnnRecallMiss> selectedMiss() {
        return !sampled() && selected < rowCount() ? Optional.of(missed().get(selected)) : Optional.empty();
    }

    /** The selected row. */
    public int selectedRow() {
        return selected;
    }

    /** Selects row {@code row}. */
    public void select(int row) {
        selected = row;
    }
}
