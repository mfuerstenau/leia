package io.github.mfuerstenau.leia.i18n;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * How a language writes numbers, sizes and dates, from its {@code language.ftl} (ADR 0155 §5).
 *
 * @param group the separator of the groups of 3 digits
 * @param decimal the decimal separator
 * @param datePattern the date pattern: {@code yyyy}, {@code MM}, {@code dd}, {@code HH}, {@code mm} and
 *     {@code ss}, every other character literal
 */
record Format(String group, String decimal, String datePattern) {

    /** What a language without its own, and English without one, writes. */
    static final Format BUILT_IN = new Format(",", ".", "yyyy-MM-dd HH:mm:ss");

    private static final long KIB = 1024;
    private static final long MIB = KIB * 1024;
    private static final long GIB = MIB * 1024;

    /** An integer, in groups of 3 digits. */
    String count(long number) {
        String digits = Long.toString(number);
        int start = number < 0 ? 1 : 0;
        StringBuilder text = new StringBuilder(digits.length() + digits.length() / 3 * group.length());
        text.append(digits, 0, start);
        for (int i = start; i < digits.length(); i++) {
            if (i > start && (digits.length() - i) % 3 == 0) {
                text.append(group);
            }
            text.append(digits.charAt(i));
        }
        return text.toString();
    }

    /**
     * A size in bytes: under 1024 the bytes, else in the largest of KiB, MiB and GiB that keeps it at 1 or
     * more, with one decimal rounded half up in integer arithmetic, so that every frontend rounds alike.
     */
    String size(long bytes) {
        if (bytes < KIB) {
            return count(bytes) + " B";
        }
        long unit = bytes < MIB ? KIB : bytes < GIB ? MIB : GIB;
        String name = unit == KIB ? "KiB" : unit == MIB ? "MiB" : "GiB";
        long tenths = bytes / unit * 10 + (bytes % unit * 10 + unit / 2) / unit;
        return count(tenths / 10) + decimal + tenths % 10 + " " + name;
    }

    /** A time, in milliseconds since the epoch, in UTC. */
    String date(long millis) {
        LocalDateTime time = LocalDateTime.ofEpochSecond(Math.floorDiv(millis, 1000L), 0, ZoneOffset.UTC);
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < datePattern.length()) {
            if (datePattern.startsWith("yyyy", i)) {
                int year = time.getYear();
                text.append(year < 0 ? "-" : "").append(padded(Math.abs(year), 4));
                i += 4;
            } else if (datePattern.startsWith("MM", i)) {
                text.append(padded(time.getMonthValue(), 2));
                i += 2;
            } else if (datePattern.startsWith("dd", i)) {
                text.append(padded(time.getDayOfMonth(), 2));
                i += 2;
            } else if (datePattern.startsWith("HH", i)) {
                text.append(padded(time.getHour(), 2));
                i += 2;
            } else if (datePattern.startsWith("mm", i)) {
                text.append(padded(time.getMinute(), 2));
                i += 2;
            } else if (datePattern.startsWith("ss", i)) {
                text.append(padded(time.getSecond(), 2));
                i += 2;
            } else {
                text.append(datePattern.charAt(i));
                i++;
            }
        }
        return text.toString();
    }

    private static String padded(int value, int width) {
        String digits = Integer.toString(value);
        return "0".repeat(Math.max(0, width - digits.length())) + digits;
    }
}
