package io.github.mfuerstenau.leia.tui;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.i18n.Reason;
import io.github.mfuerstenau.leia.protocol.app.log.LogLevel;
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallResultKind;
import io.github.mfuerstenau.leia.protocol.app.values.PointEncoding;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.tui.text.Structures;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * Every key the TUI shows a text of is in English and German, and {@code tui.ftl} has no key that
 * nothing uses (ADR 0155). The keys are the literals {@code "tui-…"} and {@code "common-…"} of the
 * TUI's sources; a key built at runtime from a prefix, a literal ending in {@code -"}, is a family
 * that this test lists. A key of {@code common.ftl} is used if the TUI or the GUI ({@code
 * leia-egui/src}) uses it, since both show it.
 */
class TuiKeysTest {

    private static final Pattern KEY =
            Pattern.compile("\"((?:tui|common)-[a-z0-9]+(?:-[a-z0-9]+)*(?:\\.[a-z0-9-]+)?)\"");
    private static final Pattern PREFIX = Pattern.compile("\"((?:tui|common)-[a-z0-9-]*-)\"");
    private static final Pattern REFERENCE = Pattern.compile("\\{\\s*((?:tui|common)-[a-z0-9-]+)\\s*}");

    /** The keys built at runtime, by their prefix. */
    private static final Map<String, Supplier<Set<String>>> FAMILIES = Map.ofEntries(
            Map.entry("common-postings-", () -> family("common-postings-", IndexOptions.values(), IndexOptions.NONE)),
            Map.entry(
                    "common-doc-values-",
                    () -> family("common-doc-values-", DocValuesType.values(), DocValuesType.NONE)),
            Map.entry(
                    "common-vector-encoding-", () -> family("common-vector-encoding-", VectorEncoding.values(), null)),
            Map.entry(
                    "common-vector-similarity-",
                    () -> family("common-vector-similarity-", VectorSimilarity.values(), null)),
            Map.entry("common-place-", TuiKeysTest::places),
            Map.entry(
                    "common-commits-format-",
                    () -> Set.of(
                            "common-commits-format-postings",
                            "common-commits-format-doc-values",
                            "common-commits-format-knn-vectors")),
            Map.entry("common-number-", () -> family("common-number-", DocValuesNumber.values(), null)),
            Map.entry("common-point-", () -> family("common-point-", PointEncoding.values(), null)),
            Map.entry("common-log-level-", () -> family("common-log-level-", LogLevel.values(), null)),
            Map.entry("common-locale-problem-", () -> family("common-locale-problem-", Reason.values(), null)),
            Map.entry(
                    "common-install-result-",
                    () -> family("common-install-result-", InstallResultKind.values(), null)));

    /** The places: the TUI's screens and the GUI's sidebar, each named once for both. */
    private static Set<String> places() {
        Set<String> keys = new TreeSet<>();
        for (String place : List.of(
                "open",
                "overview",
                "terms",
                "documents",
                "search",
                "commits",
                "check",
                "analysis",
                "converter",
                "runtimes",
                "jars",
                "log")) {
            keys.add("common-place-" + place);
        }
        return keys;
    }

    /** The keys of an enum's values but {@code none}, as {@link Structures#name} makes them. */
    private static Set<String> family(String prefix, Enum<?>[] values, @Nullable Enum<?> none) {
        Set<String> keys = new TreeSet<>();
        for (Enum<?> value : values) {
            if (value != none) {
                keys.add(prefix + Structures.name(value));
            }
        }
        return keys;
    }

    private final Locales bundled = LocaleLoader.bundled();

    @Test
    void everyKeyTheTuiUsesIsInEnglishAndGerman() {
        Set<String> used = used(tuiSources());

        assertThat(used).isNotEmpty();
        assertThat(bundled.keys(Lang.EN)).containsAll(used);
        assertThat(bundled.keys(new Lang("de"))).containsAll(used);
    }

    @Test
    void everyKeyBuiltAtRuntimeIsOfAFamily() {
        assertThat(FAMILIES.keySet()).containsAll(matches(PREFIX, tuiSources()));
    }

    @Test
    void everyKeyOfEnglishIsUsed() {
        Set<String> used = used(tuiSources() + guiSources());
        used.addAll(matches(REFERENCE, file("en/tui.ftl") + file("en/common.ftl")));

        Set<String> unused = new TreeSet<>(bundled.keys(Lang.EN));
        unused.removeIf(key -> !key.startsWith("tui-") && !key.startsWith("common-"));
        unused.removeAll(used);

        assertThat(unused)
                .as("keys of tui.ftl and common.ftl that nothing uses")
                .isEmpty();
    }

    @Test
    void germanHasNoKeyThatEnglishLacks() {
        Set<String> german = new TreeSet<>(bundled.keys(new Lang("de")));
        german.removeIf(key -> !key.startsWith("tui-") && !key.startsWith("common-"));
        german.removeAll(bundled.keys(Lang.EN));

        assertThat(german).as("keys of de that en lacks").isEmpty();
    }

    @Test
    void germanHasEveryKeyOfEnglish() {
        Set<String> english = new TreeSet<>(bundled.keys(Lang.EN));
        english.removeIf(key -> !key.startsWith("tui-") && !key.startsWith("common-"));
        english.removeAll(bundled.keys(new Lang("de")));

        assertThat(english).as("keys of en, attributes included, that de lacks").isEmpty();
    }

    private static Set<String> used(String sources) {
        Set<String> keys = new TreeSet<>(matches(KEY, sources));
        for (String prefix : matches(PREFIX, sources)) {
            Supplier<Set<String>> family = FAMILIES.get(prefix);
            if (family != null) {
                keys.addAll(family.get());
            }
        }
        return keys;
    }

    private static String file(String path) {
        try (InputStream in = TuiKeysTest.class.getClassLoader().getResourceAsStream("leia/locales/" + path)) {
            assertThat(in).as(path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String tuiSources() {
        return sources(Path.of("src/main/java"), ".java");
    }

    /** The GUI's sources, beside this module in the repository; none where it isn't. */
    private static String guiSources() {
        Path gui = Path.of("../leia-egui/src");
        return Files.isDirectory(gui) ? sources(gui, ".rs") : "";
    }

    private static String sources(Path root, String suffix) {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(file -> file.toString().endsWith(suffix)).sorted().forEach(file -> {
                try {
                    text.append(Files.readString(file, StandardCharsets.UTF_8)).append('\n');
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return text.toString();
    }

    private static Set<String> matches(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }
}
