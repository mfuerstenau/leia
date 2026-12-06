package io.github.mfuerstenau.leia.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The bundled languages, {@code en} and {@code de}, as leia.jar and leia-gui carry them (ADR 0155 §1). */
class BundledTest {

    private static final Path LOCALES = Path.of("src/main/resources/leia/locales");

    @Test
    void everyBundledFileParses() {
        assertThat(LocaleLoader.bundled().broken()).isEmpty();
    }

    @Test
    void theBundledLanguagesAreTheFoldersAndTheirAreasTheFiles() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(LOCALES)) {
            files.filter(f -> f.toString().endsWith(".ftl"))
                    .forEach(f -> found.add(LOCALES.relativize(f).toString().replace('\\', '/')));
        }
        List<String> expected = new ArrayList<>();
        for (String code : LocaleLoader.BUNDLED) {
            for (String area : LocaleLoader.AREAS) {
                expected.add(code + "/" + area + ".ftl");
            }
        }
        assertThat(found).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void enAndDeHaveTheSameKeysWithTheSameVariables() {
        Locales locales = LocaleLoader.bundled();
        assertThat(variables(locales, new Lang("de"))).isEqualTo(variables(locales, Lang.EN));
    }

    @Test
    void eachFileHoldsTheKeysOfItsAreaOnce() {
        for (String code : LocaleLoader.BUNDLED) {
            int keys = 0;
            for (String area : LocaleLoader.AREAS) {
                String path = "leia/locales/" + code + "/" + area + ".ftl";
                Locales file =
                        Locales.of(List.of(new LocaleFile("xx", Origin.BUNDLED, path, LocaleLoader.resource(path))));
                String prefix = switch (area) {
                    case "keys" -> "key-";
                    default -> area + "-";
                };
                assertThat(file.keys(new Lang("xx"))).as(path).allMatch(k -> k.startsWith(prefix));
                keys += file.keys(new Lang("xx")).size();
            }
            assertThat(LocaleLoader.bundled().keys(new Lang(code)))
                    .as("no key twice in %s", code)
                    .hasSize(keys);
        }
    }

    private static Map<String, List<String>> variables(Locales locales, Lang lang) {
        Map<String, List<String>> variables = new TreeMap<>();
        for (String key : locales.keys(lang)) {
            variables.put(key, locales.variables(lang, key));
        }
        return variables;
    }
}
