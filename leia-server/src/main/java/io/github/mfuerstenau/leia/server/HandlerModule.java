package io.github.mfuerstenau.leia.server;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoSet;
import io.github.mfuerstenau.leia.server.analysis.AnalyzeHandler;
import io.github.mfuerstenau.leia.server.analysis.GetAnalysisComponentsHandler;
import io.github.mfuerstenau.leia.server.analysis.GetAutoStopWordsHandler;
import io.github.mfuerstenau.leia.server.analysis.StartAutoStopWordsHandler;
import io.github.mfuerstenau.leia.server.check.GetCheckIndexHandler;
import io.github.mfuerstenau.leia.server.check.GetCheckTargetsHandler;
import io.github.mfuerstenau.leia.server.check.StartCheckIndexHandler;
import io.github.mfuerstenau.leia.server.commits.GetCommitHandler;
import io.github.mfuerstenau.leia.server.commits.GetCommitsHandler;
import io.github.mfuerstenau.leia.server.convert.GetConvertHandler;
import io.github.mfuerstenau.leia.server.convert.GetSchemaDifferencesHandler;
import io.github.mfuerstenau.leia.server.convert.PlanConvertHandler;
import io.github.mfuerstenau.leia.server.convert.StartConvertHandler;
import io.github.mfuerstenau.leia.server.document.GetDocumentHandler;
import io.github.mfuerstenau.leia.server.document.GetReconstructHandler;
import io.github.mfuerstenau.leia.server.document.GetStoredValueHandler;
import io.github.mfuerstenau.leia.server.document.GetTermVectorHandler;
import io.github.mfuerstenau.leia.server.document.StartReconstructHandler;
import io.github.mfuerstenau.leia.server.docvalues.GetDocValuesComparisonHandler;
import io.github.mfuerstenau.leia.server.docvalues.GetDocValuesHandler;
import io.github.mfuerstenau.leia.server.docvalues.GetDocValuesStatsHandler;
import io.github.mfuerstenau.leia.server.docvalues.StartDocValuesComparisonHandler;
import io.github.mfuerstenau.leia.server.docvalues.StartDocValuesStatsHandler;
import io.github.mfuerstenau.leia.server.filter.GetFilterHandler;
import io.github.mfuerstenau.leia.server.filter.ReleaseFilterHandler;
import io.github.mfuerstenau.leia.server.filter.StartFilterHandler;
import io.github.mfuerstenau.leia.server.filter.StepFilterHandler;
import io.github.mfuerstenau.leia.server.index.CloseIndexHandler;
import io.github.mfuerstenau.leia.server.index.GetIndexStatsHandler;
import io.github.mfuerstenau.leia.server.index.OpenIndexHandler;
import io.github.mfuerstenau.leia.server.index.ReopenIndexHandler;
import io.github.mfuerstenau.leia.server.jars.AddJarsHandler;
import io.github.mfuerstenau.leia.server.jars.GetJarsHandler;
import io.github.mfuerstenau.leia.server.jars.GetRuntimesHandler;
import io.github.mfuerstenau.leia.server.jars.LoadRuntimesHandler;
import io.github.mfuerstenau.leia.server.job.CancelJobHandler;
import io.github.mfuerstenau.leia.server.knn.GetKnnGraphHandler;
import io.github.mfuerstenau.leia.server.knn.GetKnnGraphNodeHandler;
import io.github.mfuerstenau.leia.server.knn.GetKnnGraphNodesHandler;
import io.github.mfuerstenau.leia.server.knn.GetKnnRecallHandler;
import io.github.mfuerstenau.leia.server.knn.StartKnnRecallHandler;
import io.github.mfuerstenau.leia.server.points.GetPointCellHandler;
import io.github.mfuerstenau.leia.server.points.GetPointTreeHandler;
import io.github.mfuerstenau.leia.server.search.GetExplainHandler;
import io.github.mfuerstenau.leia.server.search.GetHighlightHandler;
import io.github.mfuerstenau.leia.server.search.GetQueryTermsHandler;
import io.github.mfuerstenau.leia.server.search.GetSearchHandler;
import io.github.mfuerstenau.leia.server.search.GetStoredScanHandler;
import io.github.mfuerstenau.leia.server.search.StartExplainHandler;
import io.github.mfuerstenau.leia.server.search.StartHighlightHandler;
import io.github.mfuerstenau.leia.server.search.StartSearchHandler;
import io.github.mfuerstenau.leia.server.search.StartStoredScanHandler;
import io.github.mfuerstenau.leia.server.stored.GetStoredFieldsScanHandler;
import io.github.mfuerstenau.leia.server.stored.StartStoredFieldsScanHandler;
import io.github.mfuerstenau.leia.server.terms.GetExportTermsHandler;
import io.github.mfuerstenau.leia.server.terms.GetFieldTermScanHandler;
import io.github.mfuerstenau.leia.server.terms.GetPositionsHandler;
import io.github.mfuerstenau.leia.server.terms.GetPostingsHandler;
import io.github.mfuerstenau.leia.server.terms.GetTermDocFreqsHandler;
import io.github.mfuerstenau.leia.server.terms.GetTermsHandler;
import io.github.mfuerstenau.leia.server.terms.StartExportTermsHandler;
import io.github.mfuerstenau.leia.server.terms.StartFieldTermScanHandler;
import io.github.mfuerstenau.leia.server.version.VersionHandler;

/** One binding per method. {@link Handlers} checks that every method in {@code Methods} has one. */
@Module
interface HandlerModule {

    @Binds
    @IntoSet
    MethodHandler<?, ?> version(VersionHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> openIndex(OpenIndexHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> reopenIndex(ReopenIndexHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getIndexStats(GetIndexStatsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> closeIndex(CloseIndexHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startFieldTermScan(StartFieldTermScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getFieldTermScan(GetFieldTermScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> cancelJob(CancelJobHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getDocument(GetDocumentHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getStoredValue(GetStoredValueHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getTermVector(GetTermVectorHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startReconstruct(StartReconstructHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getReconstruct(GetReconstructHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getTerms(GetTermsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getTermDocFreqs(GetTermDocFreqsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getSchemaDifferences(GetSchemaDifferencesHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getPostings(GetPostingsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getDocValues(GetDocValuesHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startDocValuesStats(StartDocValuesStatsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getDocValuesStats(GetDocValuesStatsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startDocValuesComparison(StartDocValuesComparisonHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getDocValuesComparison(GetDocValuesComparisonHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getPointTree(GetPointTreeHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getPointCell(GetPointCellHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getKnnGraph(GetKnnGraphHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getKnnGraphNodes(GetKnnGraphNodesHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getKnnGraphNode(GetKnnGraphNodeHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startKnnRecall(StartKnnRecallHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getKnnRecall(GetKnnRecallHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getPositions(GetPositionsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getCommits(GetCommitsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getCommit(GetCommitHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startSearch(StartSearchHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getSearch(GetSearchHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startExplain(StartExplainHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getExplain(GetExplainHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getQueryTerms(GetQueryTermsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startHighlight(StartHighlightHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getHighlight(GetHighlightHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startStoredScan(StartStoredScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getStoredScan(GetStoredScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startStoredFieldsScan(StartStoredFieldsScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getStoredFieldsScan(GetStoredFieldsScanHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startFilter(StartFilterHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getFilter(GetFilterHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> stepFilter(StepFilterHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> releaseFilter(ReleaseFilterHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getAnalysisComponents(GetAnalysisComponentsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> analyze(AnalyzeHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startAutoStopWords(StartAutoStopWordsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getAutoStopWords(GetAutoStopWordsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getCheckTargets(GetCheckTargetsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startCheckIndex(StartCheckIndexHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getCheckIndex(GetCheckIndexHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startExportTerms(StartExportTermsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getExportTerms(GetExportTermsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> planConvert(PlanConvertHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> startConvert(StartConvertHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getConvert(GetConvertHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> addJars(AddJarsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getJars(GetJarsHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> getRuntimes(GetRuntimesHandler handler);

    @Binds
    @IntoSet
    MethodHandler<?, ?> loadRuntimes(LoadRuntimesHandler handler);
}
