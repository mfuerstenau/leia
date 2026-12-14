package io.github.mfuerstenau.leia.tui.app;

import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/**
 * The app's side of one screen session (ADR 0140), whatever its screen or window: on top of its
 * {@link ScreenCalls}, what the app does as the session's start, operations and fetches answer or
 * fail, and as it notifies a change. A screen says, through the hooks, what it shows, how it shows
 * a view, and how it takes a key that waited.
 *
 * <p>Not thread-safe: on the UI thread.
 *
 * @param <V> the session's view
 */
abstract class ScreenLink<V extends SessionView> extends ScreenCalls {

    /** The newest version announced of each session whose screen shows no view yet, which the app keeps. */
    private final Map<Long, Long> unclaimed;

    /** The view a screen shows. */
    @FunctionalInterface
    interface Shown<V> {
        /** The view; null without the screen, or before its first view. */
        @Nullable
        V get();
    }

    /** The view the screen shows; null without the screen, or before its first view. */
    private final Shown<V> shown;

    /** The action that fetches a session's view. */
    private final LongFunction<Action> fetch;

    /**
     * @param unclaimed the newest version announced of each session whose screen shows no view yet
     * @param shown the view the screen shows; null without the screen, or before its first view
     * @param fetch the action that fetches a session's view
     */
    ScreenLink(Map<Long, Long> unclaimed, Shown<V> shown, LongFunction<Action> fetch) {
        this.unclaimed = unclaimed;
        this.shown = shown;
        this.fetch = fetch;
    }

    /** The view the screen shows; null without the screen, or before its first view. */
    final @Nullable V shown() {
        return shown.get();
    }

    /** Whether {@code view} is for the screen shown now; one that isn't is dropped. */
    boolean accepts(V view) {
        return true;
    }

    /** Shows {@code view}; returns an action that goes before the keys that waited, if any. */
    abstract Optional<Action> show(V view);

    /** What waited for the operation before, such as a seek typed meanwhile, to go before the keys. */
    Optional<Action> pending() {
        return Optional.empty();
    }

    /** Whether the screen can take the keys that waited; if not, they are dropped. */
    abstract boolean replayable();

    /** Takes {@code key}, which waited, as the screen would have. */
    abstract Optional<Action> replay(KeyEvent key);

    /** Whether the screen's keys wait: for an operation's answer, unless a screen waits for more. */
    boolean keysWait() {
        return waiting();
    }

    /** Whether no fetch may go now, such as during a reopen. */
    boolean fetchBlocked() {
        return false;
    }

    /** What the app says of a failure, after the keys that waited were dropped. */
    abstract void failure(@Nullable String error);

    /** The session ended: what the app does then; a screen's own ends with its index, and does nothing. */
    void ended() {
        // The screen goes with the index.
    }

    /** The start that the app asked for came back without a screen to show it in. */
    Optional<Action> startedWithoutScreen(V view) {
        return Optional.of(new Action.CloseSession(view.session()));
    }

    /** Whether the screen is there to show a started session in. */
    boolean present() {
        return true;
    }

    /** The session started with the index, not through a call of these: its first view. */
    final Optional<Action> started(V view) {
        claim(view.session());
        return shown(view).or(this::fetchDue);
    }

    /** The start that the app called answered: its first view; without a screen, the close of the session. */
    final Optional<Action> startAnswered(V view) {
        answered();
        if (!present()) {
            return startedWithoutScreen(view);
        }
        return started(view);
    }

    /** An operation answered its view: shows it, and takes the keys that waited for it, up to the next operation. */
    final Optional<Action> answered(V view) {
        answered();
        return shown(view).or(this::fetchDue);
    }

    /** An operation, or the start, failed: the keys that waited for it are dropped; the error, if any, is said. */
    final Optional<Action> failed(@Nullable String error) {
        failed();
        failure(error);
        return Optional.empty();
    }

    /** The fetch of the view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    final Optional<Action> fetched(V view) {
        fetched();
        return shown(view).or(this::fetchDue);
    }

    /** The fetch of the view failed, such as for a session that ended meanwhile. */
    final Optional<Action> fetchFailed() {
        fetched();
        return Optional.empty();
    }

    /** Whether {@code session} is the one whose view the screen shows. */
    final boolean owns(long session) {
        V view = shown();
        return view != null && view.session() == session;
    }

    /** The session notified a change: fetches the newer view, or takes its end. */
    final Optional<Action> changed(SessionChanged change) {
        if (change.closed()) {
            ended();
            return Optional.empty();
        }
        announced(change.version());
        return fetchDue();
    }

    /** The fetch of the newest view, unless it is shown or fetched. */
    final Optional<Action> fetchDue() {
        V view = shown();
        if (view == null || fetchBlocked() || !fetchDue(view.version())) {
            return Optional.empty();
        }
        fetching();
        return Optional.of(fetch.apply(view.session()));
    }

    /** Shows {@code view}, then what waited: an action of its own, a pending one, or the keys. */
    Optional<Action> shown(V view) {
        if (!accepts(view)) {
            return Optional.empty();
        }
        Optional<Action> first = show(view);
        if (first.isPresent() || waiting()) {
            return first;
        }
        return pending().or(this::replay);
    }

    /** Takes the keys that waited, until one asks for something, while the screen can take them. */
    final Optional<Action> replay() {
        while (!keysWait() && holding()) {
            KeyEvent key = Objects.requireNonNull(nextHeld());
            if (!replayable()) {
                dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = replay(key);
            if (next.isPresent()) {
                if (!waiting()) {
                    // Another screen's action, or the window closed: the keys after it are gone.
                    dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Announces what session {@code session} notified before the screen took its first view. */
    final void claim(long session) {
        Long version = unclaimed.remove(session);
        if (version != null) {
            announced(version);
        }
    }
}
