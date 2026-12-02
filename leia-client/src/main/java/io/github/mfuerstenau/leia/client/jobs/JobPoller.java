package io.github.mfuerstenau.leia.client.jobs;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a frontend that polls several jobs at once keeps of its polls (ADR 0136), on its own thread,
 * since it isn't thread-safe.
 *
 * <ul>
 *   <li><b>Rounds of first polls.</b> When the jobs being polled change, a round of {@link
 *       PollCadence#FIRST_POLLS} first polls begins, each {@link PollCadence#FIRST_INTERVAL} after the
 *       one before; the frontend's own timer polls at {@link PollCadence#INTERVAL} after that. A
 *       first poll of an older round is dropped.
 *   <li><b>Polls in flight.</b> A poll whose call hasn't come back isn't sent again, so that a slow
 *       one doesn't pile up.
 * </ul>
 *
 * @param <K> a poll: equal for the same request
 */
public final class JobPoller<K> {

    /** The jobs of the current round, as {@link #watch} was last given them. */
    private List<K> watched = List.of();

    private long round;

    private int firstPolls;

    private final Set<K> inFlight = new HashSet<>();

    /**
     * Takes the jobs that are polled now, after each event the frontend handles.
     *
     * @param jobs a key per job that stays the same while the job runs: one that names how far it
     *     has been read, such as the next hit to fetch, doesn't count as a change
     * @return whether they changed, which starts a new round; schedule its first poll then, if
     *     {@link #firstPollsLeft()}
     */
    public boolean watch(List<K> jobs) {
        if (jobs.equals(watched)) {
            return false;
        }
        watched = List.copyOf(jobs);
        round++;
        firstPolls = jobs.isEmpty() ? 0 : PollCadence.FIRST_POLLS;
        return true;
    }

    /** The current round, which a scheduled first poll carries. */
    public long round() {
        return round;
    }

    /** Whether the current round has first polls left to schedule. */
    public boolean firstPollsLeft() {
        return firstPolls > 0;
    }

    /**
     * A first poll scheduled in {@code round} came due.
     *
     * @return whether to poll now, which uses it up; false if the round is over or a newer one began
     */
    public boolean firstPollDue(long round) {
        if (round != this.round || firstPolls == 0) {
            return false;
        }
        firstPolls--;
        return true;
    }

    /**
     * Whether to send {@code poll} now: false while the same poll is still in flight. A poll sent is
     * in flight until {@link #returned}.
     */
    public boolean send(K poll) {
        return inFlight.add(poll);
    }

    /** {@code poll}'s call came back, failed or not, so it may be sent again. */
    public void returned(K poll) {
        inFlight.remove(poll);
    }
}
