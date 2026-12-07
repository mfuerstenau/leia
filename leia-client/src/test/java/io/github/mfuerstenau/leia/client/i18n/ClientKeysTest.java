package io.github.mfuerstenau.leia.client.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every key the client puts into a message is in English and German, and {@code client.ftl} has no
 * key that nothing uses (ADR 0155 §6). The keys are the literals {@code "client-…"} of the client's
 * sources; a key built at runtime from a prefix, a literal ending in {@code -"}, is a family that
 * this test lists.
 */
class ClientKeysTest {

    private static final Pattern KEY = Pattern.compile("\"(client-[a-z0-9]+(?:-[a-z0-9]+)*)\"");
    private static final Pattern PREFIX = Pattern.compile("\"(client-[a-z0-9-]*-)\"");
    private static final Pattern REFERENCE = Pattern.compile("\\{\\s*(client-[a-z0-9-]+)\\s*}");

    /** The keys built at runtime, by their prefix. */
    private static final Map<String, Supplier<Set<String>>> FAMILIES = Map.of(
            "client-error-",
            () -> new TreeSet<>(
                    Arrays.stream(ErrorCode.values()).map(Errors::headlineKey).toList()));

    private final Locales bundled = LocaleLoader.bundled();

    @Test
    void everyKeyTheClientUsesIsInEnglishAndGerman() {
        Set<String> used = used();

        assertThat(used).isNotEmpty();
        assertThat(bundled.keys(Lang.EN)).containsAll(used);
        assertThat(bundled.keys(new Lang("de"))).containsAll(used);
    }

    @Test
    void everyKeyBuiltAtRuntimeIsOfAFamily() {
        assertThat(FAMILIES.keySet()).containsAll(prefixes());
    }

    @Test
    void everyClientKeyOfEnglishIsUsed() {
        Set<String> used = used();
        used.addAll(referenced());

        Set<String> unused = new TreeSet<>(bundled.keys(Lang.EN));
        unused.removeIf(key -> !key.startsWith("client-"));
        unused.removeAll(used);

        assertThat(unused).as("keys of client.ftl that nothing uses").isEmpty();
    }

    private static Set<String> used() {
        Set<String> keys = new TreeSet<>(matches(KEY, sources()));
        for (String prefix : prefixes()) {
            Supplier<Set<String>> family = FAMILIES.get(prefix);
            if (family != null) {
                keys.addAll(family.get());
            }
        }
        return keys;
    }

    private static Set<String> prefixes() {
        return matches(PREFIX, sources());
    }

    private static Set<String> referenced() {
        try (InputStream in = ClientKeysTest.class.getClassLoader().getResourceAsStream("leia/locales/en/client.ftl")) {
            assertThat(in).isNotNull();
            return matches(REFERENCE, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sources() {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            files.filter(file -> file.toString().endsWith(".java")).sorted().forEach(file -> {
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
