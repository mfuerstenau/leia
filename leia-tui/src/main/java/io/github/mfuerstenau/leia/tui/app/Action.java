package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.runtimes.InstallJob;
import io.github.mfuerstenau.leia.client.runtimes.Mirror;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.StartAutoStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.convert.StartConvertParams;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.knn.StartKnnRecallParams;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the {@link Session} has to do after a key: {@link App} makes no calls itself. Each action
 * says how the outcome is reported back to the app.
 */
public sealed interface Action {

    /** Quit leia. */
    record Quit() implements Action {}

    /**
     * Open this index through this {@code Directory}, with or without a reader, and fetch its
     * statistics if it has a reader. The prompt shows "Opening…" until {@link App#opened}, {@link
     * App#openedWithoutReader} or {@link App#openFailed} reports the outcome.
     */
    record Open(String path, DirectoryImpl directory, OpenMode mode) implements Action {}

    /** Close the open index, and report back with {@link App#closed}. */
    record Close() implements Action {}

    /**
     * Reopen the open index if it changed, and report back with {@link App#reopened}, {@link
     * App#reopenUnchanged} or {@link App#reopenFailed} (ADR 0019).
     */
    record Reopen() implements Action {}

    /**
     * Fetch the view of the overview's screen session (ADR 0140), and report back with {@link
     * App#overviewFetched} or {@link App#overviewFetchFailed}.
     */
    record FetchOverview(long session) implements Action {}

    /**
     * Select this row of the overview's fields, and report back with {@link App#overviewAnswered} or
     * {@link App#overviewFailed}, as every operation of the overview's session does.
     */
    record SelectOverviewField(long session, int row) implements Action {}

    /** Select this row of the selected field's top terms. */
    record SelectOverviewTerm(long session, int row) implements Action {}

    /** Scan these fields, one at a time. */
    record ScanOverviewFields(long session, List<String> fields) implements Action {}

    /** Scan the stored fields (ADR 0113). */
    record ScanOverviewStoredFields(long session) implements Action {}

    /** Show, and scan for, this many top terms. */
    record SetOverviewTopN(long session, int topN) implements Action {}

    /** Sort the overview's fields by {@code sort}, the other way if {@code descending}, or in its own direction if null. */
    record SortOverview(
            long session, OverviewSort sort, @Nullable Boolean descending) implements Action {}

    /** Stop the overview's term scan that runs and forget the queued ones, or else the scan of the stored fields. */
    record CancelOverview(long session) implements Action {}

    /**
     * Fetch the commits of the index directory at this position, and report back with {@link
     * App#commitsLoaded} or {@link App#commitsFailed}.
     */
    record LoadCommits(int index) implements Action {}

    /**
     * Fetch a commit of the index directory at this position whole, by generation, and report back
     * with {@link App#commitLoaded} or {@link App#commitFailed}.
     */
    record LoadCommit(int index, long generation) implements Action {}

    /**
     * Fetch the view of the terms screen's session (ADR 0140), and report back with {@link
     * App#termsFetched} or {@link App#termsFetchFailed}.
     */
    record FetchTerms(long session) implements Action {}

    /**
     * Select this row of a column of the terms screen, and report back with {@link App#termsAnswered}
     * or {@link App#termsFailed}, as every operation of the terms screen's session does.
     */
    record SelectTermsRow(long session, TermsColumn column, int row) implements Action {}

    /** Move the terms screen's focus to this column. */
    record FocusTerms(long session, TermsColumn column) implements Action {}

    /** Open the selected row of the focused column, or move the focus right. */
    record OpenTermsRow(long session) implements Action {}

    /** Walk back on the graphs (ADR 0085). */
    record WalkBackTerms(long session) implements Action {}

    /** Show the selected field's terms from {@code text} on. */
    record SeekTerms(long session, String text) implements Action {}

    /** Read the postings through this filter, or none if null (ADR 0032), and show only those in it or all of them. */
    record FilterTerms(long session, @Nullable Long filter, boolean onlyFiltered) implements Action {}

    /** Show a field's row of {@code kind}, its terms from {@code term} on if there is one (ADR 0052). */
    record ShowTermsField(
            long session,
            String field,
            TermsRowKind kind,
            @Nullable BytesValue term) implements Action {}

    /** Show the graphs of {@code field} with the neighbours of document {@code docId}'s node (ADR 0085). */
    record ShowTermsNode(long session, String field, int docId) implements Action {}

    /** Step to the previous or next posting of the selected term. */
    record StepTermsPosting(long session, boolean forward) implements Action {}

    /** Keep where the terms screen is under {@code mark} (ADR 0053, ADR 0141). */
    record MarkTerms(long session, long mark) implements Action {}

    /** Show the terms screen as mark {@code mark} left it. */
    record RestoreTerms(long session, long mark) implements Action {}

    /**
     * Fetch the view of the documents screen's session (ADR 0140, ADR 0142), and report back with
     * {@link App#documentsFetched} or {@link App#documentsFetchFailed}.
     */
    record FetchDocuments(long session) implements Action {}

    /**
     * Show this document, and report back with {@link App#documentsAnswered} or {@link
     * App#documentsFailed}, as every operation of the documents screen's session does.
     */
    record ShowDocument(long session, int docId) implements Action {}

    /** Show the previous or next document, through the filter or within the pinned segment. */
    record StepDocument(long session, boolean forward) implements Action {}

    /** Show the first document of the previous or next segment (ADR 0051). */
    record StepDocumentsSegment(long session, boolean forward) implements Action {}

    /** Pin the document's segment, or unpin it. */
    record PinDocumentsSegment(long session, boolean pinned) implements Action {}

    /** Show the first document of a segment of the open reader, pinned, as the commits screen asks. */
    record ShowDocumentsSegment(long session, int index, String segment) implements Action {}

    /** Select this row of the documents screen. */
    record SelectDocumentsRow(long session, int row) implements Action {}

    /** Select the field that {@code text} finds. */
    record SeekDocumentsField(long session, String text) implements Action {}

    /** Sort the rows, hide the empty ones, and read the doc values' numbers as asked. */
    record ArrangeDocuments(
            long session, DocumentsSort sort, boolean descending, boolean hideEmpty, DocValuesNumber numbers)
            implements Action {}

    /** Fetch the selected field's term vector. */
    record OpenDocumentsRow(long session) implements Action {}

    /** Rebuild the selected field's indexed terms and points (ADR 0029). */
    record RebuildDocumentsField(long session) implements Action {}

    /** Stop the rebuild, or else the build of the filter. */
    record CancelDocuments(long session) implements Action {}

    /** Build a filter on {@code label} from {@code params}, which starts on {@code startDoc} (ADR 0031). */
    record FilterDocuments(long session, String label, StartFilterParams params, int startDoc) implements Action {}

    /** Forget the filter. */
    record ClearDocumentsFilter(long session) implements Action {}

    /** Show the document of a posting of the terms screen. */
    record ShowDocumentsHit(long session, TermsHit hit) implements Action {}

    /** Show a document that a point or vector of the terms screen points at. */
    record ShowDocumentsPoint(long session, String field, int docId) implements Action {}

    /** Show a hit of the search screen, finding the matches of {@code matches} in it (ADR 0043). */
    record ShowDocumentsSearchHit(
            long session, int docId, @Nullable DocumentsMatchQuery matches) implements Action {}

    /** Show a hit of the search screen with a stored value to view with its matches (ADR 0042). */
    record ViewDocumentsMatches(
            long session,
            int docId,
            @Nullable DocumentsMatchQuery matches,
            String field,
            int index,
            List<MatchSpan> spans,
            int matchCount)
            implements Action {}

    /** Keep where the documents screen is under {@code mark} (ADR 0053, ADR 0141). */
    record MarkDocuments(long session, long mark) implements Action {}

    /** Show the documents screen as mark {@code mark} left it. */
    record RestoreDocuments(long session, long mark) implements Action {}

    /**
     * Fetch a stored value whole for the viewer, and report back with {@link App#storedValueLoaded}
     * or {@link App#storedValueFailed}.
     */
    record LoadStoredValue(int docId, String field, int index) implements Action {}

    /** Put this text on the terminal's clipboard (OSC 52); nothing is reported back. */
    record Copy(String text) implements Action {}

    /**
     * Start the export of a document that leia-client runs (ADR 0030, ADR 0126), and hand the app
     * its job, and how it ended.
     */
    record StartDocumentExport(long exportId, DocumentExporter.Request request) implements Action {}

    /**
     * Start export {@code exportId} of the terms of a field (ADR 0022), and report back with {@link
     * App#exportStarted} or {@link App#exportFailed}.
     */
    record StartExportTerms(long exportId, StartExportTermsParams params) implements Action {}

    /** Cancel this export job. The app has forgotten the export already, so nothing is reported back. */
    record CancelExport(long jobId) implements Action {}

    /**
     * Ask for the runtimes that can write a copy of the open index, and the plan of {@code runtime}'s
     * if one is given (ADR 0134); report back with {@link App#convertPlanned} or {@link App#convertFailed}.
     */
    record PlanConvert(@Nullable String runtime) implements Action {}

    /** Start a copy of the open index, and report back with {@link App#convertStarted} or {@link App#convertFailed}. */
    record StartConvert(StartConvertParams params) implements Action {}

    /** Cancel the copy's job, which removes what it wrote; nothing is reported back. */
    record CancelConvert(long jobId) implements Action {}

    /**
     * Fetch what custom analyzers can be built from, and report back with {@link
     * App#componentsLoaded} or {@link App#componentsFailed}.
     */
    record LoadAnalysisComponents() implements Action {}

    /** Analyze a text, and report back with {@link App#analyzed} or {@link App#analyzeFailed}. */
    record Analyze(AnalyzeParams params) implements Action {}

    /**
     * Start a search for auto stop words, and report back with {@link App#autoStopWordsStarted} or
     * {@link App#autoStopWordsFailed}, under {@code id} (ADR 0039).
     */
    record StartAutoStopWords(long id, StartAutoStopWordsParams params) implements Action {}

    /** Cancel the job of a search for auto stop words; nothing is reported back. */
    record CancelAutoStopWords(long jobId) implements Action {}

    /**
     * Cancel the jobs in {@code cancel}, then start search {@code searchId}, and report back with
     * {@link App#searchStarted} or {@link App#searchFailed}.
     */
    record StartSearch(long searchId, StartSearchParams params, List<Long> cancel) implements Action {}

    /**
     * Cancel the jobs in {@code cancel}, then start explanation {@code explainId}, and report back
     * with {@link App#explainStarted} or {@link App#explainFailed}.
     */
    record StartExplain(long explainId, StartExplainParams params, List<Long> cancel) implements Action {}

    /**
     * Cancel the jobs in {@code cancel}, then start highlight {@code highlightId} (ADR 0042), and
     * report back with {@link App#highlightStarted} or {@link App#highlightFailed}.
     */
    record StartHighlight(long highlightId, StartHighlightParams params, List<Long> cancel) implements Action {}

    /**
     * Cancel the jobs in {@code cancel}, then start regex scan {@code scanId}, and report back with
     * {@link App#storedScanStarted} or {@link App#storedScanFailed}.
     */
    record StartStoredScan(long scanId, StartStoredScanParams params, List<Long> cancel) implements Action {}

    /**
     * Cancel the jobs in {@code cancel}, then start recall check {@code recallId} (ADR 0086), and
     * report back with {@link App#knnRecallStarted} or {@link App#knnRecallFailed}.
     */
    record StartKnnRecall(long recallId, StartKnnRecallParams params, List<Long> cancel) implements Action {}

    /** Cancel these search, explanation and scan jobs; the app has forgotten them, so nothing is reported back. */
    record CancelSearch(List<Long> jobs) implements Action {}

    /**
     * Fetch the indexes of the open path with the segments of their latest commit, for the check
     * screen to mark, and report back with {@link App#checkTargetsLoaded} or {@link
     * App#checkTargetsFailed} (ADR 0093).
     */
    record LoadCheckTargets() implements Action {}

    /**
     * Start check {@code checkId} of the open path at this level, absent for a Lucene without levels
     * (ADR 0045), on this many threads, absent for a Lucene without threads or for all the processors
     * (ADR 0093), of the indexes and segments of {@code only}, absent for everything, and report back
     * with {@link App#checkStarted} or {@link App#checkFailed} (ADR 0022).
     */
    record StartCheck(
            long checkId,
            @Nullable Integer level,
            @Nullable Integer threads,
            @Nullable List<CheckTarget> only) implements Action {}

    /** Cancel this check job. The app has stopped the check already, so nothing is reported back. */
    record CancelCheck(long jobId) implements Action {}

    /**
     * Fetch the loaded jars, and report back with {@link App#jarsLoaded} or {@link App#jarsFailed}
     * (ADR 0024).
     */
    record LoadJars() implements Action {}

    /**
     * Add these jars, and report back with {@link App#jarsAdded} or {@link App#addJarsFailed}. The
     * popup shows "Loading…" until the outcome is reported.
     */
    record AddJars(List<String> paths) implements Action {

        public AddJars {
            paths = List.copyOf(paths);
        }
    }

    /**
     * Find out on a thread of its own what these runtimes need downloaded, and read the jars of the
     * {@code present} ones, which are only shown and never installed, and report back with {@link
     * App#runtimesPlanned} or {@link App#runtimesPlanFailed} (ADR 0080, ADR 0081).
     */
    record PlanRuntimes(List<RuntimeCatalog.Known> runtimes, List<RuntimeCatalog.Known> present) implements Action {}

    /**
     * Start {@code job}, the install of the runtimes the window chose (ADR 0080, ADR 0126), and
     * report back with {@link App#runtimesInstalled} once it has ended.
     */
    record InstallRuntimes(InstallJob job) implements Action {}

    /**
     * Download from {@code mirror} first, from now on and next time: save it as the mirror chosen
     * last (ADR 0124).
     */
    record UseMirror(Mirror mirror) implements Action {}

    /**
     * Load the folders of {@code runtimes/} that aren't loaded yet, and report back with {@link
     * App#runtimesReloaded} or {@link App#reloadRuntimesFailed} (ADR 0080).
     */
    record LoadRuntimes() implements Action {}
}
