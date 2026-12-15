package io.github.mfuerstenau.leia.client.analysis;

import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.session.ListOrder;
import io.github.mfuerstenau.leia.client.session.ScrollAnchor;
import io.github.mfuerstenau.leia.client.session.Slice;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.CharFilterStep;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponents;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponentsState;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStep;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStepKind;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWords;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTokens;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisTried;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/** Makes the {@link AnalysisView} of an {@link AnalysisModel} (ADR 0144). */
final class AnalysisViews {

    private AnalysisViews() {}

    /**
     * The view of {@code model} as session {@code session}'s version {@code version}, with the selected
     * step's tokens from {@code window} before the selected one, or the one scrolled to, to as many after it.
     *
     * @param list the id of the tokens' list
     * @param anchor where the frontend scrolled the tokens to, which their window is around (ADR 0153)
     * @param running whether an analysis is under way
     * @param tried how the last try of an analyzer went; null before the first
     */
    // The parts of a view that the session keeps, beside its model (ADR 0144)
    @SuppressWarnings("java:S107")
    static AnalysisView of(
            AnalysisModel model,
            long session,
            long version,
            int window,
            long list,
            ScrollAnchor anchor,
            ListOrder<Token> order,
            boolean running,
            @Nullable AnalysisTried tried) {
        AnalysisSettings settings = model.settings();
        String field = model.field().orElse(null);
        AnalysisModel.Shown shown = model.shown();
        Optional<AnalysisModel.Step> step = model.step();
        AnalysisModel.Origin origin = model.origin();
        return new AnalysisView(
                session,
                version,
                model.fields(),
                Optional.ofNullable(field),
                model.analyzerForField().toRecord(),
                model.analyzerForField().parts(),
                model.fieldHasOwn(),
                field == null ? 0 : settings.stopWords(field).size(),
                model.othersOwn(),
                settings.stopWordsMessage(),
                components(model),
                Optional.ofNullable(model.unsupported()),
                model.line(),
                origin == null ? Optional.empty() : Optional.of(origin.label()),
                running,
                Optional.ofNullable(model.error()),
                shown == null ? Optional.empty() : Optional.of(shown.text()),
                shown == null ? List.of() : steps(shown.result()),
                step.isPresent() ? OptionalInt.of(model.stepIndex()) : OptionalInt.empty(),
                step.orElse(null) instanceof AnalysisModel.Step.CharFilter filter && shown != null
                        ? Optional.of(
                                shown.result().charFilters().get(filter.index()).text())
                        : Optional.empty(),
                tokens(model, window, list, anchor, order),
                Optional.ofNullable(tried),
                new AnalysisStopWords(
                        model.stopWordsRunning(),
                        model.stopWordsScanned(),
                        Optional.ofNullable(model.foundStopWords()),
                        Optional.ofNullable(model.stopWordsMessage())),
                model.inIndex());
    }

    private static AnalysisComponents components(AnalysisModel model) {
        GetAnalysisComponentsResult loaded = model.loadedComponents();
        if (loaded != null) {
            return new AnalysisComponents(AnalysisComponentsState.LOADED, Optional.of(loaded), Optional.empty());
        }
        Message error = model.componentsError();
        if (error != null) {
            return new AnalysisComponents(AnalysisComponentsState.FAILED, Optional.empty(), Optional.of(error));
        }
        return new AnalysisComponents(
                model.hasNoAnalysis() ? AnalysisComponentsState.NO_ANALYSIS : AnalysisComponentsState.LOADING,
                Optional.empty(),
                Optional.empty());
    }

    private static List<AnalysisStep> steps(AnalyzeResult result) {
        List<AnalysisStep> steps = new ArrayList<>();
        for (CharFilterStep filter : result.charFilters()) {
            steps.add(new AnalysisStep(AnalysisStepKind.CHAR_FILTER, filter.name(), 0, false));
        }
        for (TokenStage stage : result.stages()) {
            steps.add(new AnalysisStep(
                    AnalysisStepKind.STAGE, stage.name(), stage.tokens().size(), stage.truncated()));
        }
        return steps;
    }

    private static Optional<AnalysisTokens> tokens(
            AnalysisModel model, int window, long list, ScrollAnchor anchor, ListOrder<Token> order) {
        Optional<List<Token>> tokens = model.stageTokens();
        if (tokens.isEmpty()) {
            return Optional.empty();
        }
        List<Token> all = tokens.get();
        int selected = model.selectedTokenIndex();
        Slice slice = Slice.around(order.position(anchor.centre(list, selected)), all.size(), window);
        List<Token> shown = order.rows(all, slice);
        return Optional.of(new AnalysisTokens(
                list,
                slice.from(),
                all.size(),
                order.position(selected),
                shown,
                model.docFreqs(shown),
                order.view(OptionalLong.empty())));
    }
}
