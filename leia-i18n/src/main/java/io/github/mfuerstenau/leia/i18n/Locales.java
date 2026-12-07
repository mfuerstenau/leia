package io.github.mfuerstenau.leia.i18n;

import io.github.mfuerstenau.leia.i18n.Ftl.Element;
import io.github.mfuerstenau.leia.i18n.Ftl.Expression;
import io.github.mfuerstenau.leia.i18n.Ftl.Message;
import io.github.mfuerstenau.leia.i18n.Ftl.Nested;
import io.github.mfuerstenau.leia.i18n.Ftl.Pattern;
import io.github.mfuerstenau.leia.i18n.Ftl.Placeable;
import io.github.mfuerstenau.leia.i18n.Ftl.Resource;
import io.github.mfuerstenau.leia.i18n.Ftl.Select;
import io.github.mfuerstenau.leia.i18n.Ftl.Term;
import io.github.mfuerstenau.leia.i18n.Ftl.VariableReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Variant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * The languages loaded, each its files merged message by message, and the files left out (ADR 0155 §8).
 * Immutable, and shared by every {@link Tr} made from it.
 */
public final class Locales {

    /** A language's messages and terms, the first definition of each id winning, and its plural rule. */
    private record Language(Map<String, Message> messages, Map<String, Term> terms, PluralRules plural) {}

    private static final Comparator<BrokenFile> BROKEN_ORDER =
            Comparator.comparing(BrokenFile::origin).thenComparing(BrokenFile::path);

    private final Map<String, Language> languages;
    private final List<BrokenFile> broken;
    private final List<LocaleFile> userFiles;
    private final Map<String, Set<Origin>> origins;

    private Locales(
            Map<String, Language> languages,
            List<BrokenFile> broken,
            List<LocaleFile> userFiles,
            Map<String, Set<Origin>> origins) {
        this.languages = languages;
        this.broken = broken;
        this.userFiles = userFiles;
        this.origins = origins;
    }

    /**
     * The languages of the files, each file parsed and merged into its language in the order given: a
     * message, or a term, of an earlier file wins over one of the same id in a later file. A file that is
     * broken is left out whole; a language of broken files alone isn't one.
     */
    public static Locales of(List<LocaleFile> files) {
        return of(files, List.of());
    }

    static Locales of(List<LocaleFile> files, List<BrokenFile> alreadyBroken) {
        Map<String, Map<String, Message>> messages = new TreeMap<>();
        Map<String, Map<String, Term>> terms = new TreeMap<>();
        List<BrokenFile> broken = new ArrayList<>(alreadyBroken);
        List<LocaleFile> userFiles = new ArrayList<>();
        Map<String, Set<Origin>> origins = new TreeMap<>();
        for (LocaleFile file : files) {
            Resource resource;
            try {
                resource = FtlParser.parse(file.text());
            } catch (FtlException e) {
                broken.add(new BrokenFile(file.path(), file.code(), file.origin(), e.line(), e.reason()));
                continue;
            }
            Map<String, Message> languageMessages = messages.computeIfAbsent(file.code(), c -> new LinkedHashMap<>());
            resource.messages().forEach(languageMessages::putIfAbsent);
            Map<String, Term> languageTerms = terms.computeIfAbsent(file.code(), c -> new LinkedHashMap<>());
            resource.terms().forEach(languageTerms::putIfAbsent);
            if (file.origin() != Origin.BUNDLED) {
                userFiles.add(file);
            }
            origins.computeIfAbsent(file.code(), c -> EnumSet.noneOf(Origin.class))
                    .add(file.origin());
        }
        Map<String, Language> languages = new TreeMap<>();
        messages.forEach((code, languageMessages) -> languages.put(
                code,
                new Language(
                        Map.copyOf(languageMessages),
                        Map.copyOf(terms.getOrDefault(code, Map.of())),
                        plural(languageMessages))));
        broken.sort(BROKEN_ORDER);
        Map<String, Set<Origin>> originsOf = new TreeMap<>();
        origins.forEach((code, set) -> originsOf.put(code, Collections.unmodifiableSet(set)));
        return new Locales(languages, List.copyOf(broken), List.copyOf(userFiles), Map.copyOf(originsOf));
    }

    /** A language's own plural rule, never English's: without one, it knows other alone (ADR 0155 §5). */
    private static PluralRules plural(Map<String, Message> messages) {
        Map<String, String> rules = new LinkedHashMap<>();
        for (String category : PluralRules.CATEGORIES) {
            Message message = messages.get(FtlParser.PLURAL_PREFIX + category);
            Pattern value = message == null ? null : message.value();
            String rule = value == null ? null : Subset.text(value);
            if (rule != null) {
                rules.put(category, rule);
            }
        }
        return rules.isEmpty() ? PluralRules.NONE : PluralRules.of(rules);
    }

    /** The languages, by their codes. */
    public List<Lang> languages() {
        return languages.keySet().stream().map(Lang::new).toList();
    }

    /** The language of a tag, by its primary subtag, if there is one: {@code de} for {@code de-AT}. */
    public Optional<Lang> parse(String tag) {
        String code = Lang.primary(tag);
        return languages.containsKey(code) ? Optional.of(new Lang(code)) : Optional.empty();
    }

    /** The language's name in itself, {@code language-name} of its own files, else its code. */
    public String nativeName(Lang lang) {
        String name = setting(lang.code(), "language-name");
        return name == null ? lang.code() : name;
    }

    /** The files left out, the user's first, then the system's, then the bundled ones, each by path. */
    public List<BrokenFile> broken() {
        return broken;
    }

    /** The user's and the system's files that were read, for the GUI, which doesn't read the folders. */
    public List<LocaleFile> userFiles() {
        return userFiles;
    }

    /**
     * Where the language's files that parsed come from, in the order user, system, bundled; none for
     * a language that isn't loaded.
     */
    public Set<Origin> origins(Lang lang) {
        return origins.getOrDefault(lang.code(), Set.of());
    }

    /** The translator into a language; one that isn't loaded falls back to English throughout. */
    public Tr tr(Lang lang) {
        return new Tr(this, lang);
    }

    /** How the language writes numbers and dates: its own setting, else English's, else the built-in. */
    Format format(Lang lang) {
        return new Format(
                setting(lang, "language-group-separator", Format.BUILT_IN.group()),
                setting(lang, "language-decimal-separator", Format.BUILT_IN.decimal()),
                setting(lang, "language-date-pattern", Format.BUILT_IN.datePattern()));
    }

    private String setting(Lang lang, String id, String builtIn) {
        String value = setting(lang.code(), id);
        if (value == null) {
            value = setting(Lang.EN.code(), id);
        }
        return value == null ? builtIn : value;
    }

    private @Nullable String setting(String code, String id) {
        Message message = messages(code).get(id);
        if (message == null || message.value() == null) {
            return null;
        }
        return new Renderer(this, new Lang(code), Format.BUILT_IN)
                .render(id, List.of())
                .orElse(null);
    }

    Map<String, Message> messages(String code) {
        Language language = languages.get(code);
        return language == null ? Map.of() : language.messages();
    }

    Map<String, Term> terms(String code) {
        Language language = languages.get(code);
        return language == null ? Map.of() : language.terms();
    }

    PluralRules plural(Lang lang) {
        Language language = languages.get(lang.code());
        return language == null ? PluralRules.NONE : language.plural();
    }

    /**
     * The keys of a language's own messages, without English's: {@code id} for a value, {@code
     * id.attribute} for each.
     */
    public Set<String> keys(Lang lang) {
        Set<String> keys = new TreeSet<>();
        messages(lang.code()).forEach((id, message) -> {
            if (message.value() != null) {
                keys.add(id);
            }
            message.attributes().keySet().forEach(attribute -> keys.add(id + "." + attribute));
        });
        return keys;
    }

    /** The variables a key of the language's own uses, sorted. */
    List<String> variables(Lang lang, String key) {
        int dot = key.indexOf('.');
        Message message = messages(lang.code()).get(dot < 0 ? key : key.substring(0, dot));
        Pattern pattern = message == null
                ? null
                : dot < 0 ? message.value() : message.attributes().get(key.substring(dot + 1));
        Set<String> variables = new TreeSet<>();
        if (pattern != null) {
            variables(pattern, variables);
        }
        return List.copyOf(variables);
    }

    private static void variables(Pattern pattern, Set<String> variables) {
        for (Element element : pattern.elements()) {
            if (element instanceof Placeable(Expression expression)) {
                variables(expression, variables);
            }
        }
    }

    private static void variables(Expression expression, Set<String> variables) {
        switch (expression) {
            case VariableReference(String name) -> variables.add(name);
            case Nested nested -> variables(nested.expression(), variables);
            case Select select -> {
                variables(select.selector(), variables);
                for (Variant variant : select.variants()) {
                    variables(variant.value(), variables);
                }
            }
            default -> {}
        }
    }
}
