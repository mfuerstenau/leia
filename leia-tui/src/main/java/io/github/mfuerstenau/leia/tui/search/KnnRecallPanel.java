package io.github.mfuerstenau.leia.tui.search;

import static io.github.mfuerstenau.leia.tui.widgets.Panels.highlight;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.panel;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.right;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Line;
import dev.tamboui.widgets.table.Cell;
import dev.tamboui.widgets.table.Row;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import io.github.mfuerstenau.leia.client.search.KnnRecall;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallMiss;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallTarget;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.widgets.Form;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import io.github.mfuerstenau.leia.tui.widgets.Selection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * How the search screen draws a recall check of the KNN mode (ADR 0086): the targets or the missed
 * documents, and the outcome. The check itself is leia-client's {@link KnnRecall} (ADR 0136).
 */
public final class KnnRecallPanel {

    private KnnRecallPanel() {}

    public static void render(Frame frame, Rect area, boolean focused, KnnRecall recall, TableState table) {
        KnnRecallResult result = recall.result();
        String error = recall.error();
        String title = title(recall);
        if (recall.rowCount() == 0) {
            Line line;
            if (error != null) {
                line = Line.styled(error, Palette.current().error());
            } else if (result != null) {
                line = Line.from("The approximate search found every one of the exact nearest documents.");
            } else {
                line = Line.styled("Comparing the approximate search with the exact one…", Form.muted());
            }
            frame.renderWidget(Panels.wrapped(List.of(line), panel(title, focused), area), area);
            return;
        }
        List<Row> rows = new ArrayList<>();
        Row header;
        List<Constraint> widths;
        if (recall.sampled()) {
            int docWidth = Math.max(
                    3,
                    Selection.numberWidth(Objects.requireNonNull(result).worst().stream()
                            .mapToLong(t -> t.docId().orElse(0))));
            header = Row.from(right("Doc", docWidth), right("Recall", 6), Cell.from("Missed"));
            for (KnnRecallTarget target : result.worst()) {
                rows.add(Row.from(
                        right(
                                target.docId().isPresent()
                                        ? Integer.toString(target.docId().getAsInt())
                                        : "-",
                                docWidth),
                        right(String.format(Locale.ROOT, "%.2f", target.recall()), 6),
                        Cell.from(missedText(target.missed()))));
            }
            widths = List.of(Constraint.length(docWidth), Constraint.length(6), Constraint.fill());
        } else {
            List<KnnRecallMiss> missed = recall.missed();
            int rankWidth = Math.max(4, Selection.numberWidth(missed.stream().mapToLong(KnnRecallMiss::rank)) + 1);
            int docWidth = Math.max(3, Selection.numberWidth(missed.stream().mapToLong(KnnRecallMiss::docId)));
            header = Row.from(right("Rank", rankWidth), right("Doc", docWidth), Cell.from("Exact score"));
            for (KnnRecallMiss miss : missed) {
                rows.add(Row.from(
                        right("#" + miss.rank(), rankWidth),
                        right(Integer.toString(miss.docId()), docWidth),
                        Cell.from(TextFormat.score(miss.score(), 9))));
            }
            widths = List.of(Constraint.length(rankWidth), Constraint.length(docWidth), Constraint.fill());
        }
        table.select(Math.min(recall.selectedRow(), rows.size() - 1));
        Table widget = Table.builder()
                .rows(rows)
                .header(header.style(Palette.current().heading()))
                .widths(widths)
                .columnSpacing(2)
                .highlightStyle(highlight(focused))
                .highlightSymbol("")
                .highlightSpacing(Table.HighlightSpacing.NEVER)
                .block(panel(title, focused))
                .build();
        frame.renderStatefulWidget(widget, area, table);
    }

    /** The exact ranks and documents a target's approximate search missed, such as {@code #9 doc 363}. */
    private static String missedText(List<KnnRecallMiss> missed) {
        if (missed.isEmpty()) {
            return "-";
        }
        List<String> parts = missed.stream()
                .map(miss -> "#" + miss.rank() + " doc " + miss.docId())
                .toList();
        return String.join(", ", parts);
    }

    static String title(KnnRecall recall) {
        KnnRecallResult result = recall.result();
        int k = recall.params().query().k().orElse(0);
        String what = " Recall · k " + k;
        if (recall.running()) {
            return recall.params().sample().isPresent()
                    ? what + " · checking… " + recall.checked() + " of "
                            + recall.params().sample().getAsInt() + " targets "
                    : what + " · checking… ";
        }
        if (result == null) {
            return what + " · stopped ";
        }
        if (recall.sampled()) {
            return what + " · " + TextFormat.count(result.targets(), "target") + " · mean "
                    + String.format(Locale.ROOT, "%.3f", result.meanRecall()) + " · worst first ";
        }
        return what + " · " + String.format(Locale.ROOT, "%.2f", result.minRecall()) + " · missed by approximate ";
    }

    /** The outcome over all targets, and what the check compares. */
    public static List<Line> detailLines(KnnRecall recall) {
        KnnRecallResult result = recall.result();
        String error = recall.error();
        List<Line> lines = new ArrayList<>();
        if (result != null) {
            String mean = String.format(Locale.ROOT, "%.3f", result.meanRecall());
            if (recall.sampled()) {
                lines.add(Line.from("Recall     " + mean + " mean, "
                        + String.format(Locale.ROOT, "%.2f", result.minRecall()) + " lowest"));
                lines.add(Line.from("Perfect    " + result.perfectTargets() + " of "
                        + TextFormat.count(result.targets(), "target")));
            } else {
                lines.add(Line.from("Recall     " + mean + " · "
                        + TextFormat.count(recall.missed().size(), "exact nearest document")
                        + " missed"));
            }
            if (result.maxScoreDrift().isPresent()) {
                lines.add(Line.from("Drift      "
                        + String.format(
                                Locale.ROOT, "%.3g", result.meanScoreDrift().orElse(0)) + " mean, "
                        + String.format(
                                Locale.ROOT, "%.3g", result.maxScoreDrift().getAsDouble())
                        + " most: approximate against exact score of the documents both found"));
            }
            lines.add(Line.empty());
            recall.selectedTarget()
                    .ifPresent(target -> lines.add(Line.styled(
                            "⏎ searches the nearest to doc " + target.docId().orElse(0), Form.muted())));
            recall.selectedMiss()
                    .ifPresent(miss -> lines.add(Line.styled("⏎ opens doc " + miss.docId(), Form.muted())));
        }
        lines.add(Line.from(
                recall.sampled()
                        ? "Each of " + TextFormat.count(recall.params().sample().getAsInt(), "sampled document")
                                + " is a target, left out of its own rankings; the approximate top k is"
                                + " compared with the exact top k."
                        : "The approximate top k of the line's target is compared with the exact top k."));
        recall.params()
                .query()
                .filter()
                .ifPresent(
                        filter -> lines.add(Line.from("Filter     " + TextFormat.escapeControl(filter.expression()))));
        if (error != null) {
            lines.add(Line.styled(error, Palette.current().error()));
        }
        return lines;
    }
}
