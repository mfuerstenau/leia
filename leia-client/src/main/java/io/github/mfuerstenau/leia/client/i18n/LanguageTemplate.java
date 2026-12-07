package io.github.mfuerstenau.leia.client.i18n;

import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The template of a new language (ADR 0155 §8): leia's English files, written into {@code
 * locales/<code>/} of the user's config folder to translate from, with the language's name set to its
 * code. A bundled language takes no template: an override holds only the messages it changes, so that
 * leia's later fixes still show.
 */
public final class LanguageTemplate {

    /** A folder of {@code locales/}, as {@link LocaleLoader} reads it. */
    private static final Pattern CODE = Pattern.compile("[a-z]{2,3}");

    private static final String NAME_LINE = "language-name = English\n";

    /** What the template's {@code language.ftl} says in place of English's name. */
    private static final String NAME_COMMENT = """
            # The language's own name, as its speakers write it, such as Français; then how it writes
            # numbers and dates, and its plural rule, CLDR's for the language, in the syntax of its chart.
            """;

    private LanguageTemplate() {}

    /** Why no template was written. */
    public enum Problem {
        /** The code isn't 2 or 3 lower-case letters, the name of a folder of {@code locales/}. */
        BAD_CODE,
        /** The code is a bundled language's, which a user's file overrides message by message. */
        BUNDLED,
        /** The language's folder already holds {@code .ftl} files, which the template would replace. */
        NOT_EMPTY,
        /** There is no user config folder that can be written or created. */
        NO_FOLDER,
        /** A file couldn't be written; what was written is removed. */
        FAILED,
    }

    /** The outcome of {@link #write}. */
    public sealed interface Outcome {

        /**
         * The template is written.
         *
         * @param folder the language's folder
         * @param files its files, in the order of the areas
         */
        record Written(Path folder, List<Path> files) implements Outcome {}

        /**
         * Nothing is written.
         *
         * @param problem why
         * @param detail the code, the folder for {@code NOT_EMPTY}, or the error for {@code FAILED}
         */
        record Refused(Problem problem, String detail) implements Outcome {}
    }

    /**
     * Writes the template of {@code code} into {@code locales/<code>/} of {@code configDir}, the user's
     * config folder to write into; null if there is none.
     */
    public static Outcome write(@Nullable Path configDir, String code) {
        if (!CODE.matcher(code).matches()) {
            return new Outcome.Refused(Problem.BAD_CODE, code);
        }
        if (LocaleLoader.bundledCodes().contains(code)) {
            return new Outcome.Refused(Problem.BUNDLED, code);
        }
        if (configDir == null) {
            return new Outcome.Refused(Problem.NO_FOLDER, code);
        }
        Path folder = configDir.resolve("locales").resolve(code);
        if (holdsFtl(folder)) {
            return new Outcome.Refused(Problem.NOT_EMPTY, folder.toString());
        }
        boolean existed = Files.isDirectory(folder);
        List<Path> written = new ArrayList<>();
        try {
            Files.createDirectories(folder);
            for (Map.Entry<String, String> area :
                    LocaleLoader.bundledTexts("en").entrySet()) {
                Path file = folder.resolve(area.getKey() + ".ftl");
                String text = area.getKey().equals("language") ? named(area.getValue(), code) : area.getValue();
                Files.writeString(file, text, StandardCharsets.UTF_8);
                written.add(file);
            }
            return new Outcome.Written(folder, List.copyOf(written));
        } catch (IOException e) {
            removeQuietly(written, existed ? null : folder);
            return new Outcome.Refused(Problem.FAILED, String.valueOf(e));
        }
    }

    /** English's {@code language.ftl}, its name the code, with a word on what to set. */
    static String named(String language, String code) {
        if (!language.contains(NAME_LINE)) {
            throw new IllegalStateException("English's language.ftl names no language-name");
        }
        return language.replace(NAME_LINE, NAME_COMMENT + "language-name = " + code + "\n");
    }

    private static boolean holdsFtl(Path folder) {
        if (!Files.isDirectory(folder)) {
            return false;
        }
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.anyMatch(f -> f.getFileName().toString().endsWith(".ftl"));
        } catch (IOException e) {
            // A folder that can't be listed is no folder to write into either.
            return true;
        }
    }

    private static void removeQuietly(List<Path> files, @Nullable Path folder) {
        try {
            for (Path file : files) {
                Files.deleteIfExists(file);
            }
            if (folder != null) {
                Files.deleteIfExists(folder);
            }
        } catch (IOException _) {
            // What is left is named by the failure; nothing else to do.
        }
    }
}
