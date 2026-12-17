package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.export.StartExportWindowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.tui.analysis.Analysis;
import io.github.mfuerstenau.leia.tui.check.Check;
import io.github.mfuerstenau.leia.tui.commits.Commits;
import io.github.mfuerstenau.leia.tui.convert.ConvertWindow;
import io.github.mfuerstenau.leia.tui.log.LogWindow;
import io.github.mfuerstenau.leia.tui.prompt.ExportPrompt;
import io.github.mfuerstenau.leia.tui.prompt.PathPrompt;
import io.github.mfuerstenau.leia.tui.runtimes.RuntimeWindow;
import io.github.mfuerstenau.leia.tui.search.Search;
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
     * Start the session of an open window (ADR 0150), from {@code path} with {@code mode} if given,
     * and report back with {@link App#openStarted} or {@link ScreenLink#failed}.
     */
    record StartOpenWindow(@Nullable String path, @Nullable OpenMode mode) implements Action {}

    /**
     * Fetch the view of the open window's session (ADR 0150), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchOpen(long session) implements Action {}

    /**
     * Ask the open window's session for {@code op}, and report back with {@link ScreenLink#answered} or
     * {@link ScreenLink#failed}.
     */
    record OpenOp(long session, PathPrompt.Op op) implements Action {}

    /**
     * The open window's session opened {@code result}: close the session, start the sessions of the
     * screens that show it, and report back with {@link App#opened} or {@link
     * App#openedWithoutReader}, or with {@link App#statsFailed} if its statistics can't be read after
     * all, which closes it again.
     */
    record StartScreens(long session, OpenIndexResult result) implements Action {}

    /** Close the open index, and report back with {@link App#closed}. */
    record Close() implements Action {}

    /**
     * Reopen the open index if it changed, and report back with {@link App#reopened}, {@link
     * App#reopenUnchanged} or {@link App#reopenFailed} (ADR 0019).
     */
    record Reopen() implements Action {}

    /**
     * Fetch the view of the overview's screen session (ADR 0140), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchOverview(long session) implements Action {}

    /**
     * Select this row of the overview's fields, and report back with {@link ScreenLink#answered} or
     * {@link ScreenLink#failed}, as every operation of the overview's session does.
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
     * Fetch the view of the commits screen's session (ADR 0145), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchCommits(long session) implements Action {}

    /**
     * Ask the commits screen's session for {@code op}, and report back with {@link ScreenLink#answered}
     * or {@link ScreenLink#failed}.
     */
    record CommitsOp(long session, Commits.Op op) implements Action {}

    /**
     * Fetch the view of the terms screen's session (ADR 0140), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchTerms(long session) implements Action {}

    /**
     * Select this row of a column of the terms screen, and report back with {@link ScreenLink#answered}
     * or {@link ScreenLink#failed}, as every operation of the terms screen's session does.
     */
    record SelectTermsRow(long session, TermsColumn column, int row) implements Action {}

    /** Move the terms screen's focus to this column. */
    record FocusTerms(long session, TermsColumn column) implements Action {}

    /** Open the selected row of the focused column, or move the focus right. */
    record OpenTermsRow(long session) implements Action {}

    /** Walk back on the graphs (ADR 0085). */
    record WalkBackTerms(long session) implements Action {}

    /** Count the selected doc values row's doc values (ADR 0167). */
    record CountTermsDocValues(long session) implements Action {}

    /** Compare the selected doc values row's sorted doc values with its terms (ADR 0167). */
    record CompareTermsDocValues(long session) implements Action {}

    /** Cancel the selected doc values row's count and comparison that run (ADR 0167). */
    record CancelTermsDocValues(long session) implements Action {}

    /** Show the doc values rows' numbers in {@code number}'s format. */
    record NumberTermsDocValues(long session, DocValuesNumber number) implements Action {}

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
     * {@link ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchDocuments(long session) implements Action {}

    /**
     * Show this document, and report back with {@link ScreenLink#answered} or {@link
     * ScreenLink#failed}, as every operation of the documents screen's session does.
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
     * Start the session of an export window (ADR 0149), and report back with {@link
     * ScreenLink#startAnswered} or {@link ScreenLink#failed}.
     */
    record StartExportWindow(StartExportWindowParams params) implements Action {}

    /**
     * Fetch the view of the export window's session (ADR 0149), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchExport(long session) implements Action {}

    /**
     * Ask the export window's session for {@code op}, and report back with {@link ScreenLink#answered}
     * or {@link ScreenLink#failed}.
     */
    record ExportOp(long session, ExportPrompt.Op op) implements Action {}

    /**
     * The export ended: put its {@code copy}, if any, on the terminal's clipboard (OSC 52), and close
     * its session; nothing is reported back.
     */
    record FinishExport(long session, @Nullable String copy) implements Action {}

    /**
     * Start the session of the window of {@code W} (ADR 0134, ADR 0147), and report back with {@link
     * ScreenLink#startAnswered} or {@link ScreenLink#failed}.
     */
    record StartConvertWindow() implements Action {}

    /**
     * Fetch the view of the convert window's session (ADR 0147), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchConvert(long session) implements Action {}

    /**
     * Ask the convert window's session for {@code op}, and report back with {@link ScreenLink#answered}
     * or {@link ScreenLink#failed}.
     */
    record ConvertOp(long session, ConvertWindow.Op op) implements Action {}

    /** Close the screen session {@code session}, which stops its jobs (ADR 0140); nothing is reported back. */
    record CloseSession(long session) implements Action {}

    /**
     * Start the analysis screen's session, which outlives each index (ADR 0144), and report back with
     * {@link App#analysisStarted}.
     */
    record StartAnalysis() implements Action {}

    /**
     * Fetch the view of the analysis screen's session (ADR 0144), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchAnalysis(long session) implements Action {}

    /**
     * Ask the analysis screen's session for {@code op}, and report back with {@link
     * ScreenLink#answered} or {@link ScreenLink#failed}.
     */
    record AnalysisOp(long session, Analysis.Op op) implements Action {}

    /**
     * Fetch the view of the search screen's session (ADR 0143), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchSearch(long session) implements Action {}

    /**
     * Ask the search screen's session for {@code op}, and report back with {@link ScreenLink#answered}
     * or {@link ScreenLink#failed}, as every operation of the search screen's session does.
     */
    record SearchOp(long session, Search.Op op) implements Action {}

    /**
     * Start the check screen's session, as the screen is first shown (ADR 0146), and report back with
     * {@link ScreenLink#startAnswered} or {@link ScreenLink#failed}.
     */
    record StartCheckScreen() implements Action {}

    /**
     * Fetch the view of the check screen's session (ADR 0146), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchCheck(long session) implements Action {}

    /**
     * Ask the check screen's session for {@code op}, and report back with {@link ScreenLink#answered} or
     * {@link ScreenLink#failed}.
     */
    record CheckOp(long session, Check.Op op) implements Action {}

    /**
     * Fetch the loaded jars, and report back with {@link App#jarsLoaded} or {@link App#jarsFailed}
     * (ADR 0024).
     */
    record LoadJars() implements Action {}

    /**
     * Fetch the update check's choice and what it found (ADR 0171), and report back with {@link
     * App#updateCheckLoaded}, which asks once if nothing was chosen.
     */
    record LoadUpdateCheck() implements Action {}

    /**
     * Save whether leia looks for a newer release at start (ADR 0171), through the client's {@code
     * setUpdateCheck}; a failed save is no error.
     */
    record SetUpdateCheck(boolean enabled) implements Action {}

    /**
     * Save the language that {@code N} on the start screen switched to (ADR 0155 §9), through the
     * client's {@code setLanguage}; a failed save is no error, as for the theme.
     */
    record SaveLanguage(String code) implements Action {}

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
     * Start the runtimes window's session (ADR 0148), and report back with {@link ScreenLink#startAnswered}
     * or {@link ScreenLink#failed}.
     */
    record StartRuntimesWindow() implements Action {}

    /**
     * Fetch the view of the runtimes window's session (ADR 0148), and report back with {@link
     * ScreenLink#fetched} or {@link ScreenLink#fetchFailed}.
     */
    record FetchRuntimes(long session) implements Action {}

    /**
     * Ask the runtimes window's session for {@code op}, and report back with {@link
     * ScreenLink#answered} or {@link ScreenLink#failed}.
     */
    record RuntimesOp(long session, RuntimeWindow.Op op) implements Action {}

    /**
     * Start the log window's session (ADR 0151), and report back with {@link ScreenLink#startAnswered} or {@link
     * ScreenLink#failed}.
     */
    record StartLogWindow() implements Action {}

    /**
     * Fetch the view of the log window's session (ADR 0151), and report back with {@link ScreenLink#fetched}
     * or {@link ScreenLink#fetchFailed}.
     */
    record FetchLog(long session) implements Action {}

    /**
     * Ask the log window's session for {@code op}, and report back with {@link ScreenLink#answered} or
     * {@link ScreenLink#failed}.
     */
    record LogOp(long session, LogWindow.Op op) implements Action {}
}
