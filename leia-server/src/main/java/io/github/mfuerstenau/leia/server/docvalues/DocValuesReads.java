package io.github.mfuerstenau.leia.server.docvalues;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueNumberCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.Terms;
import io.github.mfuerstenau.leia.server.ByteStrings;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import io.github.mfuerstenau.leia.server.runtime.OpenRuntime;
import io.github.mfuerstenau.leia.server.terms.TermParams;
import io.github.mfuerstenau.leia.server.terms.TermsBefore;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.Stream;

/** The doc values methods' reads through a runtime's {@link DocValuesBrowse} (ADR 0167). */
final class DocValuesReads {

    private DocValuesReads() {}

    /** The runtime's group, or {@code NOT_SUPPORTED}. */
    static DocValuesBrowse browse(OpenRuntime open) throws RpcException {
        return open.index().docValuesBrowse().orElseThrow(open::notSupported);
    }

    /**
     * The field's doc values type.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} without the field, {@code INVALID_PARAMS} without
     *     doc values, or without sorted ones if {@code sorted}
     */
    static RuntimeIndex.DocValuesType type(OpenRuntime open, String field, boolean sorted) throws RpcException {
        RuntimeIndex.Field found = open.index().fields().stream()
                .filter(f -> f.name().equals(field))
                .findFirst()
                .orElseThrow(
                        () -> new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field '" + field + "' in the index"));
        RuntimeIndex.DocValuesType type = found.docValuesType();
        if (type == RuntimeIndex.DocValuesType.NONE) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Invalid params: field '" + field + "' has no doc values");
        }
        if (sorted && type != RuntimeIndex.DocValuesType.SORTED && type != RuntimeIndex.DocValuesType.SORTED_SET) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: field '" + field + "' has " + type + " doc values, not sorted ones");
        }
        return type;
    }

    static RpcException unreadable(String field, IOException e) {
        return new RpcException(
                ErrorCode.INDEX_NOT_READABLE,
                "Cannot read the doc values of field '" + field + "': " + e.getMessage(),
                e);
    }

    /** {@code getDocValues}, with the values just before {@code from} if asked for. */
    static GetDocValuesResult values(OpenRuntime open, GetDocValuesParams params) throws RpcException {
        DocValuesBrowse browse = browse(open);
        TermParams.checkLimit(params.limit(), GetDocValuesParams.MAX_LIMIT);
        int before = params.before().orElse(0);
        if (before < 0 || before > GetDocValuesParams.MAX_BEFORE) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "Invalid params: before must be between 0 and " + GetDocValuesParams.MAX_BEFORE + ", not "
                            + before);
        }
        RuntimeIndex.DocValuesType type = type(open, params.field(), true);
        byte[] from = params.from().isPresent() ? TermParams.term(params.from().get()) : null;
        try {
            List<DocValuesBrowse.ValueEntry> earlier = from == null
                    ? List.of()
                    : TermsBefore.find(
                            (start, limit) -> {
                                DocValuesBrowse.ValuesPage page = browse.values(params.field(), start, limit);
                                return new TermsBefore.Page<>(page.values(), page.next());
                            },
                            DocValuesBrowse.ValueEntry::value,
                            from,
                            before);
            DocValuesBrowse.ValuesPage page = browse.values(params.field(), from, params.limit());
            return new GetDocValuesResult(
                    protocolType(type),
                    Stream.concat(earlier.stream(), page.values().stream())
                            .map(v -> new DocValueEntry(ByteStrings.bytesValue(v.value()), v.segments()))
                            .toList(),
                    Optional.ofNullable(page.next()).map(ByteStrings::bytesValue),
                    earlier.size());
        } catch (IOException e) {
            throw unreadable(params.field(), e);
        }
    }

    /** A count of the field's doc values, the job's work. */
    static DocValuesStats stats(DocValuesBrowse browse, String field, int topN, ScanProgress progress)
            throws RpcException {
        DocValuesBrowse.Stats stats;
        try {
            stats = browse.stats(field, topN, progress::scanned);
        } catch (IOException e) {
            throw unreadable(field, e);
        }
        DocValuesBrowse.Range range = stats.range();
        DocValuesBrowse.Lengths lengths = stats.lengths();
        return new DocValuesStats(
                field,
                protocolType(stats.type()),
                stats.documents(),
                stats.several(),
                stats.values(),
                stats.distinct(),
                stats.distinctCut(),
                stats.top().stream()
                        .map(v -> new DocValueCount(ByteStrings.bytesValue(v.value()), v.documents()))
                        .toList(),
                stats.topNumbers().stream()
                        .map(v -> new DocValueNumberCount(v.value(), v.documents()))
                        .toList(),
                range == null ? OptionalLong.empty() : OptionalLong.of(range.min()),
                range == null ? OptionalLong.empty() : OptionalLong.of(range.max()),
                lengths == null ? OptionalInt.empty() : OptionalInt.of(lengths.shortest()),
                lengths == null ? OptionalInt.empty() : OptionalInt.of(lengths.longest()));
    }

    /** The field's doc values compared with its terms, the job's work. */
    static DocValuesComparison compare(
            DocValuesBrowse browse, Terms terms, String field, int sample, ScanProgress progress) throws RpcException {
        TermsWalk walk = new TermsWalk(
                (from, limit) -> {
                    DocValuesBrowse.ValuesPage page = browse.values(field, from, limit);
                    return new TermsWalk.Page(
                            page.values().stream()
                                    .map(DocValuesBrowse.ValueEntry::value)
                                    .toList(),
                            page.next());
                },
                (from, limit) -> {
                    Terms.TermsPage page = terms.terms(field, from, limit);
                    return new TermsWalk.Page(
                            page.terms().stream().map(Terms.TermEntry::term).toList(), page.next());
                },
                term -> {
                    List<Terms.TermEntry> page = terms.terms(field, term, 1).terms();
                    return !page.isEmpty() && Arrays.equals(page.getFirst().term(), term);
                },
                value -> {
                    List<DocValuesBrowse.ValueEntry> page =
                            browse.values(field, value, 1).values();
                    return !page.isEmpty() && Arrays.equals(page.getFirst().value(), value);
                },
                sample,
                DocValuesComparison.MAX_LOWERCASE_CHECKED);
        TermsWalk.Outcome outcome;
        try {
            outcome = walk.walk(progress);
        } catch (IOException e) {
            throw unreadable(field, e);
        }
        return new DocValuesComparison(
                field,
                outcome.both(),
                outcome.onlyDocValues(),
                outcome.onlyTerms(),
                values(outcome.firstOnlyDocValues()),
                values(outcome.firstOnlyTerms()),
                outcome.lowercaseChecked(),
                outcome.lowercaseTerms(),
                outcome.termsLowercaseChecked(),
                outcome.lowercaseValues());
    }

    private static List<BytesValue> values(List<byte[]> values) {
        return values.stream().map(ByteStrings::bytesValue).toList();
    }

    private static DocValuesType protocolType(RuntimeIndex.DocValuesType type) {
        return DocValuesType.valueOf(type.name());
    }
}
