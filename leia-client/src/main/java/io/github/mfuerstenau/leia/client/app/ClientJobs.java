package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The client's jobs (ADR 0137), by their ids, which count down from {@code -1}, so that they never
 * meet the server's, which count up from {@code 1}. Thread-safe.
 */
public final class ClientJobs {

    private final Map<Long, ClientJob> byId = new LinkedHashMap<>();
    private long nextId = -1;

    /** Whether {@code jobId} is one of the client's, by its sign. */
    public static boolean isClients(long jobId) {
        return jobId < 0;
    }

    /** Keeps {@code job}; returns its id. */
    public synchronized long add(ClientJob job) {
        long id = nextId--;
        byId.put(id, job);
        return id;
    }

    /** The job of {@code jobId}, if it is still kept. */
    public synchronized Optional<ClientJob> find(long jobId) {
        return Optional.ofNullable(byId.get(jobId));
    }

    /**
     * The job of {@code jobId}, as a {@code type}.
     *
     * @throws RpcException {@code JOB_NOT_FOUND} if it is unknown, gone, or of another kind
     */
    public synchronized <T extends ClientJob> T get(long jobId, Class<T> type) throws RpcException {
        ClientJob job = byId.get(jobId);
        if (!type.isInstance(job)) {
            throw new RpcException(ErrorCode.JOB_NOT_FOUND, "No such job: " + jobId);
        }
        return type.cast(job);
    }

    /** Forgets the job of {@code jobId}, once its outcome is handed out. */
    public synchronized void remove(long jobId) {
        byId.remove(jobId);
    }

    /** Stops the job of {@code jobId} and forgets it; returns whether it was running. */
    public boolean cancel(long jobId) {
        ClientJob job;
        synchronized (this) {
            job = byId.remove(jobId);
        }
        return job != null && job.cancel();
    }

    /** Stops every job and forgets it. */
    public void cancelAll() {
        List<ClientJob> jobs;
        synchronized (this) {
            jobs = new ArrayList<>(byId.values());
            byId.clear();
        }
        jobs.forEach(ClientJob::cancel);
    }
}
