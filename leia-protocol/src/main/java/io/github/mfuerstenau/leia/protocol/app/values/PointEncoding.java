package io.github.mfuerstenau.leia.protocol.app.values;

/**
 * What the bytes of a point are read as (ADR 0041). The index doesn't record it, so a frontend
 * cycles through those that fit, as {@code t} does in the TUI.
 */
public enum PointEncoding {
    /** {@code IntPoint}: each dimension a sortable int. */
    INT,
    /** {@code LongPoint}: each dimension a sortable long. */
    LONG,
    /** {@code FloatPoint}: each dimension a sortable float. */
    FLOAT,
    /** {@code DoublePoint}: each dimension a sortable double. */
    DOUBLE,
    /** {@code LatLonPoint}: a latitude and a longitude, 4 bytes each. */
    LAT_LON,
    /** {@code InetAddressPoint}: an IPv6 address, or an IPv4 one mapped into it. */
    INET,
    /** The bytes of each dimension in hex. */
    HEX
}
