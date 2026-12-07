package io.github.mfuerstenau.leia.client.search;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The regex scan of the search screen (ADR 0027, ADR 0136): a Java regular expression over the stored values
 * of every document, run as a backend job. Its hits are values, not documents: each shows a snippet
 * around its first match, with the matches highlighted. They arrive while the scan runs, so the list
 * grows until it is done or stopped.
 */
public final class StoredScan {

    private final StartStoredScanParams params;

    /** Empty until the backend has started the job. */
    private @Nullable Long jobId;

    /** Whether the job runs: until its outcome, a failure or a cancel. */
    private boolean running = true;

    private long scannedDocs;
    private long matchedValues;
    private final List<StoredScanHit> hits = new ArrayList<>();
    private @Nullable StoredScanResult result;

    /** Why the scan could not start, failed, or was stopped; or null. */
    private @Nullable Message error;

    private int selected = -1;

    /** A scan with these params, about to start. */
    public StoredScan(StartStoredScanParams params) {
        this.params = params;
    }

    public StartStoredScanParams params() {
        return params;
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

    /** The first hit the next poll asks for: the hits that are in. */
    public int fromHit() {
        return hits.size();
    }

    /** How many documents were scanned so far. */
    public long scannedDocs() {
        return scannedDocs;
    }

    /** The outcome, once the scan is done; or null. */
    public @Nullable StoredScanResult result() {
        return result;
    }

    /** Why the scan could not start, failed, or was stopped; or null. */
    public @Nullable Message error() {
        return error;
    }

    /** How many values matched so far, or in all. */
    public long matchedValues() {
        return matchedValues;
    }

    /** The hits that are in. */
    public List<StoredScanHit> hits() {
        return Collections.unmodifiableList(hits);
    }

    /** Adds the hits that came in, and takes the outcome once it is there. */
    public void progress(GetStoredScanResult poll) {
        if (!running) {
            return;
        }
        scannedDocs = poll.scannedDocs();
        matchedValues = poll.matchedValues();
        hits.addAll(poll.hits());
        if (selected < 0 && !hits.isEmpty()) {
            selected = 0;
        }
        poll.result().ifPresent(outcome -> {
            matchedValues = outcome.matchedValues();
            result = outcome;
            running = false;
        });
    }

    /** Shows why the scan could not start or failed; the hits that are in stay. */
    public void failed(Message error) {
        running = false;
        this.error = error;
    }

    /** Marks a running scan as stopped; the hits that are in stay. */
    public void cancelled() {
        if (running) {
            failed(Messages.of("client-search-stopped"));
        }
    }

    public Optional<StoredScanHit> selected() {
        if (hits.isEmpty() || selected < 0) {
            return Optional.empty();
        }
        return Optional.of(hits.get(Math.min(selected, hits.size() - 1)));
    }

    /** The selected row; -1 before the first hit. */
    public int selectedRow() {
        return selected;
    }

    /** Selects hit {@code row}. */
    public void select(int row) {
        selected = row;
    }

    /**
     * Selects the previous or next hit in another document, for {@code [}/{@code ]} on the documents
     * screen, and returns its document id.
     */
    public OptionalInt step(boolean forward) {
        if (hits.isEmpty() || selected < 0) {
            return OptionalInt.empty();
        }
        int current = Math.min(selected, hits.size() - 1);
        int docId = hits.get(current).docId();
        int row = forward ? nextDocument(current, docId) : previousDocument(current, docId);
        if (row < 0) {
            return OptionalInt.empty();
        }
        selected = row;
        return OptionalInt.of(hits.get(row).docId());
    }

    /** The row of the first hit after {@code current} of another document than {@code docId}; -1 if none. */
    private int nextDocument(int current, int docId) {
        for (int i = current + 1; i < hits.size(); i++) {
            if (hits.get(i).docId() != docId) {
                return i;
            }
        }
        return -1;
    }

    /** The row of the first hit of the document before {@code current}'s {@code docId}; -1 if none. */
    private int previousDocument(int current, int docId) {
        int before = -1;
        for (int i = current - 1; i >= 0 && before < 0; i--) {
            if (hits.get(i).docId() != docId) {
                before = i;
            }
        }
        if (before < 0) {
            return -1;
        }
        // The first hit of that document.
        int other = hits.get(before).docId();
        int row = before;
        while (row > 0 && hits.get(row - 1).docId() == other) {
            row--;
        }
        return row;
    }
}
