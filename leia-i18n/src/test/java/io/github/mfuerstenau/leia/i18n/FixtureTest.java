package io.github.mfuerstenau.leia.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The shared fixture, {@code i18n/i18n-cases.json}, which leia-egui's tests read too: the specification
 * of both parsers of leia's Fluent subset (ADR 0155 §3).
 */
class FixtureTest {

    private static final Lang XX = new Lang("xx");
    private static final JsonNode CASES = JsonMapper.builder().build().readTree(text("i18n-cases.json"));

    static Stream<Named<JsonNode>> parse() {
        return cases("parse", "name");
    }

    static Stream<Named<JsonNode>> format() {
        return cases("format", "name");
    }

    static Stream<Named<JsonNode>> plural() {
        return cases("plural", "file");
    }

    static Stream<Named<JsonNode>> units() {
        return CASES.get("units").values().stream()
                .map(c -> Named.of(
                        c.get("lang").asString() + " "
                                + c.properties().stream()
                                        .filter(e -> !e.getKey().equals("lang")
                                                && !e.getKey().equals("text"))
                                        .map(e ->
                                                e.getKey() + " " + e.getValue().asString())
                                        .findFirst()
                                        .orElseThrow(),
                        c));
    }

    @ParameterizedTest
    @MethodSource
    void parse(JsonNode c) {
        String source =
                c.has("file") ? text(c.get("file").asString()) : c.get("source").asString();
        Locales locales = Locales.of(List.of(new LocaleFile("xx", Origin.BUNDLED, "case.ftl", source)));
        if (c.has("broken")) {
            JsonNode broken = c.get("broken");
            assertThat(locales.broken())
                    .containsExactly(new BrokenFile(
                            "case.ftl",
                            "xx",
                            Origin.BUNDLED,
                            broken.get("line").asInt(),
                            Reason.valueOf(broken.get("reason").asString())));
        } else {
            assertThat(locales.broken()).isEmpty();
            Tr tr = locales.tr(XX);
            Map<String, String> actual = new TreeMap<>();
            for (String key : locales.keys(XX)) {
                actual.put(key, tr.render(key, List.of()).orElseThrow());
            }
            Map<String, String> expected = new TreeMap<>();
            c.get("messages")
                    .properties()
                    .forEach(e -> expected.put(e.getKey(), e.getValue().asString()));
            assertThat(actual).isEqualTo(expected);
        }
    }

    @ParameterizedTest
    @MethodSource
    void format(JsonNode c) {
        List<LocaleFile> files = new ArrayList<>();
        c.get("languages")
                .properties()
                .forEach(language -> language.getValue()
                        .values()
                        .forEach(file -> files.add(new LocaleFile(
                                language.getKey(), Origin.BUNDLED, file.asString(), text(file.asString())))));
        Locales locales = Locales.of(files);
        assertThat(locales.broken()).isEmpty();
        List<Arg> args = c.get("args").values().stream()
                .map(a -> new Arg(
                        a.get("name").asString(),
                        ArgKind.valueOf(a.get("kind").asString()),
                        a.get("value").asString()))
                .toList();
        JsonNode text = c.get("text");
        assertThat(locales.tr(new Lang(c.get("lang").asString()))
                        .render(c.get("key").asString(), args))
                .isEqualTo(text.isNull() ? java.util.Optional.empty() : java.util.Optional.of(text.asString()));
    }

    @ParameterizedTest
    @MethodSource
    void plural(JsonNode c) {
        Locales locales = Locales.of(List.of(new LocaleFile(
                "xx", Origin.BUNDLED, "case.ftl", text(c.get("file").asString()))));
        assertThat(locales.broken()).isEmpty();
        PluralRules rules = locales.plural(XX);
        SoftAssertions softly = new SoftAssertions();
        c.get("categories")
                .properties()
                .forEach(category -> category.getValue()
                        .values()
                        .forEach(n -> softly.assertThat(rules.category(n.asLong()))
                                .as("%d", n.asLong())
                                .isEqualTo(category.getKey())));
        c.get("large")
                .properties()
                .forEach(e -> softly.assertThat(rules.category(Long.parseLong(e.getKey())))
                        .as(e.getKey())
                        .isEqualTo(e.getValue().asString()));
        softly.assertAll();
    }

    @ParameterizedTest
    @MethodSource
    void units(JsonNode c) {
        Tr tr = LocaleLoader.bundled().tr(new Lang(c.get("lang").asString()));
        String actual;
        if (c.has("count")) {
            actual = tr.count(c.get("count").asLong());
        } else if (c.has("size")) {
            actual = tr.size(c.get("size").asLong());
        } else if (c.has("date")) {
            actual = tr.date(c.get("date").asLong());
        } else {
            actual = tr.keys(c.get("keys").asString());
        }
        assertThat(actual).isEqualTo(c.get("text").asString());
    }

    private static Stream<Named<JsonNode>> cases(String section, String name) {
        return CASES.get(section).values().stream()
                .map(c -> Named.of(c.get(name).asString(), c));
    }

    static String text(String file) {
        try (InputStream in = Objects.requireNonNull(FixtureTest.class.getResourceAsStream("/i18n/" + file), file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
