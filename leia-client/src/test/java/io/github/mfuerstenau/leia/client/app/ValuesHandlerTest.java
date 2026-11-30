package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.values.FormatNumber;
import io.github.mfuerstenau.leia.protocol.app.values.FormatPoint;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesParams;
import io.github.mfuerstenau.leia.protocol.app.values.FormatValuesResult;
import io.github.mfuerstenau.leia.protocol.app.values.FormattedPoint;
import io.github.mfuerstenau.leia.protocol.app.values.InferEncoding;
import io.github.mfuerstenau.leia.protocol.app.values.InferredEncoding;
import io.github.mfuerstenau.leia.protocol.app.values.PointEncoding;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** {@code formatValues}: the values decoded as the TUI shows them (ADR 0137). */
class ValuesHandlerTest {

    private static FormatValuesResult numbers(FormatNumber... numbers) throws RpcException {
        return ValuesHandler.format(new FormatValuesParams(List.of(numbers), List.of(), List.of()));
    }

    private static FormattedPoint point(FormatPoint point) throws RpcException {
        return ValuesHandler.format(new FormatValuesParams(List.of(), List.of(point), List.of()))
                .points()
                .getFirst();
    }

    private static InferredEncoding infer(InferEncoding infer) throws RpcException {
        return ValuesHandler.format(new FormatValuesParams(List.of(), List.of(), List.of(infer)))
                .inferred()
                .getFirst();
    }

    @Test
    void numbersAreDecodedInTheirEncodingInOrder() throws RpcException {
        FormatValuesResult result = numbers(
                new FormatNumber(42, DocValuesNumber.LONG),
                new FormatNumber(Double.doubleToRawLongBits(1.5), DocValuesNumber.DOUBLE),
                new FormatNumber(Float.floatToRawIntBits(2.0f), DocValuesNumber.FLOAT));

        assertThat(result.numbers()).containsExactly("42", "1.5", "2.0");
        assertThat(result.points()).isEmpty();
        assertThat(result.inferred()).isEmpty();
    }

    @Test
    void aPointWithoutAnEncodingIsReadAsTheGuessOfItsSize() throws RpcException {
        // IntPoint 42: big-endian with the sign bit flipped.
        FormattedPoint intPoint = point(new FormatPoint(new PointValue(List.of("8000002a"))));

        assertThat(intPoint.text()).isEqualTo("42");
        assertThat(intPoint.encoding()).isEqualTo(PointEncoding.INT);
        assertThat(intPoint.encodings()).containsExactly(PointEncoding.INT, PointEncoding.FLOAT, PointEncoding.HEX);
    }

    @Test
    void twoDimensionsOfFourBytesAreGuessedALatitudeAndLongitude() throws RpcException {
        FormattedPoint latLon = point(new FormatPoint(new PointValue(List.of("80000000", "80000000"))));

        assertThat(latLon.text()).isEqualTo("0, 0");
        assertThat(latLon.encoding()).isEqualTo(PointEncoding.LAT_LON);
        assertThat(latLon.encodings().getFirst()).isEqualTo(PointEncoding.LAT_LON);
    }

    @Test
    void aPointIsReadAsTheEncodingAskedFor() throws RpcException {
        FormattedPoint hex = point(new FormatPoint(new PointValue(List.of("8000002a")), PointEncoding.HEX));

        assertThat(hex.text()).isEqualTo("8000002a");
        assertThat(hex.encoding()).isEqualTo(PointEncoding.HEX);
    }

    @Test
    void aPointThatDoesntFitItsEncodingShowsInHex() throws RpcException {
        FormattedPoint misfit = point(new FormatPoint(new PointValue(List.of("8000002a")), PointEncoding.LONG));

        assertThat(misfit.text()).isEqualTo("8000002a");
        assertThat(misfit.encoding()).isEqualTo(PointEncoding.LONG);
    }

    @Test
    void aPointThatIsntHexIsInvalid() {
        assertThatThrownBy(() -> point(new FormatPoint(new PointValue(List.of("xyz")))))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void storedDoublesConfirmTheirEncoding() throws RpcException {
        long bits = Double.doubleToRawLongBits(2.5);

        InferredEncoding found = infer(new InferEncoding(
                DocValuesType.NUMERIC, List.of(bits), List.of(new StoredValue(StoredType.DOUBLE, "2.5", false))));

        assertThat(found.encoding()).contains(DocValuesNumber.DOUBLE);
    }

    @Test
    void withoutStoredValuesNothingIsGuessed() throws RpcException {
        InferredEncoding found = infer(new InferEncoding(DocValuesType.NUMERIC, List.of(7L), List.of()));

        assertThat(found.encoding()).isEqualTo(Optional.empty());
    }

    @Test
    void aStoredValueThatIsntItsNumberIsInvalid() {
        assertThatThrownBy(() -> infer(new InferEncoding(
                        DocValuesType.NUMERIC, List.of(1L), List.of(new StoredValue(StoredType.DOUBLE, "x", false)))))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void thePointEncodingsAreTheTuisFormats() {
        assertThat(Arrays.stream(PointEncoding.values()).map(Enum::name))
                .containsExactlyElementsOf(
                        Arrays.stream(PointFormat.values()).map(Enum::name).toList());
    }
}
