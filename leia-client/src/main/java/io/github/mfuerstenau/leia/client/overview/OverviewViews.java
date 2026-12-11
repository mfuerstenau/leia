package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRow;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSchema;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewStoredFields;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopTerms;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The overview's view (ADR 0140): {@link #of} makes it from the model, as the overview's screen
 * session hands it out, and the rest reads it, for a frontend in Java that draws it.
 */
public final class OverviewViews {

    private OverviewViews() {}

    /** What {@code model} shows, as version {@code version} of session {@code session}'s view. */
    public static OverviewView of(OverviewModel model, long session, long version) {
        List<IndexField> fields = model.fields();
        List<OverviewRow> rows =
                model.order().stream().map(index -> row(model, index)).toList();
        int selected = model.selectedRow();
        Long total = model.totalTerms();
        return new OverviewView(
                session,
                version,
                model.stats(),
                model.skipped(),
                model.topN(),
                model.sort(),
                model.descending(),
                rows,
                selected < 0 ? OptionalInt.empty() : OptionalInt.of(selected),
                total == null ? OptionalLong.empty() : OptionalLong.of(total),
                selected < 0 ? Optional.empty() : topTerms(model, model.order().get(selected), fields),
                storedFields(model.storedFields()),
                model.scanning(),
                model.busy(),
                schema(model));
    }

    /** Where the schema differs across the segments, once checked (ADR 0160). */
    private static Optional<OverviewSchema> schema(OverviewModel model) {
        SchemaText.Words words = model.schema();
        Message error = model.schemaError();
        if (words != null) {
            return Optional.of(new OverviewSchema(words.count(), words.index(), Optional.empty()));
        }
        return error == null ? Optional.empty() : Optional.of(new OverviewSchema(0, List.of(), Optional.of(error)));
    }

    /**
     * The first view of the overview of an index with these statistics and skipped index directories,
     * showing {@code topN} top terms, as session {@code session} answers it before it has done anything.
     */
    public static OverviewView initial(long session, GetIndexStatsResult stats, List<SkippedIndex> skipped, int topN) {
        return of(new OverviewModel(stats, skipped, topN, () -> 0), session, 1);
    }

    private static OverviewRow row(OverviewModel model, int index) {
        IndexField field = model.fields().get(index);
        TermScanState state;
        OptionalLong termsScanned = OptionalLong.empty();
        OptionalLong uniqueTerms = OptionalLong.empty();
        Optional<Message> error = Optional.empty();
        switch (model.scan(field.name()).orElse(null)) {
            case null -> state = TermScanState.NOT_SCANNED;
            case FieldScan.Queued _ -> state = TermScanState.QUEUED;
            case FieldScan.Running running -> {
                state = TermScanState.RUNNING;
                termsScanned = OptionalLong.of(running.termsScanned());
            }
            case FieldScan.Done done -> {
                state = TermScanState.DONE;
                uniqueTerms = OptionalLong.of(done.terms().uniqueTerms());
            }
            case FieldScan.Failed failed -> {
                state = TermScanState.FAILED;
                error = Optional.of(failed.error());
            }
        }
        StoredField stored = model.stored(field.name());
        return new OverviewRow(
                index,
                state,
                termsScanned,
                uniqueTerms,
                error,
                model.needsScan(field),
                stored == null ? OptionalInt.empty() : OptionalInt.of(stored.liveDocs()),
                model.schema() == null ? List.of() : model.schema().field(field.name()));
    }

    /** The top terms of field {@code index}, at most the top N shown, once its scan is done. */
    private static Optional<OverviewTopTerms> topTerms(OverviewModel model, int index, List<IndexField> fields) {
        if (!(model.scan(fields.get(index).name()).orElse(null) instanceof FieldScan.Done done)) {
            return Optional.empty();
        }
        List<TopTerm> all = done.terms().topTerms();
        List<TopTerm> shown = List.copyOf(all.subList(0, Math.min(all.size(), model.topN())));
        int selected = shown.isEmpty() ? 0 : Math.min(done.selected(), shown.size() - 1);
        return Optional.of(new OverviewTopTerms(index, done.terms().uniqueTerms(), shown, selected));
    }

    private static Optional<OverviewStoredFields> storedFields(@Nullable StoredFieldsState state) {
        return Optional.ofNullable(
                switch (state) {
                    case null -> null;
                    case StoredFieldsState.Running running ->
                        new OverviewStoredFields(
                                StoredFieldsScanState.RUNNING,
                                OptionalLong.of(running.docsScanned()),
                                Optional.empty(),
                                Optional.empty());
                    case StoredFieldsState.Done done ->
                        new OverviewStoredFields(
                                StoredFieldsScanState.DONE,
                                OptionalLong.empty(),
                                Optional.of(done.fields()),
                                Optional.empty());
                    case StoredFieldsState.Failed failed ->
                        new OverviewStoredFields(
                                StoredFieldsScanState.FAILED,
                                OptionalLong.empty(),
                                Optional.empty(),
                                Optional.of(failed.error()));
                });
    }

    /** The field of a row of {@code view}. */
    public static IndexField field(OverviewView view, OverviewRow row) {
        return view.stats().fields().get(row.field());
    }

    /** The selected row of {@code view}. */
    public static Optional<OverviewRow> selectedRow(OverviewView view) {
        OptionalInt selected = view.selectedRow();
        return selected.isPresent() ? Optional.of(view.rows().get(selected.getAsInt())) : Optional.empty();
    }

    /** The field under the selection of {@code view}. */
    public static Optional<IndexField> selectedField(OverviewView view) {
        return selectedRow(view).map(row -> field(view, row));
    }

    /** The selected top term of the selected field, once its scan is done and found one. */
    public static Optional<FieldTerm> selectedTopTerm(OverviewView view) {
        return view.topTerms().filter(top -> !top.terms().isEmpty()).map(top -> {
            TopTerm term = top.terms().get(top.selected());
            return new FieldTerm(
                    view.stats().fields().get(top.field()).name(), new BytesValue(term.term(), term.binary()));
        });
    }

    /** The fields of {@code view} that need a scan, in field order. */
    public static List<String> fieldsToScan(OverviewView view) {
        return view.rows().stream()
                .filter(OverviewRow::needsScan)
                .mapToInt(OverviewRow::field)
                .sorted()
                .mapToObj(index -> view.stats().fields().get(index).name())
                .toList();
    }

    /** Whether the stored fields of {@code view} are scanned and none of them is {@code field}. */
    public static boolean storesNothing(OverviewView view, String field) {
        return view.storedFields()
                .flatMap(OverviewStoredFields::fields)
                .map(found -> found.fields().stream()
                        .noneMatch(stored -> stored.name().equals(field)))
                .orElse(false);
    }

    /** The names of the stored fields of {@code view}, once their scan is done; a name the backend reported twice once. */
    public static List<String> storedFieldNames(OverviewView view) {
        return view.storedFields()
                .flatMap(OverviewStoredFields::fields)
                .map(found -> found.fields().stream()
                        .map(StoredField::name)
                        .distinct()
                        .toList())
                .orElse(List.of());
    }

    /** The sort after {@code sort}, as the TUI's {@code s} cycles them. */
    public static OverviewSort nextSort(OverviewSort sort) {
        return OverviewModel.nextSort(sort);
    }

    /** The next top N up or down from {@code topN}, or {@code topN} at either end. */
    public static int stepTopN(int topN, boolean up) {
        return OverviewModel.stepTopTerms(topN, up);
    }

    /**
     * The filter of the documents with a stored value in {@code field} (ADR 0114), the deleted ones
     * too if {@code withDeleted}.
     */
    public static StartFilterParams storingFilter(String field, boolean withDeleted) {
        return new StartFilterParams(Optional.empty(), Optional.empty(), Optional.of(field), withDeleted);
    }
}
