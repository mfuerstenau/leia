package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.values.DocValuesNumbers;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.values.FormatPoint;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesResult;
import io.github.mfuerstenau.leia.protocol.app.values.FormattedPoint;
import io.github.mfuerstenau.leia.protocol.app.values.InferredEncoding;
import io.github.mfuerstenau.leia.protocol.app.values.PointEncoding;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import java.util.List;

/** {@code formatValues} (ADR 0137): {@link DocValuesNumbers} and {@link PointFormat}, as the TUI shows values. */
final class ValuesHandler {

    private ValuesHandler() {}

    /**
     * Decodes every value of {@code params}.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a point that isn't hex, or a stored value that
     *     isn't the number its type says
     */
    static FormatValuesResult format(FormatValuesParams params) throws RpcException {
        try {
            List<String> numbers = params.numbers().stream()
                    .map(number -> DocValuesNumbers.format(number.encoding(), number.number()))
                    .toList();
            List<FormattedPoint> points =
                    params.points().stream().map(ValuesHandler::point).toList();
            List<InferredEncoding> inferred = params.infer().stream()
                    .map(infer -> new InferredEncoding(
                            DocValuesNumbers.inferFromStored(infer.type(), infer.numbers(), infer.stored())))
                    .toList();
            return new FormatValuesResult(numbers, points, inferred);
        } catch (IllegalArgumentException e) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Cannot read a value: " + e.getMessage(), e);
        }
    }

    private static FormattedPoint point(FormatPoint asked) {
        PointValue point = asked.point();
        List<String> dimensions = point.dimensions();
        int bytes = dimensions.isEmpty() ? 0 : dimensions.getFirst().length() / 2;
        List<PointFormat> formats = PointFormat.formatsFor(bytes, dimensions.size());
        PointFormat format = asked.encoding()
                .map(encoding -> PointFormat.valueOf(encoding.name()))
                .orElse(formats.getFirst());
        return new FormattedPoint(
                format.format(point),
                PointEncoding.valueOf(format.name()),
                formats.stream().map(each -> PointEncoding.valueOf(each.name())).toList());
    }
}
