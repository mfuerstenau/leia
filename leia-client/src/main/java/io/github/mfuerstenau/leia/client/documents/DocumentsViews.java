package io.github.mfuerstenau.leia.client.documents;

import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Request;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SegmentStart;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsFilter;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJump;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJumpKind;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatches;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsNormLength;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsPositions;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuild;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuildState;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRow;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeek;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSegment;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsTermVector;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsValueOpen;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsWalk;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The views of the documents screen's session (ADR 0140, ADR 0142): a {@link DocumentsView} made from
 * a {@link DocumentsModel}, with what only the session knows, and what a frontend reads back from one.
 */
public final class DocumentsViews {

    /**
     * What the session adds to the model's state.
     *
     * @param shown how many documents were shown so far
     * @param loading whether a fetch of the session's is under way
     * @param seek what the last field seek found; or null
     * @param valueToOpen the value to view that was asked for last; or null
     */
    public record Extras(
            long shown,
            boolean loading,
            @Nullable DocumentsSeek seek,
            @Nullable DocumentsValueOpen valueToOpen) {}

    private DocumentsViews() {}

    /** The view of {@code model}, for session {@code session}, at {@code version}. */
    public static DocumentsView of(DocumentsModel model, long session, long version, Extras extras) {
        GetDocumentResult document = model.document();
        int docId = model.docId();
        Optional<DocumentField> selected = model.selectedField();
        List<SegmentStart> segments = model.segments();
        OptionalInt segment = model.segmentOf(docId)
                .map(start -> OptionalInt.of(segments.indexOf(start)))
                .orElse(OptionalInt.empty());
        SegmentStart pinned = model.pinned();
        TermHit hit = model.hit();
        return new DocumentsView(
                session,
                version,
                model.maxDoc(),
                docId,
                extras.shown(),
                document != null,
                document != null && document.deleted(),
                Optional.ofNullable(model.error()),
                document == null ? 0 : document.fields().size(),
                extras.loading(),
                model.indexOf(docId),
                model.createdVersionMajorOf(docId),
                segments.stream().map(DocumentsViews::segment).toList(),
                segment,
                pinned == null ? OptionalInt.empty() : OptionalInt.of(segments.indexOf(pinned)),
                Optional.ofNullable(model.note()),
                Optional.ofNullable(model.filter()).map(filter -> filter(model, filter)),
                model.walk().map(walk -> switch (walk) {
                    case TERM_DOCS -> DocumentsWalk.TERM_DOCS;
                    case SEARCH_HITS -> DocumentsWalk.SEARCH_HITS;
                }),
                rows(model),
                model.row() < 0 ? OptionalInt.empty() : OptionalInt.of(model.row()),
                switch (model.sort()) {
                    case NUMBER -> DocumentsSort.NUMBER;
                    case NAME -> DocumentsSort.NAME;
                    case FLAGS -> DocumentsSort.FLAGS;
                    case NORM -> DocumentsSort.NORM;
                    case VALUE -> DocumentsSort.VALUE;
                },
                model.descending(),
                model.hideEmpty(),
                model.numbers().docValuesNumber(),
                Optional.ofNullable(extras.seek()),
                Optional.ofNullable(hit).map(DocumentsViews::termsHit),
                model.shownHit().isPresent(),
                model.shownHit()
                        .flatMap(_ -> Optional.ofNullable(model.positions()))
                        .map(DocumentsViews::positions),
                model.shownMatches().map(matches -> matches(model, matches, selected.orElse(null))),
                selected.flatMap(field -> Optional.ofNullable(model.termVector(field.name()))
                        .map(vector -> termVector(field.name(), vector))),
                selected.flatMap(field -> Optional.ofNullable(model.reconstruction(field.name()))
                        .map(rebuild -> rebuild(model, field.name(), rebuild))),
                model.rebuilding(),
                Optional.ofNullable(extras.valueToOpen()),
                jumps(model));
    }

    /** The view's hit as the documents screen's model takes it. */
    public static TermHit termHit(TermsHit hit) {
        return new TermHit(
                hit.field(),
                hit.term(),
                hit.docId(),
                hit.index(),
                hit.docFreq(),
                hit.freq().isPresent() ? hit.freq().getAsInt() : null);
    }

    /** The selected row's field, if there is one. */
    public static Optional<DocumentField> selectedField(DocumentsView view) {
        return view.selectedRow().stream()
                .filter(row -> row < view.rows().size())
                .mapToObj(row -> view.rows().get(row).field())
                .findFirst();
    }

    /** The selected row, if there is one. */
    public static Optional<DocumentsRow> selectedRow(DocumentsView view) {
        return view.selectedRow().stream()
                .filter(row -> row < view.rows().size())
                .mapToObj(row -> view.rows().get(row))
                .findFirst();
    }

    /** The jump of {@code kind}, if the view lists one. */
    public static Optional<DocumentsJump> jump(DocumentsView view, DocumentsJumpKind kind) {
        return view.jumps().stream().filter(jump -> jump.kind() == kind).findFirst();
    }

    private static DocumentsSegment segment(SegmentStart start) {
        return new DocumentsSegment(start.index(), start.name(), start.docBase(), start.maxDoc(), start.numDocs());
    }

    /** A posting as the protocol has it. */
    public static TermsHit termsHit(TermHit hit) {
        return new TermsHit(
                hit.field(),
                hit.term(),
                hit.docId(),
                hit.index(),
                hit.docFreq(),
                hit.freq() == null ? OptionalInt.empty() : OptionalInt.of(hit.freq()));
    }

    private static DocumentsFilter filter(DocumentsModel model, DocFilter filter) {
        DocFilter.Title title = filter.title(model.docId(), model.maxDoc());
        return new DocumentsFilter(title.text(), title.error(), filter.building(), filter.filterId());
    }

    private static List<DocumentsRow> rows(DocumentsModel model) {
        GetDocumentResult document = model.document();
        if (document == null) {
            return List.of();
        }
        List<DocumentsRow> rows = new ArrayList<>();
        for (int i : model.rows()) {
            DocumentField field = document.fields().get(i);
            Optional<IndexField> indexed = model.field(field.name());
            rows.add(new DocumentsRow(
                    field,
                    indexed,
                    FieldFlags.of(indexed.orElse(null), field),
                    FieldFlags.isEmpty(field),
                    model.matchesIn(field.name()).isPresent(),
                    normLength(model, field)));
        }
        return List.copyOf(rows);
    }

    /** The field lengths the norm of the shown document's {@code field} stands for. */
    private static Optional<DocumentsNormLength> normLength(DocumentsModel model, DocumentField field) {
        if (field.norm().isEmpty()) {
            return Optional.empty();
        }
        return NormLengths.of(field.norm().getAsLong(), model.createdVersionMajorOf(model.docId()));
    }

    private static DocumentsPositions positions(DocumentsModel.Positions positions) {
        return switch (positions) {
            case DocumentsModel.Positions.Loaded loaded -> new DocumentsPositions(loaded.positions(), Optional.empty());
            case DocumentsModel.Positions.Failed failed ->
                new DocumentsPositions(List.of(), Optional.of(failed.error()));
        };
    }

    private static DocumentsMatches matches(
            DocumentsModel model, DocumentsModel.Matches matches, @Nullable DocumentField selected) {
        Map<String, FieldMatches> fields = matches.fields();
        boolean finding = fields == null && matches.error() == null;
        int withMatches = fields == null
                ? 0
                : (int) fields.values().stream()
                        .filter(field -> !field.values().isEmpty())
                        .count();
        Optional<FieldMatches> inSelected = selected == null ? Optional.empty() : model.matchesIn(selected.name());
        return new DocumentsMatches(finding, Optional.ofNullable(matches.error()), withMatches, inSelected);
    }

    private static DocumentsTermVector termVector(String field, DocumentsModel.TermVector vector) {
        return switch (vector) {
            case DocumentsModel.TermVector.Loaded loaded ->
                new DocumentsTermVector(field, loaded.terms(), Optional.empty());
            case DocumentsModel.TermVector.Failed failed ->
                new DocumentsTermVector(field, List.of(), Optional.of(failed.error()));
        };
    }

    private static DocumentsRebuild rebuild(DocumentsModel model, String field, Reconstruction rebuild) {
        Optional<IndexField> indexed = model.field(field);
        boolean terms = indexed.map(f -> f.indexOptions() != IndexOptions.NONE).orElse(false);
        boolean points = indexed.map(f -> f.pointDimensionCount() > 0).orElse(false);
        Message summary = rebuild.summary(terms, points);
        return switch (rebuild) {
            case Reconstruction.Starting _ ->
                new DocumentsRebuild(
                        field,
                        DocumentsRebuildState.STARTING,
                        0,
                        OptionalLong.empty(),
                        summary,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        false);
            case Reconstruction.Running running ->
                new DocumentsRebuild(
                        field,
                        DocumentsRebuildState.RUNNING,
                        running.scanned(),
                        running.total() == null ? OptionalLong.empty() : OptionalLong.of(running.total()),
                        summary,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        false);
            case Reconstruction.Done done ->
                new DocumentsRebuild(
                        field,
                        DocumentsRebuildState.DONE,
                        0,
                        OptionalLong.empty(),
                        summary,
                        Optional.of(done.field()),
                        Optional.empty(),
                        terms ? Reconstruction.tokenLine(done.field().terms()) : Optional.empty(),
                        Reconstruction.hasFreqs(done.field()));
            case Reconstruction.Failed failed ->
                new DocumentsRebuild(
                        field,
                        DocumentsRebuildState.FAILED,
                        0,
                        OptionalLong.empty(),
                        summary,
                        Optional.empty(),
                        Optional.of(failed.error()),
                        Optional.empty(),
                        false);
        };
    }

    /**
     * Where each jump from the selection leads (ADR 0052, ADR 0120): one that goes somewhere with
     * what it does; one that the index lacks the feature for, or that the selection can't make, with
     * why; one that goes nowhere without a word is left out.
     */
    static List<DocumentsJump> jumps(DocumentsModel model) {
        List<DocumentsJump> jumps = new ArrayList<>();
        Arg field = Arg.text(
                "field",
                model.selectedField()
                        .map(DocumentField::name)
                        .map(ControlChars::escape)
                        .orElse(""));
        termsJump(model).ifPresent(jumps::add);
        if (!model.searchesValues()) {
            jumps.add(
                    DocumentsJump.refused(DocumentsJumpKind.SEARCH, Messages.of("client-feature-search-value"), null));
        } else {
            model.searchDocValues()
                    .map(Request.SearchDocValues.class::cast)
                    .map(search -> target(
                            DocumentsJumpKind.SEARCH,
                            Messages.of("client-documents-jump-search", field),
                            search.field(),
                            null,
                            null,
                            null,
                            null,
                            search,
                            null,
                            null))
                    .ifPresent(jumps::add);
        }
        model.analyze()
                .map(Request.Analyze.class::cast)
                .map(analyze -> target(
                        DocumentsJumpKind.ANALYSIS,
                        Messages.of("client-documents-jump-analyze", field),
                        analyze.field(),
                        null,
                        null,
                        analyze.docId(),
                        analyze.text(),
                        null,
                        null,
                        null))
                .ifPresent(jumps::add);
        if (!model.supports(Feature.COMMITS)) {
            jumps.add(DocumentsJump.refused(DocumentsJumpKind.COMMIT, Messages.of("client-feature-commits"), null));
        } else {
            model.showCommit()
                    .map(Request.ShowCommit.class::cast)
                    .map(commit -> target(
                            DocumentsJumpKind.COMMIT,
                            Messages.of("client-documents-jump-commit", Arg.text("segment", commit.segment())),
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            commit.index(),
                            commit.segment()))
                    .ifPresent(jumps::add);
        }
        if (!model.findsSimilar()) {
            jumps.add(DocumentsJump.refused(DocumentsJumpKind.SIMILAR, Messages.of("client-feature-similar"), null));
        } else {
            model.moreLikeThis()
                    .map(Request.MoreLikeThis.class::cast)
                    .map(like -> target(
                            DocumentsJumpKind.SIMILAR,
                            Messages.of("client-documents-jump-similar"),
                            null,
                            null,
                            null,
                            like.docId(),
                            null,
                            null,
                            null,
                            null))
                    .ifPresent(jumps::add);
        }
        if (!model.nearest()) {
            jumps.add(DocumentsJump.refused(DocumentsJumpKind.NEAREST, Messages.of("client-feature-nearest"), null));
        } else {
            model.searchKnn()
                    .map(Request.SearchKnn.class::cast)
                    .map(knn -> target(
                            DocumentsJumpKind.NEAREST,
                            Messages.of("client-documents-jump-nearest", field),
                            knn.field(),
                            null,
                            null,
                            knn.docId(),
                            null,
                            null,
                            null,
                            null))
                    .ifPresent(jumps::add);
        }
        if (!model.explains()) {
            jumps.add(DocumentsJump.refused(DocumentsJumpKind.EXPLAIN, Messages.of("client-feature-explain"), null));
        } else {
            model.explainForSearch()
                    .map(Request.ExplainForSearch.class::cast)
                    .map(explain -> target(
                            DocumentsJumpKind.EXPLAIN,
                            Messages.of(
                                    "client-documents-jump-explain",
                                    Arg.text("doc", Integer.toString(explain.docId()))),
                            null,
                            null,
                            null,
                            explain.docId(),
                            null,
                            null,
                            null,
                            null))
                    .ifPresent(jumps::add);
        }
        return List.copyOf(jumps);
    }

    /** The selected field on the terms screen: its terms, its BKD tree or its graph node, or why not. */
    private static Optional<DocumentsJump> termsJump(DocumentsModel model) {
        if (!model.supports(Feature.TERMS)) {
            return Optional.of(
                    DocumentsJump.refused(DocumentsJumpKind.TERMS, Messages.of("client-feature-terms"), null));
        }
        return model.browse().map(browse -> switch (browse) {
            case DocumentsModel.Browse.Note note -> DocumentsJump.refused(DocumentsJumpKind.TERMS, null, note.note());
            case DocumentsModel.Browse.Target target ->
                switch (target.request()) {
                    case Request.BrowseTerms terms ->
                        target(
                                DocumentsJumpKind.TERMS,
                                Messages.of(
                                        terms.points() ? "client-documents-jump-points" : "client-documents-jump-terms",
                                        Arg.text("field", ControlChars.escape(terms.field()))),
                                terms.field(),
                                terms.points() ? TermsRowKind.POINTS : TermsRowKind.TERMS,
                                terms.term(),
                                null,
                                null,
                                null,
                                null,
                                null);
                    case Request.BrowseGraph graph ->
                        target(
                                DocumentsJumpKind.TERMS,
                                Messages.of(
                                        "client-documents-jump-graph",
                                        Arg.text("field", ControlChars.escape(graph.field()))),
                                graph.field(),
                                TermsRowKind.GRAPH,
                                null,
                                graph.docId(),
                                null,
                                null,
                                null,
                                null);
                    default -> throw new IllegalStateException("Not a browse: " + target.request());
                };
        });
    }

    // One record of the jump's union, each kind with its own components (ADR 0140 §3)
    @SuppressWarnings("java:S107")
    private static DocumentsJump target(
            DocumentsJumpKind kind,
            Message does,
            @Nullable String field,
            @Nullable TermsRowKind row,
            io.github.mfuerstenau.leia.protocol.document.@Nullable BytesValue term,
            @Nullable Integer docId,
            @Nullable String text,
            Request.@Nullable SearchDocValues search,
            @Nullable Integer index,
            @Nullable String segment) {
        return new DocumentsJump(
                kind,
                Optional.of(does),
                Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(field),
                Optional.ofNullable(row),
                Optional.ofNullable(term),
                docId == null ? OptionalInt.empty() : OptionalInt.of(docId),
                Optional.ofNullable(text),
                search == null ? Optional.empty() : Optional.of(search.number()),
                search != null && search.hex(),
                search == null ? List.of() : search.values(),
                index == null ? OptionalInt.empty() : OptionalInt.of(index),
                Optional.ofNullable(segment));
    }
}
