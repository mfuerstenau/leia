package io.github.mfuerstenau.leia.client.query;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.query.AnalyzerSettings.Kind;
import io.github.mfuerstenau.leia.protocol.analysis.AnalysisComponent;
import io.github.mfuerstenau.leia.protocol.analysis.Collation;
import io.github.mfuerstenau.leia.protocol.analysis.CollationStrength;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseMode;
import io.github.mfuerstenau.leia.protocol.analysis.JapaneseOptions;
import io.github.mfuerstenau.leia.protocol.analysis.LimitTokenCount;
import io.github.mfuerstenau.leia.protocol.analysis.Shingles;
import io.github.mfuerstenau.leia.protocol.analysis.StemDictionary;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerKind;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The analyzer as the analysis screen's view carries it, without loss (ADR 0144 §4). */
class AnalyzerSettingsRecordTest {

    @Test
    void theDefaultGoesThereAndBack() {
        AnalyzerSettings settings = new AnalyzerSettings();

        AnalysisAnalyzer record = settings.toRecord();

        assertThat(record.kind()).isEqualTo(AnalysisAnalyzerKind.STANDARD);
        assertThat(record.preset().className()).isEqualTo(AnalyzerSettings.DEFAULT_PRESET);
        assertThat(record.custom().tokenizer().name()).isEqualTo("standard");
        assertThat(record.shingles()).isEmpty();
        assertThat(AnalyzerSettings.of(record)).isEqualTo(settings);
        assertThat(AnalyzerSettings.of(record).toRecord()).isEqualTo(record);
    }

    @Test
    void keepsThePresetAndTheChainWhileTheOtherKindIsChosen() {
        AnalyzerSettings settings = new AnalyzerSettings();
        settings.setPreset(AnalyzerSettings.JAPANESE_ANALYZER);
        settings.setStopwords(AnalyzerSettings.words(List.of("a", "the")));
        settings.setStemExclusion(AnalyzerSettings.wordFile("keep.txt"));
        settings.setMaxTokenLength(42);
        settings.setStemOverride(new StemDictionary(Optional.of(Map.of("mice", "mouse")), Optional.empty()));
        settings.setJapanese(
                new JapaneseOptions(Optional.of("user.txt"), Optional.of(JapaneseMode.SEARCH), Optional.empty()));
        settings.setCollation(new Collation("de", Optional.of(CollationStrength.PRIMARY), Optional.empty()));
        settings.setCharFilters(List.of(new AnalysisComponent("htmlStrip", Map.of())));
        settings.setTokenizer(new AnalysisComponent("whitespace", Map.of("maxTokenLen", "10")));
        settings.setTokenFilters(
                List.of(AnalyzerSettings.component("lowercase"), AnalyzerSettings.component("porterStem")));
        settings.setConfigDir("/conf");
        settings.setShingles(new Shingles(2, 3, " ", true, false, "_"));
        settings.setLimitTokenCount(new LimitTokenCount(100, true));
        settings.setKind(Kind.CUSTOM);

        AnalysisAnalyzer record = settings.toRecord();
        AnalyzerSettings back = AnalyzerSettings.of(record);

        assertThat(record.kind()).isEqualTo(AnalysisAnalyzerKind.CUSTOM);
        assertThat(record.preset().className()).isEqualTo(AnalyzerSettings.JAPANESE_ANALYZER);
        assertThat(record.preset().japanese()).isPresent();
        assertThat(record.preset().korean()).isEmpty();
        assertThat(record.custom().configDir()).contains("/conf");
        assertThat(back).isEqualTo(settings);
        assertThat(back.configDir()).isEqualTo("/conf");
        assertThat(back.analyzer()).isEqualTo(settings.analyzer());
        back.setKind(Kind.PRESET);
        settings.setKind(Kind.PRESET);
        assertThat(back.analyzer()).isEqualTo(settings.analyzer());
        assertThat(back.toRecord()).isEqualTo(settings.toRecord());
    }
}
