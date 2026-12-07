package io.github.mfuerstenau.leia.client.query;

import io.github.mfuerstenau.leia.client.i18n.InvalidInput;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.values.ControlChars;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.analysis.AnalysisComponent;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.Collation;
import io.github.mfuerstenau.leia.protocol.analysis.CollationDecomposition;
import io.github.mfuerstenau.leia.protocol.analysis.CollationStrength;
import io.github.mfuerstenau.leia.protocol.analysis.CustomAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseCompletionMode;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseCompletionOptions;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseMode;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseOptions;
import io.github.mfuerstenau.leia.protocol.analysis.KoreanDecompoundMode;
import io.github.mfuerstenau.leia.protocol.analysis.KoreanOptions;
import io.github.mfuerstenau.leia.protocol.analysis.LimitTokenCount;
import io.github.mfuerstenau.leia.protocol.analysis.PresetAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.Shingles;
import io.github.mfuerstenau.leia.protocol.analysis.StandardAnalyzer;
import io.github.mfuerstenau.leia.protocol.analysis.StemDictionary;
import io.github.mfuerstenau.leia.protocol.analysis.WordSet;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerKind;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The current analyzer (ADR 0014): the analysis screen tries it, and the search screen parses
 * queries and analyzes More-Like-This text with it. It is Lucene's {@code StandardAnalyzer}, a preset
 * analyzer by class name (ADR 0015) with stop words and stem exclusions of its own if it takes them
 * (ADR 0017) and the options it takes (ADR 0023, ADR 0038), or a custom analyzer of char filters, a tokenizer
 * and token filters, each with its parameters, and a config directory for resource files. Any of them
 * can be wrapped in shingles, then in a token limit (ADR 0023). {@link AnalyzerForm} builds it.
 *
 * <p>The preset and the custom chain are kept while another kind is chosen, so that switching back
 * finds them again. The form edits a {@linkplain #copy() copy}.
 */
public final class AnalyzerSettings {

    /** The preset that the popup starts with. */
    public static final String DEFAULT_PRESET = "org.apache.lucene.analysis.en.EnglishAnalyzer";

    /** Kuromoji's and Nori's analyzers, which take options of their own (ADR 0023). */
    public static final String JAPANESE_ANALYZER = "org.apache.lucene.analysis.ja.JapaneseAnalyzer";

    public static final String KOREAN_ANALYZER = "org.apache.lucene.analysis.ko.KoreanAnalyzer";

    /** Kuromoji's completion analyzer, which takes options of its own (ADR 0038). */
    public static final String JAPANESE_COMPLETION_ANALYZER =
            "org.apache.lucene.analysis.ja.JapaneseCompletionAnalyzer";

    /** Which alternative of the analyzer is chosen. */
    public enum Kind {
        STANDARD("standard"),
        PRESET("preset"),
        CUSTOM("custom");

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        /** How the kind is shown, such as {@code standard}. */
        public String label() {
            return name;
        }

        /** The next kind, or the previous one. */
        public Kind cycled(boolean forward) {
            return switch (this) {
                case STANDARD -> forward ? PRESET : CUSTOM;
                case PRESET -> forward ? CUSTOM : STANDARD;
                case CUSTOM -> forward ? STANDARD : PRESET;
            };
        }
    }

    /** A preset's word set (ADR 0017). */
    public enum WordSetKind {
        STOPWORDS("Stop words", "client-analyzer-stop-words"),
        STEM_EXCLUSION("Stem exclusions", "client-analyzer-stem-exclusions");

        private final String label;
        private final String key;

        WordSetKind(String label, String key) {
            this.label = label;
            this.key = key;
        }

        /** Its label in a form, such as {@code Stop words}. */
        public String label() {
            return label;
        }

        /** The key of its part of the analyzer's line, such as {@code stop words none}. */
        String key() {
            return key;
        }
    }

    /**
     * Kuromoji's or Nori's analyzer, for the options that they share (ADR 0023): Kuromoji's
     * completion analyzer has a user dictionary but no stop tags (ADR 0038).
     */
    public enum Language {
        JAPANESE,
        KOREAN,
        JAPANESE_COMPLETION
    }

    private Kind kind = Kind.STANDARD;

    /** The preset's class name. */
    private String preset = DEFAULT_PRESET;

    /** The preset's stop words; null for its default ones. */
    @Nullable
    private WordSet stopwords;

    /** The preset's stem exclusions; null for none. */
    @Nullable
    private WordSet stemExclusion;

    /** The preset's longest token; null for its default. */
    @Nullable
    private Integer maxTokenLength;

    /** The preset's stem overrides; null for its default ones. */
    @Nullable
    private StemDictionary stemOverride;

    /** {@code JapaneseAnalyzer}'s options; sent only when one is set. */
    private JapaneseOptions japanese = noJapanese();

    /** {@code KoreanAnalyzer}'s options; sent only when one is set. */
    private KoreanOptions korean = noKorean();

    /** A collation analyzer's collator; sent only when one is set (ADR 0038). */
    private Collation collation = noCollation();

    /** {@code JapaneseCompletionAnalyzer}'s options; sent only when one is set (ADR 0038). */
    private JapaneseCompletionOptions japaneseCompletion = noJapaneseCompletion();

    /** The custom chain: by default what the standard analyzer does, the standard tokenizer, then lowercase. */
    private List<AnalysisComponent> charFilters = new ArrayList<>();

    private AnalysisComponent tokenizer = component("standard");
    private List<AnalysisComponent> tokenFilters = new ArrayList<>(List.of(component("lowercase")));

    @Nullable
    private String configDir;

    /** The wrappers of any kind; null for none. */
    @Nullable
    private Shingles shingles;

    @Nullable
    private LimitTokenCount limitTokenCount;

    public Kind kind() {
        return kind;
    }

    public void setKind(Kind kind) {
        this.kind = kind;
    }

    public String preset() {
        return preset;
    }

    public void setPreset(String preset) {
        this.preset = preset;
    }

    public @Nullable WordSet stopwords() {
        return stopwords;
    }

    public void setStopwords(@Nullable WordSet stopwords) {
        this.stopwords = stopwords;
    }

    public @Nullable WordSet stemExclusion() {
        return stemExclusion;
    }

    public void setStemExclusion(@Nullable WordSet stemExclusion) {
        this.stemExclusion = stemExclusion;
    }

    public @Nullable Integer maxTokenLength() {
        return maxTokenLength;
    }

    public void setMaxTokenLength(@Nullable Integer maxTokenLength) {
        this.maxTokenLength = maxTokenLength;
    }

    public @Nullable StemDictionary stemOverride() {
        return stemOverride;
    }

    public void setStemOverride(@Nullable StemDictionary stemOverride) {
        this.stemOverride = stemOverride;
    }

    public JapaneseOptions japanese() {
        return japanese;
    }

    public void setJapanese(JapaneseOptions japanese) {
        this.japanese = japanese;
    }

    public KoreanOptions korean() {
        return korean;
    }

    public void setKorean(KoreanOptions korean) {
        this.korean = korean;
    }

    public Collation collation() {
        return collation;
    }

    public void setCollation(Collation collation) {
        this.collation = collation;
    }

    public JapaneseCompletionOptions japaneseCompletion() {
        return japaneseCompletion;
    }

    public void setJapaneseCompletion(JapaneseCompletionOptions japaneseCompletion) {
        this.japaneseCompletion = japaneseCompletion;
    }

    public List<AnalysisComponent> charFilters() {
        return charFilters;
    }

    public void setCharFilters(List<AnalysisComponent> charFilters) {
        this.charFilters = charFilters;
    }

    public AnalysisComponent tokenizer() {
        return tokenizer;
    }

    public void setTokenizer(AnalysisComponent tokenizer) {
        this.tokenizer = tokenizer;
    }

    public List<AnalysisComponent> tokenFilters() {
        return tokenFilters;
    }

    public void setTokenFilters(List<AnalysisComponent> tokenFilters) {
        this.tokenFilters = tokenFilters;
    }

    public @Nullable String configDir() {
        return configDir;
    }

    public void setConfigDir(@Nullable String configDir) {
        this.configDir = configDir;
    }

    public @Nullable Shingles shingles() {
        return shingles;
    }

    public void setShingles(@Nullable Shingles shingles) {
        this.shingles = shingles;
    }

    public @Nullable LimitTokenCount limitTokenCount() {
        return limitTokenCount;
    }

    public void setLimitTokenCount(@Nullable LimitTokenCount limitTokenCount) {
        this.limitTokenCount = limitTokenCount;
    }

    /** The standard analyzer; {@code EnglishAnalyzer} as the preset; the standard chain as the custom one. */
    public AnalyzerSettings() {
        // The fields' initializers are the defaults.
    }

    /** A copy that can be changed without changing this one. */
    public AnalyzerSettings copy() {
        AnalyzerSettings copy = new AnalyzerSettings();
        copy.kind = kind;
        copy.preset = preset;
        copy.stopwords = stopwords;
        copy.stemExclusion = stemExclusion;
        copy.maxTokenLength = maxTokenLength;
        copy.stemOverride = stemOverride;
        copy.japanese = japanese;
        copy.korean = korean;
        copy.collation = collation;
        copy.japaneseCompletion = japaneseCompletion;
        copy.charFilters = new ArrayList<>(charFilters);
        copy.tokenizer = tokenizer;
        copy.tokenFilters = new ArrayList<>(tokenFilters);
        copy.configDir = configDir;
        copy.shingles = shingles;
        copy.limitTokenCount = limitTokenCount;
        return copy;
    }

    /**
     * The analyzer that {@code record} holds, as the analysis screen's view carries it (ADR 0144 §4):
     * its kind, the preset with its options, the custom chain and the wrappers.
     */
    public static AnalyzerSettings of(AnalysisAnalyzer record) {
        AnalyzerSettings settings = new AnalyzerSettings();
        settings.kind = Kind.valueOf(record.kind().name());
        PresetAnalyzer preset = record.preset();
        settings.preset = preset.className();
        settings.stopwords = preset.stopwords().orElse(null);
        settings.stemExclusion = preset.stemExclusion().orElse(null);
        settings.maxTokenLength = Optionals.orNull(preset.maxTokenLength());
        settings.stemOverride = preset.stemOverride().orElse(null);
        settings.japanese = preset.japanese().orElse(noJapanese());
        settings.korean = preset.korean().orElse(noKorean());
        settings.collation = preset.collation().orElse(noCollation());
        settings.japaneseCompletion = preset.japaneseCompletion().orElse(noJapaneseCompletion());
        CustomAnalyzer custom = record.custom();
        settings.charFilters = new ArrayList<>(custom.charFilters());
        settings.tokenizer = custom.tokenizer();
        settings.tokenFilters = new ArrayList<>(custom.tokenFilters());
        settings.configDir = custom.configDir().orElse(null);
        settings.shingles = record.shingles().orElse(null);
        settings.limitTokenCount = record.limitTokenCount().orElse(null);
        return settings;
    }

    /**
     * The analyzer as the analysis screen's view carries it (ADR 0144 §4): unlike {@link #analyzer()},
     * with the preset and the custom chain both, whichever kind is chosen.
     */
    public AnalysisAnalyzer toRecord() {
        return new AnalysisAnalyzer(
                AnalysisAnalyzerKind.valueOf(kind.name()),
                presetAnalyzer(),
                chain(),
                Optional.ofNullable(shingles),
                Optional.ofNullable(limitTokenCount));
    }

    public static JapaneseOptions noJapanese() {
        return new JapaneseOptions(Optional.empty(), Optional.empty(), Optional.empty());
    }

    public static KoreanOptions noKorean() {
        return new KoreanOptions(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** The root locale with the collator's defaults, which the backend uses when none is sent. */
    public static Collation noCollation() {
        return new Collation("", Optional.empty(), Optional.empty());
    }

    public static JapaneseCompletionOptions noJapaneseCompletion() {
        return new JapaneseCompletionOptions(Optional.empty(), Optional.empty());
    }

    /** The analyzer as a request sends it. */
    public Analyzer analyzer() {
        Optional<StandardAnalyzer> standard = Optional.empty();
        Optional<PresetAnalyzer> presetAnalyzer = Optional.empty();
        Optional<CustomAnalyzer> custom = Optional.empty();
        switch (kind) {
            case STANDARD -> standard = Optional.of(new StandardAnalyzer());
            case PRESET -> presetAnalyzer = Optional.of(presetAnalyzer());
            case CUSTOM -> custom = Optional.of(chain());
        }
        return new Analyzer(
                standard,
                presetAnalyzer,
                custom,
                Optional.ofNullable(shingles),
                Optional.ofNullable(limitTokenCount),
                List.of(),
                List.of());
    }

    /** The preset with its options, each sent only when it is set. */
    private PresetAnalyzer presetAnalyzer() {
        return new PresetAnalyzer(
                preset,
                Optional.ofNullable(stopwords),
                Optional.ofNullable(stemExclusion),
                Optionals.optionalInt(maxTokenLength),
                Optional.ofNullable(stemOverride),
                japanese.equals(noJapanese()) ? Optional.empty() : Optional.of(japanese),
                korean.equals(noKorean()) ? Optional.empty() : Optional.of(korean),
                collation.equals(noCollation()) ? Optional.empty() : Optional.of(collation),
                japaneseCompletion.equals(noJapaneseCompletion()) ? Optional.empty() : Optional.of(japaneseCompletion));
    }

    /** The default analyzer as a request sends it: the standard one, without wrappers. */
    public static Analyzer standardAnalyzer() {
        return new AnalyzerSettings().analyzer();
    }

    public CustomAnalyzer chain() {
        return new CustomAnalyzer(
                List.copyOf(charFilters), tokenizer, List.copyOf(tokenFilters), Optional.ofNullable(configDir));
    }

    /** Whether this is the default: the standard analyzer, without wrappers. */
    public boolean isStandard() {
        return kind == Kind.STANDARD && shingles == null && limitTokenCount == null;
    }

    public boolean isCustom() {
        return kind == Kind.CUSTOM;
    }

    public Optional<WordSet> wordSet(WordSetKind which) {
        return Optional.ofNullable(which == WordSetKind.STOPWORDS ? stopwords : stemExclusion);
    }

    public void setWordSet(WordSetKind which, @Nullable WordSet set) {
        if (which == WordSetKind.STOPWORDS) {
            stopwords = set;
        } else {
            stemExclusion = set;
        }
    }

    public Optional<String> userDictionary(Language language) {
        return switch (language) {
            case JAPANESE -> japanese.userDictionary();
            case KOREAN -> korean.userDictionary();
            case JAPANESE_COMPLETION -> japaneseCompletion.userDictionary();
        };
    }

    public void setUserDictionary(Language language, @Nullable String userDictionary) {
        Optional<String> path = Optional.ofNullable(userDictionary);
        switch (language) {
            case JAPANESE -> japanese = new JapaneseOptions(path, japanese.mode(), japanese.stopTags());
            case KOREAN ->
                korean = new KoreanOptions(
                        path, korean.decompoundMode(), korean.stopTags(), korean.outputUnknownUnigrams());
            case JAPANESE_COMPLETION ->
                japaneseCompletion = new JapaneseCompletionOptions(path, japaneseCompletion.mode());
        }
    }

    /** The stop tags; always empty for the completion analyzer, which has none. */
    public Optional<WordSet> stopTags(Language language) {
        return switch (language) {
            case JAPANESE -> japanese.stopTags();
            case KOREAN -> korean.stopTags();
            case JAPANESE_COMPLETION -> Optional.empty();
        };
    }

    public void setStopTags(Language language, @Nullable WordSet stopTags) {
        Optional<WordSet> tags = Optional.ofNullable(stopTags);
        switch (language) {
            case JAPANESE -> japanese = new JapaneseOptions(japanese.userDictionary(), japanese.mode(), tags);
            case KOREAN ->
                korean = new KoreanOptions(
                        korean.userDictionary(), korean.decompoundMode(), tags, korean.outputUnknownUnigrams());
            case JAPANESE_COMPLETION -> {}
        }
    }

    /**
     * The analyzer on one line, in parts that a frontend joins with {@code  · } (ADR 0155 §6): {@code
     * standard analyzer}, the preset's simple class name with its word sets and options, such as
     * {@code EnglishAnalyzer · stop words none}, or the chain, such as {@code htmlStrip › standard ›
     * lowercase › stop(ignoreCase=true)}, and its config directory; then the wrappers, such as {@code
     * shingles 2–3 · at most 10,000 tokens}.
     */
    public List<Message> parts() {
        List<Message> parts = new ArrayList<>();
        switch (kind) {
            case STANDARD -> parts.add(Messages.of("client-analyzer-standard"));
            case PRESET -> presetParts(parts);
            case CUSTOM -> chainParts(parts);
        }
        if (shingles != null) {
            parts.add(Messages.of("client-analyzer-shingles", Arg.text("sizes", shingleSizeText(shingles))));
        }
        if (limitTokenCount != null) {
            parts.add(Messages.of("client-analyzer-max-tokens", Arg.number("count", limitTokenCount.maxTokenCount())));
        }
        return parts;
    }

    /** {@link #parts()} in English, for MCP, the log and the tests. */
    public String text() {
        return parts().stream().map(Messages::english).collect(Collectors.joining(" · "));
    }

    private void presetParts(List<Message> parts) {
        parts.add(Messages.verbatim(ControlChars.escape(simpleName(preset))));
        for (WordSetKind which : WordSetKind.values()) {
            wordSet(which).ifPresent(set -> parts.add(Messages.of(which.key(), wordSetArgs(set))));
        }
        if (maxTokenLength != null) {
            parts.add(Messages.of("client-analyzer-token-length", Arg.number("length", maxTokenLength)));
        }
        if (stemOverride != null) {
            parts.add(Messages.of("client-analyzer-stem-overrides", stemArgs(stemOverride)));
        }
        for (Language language : Language.values()) {
            userDictionary(language)
                    .ifPresent(path -> parts.add(Messages.of(
                            "client-analyzer-user-dictionary", Arg.text("path", ControlChars.escape(path)))));
            switch (language) {
                case JAPANESE ->
                    japanese.mode()
                            .ifPresent(mode -> parts.add(
                                    Messages.of("client-analyzer-mode", Arg.key("mode", japaneseModeKey(mode)))));
                case KOREAN ->
                    korean.decompoundMode()
                            .ifPresent(mode -> parts.add(Messages.of(
                                    "client-analyzer-decompound", Arg.key("mode", decompoundModeKey(mode)))));
                case JAPANESE_COMPLETION ->
                    japaneseCompletion
                            .mode()
                            .ifPresent(mode -> parts.add(
                                    Messages.of("client-analyzer-mode", Arg.key("mode", completionModeKey(mode)))));
            }
            stopTags(language)
                    .ifPresent(tags -> parts.add(Messages.of("client-analyzer-stop-tags", wordSetArgs(tags))));
        }
        korean.outputUnknownUnigrams()
                .ifPresent(split -> parts.add(
                        Messages.of("client-analyzer-unknown-words", Arg.key("split", unknownWordsKey(split)))));
        if (!collation.equals(noCollation())) {
            parts.add(
                    collation.locale().isEmpty()
                            ? Messages.of("client-analyzer-locale-root")
                            : Messages.verbatim(ControlChars.escape(collation.locale())));
            collation.strength().ifPresent(strength -> parts.add(Messages.of(strengthKey(strength))));
            collation
                    .decomposition()
                    .ifPresent(decomposition -> parts.add(Messages.of(
                            "client-analyzer-decomposition",
                            Arg.key("decomposition", decompositionKey(decomposition)))));
        }
    }

    private void chainParts(List<Message> parts) {
        parts.add(Messages.verbatim(Stream.of(charFilters.stream(), Stream.of(tokenizer), tokenFilters.stream())
                .flatMap(s -> s)
                .map(AnalyzerSettings::componentText)
                .collect(Collectors.joining(" › "))));
        if (configDir != null) {
            parts.add(Messages.of("client-analyzer-config", Arg.text("dir", ControlChars.escape(configDir))));
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AnalyzerSettings that
                && kind == that.kind
                && preset.equals(that.preset)
                && Objects.equals(stopwords, that.stopwords)
                && Objects.equals(stemExclusion, that.stemExclusion)
                && Objects.equals(maxTokenLength, that.maxTokenLength)
                && Objects.equals(stemOverride, that.stemOverride)
                && japanese.equals(that.japanese)
                && korean.equals(that.korean)
                && collation.equals(that.collation)
                && japaneseCompletion.equals(that.japaneseCompletion)
                && chain().equals(that.chain())
                && Objects.equals(shingles, that.shingles)
                && Objects.equals(limitTokenCount, that.limitTokenCount);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, preset, chain(), shingles, limitTokenCount);
    }

    @Override
    public String toString() {
        return text();
    }

    // The texts and parsers of the values, shared with the form.

    public static WordSet words(List<String> words) {
        return new WordSet(Optional.of(List.copyOf(words)), Optional.empty());
    }

    public static WordSet wordFile(String path) {
        return new WordSet(Optional.empty(), Optional.of(path));
    }

    /** The words, separated by commas; {@code none} for no words; or {@code file} and the path. */
    public static Message wordSetWords(WordSet set) {
        return Messages.of("client-analyzer-word-set", wordSetArgs(set));
    }

    /** The arguments of {@code client-analyzer-word-set}: which it is, the file and the words. */
    private static List<Arg> wordSetArgs(WordSet set) {
        Optional<List<String>> listed = set.words();
        if (listed.isPresent()) {
            List<String> words = listed.get();
            return setArgs(words.isEmpty() ? "none" : "words", "", ControlChars.escape(String.join(", ", words)));
        }
        return setArgs("file", set.file().map(ControlChars::escape).orElse(""), "");
    }

    private static List<Arg> setArgs(String set, String file, String words) {
        return List.of(Arg.text("set", set), Arg.text("file", file), Arg.text("words", words));
    }

    /** The text that edits a word set: the words, {@code -} for no words, {@code @} and the path for a file, or blank for none. */
    public static String wordSetInput(@Nullable WordSet set) {
        if (set == null) {
            return "";
        }
        Optional<List<String>> listed = set.words();
        if (listed.isPresent()) {
            List<String> words = listed.get();
            return words.isEmpty() ? "-" : String.join(", ", words);
        }
        return set.file().map(file -> "@" + file).orElse("");
    }

    /** Splits at commas and white space, as Rust's {@code split(|c| c == ',' || c.is_whitespace())}. */
    private static List<String> items(String text) {
        List<String> items = new ArrayList<>();
        StringBuilder item = new StringBuilder();
        text.codePoints().forEach(c -> {
            if (c == ',' || Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                if (!item.isEmpty()) {
                    items.add(item.toString());
                    item.setLength(0);
                }
            } else {
                item.appendCodePoint(c);
            }
        });
        if (!item.isEmpty()) {
            items.add(item.toString());
        }
        return items;
    }

    /**
     * A word set from its text (see {@link #wordSetInput}): words are separated by commas or white
     * space. Empty for a blank text.
     *
     * @throws InvalidInput with the words to show
     */
    public static Optional<WordSet> parseWordSet(String typed) {
        String text = typed.strip();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        if (text.equals("-")) {
            return Optional.of(words(List.of()));
        }
        if (text.startsWith("@")) {
            String path = text.substring(1).strip();
            if (path.isEmpty()) {
                throw new InvalidInput(Messages.of("client-analyzer-input-word-file"));
            }
            return Optional.of(wordFile(path));
        }
        return Optional.of(words(items(text)));
    }

    /** The overrides as {@code word → stem}, separated by commas; {@code none} for none; or {@code file} and the path. */
    public static Message stemDictionaryWords(StemDictionary dictionary) {
        return Messages.of("client-analyzer-word-set", stemArgs(dictionary));
    }

    private static List<Arg> stemArgs(StemDictionary dictionary) {
        Optional<Map<String, String>> listed = dictionary.entries();
        if (listed.isPresent()) {
            Map<String, String> entries = listed.get();
            if (entries.isEmpty()) {
                return setArgs("none", "", "");
            }
            return setArgs(
                    "words",
                    "",
                    new TreeMap<>(entries)
                            .entrySet().stream()
                                    .map(entry -> ControlChars.escape(entry.getKey()) + " → "
                                            + ControlChars.escape(entry.getValue()))
                                    .collect(Collectors.joining(", ")));
        }
        return setArgs("file", dictionary.file().map(ControlChars::escape).orElse(""), "");
    }

    /** The text that edits stem overrides: {@code word=stem} pairs, {@code -} for none, {@code @} and the path for a file, or blank for the default. */
    public static String stemDictionaryInput(@Nullable StemDictionary dictionary) {
        if (dictionary == null) {
            return "";
        }
        Optional<Map<String, String>> listed = dictionary.entries();
        if (listed.isPresent()) {
            Map<String, String> entries = listed.get();
            if (entries.isEmpty()) {
                return "-";
            }
            return new TreeMap<>(entries)
                    .entrySet().stream()
                            .map(entry -> entry.getKey() + "=" + entry.getValue())
                            .collect(Collectors.joining(", "));
        }
        return dictionary.file().map(file -> "@" + file).orElse("");
    }

    /**
     * Stem overrides from their text (see {@link #stemDictionaryInput}): pairs are separated by commas
     * or white space.
     *
     * @throws InvalidInput with the words to show
     */
    public static Optional<StemDictionary> parseStemDictionary(String typed) {
        String text = typed.strip();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        if (text.equals("-")) {
            return Optional.of(new StemDictionary(Optional.of(new TreeMap<>()), Optional.empty()));
        }
        if (text.startsWith("@")) {
            String path = text.substring(1).strip();
            if (path.isEmpty()) {
                throw new InvalidInput(Messages.of("client-analyzer-input-stem-file"));
            }
            return Optional.of(new StemDictionary(Optional.empty(), Optional.of(path)));
        }
        TreeMap<String, String> entries = new TreeMap<>();
        for (String pair : items(text)) {
            int equals = pair.indexOf('=');
            if (equals <= 0 || equals == pair.length() - 1) {
                throw new InvalidInput(Messages.of("client-analyzer-input-stem-pair"));
            }
            entries.put(pair.substring(0, equals), pair.substring(equals + 1));
        }
        return Optional.of(new StemDictionary(Optional.of(entries), Optional.empty()));
    }

    /**
     * A whole number from {@code min} to {@code max}; empty for a blank text.
     *
     * @throws InvalidInput with the words to show
     */
    public static OptionalInt parseNumber(String text, int min, int max) {
        if (text.isEmpty()) {
            return OptionalInt.empty();
        }
        try {
            int number = Integer.parseInt(text);
            if (number >= min && number <= max) {
                return OptionalInt.of(number);
            }
        } catch (NumberFormatException _) {
            // Below.
        }
        throw new InvalidInput(
                Messages.of("client-analyzer-input-whole-number", Arg.number("min", min), Arg.number("max", max)));
    }

    /**
     * The shingle size as {@code min-max}, or one number if they are the same; empty for a blank
     * text. Returns the two sizes.
     *
     * @throws InvalidInput with the words to show
     */
    public static Optional<int[]> parseShingleSize(String text) {
        if (text.isEmpty()) {
            return Optional.empty();
        }
        Message error = Messages.of("client-analyzer-input-shingle-size");
        int dash = -1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '-' || text.charAt(i) == '–') {
                dash = i;
                break;
            }
        }
        String minText = dash < 0 ? text : text.substring(0, dash).strip();
        String maxText = dash < 0 ? text : text.substring(dash + 1).strip();
        OptionalInt min;
        OptionalInt max;
        try {
            min = parseNumber(minText, 2, Integer.MAX_VALUE);
            max = parseNumber(maxText, 2, Integer.MAX_VALUE);
        } catch (IllegalArgumentException e) {
            throw new InvalidInput(error, e);
        }
        if (min.isPresent() && max.isPresent() && min.getAsInt() <= max.getAsInt()) {
            return Optional.of(new int[] {min.getAsInt(), max.getAsInt()});
        }
        throw new InvalidInput(error);
    }

    /** {@code 2}, or {@code 2–3} for a range. */
    public static String shingleSizeText(Shingles shingles) {
        return shingles.minShingleSize() == shingles.maxShingleSize()
                ? Integer.toString(shingles.minShingleSize())
                : shingles.minShingleSize() + "–" + shingles.maxShingleSize();
    }

    /** When the shingles keep the tokens themselves. */
    public static Message unigramsWords(Shingles shingles) {
        String unigrams =
                shingles.outputUnigrams() ? "yes" : shingles.outputUnigramsIfNoShingles() ? "if-no-shingles" : "no";
        return Messages.of("client-analyzer-unigrams", Arg.text("unigrams", unigrams));
    }

    /** A text as typed, in quotes, so that blanks show. */
    public static String quoted(String text) {
        return "\"" + ControlChars.escape(text) + "\"";
    }

    /** A Kuromoji mode in words, such as {@code search}. */
    public static Message japaneseModeWords(JapaneseMode mode) {
        return Messages.of(japaneseModeKey(mode));
    }

    /** A Nori decompound mode in words, such as {@code discard}. */
    public static Message decompoundModeWords(KoreanDecompoundMode mode) {
        return Messages.of(decompoundModeKey(mode));
    }

    /** A Kuromoji completion mode in words: {@code index} or {@code query}. */
    public static Message completionModeWords(JapaneseCompletionMode mode) {
        return Messages.of(completionModeKey(mode));
    }

    /** A collation strength in words, such as {@code primary}. */
    public static Message strengthWords(CollationStrength strength) {
        return Messages.of(strengthKey(strength));
    }

    /** A collation decomposition in words, such as {@code canonical}. */
    public static Message decompositionWords(CollationDecomposition decomposition) {
        return Messages.of(decompositionKey(decomposition));
    }

    /** What Nori does with unknown words: {@code split into unigrams} or {@code kept whole}. */
    public static Message unknownWordsWords(boolean split) {
        return Messages.of(unknownWordsKey(split));
    }

    private static String unknownWordsKey(boolean split) {
        return split ? "client-analyzer-unknown-words-split" : "client-analyzer-unknown-words-whole";
    }

    private static String japaneseModeKey(JapaneseMode mode) {
        return switch (mode) {
            case NORMAL -> "client-analyzer-japanese-mode-normal";
            case SEARCH -> "client-analyzer-japanese-mode-search";
            case EXTENDED -> "client-analyzer-japanese-mode-extended";
        };
    }

    private static String decompoundModeKey(KoreanDecompoundMode mode) {
        return switch (mode) {
            case NONE -> "client-analyzer-decompound-mode-none";
            case DISCARD -> "client-analyzer-decompound-mode-discard";
            case MIXED -> "client-analyzer-decompound-mode-mixed";
        };
    }

    private static String completionModeKey(JapaneseCompletionMode mode) {
        return switch (mode) {
            case INDEX -> "client-analyzer-completion-mode-index";
            case QUERY -> "client-analyzer-completion-mode-query";
        };
    }

    private static String strengthKey(CollationStrength strength) {
        return switch (strength) {
            case PRIMARY -> "client-analyzer-strength-primary";
            case SECONDARY -> "client-analyzer-strength-secondary";
            case TERTIARY -> "client-analyzer-strength-tertiary";
            case QUATERNARY -> "client-analyzer-strength-quaternary";
            case IDENTICAL -> "client-analyzer-strength-identical";
        };
    }

    private static String decompositionKey(CollationDecomposition decomposition) {
        return switch (decomposition) {
            case NO -> "client-analyzer-decomposition-no";
            case CANONICAL -> "client-analyzer-decomposition-canonical";
            case FULL -> "client-analyzer-decomposition-full";
        };
    }

    /** The class name without its package. */
    public static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }

    /** The package of a class name; empty for none. */
    public static String packageOf(String className) {
        int dot = className.lastIndexOf('.');
        return dot < 0 ? "" : className.substring(0, dot);
    }

    public static AnalysisComponent component(String name) {
        return new AnalysisComponent(name, new TreeMap<>());
    }

    /** {@code name}, or {@code name(key=value, …)} with its parameters. */
    public static String componentText(AnalysisComponent component) {
        String name = ControlChars.escape(component.name());
        if (component.params().isEmpty()) {
            return name;
        }
        return name
                + new TreeMap<>(component.params())
                        .entrySet().stream()
                                .map(entry -> ControlChars.escape(entry.getKey()) + "="
                                        + ControlChars.escape(entry.getValue()))
                                .collect(Collectors.joining(", ", "(", ")"));
    }

    /** The value after {@code current} in {@code values}, or the one before it, round and round. */
    public static <T extends @Nullable Object> T cycled(T current, boolean forward, List<T> values) {
        int index = Math.max(values.indexOf(current), 0);
        int len = values.size();
        return values.get(forward ? (index + 1) % len : (index + len - 1) % len);
    }
}
