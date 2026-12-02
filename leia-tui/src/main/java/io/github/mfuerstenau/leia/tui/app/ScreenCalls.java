package io.github.mfuerstenau.leia.tui.app;

import dev.tamboui.tui.event.KeyEvent;
import java.util.ArrayDeque;
import java.util.Deque;
import org.jspecify.annotations.Nullable;

/**
 * The app's side of a screen session (ADR 0140): its operations whose answer is still to come, the
 * keys that wait for them so that each is taken against the view before it, and the fetch of the
 * newest view that a notification announced.
 *
 * <p>Not thread-safe: on the UI thread.
 */
final class ScreenCalls {

    private int calls;
    private final Deque<KeyEvent> held = new ArrayDeque<>();

    /** The newest version of the view that a notification announced. */
    private long wanted;

    /** Whether a fetch of the view is under way. */
    private boolean fetching;

    /** Whether an operation waits for its answer. */
    boolean waiting() {
        return calls > 0;
    }

    /** {@code action}, an operation of the session: the keys wait for its answer. */
    Action call(Action action) {
        calls++;
        return action;
    }

    /** An operation answered. */
    void answered() {
        calls = Math.max(calls - 1, 0);
    }

    /** An operation failed: the keys that waited for it are dropped. */
    void failed() {
        answered();
        held.clear();
    }

    /** Keeps {@code key} until the operations are answered. */
    void hold(KeyEvent key) {
        held.addLast(key);
    }

    /** The next key that waited, or null. */
    @Nullable
    KeyEvent nextHeld() {
        return held.pollFirst();
    }

    /** Whether keys wait. */
    boolean holding() {
        return !held.isEmpty();
    }

    /** Drops the keys that wait. */
    void dropHeld() {
        held.clear();
    }

    /** A notification announced version {@code version}. */
    void announced(long version) {
        wanted = Math.max(wanted, version);
    }

    /** Whether a fetch is due, the view shown being of version {@code shown}: one was announced, and none is under way. */
    boolean fetchDue(long shown) {
        return !fetching && wanted > shown;
    }

    /** A fetch is under way. */
    void fetching() {
        fetching = true;
    }

    /** The fetch answered, or failed. */
    void fetched() {
        fetching = false;
    }

    /** Whether a fetch is under way. */
    boolean fetchingNow() {
        return fetching;
    }

    /** Forgets everything, as the session went. */
    void forget() {
        calls = 0;
        held.clear();
        wanted = 0;
        fetching = false;
    }
}
