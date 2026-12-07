package io.github.mfuerstenau.leia.tui.search;

import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.right;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScan;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.Snippet;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.ValueRef;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Form;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * How the search screen draws a regex scan (ADR 0027): its hits, each a value with a snippet around
 * its first match, and the details of the selected one. The scan itself is leia-client's {@link
 * StoredScan} (ADR 0136).
 */
public final class StoredScanPanel {

    /** Marks a deleted document in the hit list. */
    private static final String DELETED_MARK = "✗";

    private StoredScanPanel() {}

    /** Draws the hits of {@code scan}, the window of them its view carries, where {@code scrolls} keeps it. */
    static void render(Frame frame, Rect area, boolean focused, int maxDoc, SearchScan scan, Scrolls scrolls) {
        StoredScanResult result = scan.result().orElse(null);
        String error = Words.text(scan.error()).orElse(null);
        String title = title(scan, maxDoc);
        if (scan.hits().isEmpty()) {
            Line line;
            if (error != null) {
                line = Line.styled(error, Palette.current().error());
            } else if (result != null) {
                line = Line.from("No stored value matches.");
            } else {
                line = Line.empty();
            }
            frame.renderWidget(Panels.wrapped(List.of(line), panel(title, focused), area), area);
            return;
        }
        int rankWidth = Integer.toString(scan.size()).length();
        int docWidth = Selection.numberWidth(scan.hits().stream().mapToLong(StoredScanHit::docId));
        List<String> fields =
                scan.hits().stream().map(StoredScanPanel::fieldText).toList();
        int fieldWidth = Math.clamp(
                fields.stream()
                        .mapToInt(field -> field.codePointCount(0, field.length()))
                        .max()
                        .orElse(0),
                5,
                32);
        int matchesWidth = Selection.numberWidth(scan.hits().stream().mapToLong(StoredScanHit::matchCount));
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < scan.hits().size(); i++) {
            StoredScanHit hit = scan.hits().get(i);
            String doc = Integer.toString(hit.docId());
            rows.add(Row.from(
                    right(Integer.toString(scan.offset() + i + 1), rankWidth),
                    Cell.from(Line.from(
                            Span.raw(" ".repeat(Math.max(docWidth - doc.length(), 0)) + doc),
                            Span.styled(
                                    hit.deleted() ? DELETED_MARK : " ",
                                    Palette.current().error()))),
                    Cell.from(fields.get(i)),
                    right(Integer.toString(hit.matchCount()), matchesWidth),
                    Cell.from(snippetLine(hit))));
        }
        Table widget = Table.builder()
                .rows(rows)
                .header(Row.from(
                                Cell.from("#"),
                                Cell.from("Doc"),
                                Cell.from("Field"),
                                Cell.from("Matches"),
                                Cell.from("Value"))
                        .style(Palette.current().heading()))
                .widths(
                        Constraint.length(Math.max(rankWidth, 1)),
                        Constraint.length(docWidth + 1),
                        Constraint.length(fieldWidth),
                        Constraint.length(Math.max(matchesWidth, 7)),
                        Constraint.fill())
                .columnSpacing(1)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(title, focused))
                .build();
        int selected = Math.clamp(
                scan.selected().orElse(0) - scan.offset(), 0, scan.hits().size() - 1);
        scrolls.render(frame, area, widget, "scan:" + scan.list(), scan.offset(), selected);
    }

    /** The selected hit of {@code scan}, which its window carries. */
    static Optional<StoredScanHit> selected(SearchScan scan) {
        if (scan.selected().isEmpty() || scan.hits().isEmpty()) {
            return Optional.empty();
        }
        int at = scan.selected().getAsInt() - scan.offset();
        return at >= 0 && at < scan.hits().size() ? Optional.of(scan.hits().get(at)) : Optional.empty();
    }

    static String title(SearchScan scan, int maxDoc) {
        StoredScanResult result = scan.result().orElse(null);
        String values = TextFormat.count(scan.matchedValues(), "value");
        String title;
        if (result != null) {
            title = " " + values + " in " + TextFormat.count(result.matchedDocs(), "doc") + " in " + result.tookMillis()
                    + " ms ";
        } else if (scan.running()) {
            long percent = maxDoc > 0 ? scan.scannedDocs() * 100 / maxDoc : 0;
            title = " " + values + " · scanning… " + percent + "% of " + maxDoc + " docs ";
        } else {
            title = " " + values + " so far · stopped ";
        }
        if (result != null && result.hitsTruncated()) {
            title += "· first " + StartStoredScanParams.MAX_HITS + " shown ";
        }
        if (result != null && result.timedOutValues() > 0) {
            title += "· " + result.timedOutValues() + " timed out ";
        }
        return title;
    }

    /** The selected hit, the pattern and the settings, and the outcome. */
    static List<Line> detailLines(SearchScan scan) {
        StoredScanResult result = scan.result().orElse(null);
        String error = Words.text(scan.error()).orElse(null);
        List<Line> lines = new ArrayList<>();
        selected(scan).ifPresent(hit -> {
            lines.add(Line.from("Doc " + hit.docId() + " · " + fieldText(hit) + " · " + TextFormat.size(hit.length())
                    + " · " + (hit.matchCount() == 1 ? "1 match" : hit.matchCount() + " matches")
                    + (hit.deleted() ? " · deleted" : "")));
            lines.add(Line.styled("⏎ opens the document · v views the value with its matches", Form.muted()));
            lines.add(Line.empty());
        });
        lines.add(Line.from(
                "Pattern    /" + TextFormat.escapeControl(scan.params().pattern()) + "/"
                        + (scan.params().caseInsensitive() ? "i" : "")));
        scan.params()
                .fields()
                .ifPresent(fields -> lines.add(Line.from("Fields     "
                        + fields.stream().map(TextFormat::escapeControl).collect(Collectors.joining(" · ")))));
        if (scan.params().includeDeleted()) {
            lines.add(Line.from("Deleted    scanned too"));
        }
        if (result != null) {
            lines.add(Line.from("Scanned    " + TextFormat.count(result.scannedDocs(), "doc") + " in "
                    + result.tookMillis() + " ms"));
            if (result.hitsTruncated()) {
                lines.add(Line.styled(
                        "Only the first " + StartStoredScanParams.MAX_HITS
                                + " values are listed; the counts are of all of them.",
                        Form.muted()));
            }
            lines.addAll(timedOutLines(scan));
        }
        if (error != null) {
            lines.add(Line.styled(error, Palette.current().error()));
        }
        return lines;
    }

    /** The values that took too long to match, if any. */
    private static List<Line> timedOutLines(SearchScan scan) {
        StoredScanResult result = scan.result().orElse(null);
        if (result == null || result.timedOutValues() == 0) {
            return List.of();
        }
        List<Line> lines = new ArrayList<>();
        lines.add(Line.styled(
                TextFormat.count(result.timedOutValues(), "value") + " took too long to match and "
                        + (result.timedOutValues() == 1 ? "was" : "were") + " skipped:",
                Palette.current().warning()));
        for (ValueRef value : result.timedOut()) {
            lines.add(Line.from("  doc " + value.docId() + " · " + TextFormat.escapeControl(value.field()) + "["
                    + value.valueIndex() + "]"));
        }
        long listed = result.timedOut().size();
        if (result.timedOutValues() > listed) {
            lines.add(Line.from("  and " + (result.timedOutValues() - listed) + " more"));
        }
        return lines;
    }

    /** {@code field[index]} of a hit. */
    static String fieldText(StoredScanHit hit) {
        return TextFormat.escapeControl(hit.field()) + "[" + hit.valueIndex() + "]";
    }

    /**
     * The snippet of a hit, with the matches in it highlighted, and {@code …} where the value goes
     * on. The spans and the snippet's start are UTF-8 byte offsets (ADR 0027).
     */
    static Line snippetLine(StoredScanHit hit) {
        return Line.from(snippetSpans(hit.snippet(), hit.spans(), hit.length()));
    }

    /**
     * {@code snippet} with the {@code matches} in it highlighted, and {@code …} where the value goes
     * on: before it unless it starts the value, and after it if it ends before {@code valueLength}.
     * The matches, the snippet's start and the length are UTF-8 byte offsets (ADR 0027, ADR 0042).
     *
     * @param valueLength the value's length in bytes; -1 if unknown, for no {@code …} after it
     */
    static List<Span> snippetSpans(Snippet snippet, List<MatchSpan> matches, long valueLength) {
        String text = snippet.text();
        long start = snippet.start();
        List<Span> spans = new ArrayList<>();
        if (start > 0) {
            spans.add(Span.styled("…", Form.muted()));
        }
        spans.addAll(TextFormat.marked(text, 0, text.length(), TextFormat.charRanges(text, start, matches)));
        if (start + TextFormat.utf8Length(text) < valueLength) {
            spans.add(Span.styled("…", Form.muted()));
        }
        return spans;
    }
}
