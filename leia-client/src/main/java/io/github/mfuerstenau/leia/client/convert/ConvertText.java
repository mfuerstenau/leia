package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.values.Units;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPhase;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import java.util.Optional;

/**
 * How a copy of an index is worded (ADR 0134, ADR 0136): alike by {@code --convert} on the command
 * line and in a frontend's window.
 */
public final class ConvertText {

    /** Where a copy is before its first segment. */
    public static final String STARTING = "Starting the copy…";

    private ConvertText() {}

    /** The documents and segments a copy writes, and the deleted documents it drops. */
    public static String planSummary(ConvertPlan plan) {
        return Units.count(plan.documents(), "document") + " in " + Units.count(plan.segments(), "segment")
                + (plan.deletedDocuments() > 0
                        ? "; " + Units.count(plan.deletedDocuments(), "deleted one") + " dropped"
                        : "");
    }

    /** What the copy changes of a field. */
    public static String change(ConvertChange change) {
        return change.field() + ": " + change.change();
    }

    /** What happens to the norms: {@code copied} or {@code computed anew}. */
    public static String norms(ConvertNorms norms) {
        return norms == ConvertNorms.COPY ? "copied" : "computed anew";
    }

    /** A phase of the copy of a segment, in words. */
    public static String phaseName(ConvertPhase phase) {
        return switch (phase) {
            case NORMS -> "norms";
            case POSTINGS -> "terms and postings";
            case DOC_VALUES -> "doc values";
            case POINTS -> "points";
            case VECTORS -> "vectors";
            case STORED_FIELDS -> "stored fields";
            case TERM_VECTORS -> "term vectors";
            case MERGE -> "merging into one segment";
            case COMMIT -> "committing";
        };
    }

    /** The segment and phase the copy is in, such as {@code segment 2 of 3: doc values}; empty before the first. */
    public static Optional<String> segmentPhase(GetConvertResult at) {
        return at.phase()
                .map(phase -> "segment " + (at.segment() + 1) + " of " + at.segments() + ": " + phaseName(phase));
    }

    /** Where the copy is, with the items of the phase done so far. */
    public static String progress(GetConvertResult at) {
        return segmentPhase(at)
                .map(phase -> "Copying " + phase + (at.done() > 0 ? ", " + Units.count(at.done(), "item") : ""))
                .orElse(STARTING);
    }

    /** What a copy wrote, and where. */
    public static String written(ConvertResult result) {
        return "Wrote " + Units.count(result.documents(), "document") + " in "
                + Units.count(result.segments(), "segment") + " with Lucene " + result.luceneVersion() + " to "
                + result.path();
    }
}
