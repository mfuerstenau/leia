package io.github.mfuerstenau.leia.client.session;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/** A {@link Scheduler} on a clock that a test advances, which runs the tasks that come due in their order. */
public final class ManualScheduler implements Scheduler {

    private record Task(long at, long order, Runnable run) {}

    private final PriorityQueue<Task> tasks = new PriorityQueue<>(
            (a, b) -> a.at() != b.at() ? Long.compare(a.at(), b.at()) : Long.compare(a.order(), b.order()));

    private final List<Long> delays = new ArrayList<>();
    private long now;
    private long order;

    @Override
    public void after(Duration delay, Runnable task) {
        delays.add(delay.toMillis());
        tasks.add(new Task(now + delay.toMillis(), order++, task));
    }

    /** Moves the clock on by {@code millis}, running each task that comes due. */
    public void advance(long millis) {
        long until = now + millis;
        while (!tasks.isEmpty() && tasks.peek().at() <= until) {
            Task next = tasks.poll();
            now = next.at();
            next.run().run();
        }
        now = until;
    }

    /** The time on the clock, in milliseconds. */
    public long now() {
        return now;
    }

    /** The tasks waiting. */
    public int waiting() {
        return tasks.size();
    }

    /** The delay of each task scheduled so far, in milliseconds. */
    public List<Long> delays() {
        return List.copyOf(delays);
    }
}
