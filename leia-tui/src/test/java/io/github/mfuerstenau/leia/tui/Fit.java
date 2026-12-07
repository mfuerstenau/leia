package io.github.mfuerstenau.leia.tui;

import dev.tamboui.text.CharWidth;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Finds the words that a screen of a given size cuts off (ADR 0155, the TUI's fit in every language).
 *
 * <p>The vocabulary is every word of the language's own files, {@code tui.ftl}, {@code common.ftl},
 * {@code client.ftl} and {@code keys.ftl}, and what a test adds for its scene's data. A token on the
 * screen is <em>cut</em> when it is no word of the vocabulary but the beginning of one: a label that
 * a fixed column pads and cuts, a title a border hides the end of, a line past the screen's edge. A
 * token that ends in {@code …} is shortened on purpose and no cut. A word that is cut exactly where
 * it turns into another word is not found; the callers' checks of the footer's lines and of the
 * labels' columns find those.
 */
public final class Fit {

    private static final Pattern WORD = Pattern.compile("\\p{L}+");
    private static final Pattern TOKEN = Pattern.compile("\\p{L}+…?");
    private static final Pattern COMMENT = Pattern.compile("(?m)^\\s*#.*$");
    private static final Pattern KEY_OF_MESSAGE = Pattern.compile("(?m)^-?[a-zA-Z][a-zA-Z0-9_-]*\\s*=");
    private static final Pattern ATTRIBUTE = Pattern.compile("(?m)^\\s+\\.[a-zA-Z][a-zA-Z0-9_-]*\\s*=");
    private static final Pattern VARIABLE = Pattern.compile("\\$[a-zA-Z][a-zA-Z0-9_-]*");
    private static final Pattern REFERENCE = Pattern.compile("\\{\\s*-?[a-z][a-zA-Z0-9_.-]*\\s*\\}");

    /** What is no prose: a URL and an option's name, whose parts no language's words begin. */
    private static final Pattern NOT_PROSE = Pattern.compile("https?://\\S+|--[a-z][a-z-]*");

    private static final int MIN_TOKEN = 3;

    private static final Map<String, Set<String>> VOCABULARY = new HashMap<>();

    private Fit() {}

    /** A word that a screen cut, with the row it is on and that row's text. */
    public record Cut(String token, int row, String line) {
        @Override
        public String toString() {
            return "'" + token + "' on row " + row + ": " + line.stripTrailing();
        }
    }

    /** The words of {@code lang}'s own files, lowercased. */
    public static synchronized Set<String> vocabulary(Lang lang) {
        return VOCABULARY.computeIfAbsent(lang.code(), code -> {
            Set<String> words = new HashSet<>();
            for (String area : List.of("tui", "common", "client", "keys")) {
                String text = read("/leia/locales/" + code + "/" + area + ".ftl");
                text = COMMENT.matcher(text).replaceAll("");
                text = KEY_OF_MESSAGE.matcher(text).replaceAll("");
                text = ATTRIBUTE.matcher(text).replaceAll("");
                text = VARIABLE.matcher(text).replaceAll("");
                text = REFERENCE.matcher(text).replaceAll("");
                Matcher matcher = WORD.matcher(text);
                while (matcher.find()) {
                    words.add(matcher.group().toLowerCase(Locale.ROOT));
                }
            }
            return Set.copyOf(words);
        });
    }

    private static String read(String resource) {
        try (InputStream in = Fit.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("no " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The words of {@code screen} that are cut, by {@code vocabulary} and {@code extra}, the words of the
     * scene's data, such as a field's name.
     */
    public static List<Cut> cuts(String screen, Set<String> vocabulary, Set<String> extra) {
        return cuts(screen, null, vocabulary, extra);
    }

    /**
     * As {@link #cuts(String, Set, Set)} for a screen with a popup over {@code base}, the screen without
     * it: a word that the popup covers is no cut, if {@code base} shows it whole at the same place.
     */
    public static List<Cut> cuts(String screen, @Nullable String base, Set<String> vocabulary, Set<String> extra) {
        String[] baseRows = base == null ? new String[0] : base.split("\n", -1);
        List<Cut> cuts = new ArrayList<>();
        String[] rows = screen.split("\n", -1);
        for (int y = 0; y < rows.length; y++) {
            Matcher matcher = TOKEN.matcher(NOT_PROSE
                    .matcher(rows[y])
                    .replaceAll(m -> " ".repeat(m.group().length())));
            while (matcher.find()) {
                String token = matcher.group();
                if (token.endsWith("…")) {
                    continue;
                }
                String lower = token.toLowerCase(Locale.ROOT);
                if (token.length() < MIN_TOKEN || vocabulary.contains(lower) || extra.contains(lower)) {
                    continue;
                }
                if ((beginsAWord(lower, vocabulary) || beginsAWord(lower, extra))
                        && !coveredByAPopup(token, matcher.start(), y < baseRows.length ? baseRows[y] : "")) {
                    cuts.add(new Cut(token, y + 1, rows[y]));
                }
            }
        }
        return cuts;
    }

    /** Whether {@code base} has {@code token} at {@code column} and goes on with a letter: the popup cut it. */
    private static boolean coveredByAPopup(String token, int column, String base) {
        int end = column + token.length();
        return base.regionMatches(column, token, 0, token.length())
                && end < base.length()
                && Character.isLetter(base.charAt(end));
    }

    private static boolean beginsAWord(String token, Set<String> words) {
        for (String word : words) {
            if (word.length() > token.length() && word.startsWith(token)) {
                return true;
            }
        }
        return false;
    }

    /** The cuts of {@code screen} in {@code lang}, with the words of the scene's data in {@code data}. */
    public static List<Cut> cuts(String screen, Lang lang, String... data) {
        return cuts(screen, null, lang, data);
    }

    /** As {@link #cuts(String, Lang, String...)} for a screen with a popup over {@code base}. */
    public static List<Cut> cuts(String screen, @Nullable String base, Lang lang, String... data) {
        Set<String> extra = new HashSet<>();
        for (String text : data) {
            Matcher matcher = WORD.matcher(text);
            while (matcher.find()) {
                extra.add(matcher.group().toLowerCase(Locale.ROOT));
            }
        }
        return cuts(screen, base, vocabulary(lang), extra);
    }

    /** The lines that {@code keys} takes as the footer at {@code width} columns. */
    public static int footerLines(Keys keys, int width) {
        return KeyLegend.lines(keys, width).size();
    }

    /** The widest entry of {@code keys}' footer: an entry wider than the screen is cut. */
    public static int widestFooterEntry(Keys keys) {
        int widest = 0;
        for (Keys.Section section : keys.footer()) {
            for (Keys.Key key : section.keys()) {
                widest = Math.max(widest, 1 + CharWidth.of(key.text()));
            }
        }
        return widest;
    }
}
