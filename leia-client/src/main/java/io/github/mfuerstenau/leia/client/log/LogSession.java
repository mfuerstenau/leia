package io.github.mfuerstenau.leia.client.log;

import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.log.LogCopy;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.log.StartLogWindowParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.jspecify.annotations.Nullable;

/**
 * The log window's session (ADR 0087, ADR 0140, ADR 0151): holds a {@link LogModel}, looks for new
 * records on the client's timer every {@link #REFRESH}, never on each record, and hands out the
 * model's state as a {@link LogView}, with the lines as a window around an anchor. It needs no index
 * and outlives each. An operation answers the view it made; new records that changed the view are
 * notified through its {@link ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code scheduler} runs the
 * looks on.
 */
public final class LogSession implements ScreenSession {

    /** How often the session looks for new records. */
    public static final Duration REFRESH = Duration.ofMillis(100);

    private final long id;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final LogModel model;
    private final int window;

    /** Told of each level chosen, which the next window starts with. */
    private final Consumer<Level> chosen;

    /** Whether the window follows the end. */
    private boolean follow = true;

    /** The frontend's top line, which the window is around unless it follows. */
    private int top;

    /** The records for the clipboard, until a view hands them out. */
    private @Nullable LogCopy copy;

    /** What the view showed last, without its version. */
    private @Nullable LogView shown;

    /** The buffer's serial and the level logged at that {@link #shown} was made with. */
    private long seenSerial = -1;

    private @Nullable Level seenLogged;

    private boolean looking;
    private boolean closed;

    /**
     * The log window of {@code model}'s records.
     *
     * @param id the session's id
     * @param scheduler runs the looks for new records on the client's thread
     * @param sink where the changes are notified
     * @param model the records, from the level the window starts with
     * @param window how many lines the view carries on either side of its anchor
     * @param chosen told of each level chosen, which the next window starts with
     */
    public LogSession(
            long id, Scheduler scheduler, NotificationSink sink, LogModel model, int window, Consumer<Level> chosen) {
        this.id = id;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = model;
        this.window = window;
        this.chosen = chosen;
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code window} is from 1 to {@code MAX_WINDOW} */
    public static void checkWindow(int window) throws RpcException {
        if (window < 1 || window > StartLogWindowParams.MAX_WINDOW) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "window must be from 1 to " + StartLogWindowParams.MAX_WINDOW + ", not " + window);
        }
    }

    @Override
    public long id() {
        return id;
    }

    /** Answers the first view, and looks for new records from now on. */
    public LogView start() {
        LogView first = answer();
        look();
        return first;
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public LogView view() {
        return answer();
    }

    /** Shows the records from {@code level} on, which is logged at from then on and chosen for the next window. */
    public LogView setLevel(LogLevel level) {
        Level filter = LogViews.javaLevel(level);
        model.setFilter(filter);
        chosen.accept(filter);
        return answer();
    }

    /** Moves the window to the frontend's top line {@code top}, or to the end, which it then follows. */
    public LogView scroll(int top, boolean follow) {
        this.follow = follow;
        this.top = Math.clamp(top, 0, Math.max(model.lines().size() - 1, 0));
        return answer();
    }

    /** Answers the view with the records shown, for the clipboard, which no view after has. */
    public LogView copy() {
        List<LogBuffer.Entry> entries = model.entries();
        copy = new LogCopy(model.copyText(entries), entries.size());
        return answer();
    }

    /** The log needs no index (ADR 0151): a reopen changes nothing. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        // The records are the same.
    }

    /** Closes the session: it looks for no more records. */
    @Override
    public void close() {
        closed = true;
    }

    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out with the copy, which goes. */
    private LogView answer() {
        LogView content = content(0);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        LogView view = content(version.version());
        copy = null;
        return view;
    }

    /** After a look: a new version, notified, if the view changed. */
    private void changed() {
        LogView content = content(0);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
    }

    private LogView content(long version) {
        seenSerial = model.buffer().serial();
        seenLogged = model.buffer().logged();
        return LogViews.of(model, id, version, new LogViews.Output(follow, top, window), copy);
    }

    /** Looks for new records every {@link #REFRESH} until closed; only a new record or level makes a new view. */
    private void look() {
        if (looking || closed) {
            return;
        }
        looking = true;
        scheduler.after(REFRESH, () -> {
            looking = false;
            if (closed) {
                return;
            }
            LogBuffer buffer = model.buffer();
            if (buffer.serial() != seenSerial || !buffer.logged().equals(seenLogged)) {
                changed();
            }
            look();
        });
    }
}
