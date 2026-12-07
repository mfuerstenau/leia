package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParser;
import io.github.mfuerstenau.leia.protocol.app.search.SearchPoint;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.search.DateResolution;
import io.github.mfuerstenau.leia.protocol.search.FieldDateResolution;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.PointField;
import io.github.mfuerstenau.leia.protocol.search.PointType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The query parser options of the search screen (ADR 0011, ADR 0026, ADR 0035): the options both
 * parsers share, the classic parser's own, how range bounds are read as dates, also per field, and
 * the type of each point field for the standard parser. {@link OptionsForm} edits a copy.
 */
public final class ParserSettings {

    /** The edit distance of fuzzy terms that give none: Lucene's largest. */
    public static final int MAX_FUZZY_EDITS = 2;

    /**
     * A point field and the type its values are read as; a null type leaves the field to text.
     *
     * @param bytes 4 or 8
     */
    public record PointSetting(
            String field, int bytes, @Nullable PointType pointType) {}

    private boolean allowLeadingWildcard;
    private int phraseSlop;
    private int fuzzyPrefixLength;
    private boolean enablePositionIncrements = true;

    @Nullable
    private DateResolution dateResolution;

    @Nullable
    private String locale;

    @Nullable
    private String timeZone;

    /** The resolutions of single fields, which win over {@link #dateResolution}. */
    private final Map<String, DateResolution> fieldDateResolutions = new HashMap<>();

    /** Classic only. */
    private int fuzzyMaxEdits = MAX_FUZZY_EDITS;

    /** Classic only. */
    private boolean splitOnWhitespace;

    /** Classic only; needs {@link #splitOnWhitespace}. */
    private boolean autoGeneratePhraseQueries;

    /** The indexed fields, in the index's order: the ones a date resolution of their own fits. */
    private final List<String> dateFields;

    /** The one-dimensional point fields of the index, for the standard parser. */
    private final List<PointSetting> points;

    public boolean allowLeadingWildcard() {
        return allowLeadingWildcard;
    }

    public void setAllowLeadingWildcard(boolean allowLeadingWildcard) {
        this.allowLeadingWildcard = allowLeadingWildcard;
    }

    public int phraseSlop() {
        return phraseSlop;
    }

    public void setPhraseSlop(int phraseSlop) {
        this.phraseSlop = phraseSlop;
    }

    public int fuzzyPrefixLength() {
        return fuzzyPrefixLength;
    }

    public void setFuzzyPrefixLength(int fuzzyPrefixLength) {
        this.fuzzyPrefixLength = fuzzyPrefixLength;
    }

    public boolean enablePositionIncrements() {
        return enablePositionIncrements;
    }

    public void setEnablePositionIncrements(boolean enablePositionIncrements) {
        this.enablePositionIncrements = enablePositionIncrements;
    }

    public @Nullable DateResolution dateResolution() {
        return dateResolution;
    }

    public void setDateResolution(@Nullable DateResolution dateResolution) {
        this.dateResolution = dateResolution;
    }

    public @Nullable String locale() {
        return locale;
    }

    public void setLocale(@Nullable String locale) {
        this.locale = locale;
    }

    public @Nullable String timeZone() {
        return timeZone;
    }

    public void setTimeZone(@Nullable String timeZone) {
        this.timeZone = timeZone;
    }

    public Map<String, DateResolution> fieldDateResolutions() {
        return fieldDateResolutions;
    }

    public void setFuzzyMaxEdits(int fuzzyMaxEdits) {
        this.fuzzyMaxEdits = fuzzyMaxEdits;
    }

    public void setSplitOnWhitespace(boolean splitOnWhitespace) {
        this.splitOnWhitespace = splitOnWhitespace;
    }

    public void setAutoGeneratePhraseQueries(boolean autoGeneratePhraseQueries) {
        this.autoGeneratePhraseQueries = autoGeneratePhraseQueries;
    }

    public List<String> dateFields() {
        return dateFields;
    }

    public List<PointSetting> points() {
        return points;
    }

    private ParserSettings(List<String> dateFields, List<PointSetting> points) {
        this.dateFields = List.copyOf(dateFields);
        this.points = new ArrayList<>(points);
    }

    /**
     * Lucene's defaults. Every one-dimensional point field of 4 or 8 bytes is guessed to hold ints or
     * longs, since the index doesn't say (ADR 0011).
     */
    public static ParserSettings of(List<IndexField> fields) {
        List<String> dateFields = new ArrayList<>();
        List<PointSetting> points = new ArrayList<>();
        for (IndexField field : fields) {
            if (field.indexOptions() != IndexOptions.NONE) {
                dateFields.add(field.name());
            }
            if (field.pointDimensionCount() != 1) {
                continue;
            }
            switch (field.pointNumBytes()) {
                case 4 -> points.add(new PointSetting(field.name(), 4, PointType.INT));
                case 8 -> points.add(new PointSetting(field.name(), 8, PointType.LONG));
                default -> {}
            }
        }
        return new ParserSettings(dateFields, points);
    }

    /**
     * The settings that {@code record} holds, with {@code dateFields} as the fields a date resolution
     * of their own fits (ADR 0143 §3).
     */
    public static ParserSettings of(SearchParser record, List<String> dateFields) {
        ParserSettings settings = new ParserSettings(
                dateFields,
                record.points().stream()
                        .map(point -> new PointSetting(
                                point.field(), point.bytes(), point.type().orElse(null)))
                        .toList());
        ParserOptions options = record.options();
        settings.allowLeadingWildcard = options.allowLeadingWildcard();
        settings.phraseSlop = options.phraseSlop();
        settings.fuzzyPrefixLength = options.fuzzyPrefixLength();
        settings.enablePositionIncrements = options.enablePositionIncrements();
        settings.dateResolution = options.dateResolution().orElse(null);
        options.fieldDateResolutions()
                .forEach(field -> settings.fieldDateResolutions.put(field.field(), field.resolution()));
        settings.locale = options.locale().orElse(null);
        settings.timeZone = options.timeZone().orElse(null);
        settings.fuzzyMaxEdits = record.fuzzyMaxEdits();
        settings.splitOnWhitespace = record.splitOnWhitespace();
        settings.autoGeneratePhraseQueries = record.autoGeneratePhraseQueries();
        return settings;
    }

    /** These settings as a record, as the search screen's view carries them (ADR 0143 §3). */
    public SearchParser toRecord() {
        return new SearchParser(
                options(),
                fuzzyMaxEdits,
                splitOnWhitespace,
                autoGeneratePhraseQueries,
                points.stream()
                        .map(point -> new SearchPoint(point.field(), point.bytes(), point.pointType()))
                        .toList());
    }

    /** A copy that can be changed without changing this one. */
    public ParserSettings copy() {
        ParserSettings copy = new ParserSettings(dateFields, points);
        copy.allowLeadingWildcard = allowLeadingWildcard;
        copy.phraseSlop = phraseSlop;
        copy.fuzzyPrefixLength = fuzzyPrefixLength;
        copy.enablePositionIncrements = enablePositionIncrements;
        copy.dateResolution = dateResolution;
        copy.locale = locale;
        copy.timeZone = timeZone;
        copy.fieldDateResolutions.putAll(fieldDateResolutions);
        copy.fuzzyMaxEdits = fuzzyMaxEdits;
        copy.splitOnWhitespace = splitOnWhitespace;
        copy.autoGeneratePhraseQueries = autoGeneratePhraseQueries;
        return copy;
    }

    /** The options both parsers take, as {@code startSearch} sends them. */
    public ParserOptions options() {
        return new ParserOptions(
                allowLeadingWildcard,
                phraseSlop,
                fuzzyPrefixLength,
                enablePositionIncrements,
                Optional.ofNullable(dateResolution),
                dateFields.stream()
                        .flatMap(field -> Stream.ofNullable(fieldDateResolutions.get(field))
                                .map(resolution -> new FieldDateResolution(field, resolution)))
                        .toList(),
                Optional.ofNullable(locale),
                Optional.ofNullable(timeZone));
    }

    public int fuzzyMaxEdits() {
        return fuzzyMaxEdits;
    }

    public boolean splitOnWhitespace() {
        return splitOnWhitespace;
    }

    public boolean autoGeneratePhraseQueries() {
        return autoGeneratePhraseQueries;
    }

    /** The point fields with a type, as {@code startSearch} takes them. */
    public List<PointField> pointFields() {
        return points.stream()
                .filter(point -> point.pointType() != null)
                .map(point -> new PointField(point.field(), point.pointType()))
                .toList();
    }

    /** The options that differ from Lucene's defaults, for the details panel; the classic ones only for the classic parser. */
    public List<Message> changed(boolean classic) {
        List<Message> changed = new ArrayList<>();
        if (allowLeadingWildcard) {
            changed.add(Messages.of("client-parser-leading-wildcards"));
        }
        if (phraseSlop != 0) {
            changed.add(Messages.of("client-parser-phrase-slop", Arg.number("slop", phraseSlop)));
        }
        if (classic && fuzzyMaxEdits != MAX_FUZZY_EDITS) {
            changed.add(Messages.of("client-parser-fuzzy-edits", Arg.number("edits", fuzzyMaxEdits)));
        }
        if (fuzzyPrefixLength != 0) {
            changed.add(Messages.of("client-parser-fuzzy-prefix", Arg.number("prefix", fuzzyPrefixLength)));
        }
        if (!enablePositionIncrements) {
            changed.add(Messages.of("client-parser-no-increments"));
        }
        if (classic && splitOnWhitespace) {
            changed.add(Messages.of("client-parser-split-whitespace"));
        }
        if (classic && autoGeneratePhraseQueries) {
            changed.add(Messages.of("client-parser-auto-phrases"));
        }
        if (dateResolution != null) {
            changed.add(Messages.of("client-parser-dates", Arg.text("resolution", dateResolution.name())));
        }
        options()
                .fieldDateResolutions()
                .forEach(field -> changed.add(Messages.of(
                        "client-parser-field-dates",
                        Arg.text("field", ControlChars.escape(field.field())),
                        Arg.text("resolution", field.resolution().name()))));
        if (locale != null) {
            changed.add(Messages.of("client-parser-locale", Arg.text("locale", ControlChars.escape(locale))));
        }
        if (timeZone != null) {
            changed.add(Messages.of("client-parser-zone", Arg.text("zone", ControlChars.escape(timeZone))));
        }
        return changed;
    }

    /** The point fields and their types, for the details panel, each a part. */
    public List<Message> pointsText() {
        if (points.isEmpty()) {
            return List.of(Messages.of("client-points-none"));
        }
        return points.stream()
                .map(point -> Messages.of(
                        "client-points-field",
                        Arg.text("field", ControlChars.escape(point.field())),
                        Arg.text("type", typeName(point.pointType()))))
                .toList();
    }

    public static String typeName(@Nullable PointType pointType) {
        return pointType == null ? "text" : pointType.name();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ParserSettings that
                && options().equals(that.options())
                && fuzzyMaxEdits == that.fuzzyMaxEdits
                && splitOnWhitespace == that.splitOnWhitespace
                && autoGeneratePhraseQueries == that.autoGeneratePhraseQueries
                && points.equals(that.points);
    }

    @Override
    public int hashCode() {
        return Objects.hash(options(), fuzzyMaxEdits, splitOnWhitespace, autoGeneratePhraseQueries, points);
    }
}
