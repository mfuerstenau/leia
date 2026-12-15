package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * The model of the overview (ADR 0019, ADR 0113, ADR 0136): the statistics of the open index, its
 * fields in a sort with one selected, and what was found out about them since. A field's terms are
 * counted, and its top terms found, by a term scan; the scans run one at a time in the backend, the
 * others wait in a queue. The stored fields are scanned for all fields at once. A frontend sends its
 * {@link Request}s, polls the jobs, draws the state and turns its input into the operations here.
 *
 * <p>The scans' ids come from the frontend, so that they stay unique across the models of one
 * session: a reply of a scan that was started before a reopen is dropped.
 *
 * <p>Not thread-safe: a frontend keeps it on its UI thread.
 */
public final class OverviewModel {

    /** How many top terms a scan asks for at first, as in Luke. */
    public static final int DEFAULT_TOP_TERMS = 50;

    /** The numbers of top terms that {@link #stepTopN} steps through; the backend allows up to 1000. */
    private static final int[] TOP_TERMS_STEPS = {10, 20, 50, 100, 200, 500, 1000};

    /** What the frontend has to do for the overview. */
    public sealed interface Request {

        /**
         * Start term scan {@code id} of {@code field} for its top {@code topN} terms, and report back
         * with {@link #scanStarted}, then {@link #scanProgress} or {@link #scanFailed}.
         */
        record StartScan(long id, String field, int topN) implements Request {}

        /**
         * Start the scan {@code id} of the stored fields, and report back with {@link
         * #storedFieldsStarted}, then {@link #storedFieldsProgress} or {@link #storedFieldsFailed}.
         */
        record StartStoredFields(long id) implements Request {}

        /** Cancel this job of a scan; nothing is reported back. */
        record Cancel(long jobId) implements Request {}
    }

    /**
     * The sort after {@code sort}, as the TUI's {@code s} cycles them: the four of its columns; a sort
     * by another column, which the GUI's titles ask for (ADR 0169), starts the cycle again.
     */
    public static OverviewSort nextSort(OverviewSort sort) {
        return switch (sort) {
            case NUMBER -> OverviewSort.NAME;
            case NAME -> OverviewSort.TERMS;
            case TERMS -> OverviewSort.STORED;
            case STORED, POSTINGS, DOC_VALUES, POINTS_VECTOR -> OverviewSort.NUMBER;
        };
    }

    /** What a field's postings hold, from none to offsets; custom frequencies are frequencies. */
    private static int postingsRank(IndexField field) {
        return switch (field.indexOptions()) {
            case NONE -> 0;
            case DOCS -> 1;
            case DOCS_AND_FREQS -> 2;
            case DOCS_AND_CUSTOM_FREQS -> 3;
            case DOCS_AND_FREQS_AND_POSITIONS -> 4;
            case DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS -> 5;
        };
    }

    /** The direction {@code sort} starts in: the largest counts first, everything else ascending. */
    public static boolean startsDescending(OverviewSort sort) {
        return sort == OverviewSort.TERMS || sort == OverviewSort.STORED;
    }

    /** A scan that runs in the backend; {@code jobId} is null until the backend has started it. */
    private record Running(
            long id, String field, int topN, @Nullable Long jobId) {}

    /** The scan of the stored fields; {@code jobId} is null until the backend has started it. */
    private record RunningStoredFields(long id, @Nullable Long jobId) {}

    private final GetIndexStatsResult stats;

    /** The index directories that were found below the opened path but left out (ADR 0021). */
    private final List<SkippedIndex> skipped;

    private final LongSupplier ids;
    private int topN;
    private OverviewSort sort = OverviewSort.NUMBER;
    private boolean descending;

    /** The fields in table order, as indexes into {@code stats.fields()}. */
    private List<Integer> order = List.of();

    /** The selected row of the table; -1 without fields. */
    private int selectedRow;

    /** Term scans by field name; a field that was never scanned has none. */
    private final Map<String, FieldScan> scans = new HashMap<>();

    private @Nullable Running scan;

    /** Fields whose scan waits for the running one. */
    private final ArrayDeque<String> queue = new ArrayDeque<>();

    private @Nullable StoredFieldsState storedFields;
    private @Nullable RunningStoredFields storedFieldsScan;

    /** The stored fields by name, once their scan is done. */
    private Map<String, StoredField> stored = Map.of();

    /** How often the state changed, for a frontend that formats it ahead. */
    private long changes;

    /** The id of the last check of the schema across segments (ADR 0160); 0 before the first. */
    private long schemaCheck;

    /** The findings of that check, once it answered. */
    private SchemaText.@Nullable Words schema;

    /** Why that check failed. */
    private @Nullable Message schemaError;

    /**
     * The overview of an index with these statistics, and the index directories that were found below
     * it but left out, showing the top {@code topN} terms; its scans' ids come from {@code ids}.
     */
    public OverviewModel(GetIndexStatsResult stats, List<SkippedIndex> skipped, int topN, LongSupplier ids) {
        this.stats = stats;
        this.skipped = List.copyOf(skipped);
        this.topN = topN;
        this.ids = ids;
        this.selectedRow = stats.fields().isEmpty() ? -1 : 0;
        reorder();
    }

    /**
     * The overview of the reopened index (ADR 0019): sorted as before, with the same field selected
     * if it is still there. The scans are not kept; their counts are stale. The skipped index
     * directories stay, as a reopen doesn't look for indexes again.
     */
    public OverviewModel reopened(GetIndexStatsResult stats) {
        Optional<String> selected = selectedField().map(IndexField::name);
        OverviewModel reopened = new OverviewModel(stats, skipped, topN, ids);
        reopened.sort = sort;
        reopened.descending = descending;
        reopened.reorder();
        // A field that is gone leaves the selection on the first row.
        reopened.selectRow(0);
        List<IndexField> fields = stats.fields();
        selected.ifPresent(name -> IntStream.range(0, reopened.order.size())
                .filter(i -> fields.get(reopened.order.get(i)).name().equals(name))
                .findFirst()
                .ifPresent(reopened::selectRow));
        return reopened;
    }

    /**
     * Checks the schema across the segments again (ADR 0160): forgets the last check's outcome, and
     * returns the id that the reply comes back with, so that a reply of an earlier check is dropped.
     */
    public long requestSchema() {
        schemaCheck = ids.getAsLong();
        schema = null;
        schemaError = null;
        changes++;
        return schemaCheck;
    }

    /** Check {@code id} answered {@code result}; dropped unless it is the last check. */
    public void schemaChecked(long id, GetSchemaDifferencesResult result) {
        if (id == schemaCheck) {
            schema = SchemaText.of(result, stats.path());
            schemaError = null;
            changes++;
        }
    }

    /** Check {@code id} failed; dropped unless it is the last check. */
    public void schemaFailed(long id, Message error) {
        if (id == schemaCheck) {
            schema = null;
            schemaError = error;
            changes++;
        }
    }

    /** The findings of the last check of the schema, once it answered. */
    public SchemaText.@Nullable Words schema() {
        return schema;
    }

    /** Why the last check of the schema failed. */
    public @Nullable Message schemaError() {
        return schemaError;
    }

    public GetIndexStatsResult stats() {
        return stats;
    }

    public List<SkippedIndex> skipped() {
        return skipped;
    }

    /** The fields of the index, by field number. */
    public List<IndexField> fields() {
        return stats.fields();
    }

    /** How often the state changed: a frontend that formats it ahead formats it again when this does. */
    public long changes() {
        return changes;
    }

    /** How many top terms are shown, and scanned for. */
    public int topN() {
        return topN;
    }

    /**
     * Shows more or fewer top terms, the next step up or down; returns how many. A scan for fewer can
     * be repeated, a scan for more is cut short.
     */
    public int stepTopN(boolean up) {
        topN = stepTopTerms(topN, up);
        changes++;
        return topN;
    }

    /**
     * Shows {@code topN} top terms, and scans for as many from now on; a frontend checks that it is
     * from 1 to the server's largest.
     */
    public void setTopN(int topN) {
        this.topN = topN;
        changes++;
    }

    /** The next number of top terms up or down from {@code topN}, or {@code topN} at either end. */
    public static int stepTopTerms(int topN, boolean up) {
        if (up) {
            for (int step : TOP_TERMS_STEPS) {
                if (step > topN) {
                    return step;
                }
            }
        } else {
            for (int i = TOP_TERMS_STEPS.length - 1; i >= 0; i--) {
                if (TOP_TERMS_STEPS[i] < topN) {
                    return TOP_TERMS_STEPS[i];
                }
            }
        }
        return topN;
    }

    public OverviewSort sort() {
        return sort;
    }

    public boolean descending() {
        return descending;
    }

    /**
     * Sorts by {@code sort}, the other way if {@code descending}, or in the direction it starts in if
     * that is null.
     */
    public void sort(OverviewSort sort, @Nullable Boolean descending) {
        this.sort = sort;
        this.descending = descending != null ? descending : startsDescending(sort);
        reorder();
    }

    /** The fields in table order, as indexes into {@link #fields}. */
    public List<Integer> order() {
        return order;
    }

    /** The selected row of the table; -1 without fields. */
    public int selectedRow() {
        return selectedRow;
    }

    /** Selects a row of the table, or the nearest there is. */
    public void selectRow(int row) {
        selectedRow = order.isEmpty() ? -1 : Math.clamp(row, 0, order.size() - 1);
        changes++;
    }

    /** The field under the selection. */
    public Optional<IndexField> selectedField() {
        return selectedRow < 0 ? Optional.empty() : Optional.of(stats.fields().get(order.get(selectedRow)));
    }

    /** The scan of the selected field, once it is done. */
    private Optional<FieldScan.Done> selectedDone() {
        return selectedField()
                .map(field -> scans.get(field.name()))
                .filter(FieldScan.Done.class::isInstance)
                .map(FieldScan.Done.class::cast);
    }

    /** The top terms of the selected field that are shown: at most {@link #topN}; none before its scan. */
    public int topTermRows() {
        return selectedDone()
                .map(done -> Math.min(done.terms().topTerms().size(), topN))
                .orElse(0);
    }

    /** Selects a top term of the selected field, or the nearest there is. */
    public void selectTopTerm(int row) {
        Optional<IndexField> field = selectedField();
        Optional<FieldScan.Done> done = selectedDone();
        int rows = topTermRows();
        if (field.isPresent() && done.isPresent() && rows > 0) {
            scans.put(
                    field.get().name(),
                    new FieldScan.Done(done.get().terms(), done.get().topN(), Math.clamp(row, 0, rows - 1)));
            changes++;
        }
    }

    /** The selected top term of the selected field, once its scan is done. */
    public Optional<FieldTerm> selectedTopTerm() {
        Optional<FieldScan.Done> done = selectedDone();
        int rows = topTermRows();
        if (done.isEmpty() || rows == 0) {
            return Optional.empty();
        }
        TopTerm top = done.get().terms().topTerms().get(Math.min(done.get().selected(), rows - 1));
        return Optional.of(
                new FieldTerm(selectedField().orElseThrow().name(), new BytesValue(top.term(), top.binary())));
    }

    /** The field named {@code name}. */
    public Optional<IndexField> field(String name) {
        return stats.fields().stream()
                .filter(field -> field.name().equals(name))
                .findFirst();
    }

    /** The term scan of {@code field}, if one was asked for. */
    public Optional<FieldScan> scan(String field) {
        return Optional.ofNullable(scans.get(field));
    }

    /** The unique term count of a scanned field. */
    public OptionalLong termCount(IndexField field) {
        return scans.get(field.name()) instanceof FieldScan.Done done
                ? OptionalLong.of(done.terms().uniqueTerms())
                : OptionalLong.empty();
    }

    /** The number of terms of all fields, once every field with postings has been scanned; null before. */
    public @Nullable Long totalTerms() {
        List<IndexField> indexed =
                stats.fields().stream().filter(IndexFormat::hasPostings).toList();
        if (indexed.isEmpty()) {
            return null;
        }
        long total = 0;
        for (IndexField field : indexed) {
            OptionalLong count = termCount(field);
            if (count.isEmpty()) {
                return null;
            }
            total += count.getAsLong();
        }
        return total;
    }

    /**
     * Whether {@code field} can be scanned: it has postings, and no scan, a failed one, or one for
     * fewer than the top N terms.
     */
    public boolean needsScan(IndexField field) {
        if (!IndexFormat.hasPostings(field)) {
            return false;
        }
        return switch (scans.get(field.name())) {
            case null -> true;
            case FieldScan.Failed _ -> true;
            case FieldScan.Done done -> !FieldScan.hasTopTerms(done.terms(), done.topN(), topN);
            case FieldScan.Queued _, FieldScan.Running _ -> false;
        };
    }

    /** The fields that {@linkplain #needsScan need a scan}, in field order. */
    public List<String> fieldsToScan() {
        return stats.fields().stream()
                .filter(this::needsScan)
                .map(IndexField::name)
                .toList();
    }

    /**
     * Queues the scans of {@code fields} that {@linkplain #needsScan need one}, each once, and returns
     * the scan to start if none runs. A name the index has no field of is left out.
     */
    public Optional<Request> requestScans(List<String> fields) {
        for (String field : fields) {
            Optional<IndexField> found = field(field);
            if (found.isPresent() && needsScan(found.get())) {
                setScan(field, new FieldScan.Queued());
                queue.addLast(field);
            }
        }
        return scan != null ? Optional.empty() : startNextScan();
    }

    private Optional<Request> startNextScan() {
        String field = queue.pollFirst();
        if (field == null) {
            return Optional.empty();
        }
        setScan(field, new FieldScan.Running(0));
        Running next = new Running(ids.getAsLong(), field, topN, null);
        scan = next;
        return Optional.of(new Request.StartScan(next.id(), field, next.topN()));
    }

    /** Whether a term scan runs. */
    public boolean scanning() {
        return scan != null;
    }

    /** Whether a scan runs, of terms or of the stored fields. */
    public boolean busy() {
        return scan != null || storedFieldsScan != null;
    }

    /** The term scan to poll, once the backend has started it: its id and job id. */
    public Optional<long[]> scanJob() {
        return scan != null && scan.jobId() != null
                ? Optional.of(new long[] {scan.id(), scan.jobId()})
                : Optional.empty();
    }

    /**
     * The job of term scan {@code scanId} has started. If that scan was cancelled meanwhile, returns
     * the request that cancels the job.
     */
    public Optional<Request> scanStarted(long scanId, long jobId) {
        Running running = scan;
        if (running == null || running.id() != scanId) {
            return Optional.of(new Request.Cancel(jobId));
        }
        scan = new Running(running.id(), running.field(), running.topN(), jobId);
        return Optional.empty();
    }

    /** The progress of term scan {@code scanId}, or its outcome; returns the next scan to start, once it is done. */
    public Optional<Request> scanProgress(long scanId, GetFieldTermScanResult result) {
        Running running = scan;
        if (running == null || running.id() != scanId) {
            return Optional.empty();
        }
        Optional<FieldTerms> scanned = result.terms();
        if (scanned.isPresent()) {
            setScan(running.field(), new FieldScan.Done(scanned.get(), running.topN(), 0));
            scan = null;
            return startNextScan();
        }
        setScan(running.field(), new FieldScan.Running(result.termsScanned()));
        return Optional.empty();
    }

    /** Term scan {@code scanId} failed; returns the next scan to start. */
    public Optional<Request> scanFailed(long scanId, Message error) {
        Running running = scan;
        if (running == null || running.id() != scanId) {
            return Optional.empty();
        }
        setScan(running.field(), new FieldScan.Failed(error));
        scan = null;
        return startNextScan();
    }

    private void setScan(String field, @Nullable FieldScan state) {
        if (state != null) {
            scans.put(field, state);
        } else {
            scans.remove(field);
        }
        reorder();
    }

    /**
     * Stops the running term scan and forgets the queued ones, or, if none runs, stops the scan of the
     * stored fields. Returns the request that cancels the job, if it has started; one that starts
     * later is cancelled then.
     */
    public Optional<Request> cancel() {
        Running running = scan;
        if (running != null) {
            setScan(running.field(), null);
            for (String field : queue) {
                setScan(field, null);
            }
            queue.clear();
            scan = null;
            return Optional.ofNullable(running.jobId()).map(Request.Cancel::new);
        }
        RunningStoredFields storedScan = storedFieldsScan;
        if (storedScan != null) {
            storedFieldsScan = null;
            setStoredFields(null);
            return Optional.ofNullable(storedScan.jobId()).map(Request.Cancel::new);
        }
        return Optional.empty();
    }

    /** The scan of the stored fields, if one was started (ADR 0113); null before. */
    public @Nullable StoredFieldsState storedFields() {
        return storedFields;
    }

    /** A field's stored values, once the stored fields are scanned; null if it stores none or before. */
    public @Nullable StoredField stored(String field) {
        return stored.get(field);
    }

    /** The live documents with a stored value in {@code field}, once the stored fields are scanned. */
    public OptionalLong storedCount(IndexField field) {
        StoredField found = stored.get(field.name());
        return found == null ? OptionalLong.empty() : OptionalLong.of(found.liveDocs());
    }

    /** Whether the stored fields scan is done and found no stored value in {@code field}. */
    public boolean storesNothing(String field) {
        return storedFields instanceof StoredFieldsState.Done && !stored.containsKey(field);
    }

    /** Starts the scan of the stored fields, unless it runs (ADR 0113). */
    public Optional<Request> requestStoredFields() {
        if (storedFieldsScan != null) {
            return Optional.empty();
        }
        RunningStoredFields next = new RunningStoredFields(ids.getAsLong(), null);
        storedFieldsScan = next;
        setStoredFields(new StoredFieldsState.Running(0));
        return Optional.of(new Request.StartStoredFields(next.id()));
    }

    /** The scan of the stored fields to poll, once the backend has started it: its id and job id. */
    public Optional<long[]> storedFieldsJob() {
        return storedFieldsScan != null && storedFieldsScan.jobId() != null
                ? Optional.of(new long[] {storedFieldsScan.id(), storedFieldsScan.jobId()})
                : Optional.empty();
    }

    /**
     * The job of stored fields scan {@code scanId} has started. If that scan was cancelled meanwhile,
     * returns the request that cancels the job.
     */
    public Optional<Request> storedFieldsStarted(long scanId, long jobId) {
        if (storedFieldsScan == null || storedFieldsScan.id() != scanId) {
            return Optional.of(new Request.Cancel(jobId));
        }
        storedFieldsScan = new RunningStoredFields(scanId, jobId);
        return Optional.empty();
    }

    /** The progress of stored fields scan {@code scanId}, or its outcome; returns whether it is done now. */
    public boolean storedFieldsProgress(long scanId, GetStoredFieldsScanResult result) {
        if (storedFieldsScan == null || storedFieldsScan.id() != scanId) {
            return false;
        }
        Optional<StoredFields> fields = result.fields();
        if (fields.isPresent()) {
            storedFieldsScan = null;
            setStoredFields(new StoredFieldsState.Done(fields.get()));
            return true;
        }
        setStoredFields(new StoredFieldsState.Running(result.docsScanned()));
        return false;
    }

    /** Stored fields scan {@code scanId} failed; returns whether it was the running one. */
    public boolean storedFieldsFailed(long scanId, Message error) {
        if (storedFieldsScan == null || storedFieldsScan.id() != scanId) {
            return false;
        }
        storedFieldsScan = null;
        setStoredFields(new StoredFieldsState.Failed(error));
        return true;
    }

    /** The names of the stored fields, once their scan is done. */
    public List<String> storedFieldNames() {
        return List.copyOf(stored.keySet());
    }

    private void setStoredFields(@Nullable StoredFieldsState state) {
        storedFields = state;
        Map<String, StoredField> byName = new LinkedHashMap<>();
        if (state instanceof StoredFieldsState.Done done) {
            // A name the backend reports twice keeps its first count.
            done.fields().fields().forEach(field -> byName.putIfAbsent(field.name(), field));
        }
        stored = Collections.unmodifiableMap(byName);
        reorder();
    }

    /** Sorts the rows again; the selection stays on its field. */
    private void reorder() {
        Integer selected = selectedRow >= 0 && selectedRow < order.size() ? order.get(selectedRow) : null;
        List<IndexField> fields = stats.fields();
        Comparator<IndexField> byKey = switch (sort) {
            case NUMBER -> directed(Comparator.comparingInt(IndexField::number));
            case NAME -> directed(Comparator.comparing(IndexField::name));
            case TERMS -> countsLast(this::termCount);
            case STORED -> countsLast(this::storedCount);
            case POSTINGS -> directed(Comparator.comparingInt(OverviewModel::postingsRank));
            case DOC_VALUES -> directed(Comparator.comparing(IndexField::docValuesType));
            case POINTS_VECTOR ->
                directed(Comparator.comparingInt(IndexField::pointDimensionCount)
                        .thenComparingInt(IndexField::vectorDimension));
        };
        Comparator<IndexField> comparator = byKey.thenComparingInt(IndexField::number);
        order = IntStream.range(0, fields.size())
                .boxed()
                .sorted((a, b) -> comparator.compare(fields.get(a), fields.get(b)))
                .toList();
        if (selected != null) {
            selectedRow = order.indexOf(selected);
        }
        changes++;
    }

    private <T> Comparator<T> directed(Comparator<T> comparator) {
        return descending ? Collections.reverseOrder(comparator) : comparator;
    }

    /** By {@code count}, in the direction chosen, the fields without one last in either direction. */
    private Comparator<IndexField> countsLast(Function<IndexField, OptionalLong> count) {
        return (a, b) -> {
            OptionalLong countA = count.apply(a);
            OptionalLong countB = count.apply(b);
            if (countA.isPresent() && countB.isPresent()) {
                int ordering = Long.compare(countA.getAsLong(), countB.getAsLong());
                return descending ? -ordering : ordering;
            }
            return Boolean.compare(countA.isEmpty(), countB.isEmpty());
        };
    }
}
