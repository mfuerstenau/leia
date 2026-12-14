package io.github.mfuerstenau.leia.protocol.app.convert;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDerivable;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import java.util.List;
import java.util.Optional;

/**
 * What the convert window shows (ADR 0134, ADR 0140, ADR 0147): the result of {@code
 * startConvertWindow}, {@code getConvertWindow} and each of the window's operations. The records of
 * {@code planConvert} and {@code getConvert} come as they are, with their words beside them, as
 * messages (ADR 0155 §6).
 *
 * @param session the convert window's session
 * @param version the version of this view, which goes up exactly when what it shows changes
 * @param index the path of the open index, which the copy is of
 * @param state where the window is
 * @param targets the runtimes that can write a copy, newest first
 * @param target the runtime chosen; absent without one
 * @param folder the folder of the copy: the runtime's default beside the index, or the one the
 *     frontend sent last
 * @param segments how the segments become the copy's
 * @param norms what becomes of the norms: as chosen, else as the plan proposes
 * @param normsChoosable whether the norms can be chosen: once the plan is in
 * @param normsText the norms in words, such as {@code computed anew}
 * @param docValues the doc values to derive from fields' terms, as chosen (ADR 0166)
 * @param derivable the fields they can come from, as the last plan said; empty before one
 * @param docValuesText the doc values chosen in words, or once the copy is done, what it derived
 * @param plan the plan of the runtime chosen; absent until it is in
 * @param planSummary the plan's documents and segments in words
 * @param changes what the fields lose to fit one schema, in words
 * @param warnings what isn't carried over, in words: as the plan says, or once the copy is done, as
 *     its outcome says
 * @param errors why the plan's copy can't be written, in words; empty without a plan or errors
 * @param error why there is nothing to write a copy with, the plan can't be had, or the copy failed
 * @param startError why the copy didn't start into {@code folder}, such as a folder that isn't
 *     empty; a frontend shows it while its folder is {@code folder}
 * @param busy whether the window waits for the server: for the runtimes, a plan, the start or the
 *     copy
 * @param startable whether the copy can start: its plan is in and has no errors
 * @param progress where the running copy is; absent before its first poll
 * @param progressText where the running copy is, in words
 * @param result what the copy wrote; absent until it is done
 * @param writtenText what the copy wrote, in words
 * @param stoppedText why the copy stopped, in words
 */
public record ConvertView(
        long session,
        long version,
        String index,
        ConvertWindowState state,
        List<ConvertTarget> targets,
        Optional<ConvertTarget> target,
        String folder,
        ConvertSegments segments,
        ConvertNorms norms,
        boolean normsChoosable,
        Message normsText,
        List<ConvertDocValues> docValues,
        List<ConvertDerivable> derivable,
        List<Message> docValuesText,
        Optional<ConvertPlan> plan,
        Optional<Message> planSummary,
        List<Message> changes,
        List<Message> warnings,
        List<Message> errors,
        Optional<Message> error,
        Optional<Message> startError,
        boolean busy,
        boolean startable,
        Optional<GetConvertResult> progress,
        Optional<Message> progressText,
        Optional<ConvertResult> result,
        Optional<Message> writtenText,
        Optional<Message> stoppedText)
        implements SessionView {}
