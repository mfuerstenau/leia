package io.github.mfuerstenau.leia.client.log;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import org.jspecify.annotations.Nullable;

/**
 * The model of the log window (ADR 0087, ADR 0136): the records of a {@link LogBuffer} at or above a
 * level, each as its lines, and what a copy of them puts on the clipboard, as {@code leia.log} has
 * them. Setting the level also sets the level logged at, so that a more verbose level shows records
 * from then on. {@link LogSession} hands them to a frontend, which draws them.
 *
 * <p>Not thread-safe: the log window's session keeps it on the client's thread (ADR 0151); the
 * buffer takes records from any.
 */
public final class LogModel {

    /** The levels shown from, least verbose first. */
    public static final List<Level> LEVELS =
            List.of(Level.SEVERE, Level.WARNING, Level.INFO, Level.CONFIG, Level.FINE, Level.FINER, Level.FINEST);

    /** What continues a record on the lines below its first. */
    public static final String INDENT = "    ";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /** A line of the window: a record's first line, or one that continues it, with the record's level. */
    public record Line(String text, Level level) {}

    private final LogBuffer buffer;
    private final ZoneId zone;
    private Level filter;

    /** The serial and filter that {@link #shown} and {@link #lines} were built for. */
    private long cachedSerial = -1;

    private @Nullable Level cachedFilter;
    private List<LogBuffer.Entry> shown = List.of();
    private List<Line> lines = List.of();
    private int widest;

    /** The records of {@code buffer} at or above {@code filter}, with their times in {@code zone}. */
    public LogModel(LogBuffer buffer, Level filter, ZoneId zone) {
        this.buffer = buffer;
        this.zone = zone;
        this.filter = nearest(filter);
    }

    /** The first of {@link #LEVELS} that shows {@code level}'s records, or FINEST for one below it. */
    public static Level nearest(Level level) {
        return LEVELS.stream()
                .filter(step -> step.intValue() <= level.intValue())
                .findFirst()
                .orElse(Level.FINEST);
    }

    public LogBuffer buffer() {
        return buffer;
    }

    /** The level shown. */
    public Level filter() {
        return filter;
    }

    /** Shows the records from {@code level} on, as {@link #nearest} has it; it is logged from then on. */
    public void setFilter(Level level) {
        filter = nearest(level);
        buffer.logFrom(filter);
    }

    /** The records at or above the level, oldest first. */
    public List<LogBuffer.Entry> entries() {
        refresh();
        return shown;
    }

    /** The lines of the records at or above the level. */
    public List<Line> lines() {
        refresh();
        return lines;
    }

    /** The widest of {@link #lines}, in code points. */
    public int widest() {
        refresh();
        return widest;
    }

    /** {@code entries} as {@code leia.log}'s default format writes them, with the loggers' full names. */
    public String copyText(List<LogBuffer.Entry> entries) {
        StringBuilder text = new StringBuilder();
        for (LogBuffer.Entry entry : entries) {
            text.append(head(entry, entry.logger())).append(entry.message()).append('\n');
            String trace = entry.trace();
            if (trace != null) {
                text.append(trace);
                if (!trace.endsWith("\n")) {
                    text.append('\n');
                }
            }
        }
        return text.toString();
    }

    /** The time, the level and the logger, as the default format writes them before the message. */
    private String head(LogBuffer.Entry entry, String logger) {
        return TIME.format(entry.instant().atZone(zone)) + " "
                + String.format("%-7s", entry.level().getLocalizedName()) + " [" + logger + "] ";
    }

    private void refresh() {
        long serial = buffer.serial();
        if (serial == cachedSerial && filter.equals(cachedFilter)) {
            return;
        }
        cachedSerial = serial;
        cachedFilter = filter;
        shown = buffer.entries().stream()
                .filter(entry -> entry.level().intValue() >= filter.intValue())
                .toList();
        List<Line> built = new ArrayList<>();
        for (LogBuffer.Entry entry : shown) {
            String logger = entry.logger().substring(entry.logger().lastIndexOf('.') + 1);
            List<String> texts = new ArrayList<>(entry.message().lines().toList());
            String trace = entry.trace();
            if (trace != null) {
                texts.addAll(trace.lines().toList());
            }
            String head = head(entry, logger);
            for (int i = 0; i < Math.max(texts.size(), 1); i++) {
                String text = i < texts.size() ? texts.get(i).replace("\t", INDENT) : "";
                built.add(new Line(i == 0 ? head + text : INDENT + text, entry.level()));
            }
        }
        lines = List.copyOf(built);
        widest = lines.stream()
                .mapToInt(line -> line.text().codePointCount(0, line.text().length()))
                .max()
                .orElse(0);
    }
}
