package io.github.mfuerstenau.leia.i18n;

import java.util.List;
import java.util.Optional;

/**
 * The translator into one language (ADR 0155 §4): immutable and cheap to copy, and passed explicitly,
 * never kept in a global, so that parallel tests can run in different languages. A key is looked up in
 * the language, then in English.
 */
public final class Tr {

    private final Locales locales;
    private final Lang lang;
    private final Format format;
    private final Renderer renderer;

    Tr(Locales locales, Lang lang) {
        this.locales = locales;
        this.lang = lang;
        this.format = locales.format(lang);
        this.renderer = new Renderer(locales, lang, format);
    }

    /** The language. */
    public Lang lang() {
        return lang;
    }

    /** The language's name in itself, such as {@code Deutsch}, else its code (ADR 0155 §8). */
    public String languageName() {
        return locales.nativeName(lang);
    }

    /** The translator into another language, over the same languages loaded. */
    public Tr withLang(Lang other) {
        return new Tr(locales, other);
    }

    /**
     * The key's text, {@code id} or {@code id.attribute}. A key that English lacks too fails an assertion,
     * which the tests turn on, and gives the key itself.
     */
    public String t(String key, Arg... args) {
        Optional<String> text = render(key, List.of(args));
        assert text.isPresent() : "no text for the key " + key;
        return text.orElse(key);
    }

    /** Whether the language or English has the key. */
    public boolean has(String key) {
        return render(key, List.of()).isPresent();
    }

    /**
     * A message that leia put into a view (ADR 0155 §6): the key's text in the language, else in English,
     * else the fallback. Never throws.
     */
    public String notice(String key, List<Arg> args, String fallback) {
        try {
            return render(key, args).orElse(fallback);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** An integer, in the language's groups of 3 digits, such as {@code 1,204,553}. */
    public String count(long number) {
        return format.count(number);
    }

    /** A size in bytes, such as {@code 4.2 MiB}. */
    public String size(long bytes) {
        return format.size(bytes);
    }

    /** A time, in milliseconds since the epoch, in UTC by the language's date pattern. */
    public String date(long millis) {
        return format.date(millis);
    }

    /**
     * A key combination with the language's names of the keys, such as {@code Strg+Umschalt+A} for
     * {@code Ctrl+Shift+A}, or {@code Bild↑/Bild↓ Pos1} for {@code PgUp/PgDn Home}: split at {@code +},
     * {@code /} and spaces, which stay, each name looked up as {@code key-<name in lower case>}, else
     * kept. A {@code +} or {@code /} that starts a name is the name.
     */
    public String keys(String combination) {
        StringBuilder text = new StringBuilder();
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < combination.length(); i++) {
            char c = combination.charAt(i);
            if ((c == '+' || c == '/' || c == ' ') && !name.isEmpty()) {
                text.append(keyName(name.toString())).append(c);
                name.setLength(0);
            } else if (c == ' ') {
                text.append(c);
            } else {
                name.append(c);
            }
        }
        if (!name.isEmpty()) {
            text.append(keyName(name.toString()));
        }
        return text.toString();
    }

    private String keyName(String name) {
        StringBuilder id = new StringBuilder("key-");
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            id.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return render(id.toString(), List.of()).orElse(name);
    }

    /** The key's text, or empty if neither the language nor English has it. */
    Optional<String> render(String key, List<Arg> args) {
        return renderer.render(key, args);
    }
}
