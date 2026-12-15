//! The analyzer dialog (features AN-1 and AN-3): a draft of the shown field's analyzer, taken whole
//! from the view's `AnalysisAnalyzer`, which keeps every kind's draft while another is chosen, so
//! that what the dialog doesn't touch goes back as it came (leia's ADR 0144 §4). Standard; a preset
//! with the options it takes; or a custom chain of components with their parameters; and the
//! shingles and the token limit around any of them. Try sends it whole, and the dialog closes once
//! leia took it, or shows why not.
//!
//! The texts that edit a word set or stem overrides are leia's (`AnalyzerSettings` in its client):
//! words separated by commas or white space, `-` for none, `@` and a path for a file, blank for the
//! analyzer's default.

use std::collections::HashMap;

use egui::{Align, Frame, Key, Layout, Margin, Modifiers, Stroke, Ui};

use crate::{
    i18n::Arg,
    protocol::{
        AnalysisAnalyzer, AnalysisAnalyzerKind, AnalysisComponent, AvailableComponent, Collation,
        CollationDecomposition, CollationStrength, GetAnalysisComponentsResult,
        JapaneseCompletionMode, JapaneseCompletionOptions, JapaneseMode, JapaneseOptions,
        KoreanDecompoundMode, KoreanOptions, LimitTokenCount, PresetOption, Shingles,
        StemDictionary, WordSet, WordSetSupport,
    },
    shell,
};
use leia_widgets::{
    field::{TextField, select},
    icons,
    theme::{self, Variant, c},
};

/// The dialog's size until the window is smaller.
const WIDTH: f32 = 760.0;
const HEIGHT: f32 = 640.0;
/// The labels' column in a row of the form.
const LABEL: f32 = 220.0;
/// How many matches the component picker lists.
const MATCHES: usize = 12;

/// Which list of the chain a component is in.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Group {
    CharFilters,
    Tokenizer,
    TokenFilters,
}

impl Group {
    /// The key of the button that adds one of the group; the tokenizer is picked, not added.
    fn add_key(self) -> &'static str {
        match self {
            Group::CharFilters => "gui-analyzer-add-char-filter",
            Group::Tokenizer | Group::TokenFilters => "gui-analyzer-add-token-filter",
        }
    }
}

/// What the dialog answers in a frame.
#[derive(Debug, Default)]
pub struct Answer {
    /// Try this analyzer: analyze with it, and keep it once leia takes it.
    pub tried: Option<AnalysisAnalyzer>,
    /// Closed without a try.
    pub closed: bool,
}

/// The texts being typed, which become the draft's values when tried.
#[derive(Clone, Debug, Default, PartialEq)]
struct Texts {
    stopwords: String,
    stem_exclusion: String,
    stem_override: String,
    max_token_length: String,
    shingle_min: String,
    shingle_max: String,
    limit: String,
    /// A parameter being added to a component: its group, its index, and the name and value.
    adding: Option<(Group, usize, String, String)>,
}

pub struct AnalyzerForm {
    draft: AnalysisAnalyzer,
    texts: Texts,
    /// The field the analyzer is for, none for the default one.
    field: Option<String>,
    /// The serial of the view's `tried` when Try was sent: a newer one is this try's answer.
    sent: Option<i64>,
    /// Why the texts can't be taken, until they are changed.
    error: Option<String>,
}

impl AnalyzerForm {
    /// The dialog over `analyzer`, the shown field's (or the default one, for none).
    pub fn new(analyzer: &AnalysisAnalyzer, field: Option<&str>) -> Self {
        let preset = &analyzer.preset;
        let shingles = analyzer.shingles.as_ref();
        Self {
            texts: Texts {
                stopwords: word_set_text(preset.stopwords.as_ref()),
                stem_exclusion: word_set_text(preset.stem_exclusion.as_ref()),
                stem_override: stem_text(preset.stem_override.as_ref()),
                max_token_length: preset
                    .max_token_length
                    .map_or_else(String::new, |n| n.to_string()),
                shingle_min: shingles
                    .map_or_else(|| "2".into(), |s| s.min_shingle_size.to_string()),
                shingle_max: shingles
                    .map_or_else(|| "2".into(), |s| s.max_shingle_size.to_string()),
                limit: analyzer
                    .limit_token_count
                    .as_ref()
                    .map_or_else(|| "10000".into(), |l| l.max_token_count.to_string()),
                adding: None,
            },
            draft: analyzer.clone(),
            field: field.map(str::to_owned),
            sent: None,
            error: None,
        }
    }

    /// Takes how the last try went: whether the dialog closes, leia having taken this try's
    /// analyzer. A refused try shows why, and the dialog stays.
    pub fn tried(&mut self, serial: Option<i64>, error: Option<&str>) -> bool {
        let Some(sent) = self.sent else {
            return false;
        };
        if serial.is_none_or(|s| s <= sent) {
            return false;
        }
        self.sent = None;
        match error {
            None => true,
            Some(error) => {
                self.error = Some(error.to_owned());
                false
            }
        }
    }

    /// Whether a try is out, awaiting leia's answer.
    pub fn trying(&self) -> bool {
        self.sent.is_some()
    }

    /// The draft as leia takes it, with the typed texts parsed in; or why they can't be.
    pub fn analyzer(&self, tr: &crate::i18n::Tr) -> Result<AnalysisAnalyzer, String> {
        let mut analyzer = self.draft.clone();
        let t = &self.texts;
        let preset = &mut analyzer.preset;
        preset.stopwords = parse_word_set(tr, &t.stopwords)?;
        preset.stem_exclusion = parse_word_set(tr, &t.stem_exclusion)?;
        preset.stem_override = parse_stem(tr, &t.stem_override)?;
        preset.max_token_length = parse_number(
            tr,
            &t.max_token_length,
            1,
            1_048_576,
            "gui-analyzer-the-token-length",
        )?;
        if let Some(shingles) = &mut analyzer.shingles {
            let min = parse_number(
                tr,
                &t.shingle_min,
                2,
                i32::MAX,
                "gui-analyzer-the-smallest-shingle",
            )?
            .unwrap_or(2);
            let max = parse_number(
                tr,
                &t.shingle_max,
                2,
                i32::MAX,
                "gui-analyzer-the-largest-shingle",
            )?
            .unwrap_or(min);
            if min > max {
                return Err(tr.t("gui-analyzer-shingle-order"));
            }
            shingles.min_shingle_size = min;
            shingles.max_shingle_size = max;
        }
        if let Some(limit) = &mut analyzer.limit_token_count {
            limit.max_token_count =
                parse_number(tr, &t.limit, 1, i32::MAX, "gui-analyzer-the-token-limit")?
                    .unwrap_or(10_000);
        }
        Ok(analyzer)
    }

    /// Draws the dialog over everything; `tried_serial` is the view's last `tried`, which a Try
    /// waits to be passed.
    pub fn show(
        &mut self,
        ctx: &egui::Context,
        components: Option<&GetAnalysisComponentsResult>,
        tried_serial: Option<i64>,
    ) -> Answer {
        let tr = &crate::words::tr(ctx);
        let mut answer = Answer::default();
        let content = ctx.content_rect();
        let width = WIDTH.min(content.width() - 96.0);
        let height = HEIGHT.min(content.height() - 80.0);
        let frame = Frame::new()
            .fill(c().card)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(10)
            .inner_margin(Margin::same(20))
            .shadow(ctx.global_style().visuals.window_shadow);
        let before = self.texts.clone();
        let draft_before = serde_json::to_value(&self.draft).ok();
        let mut try_it = false;
        let modal = egui::Modal::new(egui::Id::unique("leia-analysis-analyzer"))
            .frame(frame)
            .backdrop_color(c().backdrop)
            .show(ctx, |ui| {
                ui.set_width(width - 40.0);
                ui.set_height(height - 40.0);
                ui.spacing_mut().item_spacing.y = 14.0;
                if self.head(ui) {
                    answer.closed = true;
                }
                self.kinds(ui);
                theme::rule(ui);
                let foot = if self.error.is_some() { 84.0 } else { 44.0 };
                let body = (ui.available_height() - foot).max(120.0);
                egui::ScrollArea::vertical()
                    .max_height(body)
                    .min_scrolled_height(body)
                    .auto_shrink([false, false])
                    .show(ui, |ui| {
                        ui.spacing_mut().item_spacing.y = 12.0;
                        match self.draft.kind {
                            AnalysisAnalyzerKind::Standard => standard(ui),
                            AnalysisAnalyzerKind::Preset => self.preset(ui, components),
                            AnalysisAnalyzerKind::Custom => self.custom(ui, components),
                        }
                        theme::rule(ui);
                        self.wrappers(ui);
                    });
                theme::rule(ui);
                if let Some(error) = &self.error {
                    theme::row(ui, 28.0, |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        theme::icon(ui, icons::ALERT_CIRCLE, 14.0, c().red);
                        theme::paragraph(ui, error.as_str(), 12.0, c().red);
                    });
                }
                theme::row(ui, 34.0, |ui| {
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        let button = ui
                            .add_enabled_ui(!self.trying(), |ui| {
                                theme::small_button(ui, &tr.t("gui-analyzer-try"), Variant::Primary)
                            })
                            .inner
                            .on_hover_text(
                                tr.t_args("gui-analyzer-try-tip", &[Arg::key("key", "Ctrl+Enter")]),
                            );
                        if button.clicked() {
                            try_it = true;
                        }
                        if theme::small_button(ui, &tr.t("gui-action-cancel"), Variant::Ghost)
                            .clicked()
                        {
                            answer.closed = true;
                        }
                        if self.trying() {
                            theme::label(
                                ui,
                                tr.t("gui-analyzer-trying"),
                                12.0,
                                c().muted_fg,
                                false,
                            );
                            theme::spinner(ui, 13.0);
                        }
                    });
                });
            });
        if self.texts != before || serde_json::to_value(&self.draft).ok() != draft_before {
            self.error = None;
        }
        if ctx.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter)) {
            try_it = true;
        }
        if try_it && !self.trying() {
            match self.analyzer(tr) {
                Ok(analyzer) => {
                    self.sent = Some(tried_serial.unwrap_or(0));
                    answer.tried = Some(analyzer);
                }
                Err(error) => self.error = Some(error),
            }
        }
        if modal.should_close() && !egui::Popup::is_any_open(ctx) {
            answer.closed = true;
        }
        answer
    }

    fn head(&self, ui: &mut Ui) -> bool {
        let tr = &crate::words::tr(ui.ctx());
        let target = self
            .field
            .clone()
            .unwrap_or_else(|| tr.t("gui-analyzer-the-default"));
        theme::row(ui, 40.0, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, tr.t("common-analyzer"), 16.0, c().fg, true);
                theme::label(
                    ui,
                    tr.t_args("gui-analyzer-for", &[Arg::text("target", &target)]),
                    12.0,
                    c().muted_fg,
                    false,
                );
            });
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                shell::icon_button(ui, icons::X)
                    .on_hover_text(tr.t_args("gui-dialog-close", &[Arg::key("key", "Esc")]))
                    .clicked()
            })
            .inner
        })
    }

    fn kinds(&mut self, ui: &mut Ui) {
        const KINDS: [AnalysisAnalyzerKind; 3] = [
            AnalysisAnalyzerKind::Standard,
            AnalysisAnalyzerKind::Preset,
            AnalysisAnalyzerKind::Custom,
        ];
        let active = KINDS
            .iter()
            .position(|k| *k == self.draft.kind)
            .unwrap_or(0);
        let (left, right) = ui.input_mut(|i| {
            (
                i.consume_key(Modifiers::CTRL, Key::ArrowLeft),
                i.consume_key(Modifiers::CTRL, Key::ArrowRight),
            )
        });
        if left && active > 0 {
            self.draft.kind = KINDS[active - 1];
        } else if right && active + 1 < KINDS.len() {
            self.draft.kind = KINDS[active + 1];
        }
        theme::row(ui, 30.0, |ui| {
            let tr = &crate::words::tr(ui.ctx());
            let names = [
                tr.t("gui-analyzer-standard"),
                tr.t("gui-analyzer-preset"),
                tr.t("gui-analyzer-custom"),
            ];
            let names = [&names[0][..], &names[1], &names[2]];
            if let Some(i) = theme::segmented(ui, &names, active) {
                self.draft.kind = KINDS[i];
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                theme::label(ui, tr.keys("Ctrl+← →"), 12.0, c().faint_fg, false);
            });
        });
    }

    fn preset(&mut self, ui: &mut Ui, components: Option<&GetAnalysisComponentsResult>) {
        let tr = &crate::words::tr(ui.ctx());
        let analyzers = components.map_or(&[][..], |c| &c.analyzers[..]);
        let class = self.draft.preset.class_name.clone();
        let shown = analyzers.iter().find(|a| a.class_name == class);
        form_row(
            ui,
            &tr.t("common-analyzer"),
            Some(package_of(&class)),
            |ui| {
                let name = shown.map_or_else(|| simple_name(&class).to_owned(), |a| a.name.clone());
                let names: Vec<&str> = analyzers.iter().map(|a| a.name.as_str()).collect();
                if let Some(i) = select(ui, "analysis-preset", 300.0, &name, &names) {
                    self.draft.preset.class_name = analyzers[i].class_name.clone();
                }
            },
        );
        let takes_set = |support: Option<WordSetSupport>| support != Some(WordSetSupport::None);
        if takes_set(shown.map(|a| a.stopwords)) {
            let note = tr.t(
                if shown.is_some_and(|a| a.stopwords == WordSetSupport::Required) {
                    "gui-analyzer-words-required"
                } else {
                    "gui-analyzer-words-note"
                },
            );
            form_row(ui, &tr.t("common-analyzer-stop-words"), Some(&note), |ui| {
                TextField::new("analysis-stopwords", &mut self.texts.stopwords)
                    .hint(&tr.t("common-analyzer-default-own"))
                    .show(ui);
            });
        }
        if takes_set(shown.map(|a| a.stem_exclusion)) {
            let note = tr.t("gui-analyzer-kept");
            form_row(
                ui,
                &tr.t("common-analyzer-stem-exclusions"),
                Some(&note),
                |ui| {
                    TextField::new("analysis-stem-exclusion", &mut self.texts.stem_exclusion)
                        .hint(&tr.t("common-none"))
                        .show(ui);
                },
            );
        }
        let takes = |option: PresetOption| shown.is_none_or(|a| a.options.contains(&option));
        if takes(PresetOption::MaxTokenLength) {
            let note = tr.t("gui-analyzer-longest");
            form_row(
                ui,
                &tr.t("common-analyzer-token-length"),
                Some(&note),
                |ui| {
                    TextField::new("analysis-token-length", &mut self.texts.max_token_length)
                        .hint(&tr.t("gui-analyzer-default-255"))
                        .width(120.0)
                        .show(ui);
                },
            );
        }
        if takes(PresetOption::StemOverride) {
            let note = tr.t("gui-analyzer-overrides-note");
            form_row(
                ui,
                &tr.t("common-analyzer-stem-overrides"),
                Some(&note),
                |ui| {
                    TextField::new("analysis-stem-override", &mut self.texts.stem_override)
                        .hint(&tr.t("common-none"))
                        .show(ui);
                },
            );
        }
        if takes(PresetOption::Collation) {
            self.collation(ui);
        }
        if takes(PresetOption::Japanese) {
            self.japanese(ui);
        }
        if takes(PresetOption::Korean) {
            self.korean(ui);
        }
        if takes(PresetOption::JapaneseCompletion) {
            self.japanese_completion(ui);
        }
        let lacks: Vec<String> = [
            (
                PresetOption::MaxTokenLength,
                "gui-analyzer-lacks-token-length",
            ),
            (
                PresetOption::StemOverride,
                "gui-analyzer-lacks-stem-override",
            ),
            (PresetOption::Japanese, "gui-analyzer-lacks-japanese"),
            (PresetOption::Korean, "gui-analyzer-lacks-korean"),
            (PresetOption::Collation, "gui-analyzer-lacks-collation"),
        ]
        .into_iter()
        .filter(|(option, _)| !takes(*option))
        .map(|(_, key)| tr.t(key))
        .collect();
        if let Some(shown) = shown
            && !lacks.is_empty()
        {
            theme::row(ui, 18.0, |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                theme::icon(ui, icons::INFO, 13.0, c().faint_fg);
                theme::label(
                    ui,
                    tr.t_args(
                        "gui-analyzer-takes-no",
                        &[
                            Arg::text("name", &shown.name),
                            Arg::text("what", or_list(tr, &lacks)),
                        ],
                    ),
                    12.0,
                    c().faint_fg,
                    false,
                );
            });
        }
    }

    fn collation(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        let collation = self
            .draft
            .preset
            .collation
            .get_or_insert_with(|| Collation {
                locale: String::new(),
                strength: None,
                decomposition: None,
            });
        form_row(
            ui,
            &tr.t("common-analyzer-locale"),
            Some(&tr.t("gui-analyzer-locale-note")),
            |ui| {
                TextField::new("analysis-locale", &mut collation.locale)
                    .hint(&tr.t("common-analyzer-root"))
                    .width(200.0)
                    .show(ui);
            },
        );
        const STRENGTHS: [Option<CollationStrength>; 6] = [
            None,
            Some(CollationStrength::Primary),
            Some(CollationStrength::Secondary),
            Some(CollationStrength::Tertiary),
            Some(CollationStrength::Quaternary),
            Some(CollationStrength::Identical),
        ];
        let own = tr.t("gui-analyzer-collators-own");
        // Collator strengths are ICU's and the JDK's names.
        let names = [
            own.as_str(),
            "primary",    // not words: a collator's strength
            "secondary",  // not words: a collator's strength
            "tertiary",   // not words: a collator's strength
            "quaternary", // not words: a collator's strength
            "identical",  // not words: a collator's strength
        ];
        form_row(ui, &tr.t("common-analyzer-strength"), None, |ui| {
            let at = STRENGTHS
                .iter()
                .position(|s| *s == collation.strength)
                .unwrap_or(0);
            if let Some(i) = select(ui, "analysis-strength", 200.0, names[at], &names) {
                collation.strength = STRENGTHS[i];
            }
        });
        const DECOMPOSITIONS: [Option<CollationDecomposition>; 4] = [
            None,
            Some(CollationDecomposition::No),
            Some(CollationDecomposition::Canonical),
            Some(CollationDecomposition::Full),
        ];
        let names = [
            own.as_str(),
            "no",        // not words: a collator's decomposition
            "canonical", // not words: a collator's decomposition
            "full",      // not words: a collator's decomposition
        ];
        form_row(ui, &tr.t("common-analyzer-decomposition"), None, |ui| {
            let at = DECOMPOSITIONS
                .iter()
                .position(|d| *d == collation.decomposition)
                .unwrap_or(0);
            if let Some(i) = select(ui, "analysis-decomposition", 200.0, names[at], &names) {
                collation.decomposition = DECOMPOSITIONS[i];
            }
        });
        if collation.locale.trim().is_empty()
            && collation.strength.is_none()
            && collation.decomposition.is_none()
        {
            self.draft.preset.collation = None;
        }
    }

    fn japanese(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        let options = self.draft.preset.japanese.get_or_insert(JapaneseOptions {
            mode: None,
            stop_tags: None,
            user_dictionary: None,
        });
        const MODES: [Option<JapaneseMode>; 4] = [
            None,
            Some(JapaneseMode::Normal),
            Some(JapaneseMode::Search),
            Some(JapaneseMode::Extended),
        ];
        let default = tr.t("common-analyzer-default-search");
        let names = [
            default.as_str(),
            "normal",   // not words: Kuromoji's mode
            "search",   // not words: Kuromoji's mode
            "extended", // not words: Kuromoji's mode
        ];
        form_row(ui, &tr.t("common-analyzer-mode"), None, |ui| {
            let at = MODES.iter().position(|m| *m == options.mode).unwrap_or(0);
            if let Some(i) = select(ui, "analysis-ja-mode", 200.0, names[at], &names) {
                options.mode = MODES[i];
            }
        });
        user_dictionary(ui, "analysis-ja-dictionary", &mut options.user_dictionary);
        if options.mode.is_none()
            && options.user_dictionary.is_none()
            && options.stop_tags.is_none()
        {
            self.draft.preset.japanese = None;
        }
    }

    fn korean(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        let options = self.draft.preset.korean.get_or_insert(KoreanOptions {
            decompound_mode: None,
            output_unknown_unigrams: None,
            stop_tags: None,
            user_dictionary: None,
        });
        const MODES: [Option<KoreanDecompoundMode>; 4] = [
            None,
            Some(KoreanDecompoundMode::None),
            Some(KoreanDecompoundMode::Discard),
            Some(KoreanDecompoundMode::Mixed),
        ];
        let default = tr.t("common-analyzer-default-discard");
        let names = [
            default.as_str(),
            "none",    // not words: Nori's mode
            "discard", // not words: Nori's mode
            "mixed",   // not words: Nori's mode
        ];
        form_row(ui, &tr.t("gui-analyzer-compounds"), None, |ui| {
            let at = MODES
                .iter()
                .position(|m| *m == options.decompound_mode)
                .unwrap_or(0);
            if let Some(i) = select(ui, "analysis-ko-mode", 200.0, names[at], &names) {
                options.decompound_mode = MODES[i];
            }
        });
        let note = tr.t("gui-analyzer-as-unigrams");
        form_row(
            ui,
            &tr.t("common-analyzer-unknown-words"),
            Some(&note),
            |ui| {
                let on = options.output_unknown_unigrams.unwrap_or(false);
                if theme::switch(ui, on).clicked() {
                    options.output_unknown_unigrams = (!on).then_some(true);
                }
            },
        );
        user_dictionary(ui, "analysis-ko-dictionary", &mut options.user_dictionary);
        if options.decompound_mode.is_none()
            && options.output_unknown_unigrams.is_none()
            && options.user_dictionary.is_none()
            && options.stop_tags.is_none()
        {
            self.draft.preset.korean = None;
        }
    }

    fn japanese_completion(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        let options =
            self.draft
                .preset
                .japanese_completion
                .get_or_insert(JapaneseCompletionOptions {
                    mode: None,
                    user_dictionary: None,
                });
        const MODES: [Option<JapaneseCompletionMode>; 3] = [
            None,
            Some(JapaneseCompletionMode::Index),
            Some(JapaneseCompletionMode::Query),
        ];
        let default = tr.t("common-analyzer-default-index");
        let names = [
            default.as_str(),
            "index", // not words: the completion filter's mode
            "query", // not words: the completion filter's mode
        ];
        form_row(ui, &tr.t("gui-analyzer-completion"), None, |ui| {
            let at = MODES.iter().position(|m| *m == options.mode).unwrap_or(0);
            if let Some(i) = select(ui, "analysis-jc-mode", 200.0, names[at], &names) {
                options.mode = MODES[i];
            }
        });
        user_dictionary(ui, "analysis-jc-dictionary", &mut options.user_dictionary);
        if options.mode.is_none() && options.user_dictionary.is_none() {
            self.draft.preset.japanese_completion = None;
        }
    }

    fn custom(&mut self, ui: &mut Ui, components: Option<&GetAnalysisComponentsResult>) {
        let empty = GetAnalysisComponentsResult {
            analyzers: Vec::new(),
            char_filters: Vec::new(),
            token_filters: Vec::new(),
            tokenizers: Vec::new(),
        };
        let all = components.unwrap_or(&empty);
        let tr = &crate::words::tr(ui.ctx());
        self.group(
            ui,
            Group::CharFilters,
            &tr.t("common-analyzer-char-filters"),
            &tr.t("gui-analyzer-before-tokenizer"),
            &all.char_filters,
        );
        self.group(
            ui,
            Group::Tokenizer,
            &tr.t("common-analyzer-tokenizer"),
            &tr.t("gui-analyzer-exactly-one"),
            &all.tokenizers,
        );
        self.group(
            ui,
            Group::TokenFilters,
            &tr.t("common-analyzer-token-filters"),
            &tr.t("gui-analyzer-in-order"),
            &all.token_filters,
        );
        let mut dir = self.draft.custom.config_dir.clone().unwrap_or_default();
        form_row(
            ui,
            &tr.t("gui-analyzer-config-folder"),
            Some(&tr.t("gui-analyzer-config-folder-note")),
            |ui| {
                TextField::new("analysis-config-dir", &mut dir)
                    .hint(&tr.t("gui-analyzer-config-folder-none"))
                    .show(ui);
            },
        );
        let dir = dir.trim();
        self.draft.custom.config_dir = (!dir.is_empty()).then(|| dir.to_owned());
    }

    fn group(
        &mut self,
        ui: &mut Ui,
        group: Group,
        title: &str,
        note: &str,
        available: &[AvailableComponent],
    ) {
        let add = theme::row(ui, 28.0, |ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            theme::label(ui, title, 13.0, c().fg, true);
            theme::label(ui, note, 12.0, c().muted_fg, false);
            if group == Group::Tokenizer {
                return None;
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let add = crate::words::tr(ui.ctx()).t(group.add_key());
                picker(ui, ("add", group), &add, available) // not words: an id
            })
            .inner
        });
        if let Some(name) = add {
            let list = self.list(group);
            list.push(component(name));
        }
        let count = self.len(group);
        let mut action = None;
        for index in 0..count {
            if let Some(a) = self.component_row(ui, group, index, count, available) {
                action = Some(a);
            }
        }
        match action {
            Some(RowAction::Remove(i)) => {
                self.list(group).remove(i);
            }
            Some(RowAction::Up(i)) if i > 0 => self.list(group).swap(i, i - 1),
            Some(RowAction::Down(i)) if i + 1 < count => self.list(group).swap(i, i + 1),
            _ => {}
        }
    }

    fn len(&self, group: Group) -> usize {
        match group {
            Group::CharFilters => self.draft.custom.char_filters.len(),
            Group::Tokenizer => 1,
            Group::TokenFilters => self.draft.custom.token_filters.len(),
        }
    }

    fn list(&mut self, group: Group) -> &mut Vec<AnalysisComponent> {
        match group {
            Group::CharFilters => &mut self.draft.custom.char_filters,
            Group::TokenFilters | Group::Tokenizer => &mut self.draft.custom.token_filters,
        }
    }

    fn component_mut(&mut self, group: Group, index: usize) -> &mut AnalysisComponent {
        match group {
            Group::Tokenizer => &mut self.draft.custom.tokenizer,
            _ => &mut self.list(group)[index],
        }
    }

    /// A component of the chain: its name, which a pick replaces, its parameters, each removed by
    /// its ✕, and + Parameter; up, down and remove for a filter.
    fn component_row(
        &mut self,
        ui: &mut Ui,
        group: Group,
        index: usize,
        count: usize,
        available: &[AvailableComponent],
    ) -> Option<RowAction> {
        let mut action = None;
        let name = self.component_mut(group, index).name.clone();
        let mut params: Vec<(String, String)> = self
            .component_mut(group, index)
            .params
            .iter()
            .map(|(k, v)| (k.clone(), v.clone()))
            .collect();
        params.sort();
        let mut removed = None;
        let mut renamed = None;
        let mut add_param = false;
        let tr = &crate::words::tr(ui.ctx());
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = egui::vec2(8.0, 6.0);
            let id = ("pick", group, index); // not words: an id
            if let Some(chosen) = picker(ui, id, &name, available) {
                renamed = Some(chosen);
            }
            for (key, value) in &params {
                let chip = Frame::new()
                    .fill(c().accent)
                    .corner_radius(4)
                    .inner_margin(Margin::symmetric(6, 2))
                    .show(ui, |ui| {
                        ui.spacing_mut().item_spacing.x = 6.0;
                        ui.label(
                            theme::text(format!("{key}={value}"), 12.0, c().fg, false).monospace(),
                        );
                        ui.add(
                            egui::Button::new(
                                theme::text(icons::X, 11.0, c().faint_fg, false)
                                    .font(theme::icon_font(11.0)),
                            )
                            .frame(false),
                        )
                        .on_hover_text(tr.t_args("gui-analyzer-remove", &[Arg::text("name", key)]))
                        .clicked()
                    });
                if chip.inner {
                    removed = Some(key.clone());
                }
            }
            match &mut self.texts.adding {
                Some((g, i, key, value)) if *g == group && *i == index => {
                    TextField::new(("param-key", group, index), key)
                        .hint(&tr.t("gui-analyzer-param-name"))
                        .width(130.0)
                        .show(ui);
                    let v = TextField::new(("param-value", group, index), value)
                        .hint(&tr.t("gui-analyzer-param-value"))
                        .width(160.0)
                        .show(ui);
                    if v.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        add_param = true;
                    }
                    if theme::small_button(ui, &tr.t("gui-jars-add-button"), Variant::Outline)
                        .clicked()
                    {
                        add_param = true;
                    }
                }
                _ => {
                    if theme::small_button(ui, &tr.t("gui-analyzer-add-param"), Variant::Ghost)
                        .clicked()
                    {
                        self.texts.adding = Some((group, index, String::new(), String::new()));
                    }
                }
            }
            if group != Group::Tokenizer {
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.spacing_mut().item_spacing.x = 2.0;
                    if shell::icon_button(ui, icons::X)
                        .on_hover_text(
                            tr.t_args("gui-analyzer-remove", &[Arg::text("name", &name)]),
                        )
                        .clicked()
                    {
                        action = Some(RowAction::Remove(index));
                    }
                    if index + 1 < count
                        && shell::icon_button(ui, icons::ARROW_DOWN)
                            .on_hover_text(tr.t("gui-analyzer-later"))
                            .clicked()
                    {
                        action = Some(RowAction::Down(index));
                    }
                    if index > 0
                        && shell::icon_button(ui, icons::ARROW_UP)
                            .on_hover_text(tr.t("gui-analyzer-earlier"))
                            .clicked()
                    {
                        action = Some(RowAction::Up(index));
                    }
                });
            }
        });
        let texts_adding = self.texts.adding.clone();
        let target = self.component_mut(group, index);
        if let Some(name) = renamed {
            target.name = name;
        }
        if let Some(key) = removed {
            target.params.remove(&key);
        }
        if add_param && let Some((_, _, key, value)) = texts_adding {
            let key = key.trim();
            if !key.is_empty() {
                target.params.insert(key.to_owned(), value);
            }
            self.texts.adding = None;
        }
        action
    }

    /// The shingles and the token limit, around any analyzer; each off until switched on.
    fn wrappers(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
        let summary = self.draft.shingles.as_ref().map_or_else(
            || tr.t("gui-analyzer-off"),
            |s| {
                tr.t_args(
                    "gui-analyzer-shingle-summary",
                    &[
                        Arg::text("min", s.min_shingle_size.to_string()),
                        Arg::text("max", s.max_shingle_size.to_string()),
                        Arg::key("unigrams", unigrams(s).1),
                    ],
                )
            },
        );
        if wrapper_head(
            ui,
            &tr.t("common-analyzer-shingles"),
            &summary,
            self.draft.shingles.is_some(),
        ) {
            self.draft.shingles = match self.draft.shingles {
                Some(_) => None,
                None => Some(Shingles {
                    filler_token: "_".into(),
                    max_shingle_size: 2,
                    min_shingle_size: 2,
                    output_unigrams: true,
                    output_unigrams_if_no_shingles: false,
                    token_separator: " ".into(),
                }),
            };
        }
        if let Some(shingles) = &mut self.draft.shingles {
            let note = tr.t("gui-analyzer-tokens-per-shingle");
            form_row(ui, &tr.t("common-column-size"), Some(&note), |ui| {
                TextField::new("analysis-shingle-min", &mut self.texts.shingle_min)
                    .width(64.0)
                    .show(ui);
                theme::label(ui, tr.t("gui-analyzer-to"), 12.0, c().muted_fg, false);
                TextField::new("analysis-shingle-max", &mut self.texts.shingle_max)
                    .width(64.0)
                    .show(ui);
            });
            form_row(ui, &tr.t("gui-analyzer-separator"), None, |ui| {
                TextField::new("analysis-shingle-separator", &mut shingles.token_separator)
                    .width(64.0)
                    .show(ui);
            });
            form_row(ui, &tr.t("gui-analyzer-unigrams"), None, |ui| {
                let (at, _) = unigrams(shingles);
                let choices = [
                    tr.t("gui-analyzer-always"),
                    tr.t("gui-analyzer-never"),
                    tr.t("gui-analyzer-without-shingles"),
                ];
                let choices = [&choices[0][..], &choices[1], &choices[2]];
                if let Some(i) = theme::segmented(ui, &choices, at) {
                    (
                        shingles.output_unigrams,
                        shingles.output_unigrams_if_no_shingles,
                    ) = [(true, false), (false, false), (false, true)][i];
                }
            });
            let note = tr.t("gui-analyzer-filler-note");
            form_row(ui, &tr.t("gui-analyzer-filler"), Some(&note), |ui| {
                TextField::new("analysis-shingle-filler", &mut shingles.filler_token)
                    .width(64.0)
                    .show(ui);
            });
        }
        let summary = self.draft.limit_token_count.as_ref().map_or_else(
            || tr.t("gui-analyzer-off"),
            |l| crate::format::counted(tr, "gui-count-tokens", l.max_token_count),
        );
        if wrapper_head(
            ui,
            &tr.t("common-analyzer-token-limit"),
            &summary,
            self.draft.limit_token_count.is_some(),
        ) {
            self.draft.limit_token_count = match self.draft.limit_token_count {
                Some(_) => None,
                None => Some(LimitTokenCount {
                    consume_all_tokens: false,
                    max_token_count: 10_000,
                }),
            };
        }
        if let Some(limit) = &mut self.draft.limit_token_count {
            let note = tr.t("gui-analyzer-tokens");
            form_row(ui, &tr.t("gui-analyzer-at-most"), Some(&note), |ui| {
                TextField::new("analysis-limit", &mut self.texts.limit)
                    .width(100.0)
                    .show(ui);
            });
            form_row(
                ui,
                &tr.t("gui-analyzer-consume-all"),
                Some(&tr.t("gui-analyzer-consume-all-note")),
                |ui| {
                    if theme::switch(ui, limit.consume_all_tokens).clicked() {
                        limit.consume_all_tokens = !limit.consume_all_tokens;
                    }
                },
            );
        }
    }
}

#[derive(Clone, Copy, Debug)]
enum RowAction {
    Remove(usize),
    Up(usize),
    Down(usize),
}

fn standard(ui: &mut Ui) {
    let tr = crate::words::tr(ui.ctx());
    theme::paragraph(ui, tr.t("gui-analyzer-standard-note"), 13.0, c().muted_fg);
}

/// A wrapper's head: its title and summary, and its switch; answers whether it was switched.
fn wrapper_head(ui: &mut Ui, title: &str, summary: &str, on: bool) -> bool {
    theme::row(ui, 28.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, title, 13.0, c().fg, true);
        theme::label(ui, summary, 12.0, c().muted_fg, false);
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            let tr = crate::words::tr(ui.ctx());
            theme::switch(ui, on)
                .on_hover_text(tr.t_args("gui-analyzer-on-off", &[Arg::text("what", title)]))
                .clicked()
        })
        .inner
    })
}

fn form_row(ui: &mut Ui, label: &str, note: Option<&str>, control: impl FnOnce(&mut Ui)) {
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 16.0;
        ui.vertical(|ui| {
            ui.set_width(LABEL);
            ui.spacing_mut().item_spacing.y = 2.0;
            theme::label(ui, label, 13.0, c().fg, false);
            if let Some(note) = note {
                theme::label(ui, note, 12.0, c().muted_fg, false);
            }
        });
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 8.0;
            control(ui);
        });
    });
}

fn user_dictionary(ui: &mut Ui, id: &str, dictionary: &mut Option<String>) {
    let mut text = dictionary.clone().unwrap_or_default();
    let tr = crate::words::tr(ui.ctx());
    let note = tr.t("gui-analyzer-a-file");
    form_row(
        ui,
        &tr.t("common-analyzer-user-dictionary"),
        Some(&note),
        |ui| {
            TextField::new(id, &mut text)
                .hint(&tr.t("common-none"))
                .show(ui);
        },
    );
    let text = text.trim();
    *dictionary = (!text.is_empty()).then(|| text.to_owned());
}

/// A button showing `label` that opens a list of `available` filtered by what is typed; answers
/// the name chosen, or the typed one with Enter where none matches.
fn picker(
    ui: &mut Ui,
    id_salt: impl std::hash::Hash + std::fmt::Debug,
    label: &str,
    available: &[AvailableComponent],
) -> Option<String> {
    let id = egui::Id::unique(("leia-analysis-picker", id_salt));
    let filter_id = id.with("filter");
    let mut typed: String = ui.ctx().data(|d| d.get_temp(filter_id)).unwrap_or_default();
    let button = theme::small_button(ui, label, Variant::Outline);
    let mut chosen = None;
    let tr = &crate::words::tr(ui.ctx());
    egui::Popup::menu(&button).id(id).show(|ui| {
        ui.set_min_width(340.0);
        let field = TextField::new(id.with("field"), &mut typed)
            .hint(&tr.t("gui-analyzer-filter"))
            .lead(icons::SEARCH)
            .show(ui);
        if !field.has_focus() && typed.is_empty() {
            field.request_focus();
        }
        let lower = typed.to_lowercase();
        let matches: Vec<&AvailableComponent> = available
            .iter()
            .filter(|c| c.name.to_lowercase().contains(&lower))
            .collect();
        for component in matches.iter().take(MATCHES) {
            let item = ui
                .button(component.name.as_str())
                .on_hover_text(component.class_name.as_str());
            if item.clicked() {
                chosen = Some(component.name.clone());
            }
        }
        let of = |shown: usize, count: usize| {
            [
                Arg::number("shown", shown as i64),
                Arg::number("count", count as i64),
            ]
        };
        let caption = if matches.len() > MATCHES {
            tr.t_args("gui-analyzer-narrow", &of(MATCHES, matches.len()))
        } else if matches.is_empty() && !typed.is_empty() {
            tr.t_args(
                "gui-analyzer-no-match",
                &[Arg::key("key", "Enter"), Arg::text("typed", &typed)],
            )
        } else {
            tr.t_args("gui-terms-of", &of(matches.len(), available.len()))
        };
        theme::label(ui, caption, 12.0, c().faint_fg, false);
        if field.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
            chosen = matches
                .first()
                .map(|c| c.name.clone())
                .or_else(|| (!typed.trim().is_empty()).then(|| typed.trim().to_owned()));
        }
    });
    if chosen.is_some() {
        typed.clear();
        egui::Popup::close_id(ui.ctx(), id);
    }
    ui.ctx().data_mut(|d| d.insert_temp(filter_id, typed));
    chosen
}

fn component(name: String) -> AnalysisComponent {
    AnalysisComponent {
        name,
        params: HashMap::new(),
    }
}

/// The unigrams' choice and the key of its words: always, never, or without shingles.
fn unigrams(s: &Shingles) -> (usize, &'static str) {
    match (s.output_unigrams, s.output_unigrams_if_no_shingles) {
        (true, _) => (0, "gui-analyzer-always"),
        (false, false) => (1, "gui-analyzer-never"),
        (false, true) => (2, "gui-analyzer-without-shingles"),
    }
}

fn simple_name(class: &str) -> &str {
    class.rsplit('.').next().unwrap_or(class)
}

fn package_of(class: &str) -> &str {
    class.rsplit_once('.').map_or("", |(package, _)| package)
}

/// `a`, `a or b`, `a, b or c`.
fn or_list(tr: &crate::i18n::Tr, items: &[String]) -> String {
    match items {
        [] => String::new(),
        [one] => one.clone(),
        [rest @ .., last] => tr.t_args(
            "gui-analyzer-or",
            &[Arg::text("first", rest.join(", ")), Arg::text("last", last)],
        ),
    }
}

// The texts of the values, as leia's AnalyzerSettings writes and reads them.

/// Splits at commas and white space.
fn items(text: &str) -> Vec<String> {
    text.split(|c: char| c == ',' || c.is_whitespace())
        .filter(|s| !s.is_empty())
        .map(str::to_owned)
        .collect()
}

/// The text that edits a word set: the words, `-` for none, `@` and the path for a file, blank for
/// the analyzer's own.
pub fn word_set_text(set: Option<&WordSet>) -> String {
    match set {
        None => String::new(),
        Some(WordSet {
            words: Some(words), ..
        }) if words.is_empty() => "-".into(),
        Some(WordSet {
            words: Some(words), ..
        }) => words.join(", "),
        Some(WordSet {
            file: Some(file), ..
        }) => format!("@{file}"),
        Some(_) => String::new(),
    }
}

/// A word set from its text; none for a blank one.
pub fn parse_word_set(tr: &crate::i18n::Tr, typed: &str) -> Result<Option<WordSet>, String> {
    let text = typed.trim();
    if text.is_empty() {
        return Ok(None);
    }
    if text == "-" {
        return Ok(Some(WordSet {
            words: Some(Vec::new()),
            file: None,
        }));
    }
    if let Some(path) = text.strip_prefix('@') {
        let path = path.trim();
        if path.is_empty() {
            return Err(tr.t("client-analyzer-input-word-file"));
        }
        return Ok(Some(WordSet {
            words: None,
            file: Some(path.to_owned()),
        }));
    }
    Ok(Some(WordSet {
        words: Some(items(text)),
        file: None,
    }))
}

/// The text that edits stem overrides: `word=stem` pairs, `-` for none, `@` and a path for a file.
pub fn stem_text(dictionary: Option<&StemDictionary>) -> String {
    match dictionary {
        None => String::new(),
        Some(StemDictionary {
            entries: Some(entries),
            ..
        }) if entries.is_empty() => "-".into(),
        Some(StemDictionary {
            entries: Some(entries),
            ..
        }) => {
            let mut pairs: Vec<String> = entries.iter().map(|(k, v)| format!("{k}={v}")).collect();
            pairs.sort();
            pairs.join(", ")
        }
        Some(StemDictionary {
            file: Some(file), ..
        }) => format!("@{file}"),
        Some(_) => String::new(),
    }
}

/// Stem overrides from their text; none for a blank one.
pub fn parse_stem(tr: &crate::i18n::Tr, typed: &str) -> Result<Option<StemDictionary>, String> {
    let text = typed.trim();
    if text.is_empty() {
        return Ok(None);
    }
    if text == "-" {
        return Ok(Some(StemDictionary {
            entries: Some(HashMap::new()),
            file: None,
        }));
    }
    if let Some(path) = text.strip_prefix('@') {
        let path = path.trim();
        if path.is_empty() {
            return Err(tr.t("client-analyzer-input-stem-file"));
        }
        return Ok(Some(StemDictionary {
            entries: None,
            file: Some(path.to_owned()),
        }));
    }
    let mut entries = HashMap::new();
    for pair in items(text) {
        match pair.split_once('=') {
            Some((word, stem)) if !word.is_empty() && !stem.is_empty() => {
                entries.insert(word.to_owned(), stem.to_owned());
            }
            _ => return Err(tr.t("client-analyzer-input-stem-pair")),
        }
    }
    Ok(Some(StemDictionary {
        entries: Some(entries),
        file: None,
    }))
}

/// A whole number from `min` to `max`; none for a blank text. `what` is the key of what the
/// number is.
pub fn parse_number(
    tr: &crate::i18n::Tr,
    text: &str,
    min: i32,
    max: i32,
    what: &str,
) -> Result<Option<i32>, String> {
    let text = text.trim();
    if text.is_empty() {
        return Ok(None);
    }
    match text.parse::<i32>() {
        Ok(n) if (min..=max).contains(&n) => Ok(Some(n)),
        _ if max == i32::MAX => Err(tr.t_args(
            "gui-analyzer-at-least",
            &[Arg::key("what", what), Arg::text("min", min.to_string())],
        )),
        _ => Err(tr.t_args(
            "gui-analyzer-from-to",
            &[
                Arg::key("what", what),
                Arg::text("min", min.to_string()),
                Arg::text("max", max.to_string()),
            ],
        )),
    }
}

#[cfg(test)]
pub(super) fn draft_of(form: &AnalyzerForm) -> &AnalysisAnalyzer {
    &form.draft
}

#[cfg(test)]
pub(super) fn set_text(form: &mut AnalyzerForm, which: &str, text: &str) {
    let t = &mut form.texts;
    let field = match which {
        "stopwords" => &mut t.stopwords,
        "stem_override" => &mut t.stem_override,
        "shingle_min" => &mut t.shingle_min,
        "shingle_max" => &mut t.shingle_max,
        _ => panic!("no text {which}"),
    };
    *field = text.to_owned();
}

#[cfg(test)]
pub(super) fn set_shingles(form: &mut AnalyzerForm) {
    form.draft.shingles = Some(Shingles {
        filler_token: "_".into(),
        max_shingle_size: 2,
        min_shingle_size: 2,
        output_unigrams: true,
        output_unigrams_if_no_shingles: false,
        token_separator: " ".into(),
    });
}

#[cfg(test)]
impl AnalyzerForm {
    /// As if Try had been sent while the view's last `tried` was `serial`.
    pub(super) fn sent_for_test(&mut self, serial: Option<i64>) {
        self.sent = Some(serial.unwrap_or(0));
    }
}
