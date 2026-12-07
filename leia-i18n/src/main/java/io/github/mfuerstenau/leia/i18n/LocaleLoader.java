package io.github.mfuerstenau.leia.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Loads the languages: leia's own from leia.jar, and the user's and the system's from {@code locales/} of
 * the config folders, which add a language or override a bundled one message by message (ADR 0155 §8).
 */
public final class LocaleLoader {

    /** The bundled languages, which leia.jar and leia-gui carry. */
    static final List<String> BUNDLED = List.of("en", "de");

    /** The files of a bundled language, one per area. */
    static final List<String> AREAS = List.of("common", "tui", "gui", "client", "keys", "language");

    private static final java.util.regex.Pattern CODE = java.util.regex.Pattern.compile("[a-z]{2,3}");

    private LocaleLoader() {}

    /** The bundled languages alone. */
    public static Locales bundled() {
        return Locales.of(bundledFiles());
    }

    /**
     * The bundled languages and those of the config folders, in the order given, the user's before the
     * system's: {@code <folder>/locales/<code>/*.ftl}, each folder's files by name. A message of an
     * earlier file wins.
     */
    public static Locales load(List<ConfigFolder> folders) {
        List<LocaleFile> files = new ArrayList<>();
        List<BrokenFile> broken = new ArrayList<>();
        for (ConfigFolder folder : folders) {
            read(folder, files, broken);
        }
        files.addAll(bundledFiles());
        return Locales.of(files, broken);
    }

    /** The codes of the bundled languages, which a user's folder overrides but never replaces. */
    public static List<String> bundledCodes() {
        return BUNDLED;
    }

    /**
     * A bundled language's files by area, in the order of {@link #AREAS}: the texts that a template of
     * a new language starts from (ADR 0155 §8).
     *
     * @throws IllegalArgumentException if {@code code} is no bundled language's
     */
    public static Map<String, String> bundledTexts(String code) {
        if (!BUNDLED.contains(code)) {
            throw new IllegalArgumentException("No bundled language: " + code);
        }
        Map<String, String> texts = new LinkedHashMap<>();
        for (String area : AREAS) {
            texts.put(area, resource("leia/locales/" + code + "/" + area + ".ftl"));
        }
        return Collections.unmodifiableMap(texts);
    }

    private static List<LocaleFile> bundledFiles() {
        List<LocaleFile> files = new ArrayList<>();
        for (String code : BUNDLED) {
            for (String area : AREAS) {
                String path = "leia/locales/" + code + "/" + area + ".ftl";
                files.add(new LocaleFile(code, Origin.BUNDLED, path, resource(path)));
            }
        }
        return files;
    }

    /** A bundled file's text; one missing is a build that lost it. */
    static String resource(String path) {
        try (InputStream in = LocaleLoader.class.getResourceAsStream("/" + path)) {
            if (in == null) {
                throw new IllegalStateException("leia's bundled " + path + " is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void read(ConfigFolder folder, List<LocaleFile> files, List<BrokenFile> broken) {
        Path locales = folder.path().resolve("locales");
        if (!Files.isDirectory(locales)) {
            return;
        }
        for (Path language : list(locales, Files::isDirectory, folder, broken)) {
            String code = language.getFileName().toString();
            if (!CODE.matcher(code).matches()) {
                broken.add(new BrokenFile(language.toString(), code, folder.origin(), 0, Reason.BAD_CODE));
                continue;
            }
            for (Path file : list(
                    language,
                    f -> Files.isRegularFile(f) && f.getFileName().toString().endsWith(".ftl"),
                    folder,
                    broken)) {
                try {
                    String text = StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(Files.readAllBytes(file)))
                            .toString();
                    files.add(new LocaleFile(code, folder.origin(), file.toString(), text));
                } catch (CharacterCodingException e) {
                    broken.add(new BrokenFile(file.toString(), code, folder.origin(), 0, Reason.UNREADABLE));
                } catch (IOException e) {
                    broken.add(new BrokenFile(file.toString(), code, folder.origin(), 0, Reason.UNREADABLE));
                }
            }
        }
    }

    private static List<Path> list(
            Path folder, java.util.function.Predicate<Path> filter, ConfigFolder config, List<BrokenFile> broken) {
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.filter(filter)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            broken.add(new BrokenFile(
                    folder.toString(), folder.getFileName().toString(), config.origin(), 0, Reason.UNREADABLE));
            return List.of();
        }
    }
}
