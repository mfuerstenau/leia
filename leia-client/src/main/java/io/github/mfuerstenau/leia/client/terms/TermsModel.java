package io.github.mfuerstenau.leia.client.terms;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSearch;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodesResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The model of the terms screen (ADR 0007, ADR 0136): the fields with postings, the terms of the
 * selected field and the postings of the selected term, side by side, as far as they are fetched; a
 * point field's BKD tree (ADR 0041) and a vector field's HNSW graphs (ADR 0085) instead of terms. It
 * takes the replies to its {@link Request}s and returns what to fetch next, so that a frontend only
 * sends the requests, draws the state and turns its input into the operations here.
 *
 * <p>A reply can come after the user moved on. So a fetch that is under way is not asked for again,
 * and a reply that no longer fits what the model shows is dropped: a first page of terms that isn't
 * the last one asked for, postings of a term that isn't selected any more, and a next page of a list
 * that was replaced. The fetch for what the model shows now has always been asked for, and the
 * backend answers in order, so its reply comes last.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class TermsModel {

    /** How many terms one {@code getTerms} call fetches. */
    public static final int TERMS_PAGE = 100;

    /**
     * How many of the terms before a sought one a first page from it has ahead of it (ADR 0164), so
     * that the terms around a term in no document show.
     */
    public static final int TERMS_BEFORE = 10;

    /** How many postings one {@code getPostings} call fetches. */
    public static final int POSTINGS_PAGE = 100;

    /** What the frontend has to fetch or show for the terms screen. */
    public sealed interface Request {

        /**
         * A page of the terms of {@code field} from {@code from} on, reported back with {@link
         * #termsLoaded} or {@link #termsFailed}. With {@code more}, it continues the shown terms;
         * otherwise it replaces them.
         */
        record LoadTerms(String field, @Nullable BytesValue from, boolean more) implements Request {}

        /**
         * A page of the postings of a term from {@code fromDoc} on, reported back with {@link
         * #postingsLoaded} or {@link #postingsFailed}. With {@code more}, it continues the shown
         * postings; otherwise it replaces them. {@code filter} is the filter to read them through.
         */
        record LoadPostings(
                String field,
                BytesValue term,
                int fromDoc,
                boolean more,
                @Nullable PostingsFilter filter) implements Request {}

        /**
         * The BKD tree of a point field, reported back with {@link #pointTreeLoaded} or {@link
         * #pointTreeFailed}; {@code serial} tells the replies of one call from another's.
         */
        record LoadPointTree(String field, long serial) implements Request {}

        /**
         * A cell of the BKD tree {@code serial} of a point field, reported back with {@link
         * #pointCellLoaded} or {@link #pointCellFailed}.
         */
        record LoadPointCell(String field, long serial, int segment, List<Integer> path) implements Request {}

        /**
         * The HNSW graphs of a vector field (ADR 0085), reported back with {@link #knnGraphLoaded} or
         * {@link #knnGraphFailed}; {@code serial} tells the replies of one call from another's.
         */
        record LoadKnnGraph(String field, long serial) implements Request {}

        /**
         * A page of the nodes of a level of the graphs {@code serial}, from {@code offset} on, reported
         * back with {@link #knnNodesLoaded} or {@link #knnNodesFailed}.
         */
        record LoadKnnNodes(String field, long serial, int segment, int level, int offset) implements Request {}

        /**
         * A node of the graphs {@code serial} with its neighbours, reported back with {@link
         * #knnNodeLoaded} or {@link #knnNodeFailed}: node {@code ord} of segment {@code segment}, or
         * else the node of document {@code docId}. With {@code walk}, it continues the walk shown;
         * otherwise it starts one.
         */
        record LoadKnnNode(
                String field,
                long serial,
                @Nullable Integer segment,
                @Nullable Integer ord,
                @Nullable Integer docId,
                boolean walk)
                implements Request {

            public static LoadKnnNode ofOrd(String field, long serial, int segment, int ord, boolean walk) {
                return new LoadKnnNode(field, serial, segment, ord, null, walk);
            }

            public static LoadKnnNode ofDoc(String field, long serial, int docId) {
                return new LoadKnnNode(field, serial, null, null, docId, false);
            }
        }
    }

    /** A row of the fields column: a field's terms, BKD tree or HNSW graphs. */
    public record FieldRow(IndexField field, TermsRowKind kind) {

        public boolean points() {
            return kind == TermsRowKind.POINTS;
        }
    }

    /** The terms of the selected field, as far as they are fetched. */
    public static final class TermList {

        final String field;

        /** The list's id: another list has another (ADR 0141). */
        final long list;

        /** The term the list starts from, if it was sought. */
        final @Nullable BytesValue from;

        final List<TermEntry> entries;

        /** Where the next page starts; null after the last term. */
        @Nullable
        BytesValue next;

        /** Why the last page could not be fetched; no more pages are fetched then. Null if it could. */
        @Nullable
        Message error;

        int selected;

        /** Where the frontend scrolled the terms to (ADR 0153). */
        final ScrollAnchor anchor = new ScrollAnchor();

        TermList(
                String field,
                long list,
                @Nullable BytesValue from,
                List<TermEntry> entries,
                @Nullable BytesValue next) {
            this.field = field;
            this.list = list;
            this.from = from;
            this.entries = new ArrayList<>(entries);
            this.next = next;
        }

        public String field() {
            return field;
        }

        /** The list's id: another list has another (ADR 0141). */
        public long list() {
            return list;
        }

        /** The term the list starts from, if it was sought; null from the first term. */
        public @Nullable BytesValue from() {
            return from;
        }

        public List<TermEntry> entries() {
            return Collections.unmodifiableList(entries);
        }

        /** Where the next page starts; null after the last term. */
        public @Nullable BytesValue next() {
            return next;
        }

        /** Why the last page could not be fetched; null if it could. */
        public @Nullable Message error() {
            return error;
        }

        public int selected() {
            return selected;
        }

        public Optional<BytesValue> selectedTerm() {
            if (selected >= entries.size()) {
                return Optional.empty();
            }
            TermEntry entry = entries.get(selected);
            return Optional.of(new BytesValue(entry.term(), entry.binary()));
        }
    }

    /** The postings of the selected term, as far as they are fetched. */
    public static final class PostingList {

        final String field;
        final BytesValue term;

        /** The list's id: another list has another (ADR 0141). */
        final long list;

        /** The filter the postings were read through. */
        final @Nullable PostingsFilter filter;

        int docFreq;
        final List<Posting> postings;

        /** Where the next page starts; null after the last posting. */
        @Nullable
        Integer nextDoc;

        /** Why the last page could not be fetched; no more pages are fetched then. Null if it could. */
        @Nullable
        Message error;

        int selected;

        /** Where the frontend scrolled the postings to (ADR 0153). */
        final ScrollAnchor anchor = new ScrollAnchor();

        /** Whether the posting after the last one is to be shown once the next page is in. */
        boolean stepPending;

        PostingList(
                String field,
                BytesValue term,
                long list,
                @Nullable PostingsFilter filter,
                int docFreq,
                List<Posting> postings,
                @Nullable Integer nextDoc) {
            this.field = field;
            this.term = term;
            this.list = list;
            this.filter = filter;
            this.docFreq = docFreq;
            this.postings = new ArrayList<>(postings);
            this.nextDoc = nextDoc;
        }

        boolean isOf(String field, BytesValue term, @Nullable PostingsFilter filter) {
            return this.field.equals(field) && this.term.equals(term) && Objects.equals(this.filter, filter);
        }

        public String field() {
            return field;
        }

        public BytesValue term() {
            return term;
        }

        /** The list's id: another list has another (ADR 0141). */
        public long list() {
            return list;
        }

        /** Whether a step waits for the next page, to show the posting after the last one. */
        public boolean stepPending() {
            return stepPending;
        }

        /** The filter the postings were read through; null for none. */
        public @Nullable PostingsFilter filter() {
            return filter;
        }

        public int docFreq() {
            return docFreq;
        }

        public List<Posting> postings() {
            return Collections.unmodifiableList(postings);
        }

        /** Where the next page starts; null after the last posting. */
        public @Nullable Integer nextDoc() {
            return nextDoc;
        }

        /** Why the last page could not be fetched; null if it could. */
        public @Nullable Message error() {
            return error;
        }

        public int selected() {
            return selected;
        }

        /** The selected posting, as the documents screen shows it. */
        public Optional<TermHit> hit() {
            if (selected >= postings.size()) {
                return Optional.empty();
            }
            Posting posting = postings.get(selected);
            return Optional.of(
                    new TermHit(field, term, posting.docId(), selected, docFreq, Optionals.orNull(posting.freq())));
        }
    }

    /**
     * The fields with postings, those with points, and those with vectors, in field number order; a
     * field with more than one has a row for each, its postings first, then its points.
     */
    private final List<FieldRow> fields;

    private int fieldRow;

    /** The terms shown; null before the first page. */
    private @Nullable TermList terms;

    /** The postings shown; null before the first page. */
    private @Nullable PostingList postings;

    private TermsColumn focus = TermsColumn.FIELDS;

    /** The first page of terms asked for last; a reply for another first page is dropped. Null before. */
    private Request.@Nullable LoadTerms wantedFirst;

    /**
     * The first page of terms that another screen's term asked for (ADR 0164): if the term isn't the
     * one selected in it, the term is in no document. Null after its reply.
     */
    private Request.@Nullable LoadTerms handedOver;

    /** The filter of the documents screen, once it is built (ADR 0032). */
    private @Nullable Long filter;

    /** Whether only the postings in the filter are shown, rather than all of them marked. */
    private boolean onlyFiltered;

    /** The fetches that are under way. */
    private final Set<Request> pending = new HashSet<>();

    /** The tree of the selected point field; null before it is in, or for a field with postings. */
    private @Nullable PointTree pointTree;

    /** The tree asked for last; a reply for another is dropped. Null before. */
    private Request.@Nullable LoadPointTree wantedTree;

    /** The serial of the next tree asked for. */
    private long nextTreeSerial = 1;

    /** The id of the next list shown (ADR 0141): of terms, of postings, of a leaf's points or a node's neighbours. */
    private long nextList = 1;

    /** The graphs of the selected vector field; null before they are in, or for another row. */
    private @Nullable KnnGraphTree knnTree;

    /** The graphs asked for last; a reply for others is dropped. Null before. */
    private Request.@Nullable LoadKnnGraph wantedGraph;

    /** The node asked for last; a reply for another is dropped. Null before. */
    private Request.@Nullable LoadKnnNode wantedNode;

    /** The document whose node is to be shown once the graphs are in (ADR 0085); null if none. */
    private @Nullable Integer wantedDocNode;

    /** What an operation that doesn't work on the shown field said; until the frontend clears it. */
    private @Nullable Message note;

    /** What the index can do (ADR 0044). */
    private Set<Feature> features = Feature.all();

    public TermsModel(List<IndexField> fields) {
        List<FieldRow> rows = new ArrayList<>();
        for (IndexField field : fields) {
            if (field.indexOptions() != IndexOptions.NONE) {
                rows.add(new FieldRow(field, TermsRowKind.TERMS));
            }
            if (field.pointDimensionCount() > 0) {
                rows.add(new FieldRow(field, TermsRowKind.POINTS));
            }
            if (field.vectorDimension() > 0) {
                rows.add(new FieldRow(field, TermsRowKind.GRAPH));
            }
        }
        this.fields = List.copyOf(rows);
    }

    /** Fetches only what {@code features} allow (ADR 0044). */
    public TermsModel withFeatures(Set<Feature> features) {
        this.features = Set.copyOf(features);
        return this;
    }

    /** What the index can do (ADR 0044). */
    public Set<Feature> features() {
        return features;
    }

    /**
     * The model for the reopened index (ADR 0019): the same field, if it still has postings, and the
     * same column. Its terms are fetched again from the first one.
     */
    public TermsModel reopened(List<IndexField> fields) {
        TermsModel reopened = new TermsModel(fields);
        selectedRow().ifPresent(row -> {
            for (int i = 0; i < reopened.fields.size(); i++) {
                FieldRow other = reopened.fields.get(i);
                if (other.field().name().equals(row.field().name()) && other.kind() == row.kind()) {
                    reopened.fieldRow = i;
                    break;
                }
            }
        });
        reopened.focus = focus;
        reopened.onlyFiltered = onlyFiltered;
        reopened.features = features;
        // The segments' positions change with a reopen: the tree or graphs are fetched again, collapsed.
        reopened.nextTreeSerial = nextTreeSerial;
        reopened.nextList = nextList;
        return reopened;
    }

    /**
     * Takes the filter of the documents screen: the one built, or null. The postings are fetched
     * again through a new filter; without one, all of them are shown.
     */
    public void setFilter(@Nullable Long filter) {
        if (!Objects.equals(filter, this.filter)) {
            this.filter = filter;
            if (filter == null) {
                onlyFiltered = false;
            }
        }
    }

    /** Whether there is a filter to show only the postings of. */
    public boolean filtered() {
        return filter != null;
    }

    /** Whether only the postings in the filter are shown. */
    public boolean onlyFiltered() {
        return onlyFiltered;
    }

    /**
     * Shows only the postings in the filter, or all of them, if there is a filter; then what that
     * needs.
     */
    public Optional<Request> setOnlyFiltered(boolean onlyFiltered) {
        if (filter == null) {
            return Optional.empty();
        }
        this.onlyFiltered = onlyFiltered;
        return nextRequest();
    }

    /** The filter of the documents screen; null without one. */
    public @Nullable Long filter() {
        return filter;
    }

    /** What the postings are read through; null without a filter. */
    private @Nullable PostingsFilter postingsFilter() {
        return filter != null ? new PostingsFilter(filter, onlyFiltered) : null;
    }

    /** What to fetch when the screen is shown. */
    public Optional<Request> initialRequest() {
        return nextRequest();
    }

    /** Whether a fetch is under way. */
    public boolean loading() {
        return !pending.isEmpty();
    }

    /** The rows of the fields column. */
    public List<FieldRow> fields() {
        return fields;
    }

    /** The selected row of the fields column. */
    public int fieldRow() {
        return fieldRow;
    }

    public Optional<FieldRow> selectedRow() {
        return fieldRow < fields.size() ? Optional.of(fields.get(fieldRow)) : Optional.empty();
    }

    /** The selected field, if its postings are shown. */
    public Optional<IndexField> selectedField() {
        return selectedRow().filter(row -> row.kind() == TermsRowKind.TERMS).map(FieldRow::field);
    }

    /** The selected field, if its HNSW graphs are shown. */
    public Optional<IndexField> selectedVectorField() {
        return selectedRow().filter(row -> row.kind() == TermsRowKind.GRAPH).map(FieldRow::field);
    }

    /** The selected field, if its BKD tree is shown. */
    public Optional<IndexField> selectedPointField() {
        return selectedRow().filter(FieldRow::points).map(FieldRow::field);
    }

    /** Whether the selected field's HNSW graphs are shown rather than its terms (ADR 0085). */
    public boolean showsGraph() {
        return selectedVectorField().isPresent();
    }

    /** Whether the selected field's BKD tree is shown rather than its terms. */
    public boolean showsPoints() {
        return selectedPointField().isPresent();
    }

    /** The terms shown; null before the first page. */
    public @Nullable TermList terms() {
        return terms;
    }

    /** The postings shown; null before the first page. */
    public @Nullable PostingList postings() {
        return postings;
    }

    /** The BKD tree shown; null before it is in, or for another row. */
    public @Nullable PointTree pointTree() {
        return pointTree;
    }

    /** The HNSW graphs shown; null before they are in, or for another row. */
    public @Nullable KnnGraphTree knnTree() {
        return knnTree;
    }

    /** The column that takes the selection's moves. */
    public TermsColumn focus() {
        return focus;
    }

    public void setFocus(TermsColumn focus) {
        this.focus = focus;
    }

    /** Moves the focus to the column on the right; at the last one, to the first if {@code wraps}. */
    public void focusRight(boolean wraps) {
        focus = switch (focus) {
            case FIELDS -> TermsColumn.TERMS;
            case TERMS -> TermsColumn.POSTINGS;
            case POSTINGS -> wraps ? TermsColumn.FIELDS : TermsColumn.POSTINGS;
        };
    }

    /** Moves the focus to the column on the left; at the first one, to the last if {@code wraps}. */
    public void focusLeft(boolean wraps) {
        focus = switch (focus) {
            case FIELDS -> wraps ? TermsColumn.POSTINGS : TermsColumn.FIELDS;
            case TERMS -> TermsColumn.FIELDS;
            case POSTINGS -> TermsColumn.TERMS;
        };
    }

    /** What the last operation that doesn't work on the shown field said; null if none. */
    public @Nullable Message note() {
        return note;
    }

    public void setNote(@Nullable Message note) {
        this.note = note;
    }

    /** {@code request}, unless it is under way already. */
    private Optional<Request> send(Request request) {
        return pending.add(request) ? Optional.of(request) : Optional.empty();
    }

    /**
     * What the screen still lacks: the first page of the selected field's terms, the next page once
     * the selection is on the last term, the postings of the selected term, and the next page of
     * those once the selection is on the last posting. A page that failed is not fetched again by
     * itself.
     */
    private Optional<Request> nextRequest() {
        Optional<IndexField> vectorField = selectedVectorField();
        if (vectorField.isPresent()) {
            return graphRequest(vectorField.get().name());
        }
        Optional<IndexField> pointField = selectedPointField();
        if (pointField.isPresent()) {
            return pointTreeRequest(pointField.get().name());
        }
        Optional<IndexField> selected = selectedField();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        String field = selected.get().name();
        if (terms == null || !terms.field.equals(field)) {
            postings = null;
            // A first page of the field that was sought or browsed to is still the one wanted.
            if (wantedFirst == null || !wantedFirst.field().equals(field)) {
                wantedFirst = new Request.LoadTerms(field, null, false);
            }
            return send(wantedFirst);
        }
        if (terms.error == null && terms.selected + 1 >= terms.entries.size() && terms.next != null) {
            return send(new Request.LoadTerms(field, terms.next, true));
        }
        return postingsRequest(field);
    }

    /** The HNSW graph of vector field {@code field}, unless it is loaded or the index has none. */
    private Optional<Request> graphRequest(String field) {
        if (!features.contains(Feature.KNN_GRAPH)) {
            return Optional.empty();
        }
        if (knnTree != null && knnTree.field.equals(field)) {
            return Optional.empty();
        }
        knnTree = null;
        if (wantedGraph == null || !wantedGraph.field().equals(field)) {
            wantedGraph = new Request.LoadKnnGraph(field, nextTreeSerial++);
        }
        return send(wantedGraph);
    }

    /** The BKD tree of point field {@code field}, unless it is loaded. */
    private Optional<Request> pointTreeRequest(String field) {
        if (pointTree != null && pointTree.field.equals(field)) {
            return Optional.empty();
        }
        pointTree = null;
        if (wantedTree == null || !wantedTree.field().equals(field)) {
            wantedTree = new Request.LoadPointTree(field, nextTreeSerial++);
        }
        return send(wantedTree);
    }

    /** The postings of the selected term, or their next page once the last one is selected. */
    private Optional<Request> postingsRequest(String field) {
        Optional<BytesValue> term = Objects.requireNonNull(terms).selectedTerm();
        if (term.isEmpty()) {
            return Optional.empty();
        }
        PostingsFilter postingsFilter = postingsFilter();
        if (postings == null || !postings.isOf(field, term.get(), postingsFilter)) {
            return send(new Request.LoadPostings(field, term.get(), 0, false, postingsFilter));
        }
        if (postings.error == null && postings.selected + 1 >= postings.postings.size() && postings.nextDoc != null) {
            return send(new Request.LoadPostings(field, term.get(), postings.nextDoc, true, postingsFilter));
        }
        return Optional.empty();
    }

    /** Whether {@code request} is the first page that is wanted, of the selected field. */
    private boolean wanted(Request.LoadTerms request) {
        return request.equals(wantedFirst)
                && selectedField()
                        .map(IndexField::name)
                        .filter(request.field()::equals)
                        .isPresent();
    }

    /** Whether {@code request} continues the shown terms. */
    private boolean continuesTerms(Request.LoadTerms request) {
        return terms != null && terms.field.equals(request.field()) && Objects.equals(terms.next, request.from());
    }

    /** Whether {@code request} has the postings that the selected term needs. */
    private boolean wanted(Request.LoadPostings request) {
        return selectedField()
                        .map(IndexField::name)
                        .filter(request.field()::equals)
                        .isPresent()
                && terms != null
                && terms.field.equals(request.field())
                && terms.selectedTerm().filter(request.term()::equals).isPresent()
                && Objects.equals(postingsFilter(), request.filter());
    }

    /** Whether {@code request} continues the shown postings. */
    private boolean continuesPostings(Request.LoadPostings request) {
        return postings != null
                && postings.isOf(request.field(), request.term(), request.filter())
                && postings.nextDoc != null
                && postings.nextDoc == request.fromDoc();
    }

    /** Shows a page of terms. Returns what the screen needs next. */
    public Optional<Request> termsLoaded(Request.LoadTerms request, GetTermsResult result) {
        pending.remove(request);
        if (request.more()) {
            if (!continuesTerms(request)) {
                return Optional.empty();
            }
            Objects.requireNonNull(terms).entries.addAll(result.terms());
            terms.next = result.next().orElse(null);
        } else {
            if (!wanted(request)) {
                return Optional.empty();
            }
            terms = new TermList(
                    request.field(),
                    nextList++,
                    request.from(),
                    result.terms(),
                    result.next().orElse(null));
            // The terms before a sought one come first (ADR 0164); past the last term, the last.
            terms.selected = Math.max(Math.min(result.before(), terms.entries.size() - 1), 0);
            if (request.equals(handedOver)) {
                handedOver = null;
                inNoDocument(terms, Objects.requireNonNull(request.from()));
            }
        }
        return nextRequest();
    }

    /**
     * Where another screen's term {@code term} is in no document, the terms around it show with the
     * focus on them, not on the postings of another term, and the note says so.
     */
    private void inNoDocument(TermList list, BytesValue term) {
        if (list.selectedTerm().filter(term::equals).isPresent()) {
            return;
        }
        focus = TermsColumn.TERMS;
        note = Messages.of(
                "client-terms-in-no-document", Arg.text("term", term.binary() ? "0x" + term.value() : term.value()));
    }

    /** Shows why a page of terms could not be fetched. Returns what the screen needs next. */
    public Optional<Request> termsFailed(Request.LoadTerms request, Message error) {
        pending.remove(request);
        if (request.more()) {
            if (!continuesTerms(request)) {
                return Optional.empty();
            }
            // The selection may have moved on to a term whose postings are still missing.
            Objects.requireNonNull(terms).error = error;
            return nextRequest();
        }
        if (wanted(request)) {
            terms = new TermList(request.field(), nextList++, request.from(), List.of(), null);
            terms.error = error;
            postings = null;
        }
        return Optional.empty();
    }

    /**
     * Shows a page of postings, and the posting after the selected one if a step waited for the page.
     * Returns what the screen needs next.
     */
    public Optional<Request> postingsLoaded(Request.LoadPostings request, GetPostingsResult result) {
        pending.remove(request);
        if (request.more()) {
            if (!continuesPostings(request)) {
                return Optional.empty();
            }
            Objects.requireNonNull(postings).postings.addAll(result.postings());
            postings.nextDoc = Optionals.orNull(result.nextDoc());
            postings.docFreq = result.docFreq();
            if (postings.stepPending) {
                postings.stepPending = false;
                if (postings.selected + 1 < postings.postings.size()) {
                    postings.selected++;
                }
            }
        } else {
            if (!wanted(request)) {
                return Optional.empty();
            }
            postings = new PostingList(
                    request.field(),
                    request.term(),
                    nextList++,
                    request.filter(),
                    result.docFreq(),
                    result.postings(),
                    Optionals.orNull(result.nextDoc()));
        }
        return nextRequest();
    }

    /** Shows why a page of postings could not be fetched. */
    public void postingsFailed(Request.LoadPostings request, Message error) {
        pending.remove(request);
        if (request.more()) {
            if (continuesPostings(request)) {
                Objects.requireNonNull(postings).error = error;
                postings.stepPending = false;
            }
        } else if (wanted(request)) {
            postings =
                    new PostingList(request.field(), request.term(), nextList++, request.filter(), 0, List.of(), null);
            postings.error = error;
        }
    }

    /** Shows the BKD tree of a point field, if it is still the one wanted; returns whether it is. */
    public boolean pointTreeLoaded(Request.LoadPointTree request, GetPointTreeResult result) {
        pending.remove(request);
        if (!wantedTree(request)) {
            return false;
        }
        pointTree = new PointTree(request.serial(), request.field(), result);
        return true;
    }

    /**
     * Shows why the BKD tree of a point field could not be fetched, if it is still the one wanted;
     * returns whether it is.
     */
    public boolean pointTreeFailed(Request.LoadPointTree request, Message error) {
        pending.remove(request);
        if (!wantedTree(request)) {
            return false;
        }
        pointTree = new PointTree(request.serial(), request.field(), error);
        return true;
    }

    private boolean wantedTree(Request.LoadPointTree request) {
        return request.equals(wantedTree)
                && selectedPointField()
                        .map(IndexField::name)
                        .filter(request.field()::equals)
                        .isPresent();
    }

    /**
     * Shows the children of a cell, or the points of a leaf, if its tree is still shown. A leaf that
     * is selected shows its points, and the focus moves to them.
     */
    public void pointCellLoaded(Request.LoadPointCell request, GetPointCellResult result) {
        pending.remove(request);
        cellOf(request).ifPresent(node -> {
            node.loaded(result);
            if (node.points != null
                    && Objects.requireNonNull(pointTree)
                            .selectedNode()
                            .filter(node::equals)
                            .isPresent()) {
                pointTree.showLeaf(node, nextList++);
                focus = TermsColumn.POSTINGS;
            }
        });
    }

    /** Shows why a cell could not be fetched, if its tree is still shown. */
    public void pointCellFailed(Request.LoadPointCell request, Message error) {
        pending.remove(request);
        cellOf(request).ifPresent(node -> {
            node.loading = false;
            node.error = error;
        });
    }

    private Optional<PointTree.Node> cellOf(Request.LoadPointCell request) {
        if (pointTree == null || pointTree.serial != request.serial()) {
            return Optional.empty();
        }
        return pointTree.find(request.segment(), request.path());
    }

    /**
     * Shows the HNSW graphs of a vector field, if they are still the ones wanted.
     *
     * @return whether they are; then also the node of the document asked for, if one was
     */
    public Optional<Optional<Request>> knnGraphLoaded(Request.LoadKnnGraph request, GetKnnGraphResult result) {
        pending.remove(request);
        if (!wantedGraph(request)) {
            return Optional.empty();
        }
        knnTree = new KnnGraphTree(request.serial(), request.field(), result);
        return Optional.of(docNodeRequest());
    }

    /**
     * Shows why the graphs of a vector field could not be fetched, if they are still the ones
     * wanted; returns whether they are.
     */
    public boolean knnGraphFailed(Request.LoadKnnGraph request, Message error) {
        pending.remove(request);
        if (!wantedGraph(request)) {
            return false;
        }
        knnTree = new KnnGraphTree(request.serial(), request.field(), error);
        wantedDocNode = null;
        return true;
    }

    /**
     * Whether what is past the fields column waits for the selected row's point tree or HNSW graphs,
     * which are being fetched: a frontend holds the input for it until they are in.
     */
    public boolean awaitingTree() {
        if (focus == TermsColumn.FIELDS) {
            return false;
        }
        if (selectedVectorField().isPresent()) {
            return knnTree == null && wantedGraph != null && pending.contains(wantedGraph);
        }
        if (selectedPointField().isPresent()) {
            return pointTree == null && wantedTree != null && pending.contains(wantedTree);
        }
        return false;
    }

    private boolean wantedGraph(Request.LoadKnnGraph request) {
        return request.equals(wantedGraph)
                && selectedVectorField()
                        .map(IndexField::name)
                        .filter(request.field()::equals)
                        .isPresent();
    }

    /** The node of the document asked for, once the graphs it is in are shown. */
    private Optional<Request> docNodeRequest() {
        if (wantedDocNode == null || knnTree == null || knnTree.graph == null) {
            return Optional.empty();
        }
        int docId = wantedDocNode;
        wantedDocNode = null;
        wantedNode = Request.LoadKnnNode.ofDoc(knnTree.field, knnTree.serial, docId);
        return send(wantedNode);
    }

    /** Shows a page of a level's nodes, if its graphs are still shown. */
    public void knnNodesLoaded(Request.LoadKnnNodes request, GetKnnGraphNodesResult result) {
        pending.remove(request);
        levelOf(request)
                .filter(level -> level.nodes.size() == request.offset())
                .ifPresent(level -> level.loaded(result));
    }

    /** Shows why a page of a level's nodes could not be fetched, if its graphs are still shown. */
    public void knnNodesFailed(Request.LoadKnnNodes request, Message error) {
        pending.remove(request);
        levelOf(request).ifPresent(level -> {
            level.loading = false;
            level.error = error;
        });
    }

    private Optional<KnnGraphTree.Level> levelOf(Request.LoadKnnNodes request) {
        if (knnTree == null || knnTree.serial != request.serial()) {
            return Optional.empty();
        }
        return knnTree.level(request.segment(), request.level());
    }

    /**
     * Shows a node's neighbours, if it is the node asked for last: on the walk shown, or as the start
     * of a new one. The focus moves to them.
     */
    public void knnNodeLoaded(Request.LoadKnnNode request, GetKnnGraphNodeResult result) {
        pending.remove(request);
        if (!wantedNode(request)) {
            return;
        }
        if (!request.walk()) {
            Objects.requireNonNull(knnTree).path.clear();
        }
        Objects.requireNonNull(knnTree).path.add(new KnnGraphTree.Shown(result, nextList++));
        knnTree.nodeError = null;
        focus = TermsColumn.POSTINGS;
    }

    /** Shows why a node could not be fetched, if it is the node asked for last. */
    public void knnNodeFailed(Request.LoadKnnNode request, Message error) {
        pending.remove(request);
        if (wantedNode(request)) {
            Objects.requireNonNull(knnTree).nodeError = error;
        }
    }

    private boolean wantedNode(Request.LoadKnnNode request) {
        return request.equals(wantedNode) && knnTree != null && knnTree.serial == request.serial();
    }

    /** Whether the selected vector field's graphs are in and could be read. */
    public boolean graphShown() {
        return knnTree != null && knnTree.graph != null;
    }

    /**
     * Opens the selected row of the graphs: expands or collapses a segment or level, fetching a
     * level's first page, fetches the next page on the row after a level's nodes, and shows the
     * neighbours of a node.
     */
    public Optional<Request> openGraphRow() {
        Optional<KnnGraphTree.Item> selected = Objects.requireNonNull(knnTree).selectedItem();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        return switch (selected.get()) {
            case KnnGraphTree.Item.SegmentItem item -> {
                if (item.segment().info.shape().isEmpty()) {
                    note = Messages.of("client-terms-no-graph");
                } else {
                    item.segment().expanded = !item.segment().expanded;
                }
                yield Optional.empty();
            }
            case KnnGraphTree.Item.EntryItem item ->
                openNode(item.segment().info.segment(), item.node());
            case KnnGraphTree.Item.LevelItem item -> {
                KnnGraphTree.Level level = item.level();
                if (level.fetched()) {
                    level.expanded = !level.expanded;
                    yield Optional.empty();
                }
                yield nodesPage(level);
            }
            case KnnGraphTree.Item.NodeItem item -> openNode(item.level().segment, item.node());
            case KnnGraphTree.Item.MoreItem item -> nodesPage(item.level());
        };
    }

    /** The next page of a level's nodes, unless one is under way. */
    private Optional<Request> nodesPage(KnnGraphTree.Level level) {
        if (level.loading) {
            return Optional.empty();
        }
        level.loading = true;
        level.error = null;
        return send(new Request.LoadKnnNodes(
                Objects.requireNonNull(knnTree).field,
                knnTree.serial,
                level.segment,
                level.number,
                level.nodes.size()));
    }

    /** The neighbours of {@code node} of {@code segment}, as the start of a walk. */
    private Optional<Request> openNode(int segment, KnnGraphNode node) {
        wantedNode = Request.LoadKnnNode.ofOrd(
                Objects.requireNonNull(knnTree).field, knnTree.serial, segment, node.ord(), false);
        return send(wantedNode);
    }

    /** Walks on to the selected neighbour. */
    public Optional<Request> walkOn() {
        Optional<KnnGraphTree.Shown> shown = Objects.requireNonNull(knnTree).shown();
        if (shown.isEmpty()) {
            return Optional.empty();
        }
        return shown.get().selectedNeighbour().flatMap(neighbour -> {
            wantedNode = Request.LoadKnnNode.ofOrd(
                    Objects.requireNonNull(knnTree).field,
                    knnTree.serial,
                    shown.get().node.segment(),
                    neighbour.node().ord(),
                    true);
            return send(wantedNode);
        });
    }

    /** Back to the node the walk came from. */
    public void walkBack() {
        if (Objects.requireNonNull(knnTree).path.size() > 1) {
            knnTree.path.removeLast();
            // A node still on its way would land on the wrong step.
            wantedNode = null;
        } else {
            note = Messages.of("client-terms-walk-start");
        }
    }

    /** The node whose document the focus points at: the selected neighbour, or the selected entry or node. */
    public Optional<KnnGraphNode> graphNode() {
        if (knnTree == null) {
            return Optional.empty();
        }
        Optional<KnnGraphNode> node = Optional.empty();
        if (focus == TermsColumn.POSTINGS) {
            node = Objects.requireNonNull(knnTree)
                    .shown()
                    .flatMap(KnnGraphTree.Shown::selectedNeighbour)
                    .map(neighbour -> neighbour.node());
        } else if (focus == TermsColumn.TERMS) {
            node = Objects.requireNonNull(knnTree).selectedItem().flatMap(item -> switch (item) {
                case KnnGraphTree.Item.EntryItem entry -> Optional.of(entry.node());
                case KnnGraphTree.Item.NodeItem nodeItem -> Optional.of(nodeItem.node());
                default -> Optional.empty();
            });
        }
        return node;
    }

    /**
     * Opens the selected cell: expands or collapses it, or shows the points of a leaf; fetches what
     * that needs first.
     */
    public Optional<Request> openCell() {
        Optional<PointTree.Node> selected = Objects.requireNonNull(pointTree).selectedNode();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        PointTree.Node node = selected.get();
        if (node.points != null) {
            pointTree.showLeaf(node, nextList++);
            focus = TermsColumn.POSTINGS;
            return Optional.empty();
        }
        if (node.children != null) {
            node.expanded = !node.expanded;
            return Optional.empty();
        }
        if (node.loading) {
            return Optional.empty();
        }
        node.loading = true;
        return send(new Request.LoadPointCell(pointTree.field, pointTree.serial, node.segment, node.path));
    }

    /**
     * Moves to the previous ({@code forward} false) or next posting of the selected term; fetches the
     * next page first if the next posting is not in yet, and moves once it is.
     */
    public Optional<Request> step(boolean forward) {
        if (postings == null) {
            return Optional.empty();
        }
        if (!forward) {
            if (postings.selected > 0) {
                postings.selected--;
            }
            return Optional.empty();
        }
        if (postings.selected + 1 < postings.postings.size()) {
            postings.selected++;
            return nextRequest();
        }
        if (postings.error != null || postings.nextDoc == null) {
            return Optional.empty();
        }
        postings.stepPending = true;
        return send(new Request.LoadPostings(postings.field, postings.term, postings.nextDoc, true, postings.filter));
    }

    /**
     * Shows the HNSW graphs of {@code field} with the neighbours of document {@code docId}'s node
     * (ADR 0085), as the documents screen asks for. Nothing changes if the screen has no such row.
     *
     * @return whether it has; then what to fetch
     */
    public Optional<Optional<Request>> showNode(String field, int docId) {
        int row = row(TermsRowKind.GRAPH, field);
        if (row < 0) {
            return Optional.empty();
        }
        fieldRow = row;
        note = null;
        focus = TermsColumn.POSTINGS;
        wantedDocNode = docId;
        if (knnTree != null && knnTree.field.equals(field)) {
            return Optional.of(docNodeRequest());
        }
        return Optional.of(nextRequest());
    }

    /**
     * Shows {@code field}'s row of {@code kind}, as another screen asks for (ADR 0052): its BKD tree or
     * HNSW graphs, or its terms, with a term from there on with the focus on the term's postings, and
     * otherwise with the focus on them. Nothing changes if the screen has no such row.
     *
     * @return whether it has; then what to fetch
     */
    public Optional<Optional<Request>> show(String field, TermsRowKind kind, @Nullable BytesValue term) {
        int row = row(kind, field);
        if (row < 0) {
            return Optional.empty();
        }
        fieldRow = row;
        note = null;
        if (kind != TermsRowKind.TERMS || term == null) {
            focus = TermsColumn.TERMS;
            return Optional.of(nextRequest());
        }
        focus = TermsColumn.POSTINGS;
        wantedFirst = new Request.LoadTerms(field, term, false);
        handedOver = wantedFirst;
        return Optional.of(send(wantedFirst));
    }

    /** The row of {@code field}'s {@code kind}; -1 if there is none. */
    private int row(TermsRowKind kind, String field) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).kind() == kind && fields.get(i).field().name().equals(field)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * What a jump leaves the screen at, for {@link #restore} to show again (ADR 0053): the field, the
     * focus, and the terms, postings and tree it had loaded. They are the model's own objects, so
     * moves made in them afterwards, such as a document's {@code ]}, still show.
     */
    public static final class Mark {
        private final int fieldRow;
        private final TermsColumn focus;
        private final @Nullable TermList terms;
        private final @Nullable PostingList postings;
        private final @Nullable PointTree pointTree;
        private final @Nullable KnnGraphTree knnTree;
        private final Request.@Nullable LoadTerms wantedFirst;
        private final Request.@Nullable LoadPointTree wantedTree;
        private final Request.@Nullable LoadKnnGraph wantedGraph;

        private Mark(TermsModel of) {
            this.fieldRow = of.fieldRow;
            this.focus = of.focus;
            this.terms = of.terms;
            this.postings = of.postings;
            this.pointTree = of.pointTree;
            this.knnTree = of.knnTree;
            this.wantedFirst = of.wantedFirst;
            this.wantedTree = of.wantedTree;
            this.wantedGraph = of.wantedGraph;
        }
    }

    /** Where the screen is, for {@link #restore} to come back to (ADR 0053). */
    public Mark mark() {
        return new Mark(this);
    }

    /**
     * Shows the screen as {@code mark} left it (ADR 0053). It sends nothing: what is still missing,
     * such as a page that was loading when the screen was left, comes from {@link #initialRequest}.
     */
    public void restore(Mark mark) {
        fieldRow = mark.fieldRow;
        focus = mark.focus;
        terms = mark.terms;
        postings = mark.postings;
        pointTree = mark.pointTree;
        knnTree = mark.knnTree;
        wantedFirst = mark.wantedFirst;
        handedOver = null;
        wantedTree = mark.wantedTree;
        wantedGraph = mark.wantedGraph;
        wantedNode = null;
        wantedDocNode = null;
        note = null;
    }

    /** Whether the selected field's terms can be sought. */
    public boolean canSeek() {
        return selectedField().isPresent();
    }

    /**
     * Shows the selected field's terms from {@code text} on, or from the first one if it is empty,
     * as its seek prompt changes.
     */
    public Optional<Request> seek(String text) {
        Optional<IndexField> field = selectedField();
        if (field.isEmpty()) {
            return Optional.empty();
        }
        BytesValue from = text.isEmpty() ? null : new BytesValue(text, false);
        wantedFirst = new Request.LoadTerms(field.get().name(), from, false);
        handedOver = null;
        note = null;
        return send(wantedFirst);
    }

    /** The selected posting, as the documents screen shows it. */
    public Optional<TermHit> hit() {
        return postings == null ? Optional.empty() : postings.hit();
    }

    /** Whether a step waits for the next page of postings. */
    public boolean stepping() {
        return postings != null && postings.stepPending;
    }

    /**
     * The term to search for (ADR 0052): the postings' on the postings column, otherwise the selected
     * one.
     */
    public Optional<TermsSearch> searchedTerm() {
        if (focus == TermsColumn.POSTINGS && postings != null) {
            return Optional.of(new TermsSearch(postings.field, postings.term));
        }
        if (terms == null
                || selectedField()
                        .filter(field -> field.name().equals(Objects.requireNonNull(terms).field))
                        .isEmpty()) {
            return Optional.empty();
        }
        TermList list = Objects.requireNonNull(terms);
        return list.selectedTerm().map(term -> new TermsSearch(list.field, term));
    }

    /**
     * Selects row {@code row} of {@code column}, or the nearest there is: a field's row; a term, a
     * tree's row or a graph's row; a posting, a leaf's point or a neighbour, as the selected row
     * shows. Then what that needs.
     */
    public Optional<Request> selectRow(TermsColumn column, int row) {
        int size = rows(column);
        if (size == 0) {
            return Optional.empty();
        }
        int clamped = Math.clamp(row, 0, size - 1);
        return switch (column) {
            case FIELDS -> selectField(clamped);
            case TERMS -> {
                if (showsGraph()) {
                    selectGraphRow(clamped);
                    yield Optional.empty();
                }
                if (showsPoints()) {
                    selectCell(clamped);
                    yield Optional.empty();
                }
                yield selectTerm(clamped);
            }
            case POSTINGS -> {
                if (showsGraph()) {
                    selectNeighbour(clamped);
                    yield Optional.empty();
                }
                if (showsPoints()) {
                    selectPoint(clamped);
                    yield Optional.empty();
                }
                yield selectPosting(clamped);
            }
        };
    }

    /**
     * The frontend shows the rows of {@code column} up to row {@code row}, or the nearest there is
     * (ADR 0153): the window of its list is around that row until the selection moves, and the next
     * page of terms or postings comes once the last one fetched is shown. The selection stays.
     */
    public Optional<Request> scroll(TermsColumn column, int row) {
        int size = rows(column);
        if (size == 0 || column == TermsColumn.FIELDS) {
            return Optional.empty();
        }
        int shown = Math.clamp(row, 0, size - 1);
        if (column == TermsColumn.TERMS) {
            if (showsGraph()) {
                KnnGraphTree tree = Objects.requireNonNull(knnTree);
                tree.anchor.scrolled(tree.serial(), tree.selected, shown);
                return Optional.empty();
            }
            if (showsPoints()) {
                PointTree tree = Objects.requireNonNull(pointTree);
                tree.anchor.scrolled(tree.serial(), tree.selected, shown);
                return Optional.empty();
            }
            TermList list = Objects.requireNonNull(terms);
            list.anchor.scrolled(list.list, list.selected, shown);
            if (list.error == null && shown + 1 >= list.entries.size() && list.next != null) {
                return send(new Request.LoadTerms(list.field, list.next, true));
            }
            return Optional.empty();
        }
        if (showsGraph()) {
            // A node's neighbours come whole.
            return Optional.empty();
        }
        if (showsPoints()) {
            PointTree tree = Objects.requireNonNull(pointTree);
            tree.pointAnchor.scrolled(tree.leafList, tree.pointSelected, shown);
            return Optional.empty();
        }
        PostingList list = Objects.requireNonNull(postings);
        list.anchor.scrolled(list.list, list.selected, shown);
        if (list.error == null && shown + 1 >= list.postings.size() && list.nextDoc != null) {
            return send(new Request.LoadPostings(list.field, list.term, list.nextDoc, true, list.filter));
        }
        return Optional.empty();
    }

    /** How many rows {@code column} has, as the selected row shows. */
    public int rows(TermsColumn column) {
        return switch (column) {
            case FIELDS -> fields.size();
            case TERMS -> {
                if (showsGraph()) {
                    yield knnTree == null ? 0 : knnTree.visible().size();
                }
                if (showsPoints()) {
                    yield pointTree == null ? 0 : pointTree.visible().size();
                }
                yield terms == null ? 0 : terms.entries.size();
            }
            case POSTINGS -> {
                if (showsGraph()) {
                    yield knnTree == null
                            ? 0
                            : knnTree.shown()
                                    .map(shown -> shown.neighbours().size())
                                    .orElse(0);
                }
                if (showsPoints()) {
                    List<?> points = pointTree == null || pointTree.leaf == null ? null : pointTree.leaf.points;
                    yield points == null ? 0 : points.size();
                }
                yield postings == null ? 0 : postings.postings.size();
            }
        };
    }

    /** Selects row {@code row} of the fields column; then what that row needs. */
    public Optional<Request> selectField(int row) {
        if (row == fieldRow || row < 0 || row >= fields.size()) {
            return Optional.empty();
        }
        fieldRow = row;
        return nextRequest();
    }

    /** Selects term {@code row} of the shown terms; then what that needs, such as its postings. */
    public Optional<Request> selectTerm(int row) {
        if (terms == null) {
            return Optional.empty();
        }
        terms.selected = row;
        return nextRequest();
    }

    /** Selects posting {@code row} of the shown postings; then what that needs, such as the next page. */
    public Optional<Request> selectPosting(int row) {
        if (postings == null) {
            return Optional.empty();
        }
        postings.selected = row;
        return nextRequest();
    }

    /** Selects row {@code row} of the shown graphs. */
    public void selectGraphRow(int row) {
        if (knnTree != null) {
            knnTree.selected = row;
        }
    }

    /** Selects neighbour {@code row} of the node shown. */
    public void selectNeighbour(int row) {
        if (knnTree != null) {
            knnTree.shown().ifPresent(shown -> shown.selected = row);
        }
    }

    /** Selects row {@code row} of the shown tree's cells. */
    public void selectCell(int row) {
        if (pointTree != null) {
            pointTree.selected = row;
        }
    }

    /** Selects point {@code row} of the shown leaf. */
    public void selectPoint(int row) {
        if (pointTree != null && pointTree.leaf != null) {
            pointTree.pointSelected = row;
        }
    }
}
