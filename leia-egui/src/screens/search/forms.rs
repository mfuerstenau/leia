//! The search's settings as popover forms (leia's ADR 0143 §3): each edits a draft of the view's
//! record, and Apply sends it whole. What the forms offer comes from the view: the date fields, the
//! point fields and their bytes, the sortable fields and their selectors, the fields to take terms
//! from and the stored fields.

use egui::{DragValue, Ui};

use crate::{
    i18n::{Arg, Tr},
    protocol::{
        DateResolution, DocValuesType, FieldDateResolution, PointType, SearchLike, SearchMode,
        SearchParser, SearchScoring, SearchSimilarityKind, SearchSortLevel, SearchSortTarget,
        SearchView, SortMissing, SortSelector, SortType,
    },
    theme::{self, Variant, c},
    widgets::{
        field::{TextField, select},
        popover::form_row,
    },
};

use super::{Ask, Form};

/// At most this many sort levels, as leia takes them.
const MAX_LEVELS: usize = 2;
/// The largest phrase slop and fuzzy prefix the form takes.
const MAX_SLOP: i32 = 1000;

/// A setting's draft, while its form is open.
pub enum Draft {
    Parser {
        parser: SearchParser,
        locale: String,
        time_zone: String,
    },
    Like {
        like: SearchLike,
        stop_words: String,
    },
    Scoring {
        scoring: SearchScoring,
        k1: f64,
        b: f64,
    },
    Fields(Vec<String>),
}

impl Draft {
    /// A draft of the view's record for `form`.
    pub fn of(form: Form, view: &SearchView) -> Self {
        let s = &view.settings;
        match form {
            Form::Parser => Draft::Parser {
                parser: s.parser.clone(),
                locale: s.parser.options.locale.clone().unwrap_or_default(),
                time_zone: s.parser.options.time_zone.clone().unwrap_or_default(),
            },
            Form::Like => Draft::Like {
                like: s.like.clone(),
                stop_words: s.like.stop_words.join(" "),
            },
            Form::Scoring => Draft::Scoring {
                scoring: s.scoring.clone(),
                k1: f64::from(s.scoring.k1) / 100.0,
                b: f64::from(s.scoring.b) / 100.0,
            },
            Form::Fields => Draft::Fields(s.shown_hit_fields.clone()),
        }
    }

    pub fn form(&self) -> Form {
        match self {
            Draft::Parser { .. } => Form::Parser,
            Draft::Like { .. } => Form::Like,
            Draft::Scoring { .. } => Form::Scoring,
            Draft::Fields(_) => Form::Fields,
        }
    }

    /// The record to send, as the draft has it.
    pub fn into_ask(self) -> Ask {
        match self {
            Draft::Parser {
                mut parser,
                locale,
                time_zone,
            } => {
                let text = |s: String| {
                    let s = s.trim().to_owned();
                    (!s.is_empty()).then_some(s)
                };
                parser.options.locale = text(locale);
                parser.options.time_zone = text(time_zone);
                Ask::Parser(parser)
            }
            Draft::Like {
                mut like,
                stop_words,
            } => {
                like.stop_words = split_words(&stop_words);
                Ask::Like(like)
            }
            Draft::Scoring { mut scoring, k1, b } => {
                scoring.k1 = hundredths(k1);
                scoring.b = hundredths(b);
                Ask::Scoring(scoring)
            }
            Draft::Fields(shown) => Ask::HitFields(shown),
        }
    }

    /// The form's rows.
    pub fn rows(&mut self, ui: &mut Ui, view: &SearchView) {
        match self {
            Draft::Parser {
                parser,
                locale,
                time_zone,
            } => parser_rows(ui, view, parser, locale, time_zone),
            Draft::Like { like, stop_words } => like_rows(ui, view, like, stop_words),
            Draft::Scoring { scoring, k1, b } => scoring_rows(ui, view, scoring, k1, b),
            Draft::Fields(shown) => fields_rows(ui, &view.settings.hit_fields, shown),
        }
    }
}

/// A number in hundredths, as leia takes k1 and b.
fn hundredths(x: f64) -> i32 {
    (x * 100.0).round().clamp(0.0, f64::from(i32::MAX)) as i32
}

/// Stop words as typed: split at spaces and commas.
fn split_words(s: &str) -> Vec<String> {
    s.split(|c: char| c.is_whitespace() || c == ',')
        .filter(|w| !w.is_empty())
        .map(str::to_owned)
        .collect()
}

fn number(ui: &mut Ui, value: &mut i32, max: i32) {
    ui.add(DragValue::new(value).range(0..=max).speed(0.2));
}

fn switch(ui: &mut Ui, on: &mut bool) {
    if theme::switch(ui, *on).clicked() {
        *on = !*on;
    }
}

fn note(ui: &mut Ui, text: &str) {
    theme::paragraph(ui, text, 12.0, c().faint_fg);
}

// --- The parser (SE-2) ------------------------------------------------------------------------------

const RESOLUTIONS: [DateResolution; 7] = [
    DateResolution::Year,
    DateResolution::Month,
    DateResolution::Day,
    DateResolution::Hour,
    DateResolution::Minute,
    DateResolution::Second,
    DateResolution::Millisecond,
];

fn resolution_title(tr: &Tr, r: DateResolution) -> String {
    tr.t(match r {
        DateResolution::Year => "gui-search-form-year",
        DateResolution::Month => "gui-search-form-month",
        DateResolution::Day => "gui-search-form-day",
        DateResolution::Hour => "gui-search-form-hour",
        DateResolution::Minute => "gui-search-form-minute",
        DateResolution::Second => "gui-search-form-second",
        DateResolution::Millisecond => "gui-search-form-millisecond",
    })
}

fn parser_rows(
    ui: &mut Ui,
    view: &SearchView,
    parser: &mut SearchParser,
    locale: &mut String,
    time_zone: &mut String,
) {
    ui.spacing_mut().item_spacing.y = 6.0;
    let tr = &crate::words::tr(ui.ctx());
    let o = &mut parser.options;
    form_row(ui, &tr.t("common-search-phrase-slop"), |ui| {
        number(ui, &mut o.phrase_slop, MAX_SLOP)
    });
    form_row(ui, &tr.t("gui-search-form-fuzzy-edits"), |ui| {
        let active = usize::try_from(parser.fuzzy_max_edits.clamp(0, 2)).unwrap_or(2);
        if let Some(i) = theme::segmented(ui, &["0", "1", "2"], active) {
            parser.fuzzy_max_edits = i32::try_from(i).unwrap_or(2);
        }
    });
    let o = &mut parser.options;
    form_row(ui, &tr.t("gui-search-form-fuzzy-prefix"), |ui| {
        number(ui, &mut o.fuzzy_prefix_length, MAX_SLOP);
    });
    form_row(ui, &tr.t("common-search-leading-wildcard"), |ui| {
        switch(ui, &mut o.allow_leading_wildcard);
    });
    form_row(ui, &tr.t("common-search-position-increments"), |ui| {
        switch(ui, &mut o.enable_position_increments);
    });
    form_row(ui, &tr.t("common-search-split-whitespace"), |ui| {
        switch(ui, &mut parser.split_on_whitespace);
    });
    if view.mode == SearchMode::Classic {
        form_row(ui, &tr.t("gui-search-form-phrases"), |ui| {
            switch(ui, &mut parser.auto_generate_phrase_queries);
        });
    }
    theme::rule(ui);
    let o = &mut parser.options;
    form_row(ui, &tr.t("gui-search-form-date-resolution"), |ui| {
        let mut names = vec![tr.t("gui-stop-words-none")];
        names.extend(RESOLUTIONS.iter().map(|r| resolution_title(tr, *r)));
        let titles: Vec<&str> = names.iter().map(String::as_str).collect();
        let value = o
            .date_resolution
            .map_or_else(|| tr.t("gui-stop-words-none"), |r| resolution_title(tr, r));
        if let Some(i) = select(ui, "parser-resolution", 150.0, &value, &titles) {
            o.date_resolution = i.checked_sub(1).map(|i| RESOLUTIONS[i]);
        }
    });
    form_row(ui, &tr.t("gui-search-form-locale-zone"), |ui| {
        TextField::new("parser-locale", locale)
            .hint("en-US") // not words: a language tag
            .width(90.0)
            .show(ui);
        TextField::new("parser-zone", time_zone)
            .hint("UTC")
            .width(90.0)
            .show(ui);
    });
    let mut remove = None;
    for (i, own) in o.field_date_resolutions.iter_mut().enumerate() {
        form_row(ui, &own.field, |ui| {
            let names: Vec<String> = RESOLUTIONS
                .iter()
                .map(|r| resolution_title(tr, *r))
                .collect();
            let titles: Vec<&str> = names.iter().map(String::as_str).collect();
            let shown = resolution_title(tr, own.resolution);
            let id = ("parser-field-resolution", i); // not words: an id
            if let Some(r) = select(ui, id, 120.0, &shown, &titles) {
                own.resolution = RESOLUTIONS[r];
            }
            if theme::small_button(ui, &tr.t("gui-search-form-remove"), Variant::Ghost).clicked() {
                remove = Some(i);
            }
        });
    }
    if let Some(i) = remove {
        o.field_date_resolutions.remove(i);
    }
    let free: Vec<&str> = view
        .settings
        .date_fields
        .iter()
        .filter(|f| !o.field_date_resolutions.iter().any(|r| &r.field == *f))
        .map(String::as_str)
        .collect();
    if !free.is_empty() {
        form_row(ui, &tr.t("gui-search-form-fields-own"), |ui| {
            let add = tr.t("gui-search-form-add-field");
            if let Some(i) = select(ui, "parser-add-field", 150.0, &add, &free) {
                o.field_date_resolutions.push(FieldDateResolution {
                    field: free[i].to_owned(),
                    resolution: o.date_resolution.unwrap_or(DateResolution::Day),
                });
            }
        });
    }
    if view.mode == SearchMode::Standard && !parser.points.is_empty() {
        theme::rule(ui);
        note(ui, &tr.t("gui-search-form-point-fields"));
        for (i, point) in parser.points.iter_mut().enumerate() {
            let types = point_types(point.bytes);
            let label = tr.t_args(
                "gui-search-form-point-bytes",
                &[
                    Arg::text("field", &point.field),
                    Arg::text("bytes", point.bytes.to_string()),
                ],
            );
            form_row(ui, &label, |ui| {
                let titles: Vec<&str> = types.iter().map(|t| point_title(*t)).collect();
                let guessed = tr.t("gui-search-form-guessed");
                let value = match point.type_ {
                    Some(t) => point_title(t),
                    None => guessed.as_str(),
                };
                let id = ("parser-point", i); // not words: an id
                if let Some(t) = select(ui, id, 120.0, value, &titles) {
                    point.type_ = Some(types[t]);
                }
            });
        }
    }
}

/// The types a point of `bytes` bytes can hold.
fn point_types(bytes: i32) -> Vec<PointType> {
    match bytes {
        4 => vec![PointType::Int, PointType::Float],
        8 => vec![PointType::Long, PointType::Double],
        _ => vec![
            PointType::Int,
            PointType::Long,
            PointType::Float,
            PointType::Double,
        ],
    }
}

/// Java's names of the point types.
fn point_title(t: PointType) -> &'static str {
    match t {
        PointType::Int => "Int",       // not words: Java's type
        PointType::Long => "Long",     // not words: Java's type
        PointType::Float => "Float",   // not words: Java's type
        PointType::Double => "Double", // not words: Java's type
    }
}

// --- More-Like-This (SE-7) --------------------------------------------------------------------------

fn like_rows(ui: &mut Ui, view: &SearchView, like: &mut SearchLike, stop_words: &mut String) {
    ui.spacing_mut().item_spacing.y = 6.0;
    let tr = &crate::words::tr(ui.ctx());
    theme::label(ui, tr.t("common-search-like-fields"), 13.0, c().fg, false);
    ui.horizontal_wrapped(|ui| {
        ui.spacing_mut().item_spacing = egui::vec2(12.0, 6.0);
        for field in &view.settings.like_fields {
            let on = like.fields.contains(field);
            // At least one field stays.
            let clicked = theme::row(ui, 20.0, |ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let clicked = theme::checkbox(ui, on).clicked();
                theme::label(ui, field, 12.0, c().fg, false);
                clicked
            });
            if clicked {
                if on && like.fields.len() > 1 {
                    like.fields.retain(|f| f != field);
                } else if !on {
                    like.fields.push(field.clone());
                }
            }
        }
    });
    theme::rule(ui);
    form_row(ui, &tr.t("common-search-min-term-freq"), |ui| {
        number(ui, &mut like.min_term_freq, i32::MAX)
    });
    form_row(ui, &tr.t("common-search-min-doc-freq"), |ui| {
        number(ui, &mut like.min_doc_freq, i32::MAX)
    });
    form_row(ui, &tr.t("gui-search-form-max-doc-freq"), |ui| {
        number(ui, &mut like.max_doc_freq, i32::MAX);
    });
    form_row(ui, &tr.t("common-search-max-query-terms"), |ui| {
        number(ui, &mut like.max_query_terms, i32::MAX);
    });
    form_row(ui, &tr.t("gui-search-form-word-length"), |ui| {
        number(ui, &mut like.min_word_len, i32::MAX);
        theme::label(ui, tr.t("gui-analyzer-to"), 12.0, c().muted_fg, false);
        number(ui, &mut like.max_word_len, i32::MAX);
    });
    form_row(ui, &tr.t("common-search-boost"), |ui| {
        switch(ui, &mut like.boost)
    });
    form_row(ui, &tr.t("common-analyzer-stop-words"), |ui| {
        TextField::new("like-stop-words", stop_words)
            .hint("the a of") // not words: an example of English stop words
            .width(200.0)
            .show(ui);
    });
}

// --- The similarity and sort (SE-3) -----------------------------------------------------------------

const SIMILARITIES: [SearchSimilarityKind; 3] = [
    SearchSimilarityKind::Bm25,
    SearchSimilarityKind::Classic,
    SearchSimilarityKind::Boolean,
];
const TARGETS: [SearchSortTarget; 3] = [
    SearchSortTarget::Score,
    SearchSortTarget::Doc,
    SearchSortTarget::Field,
];
const NUMERIC_TYPES: [SortType; 4] = [
    SortType::Long,
    SortType::Int,
    SortType::Double,
    SortType::Float,
];
const MISSING: [SortMissing; 3] = [SortMissing::Default, SortMissing::First, SortMissing::Last];

fn target_title(tr: &Tr, t: SearchSortTarget) -> String {
    tr.t(match t {
        SearchSortTarget::Score => "common-column-score",
        SearchSortTarget::Doc => "common-column-document",
        SearchSortTarget::Field => "common-column-field",
    })
}

/// Java's names of the sort's types.
fn type_title(t: SortType) -> &'static str {
    match t {
        SortType::Int => "Int",       // not words: Java's type
        SortType::Long => "Long",     // not words: Java's type
        SortType::Float => "Float",   // not words: Java's type
        SortType::Double => "Double", // not words: Java's type
        SortType::String => "String", // not words: Java's type
    }
}

fn selector_title(tr: &Tr, s: SortSelector) -> String {
    tr.t(match s {
        SortSelector::Min => "gui-search-form-min",
        SortSelector::Max => "gui-search-form-max",
        SortSelector::MiddleMin => "gui-search-form-middle-min",
        SortSelector::MiddleMax => "gui-search-form-middle-max",
    })
}

fn missing_title(tr: &Tr, m: SortMissing) -> String {
    tr.t(match m {
        SortMissing::Default => "gui-search-form-missing-default",
        SortMissing::First => "gui-search-form-first",
        SortMissing::Last => "gui-search-form-last",
    })
}

fn numeric(kind: DocValuesType) -> bool {
    matches!(kind, DocValuesType::Numeric | DocValuesType::SortedNumeric)
}

/// A level that sorts by `field` as its doc values allow: a number as a long, else its bytes.
fn level_for(view: &SearchView, field: &str) -> SearchSortLevel {
    let sortable = view.settings.sortable.iter().find(|s| s.field == field);
    let is_numeric = sortable.is_some_and(|s| numeric(s.doc_values));
    SearchSortLevel {
        target: SearchSortTarget::Field,
        field: Some(field.to_owned()),
        sort_type: if is_numeric {
            SortType::Long
        } else {
            SortType::String
        },
        reverse: false,
        selector: SortSelector::Min,
        missing: SortMissing::Default,
    }
}

fn scoring_rows(
    ui: &mut Ui,
    view: &SearchView,
    scoring: &mut SearchScoring,
    k1: &mut f64,
    b: &mut f64,
) {
    ui.spacing_mut().item_spacing.y = 6.0;
    let tr = &crate::words::tr(ui.ctx());
    form_row(ui, &tr.t("common-search-similarity"), |ui| {
        let active = SIMILARITIES
            .iter()
            .position(|s| *s == scoring.similarity)
            .unwrap_or(0);
        let names = ["BM25", "Classic", "Boolean"]; // not words: Lucene's similarities
        if let Some(i) = theme::segmented(ui, &names, active) {
            scoring.similarity = SIMILARITIES[i];
        }
    });
    if scoring.similarity == SearchSimilarityKind::Bm25 {
        form_row(ui, "k1, b", |ui| {
            ui.add(
                DragValue::new(k1)
                    .range(0.0..=10.0)
                    .speed(0.01)
                    .fixed_decimals(2),
            );
            ui.add(
                DragValue::new(b)
                    .range(0.0..=1.0)
                    .speed(0.01)
                    .fixed_decimals(2),
            );
        });
    }
    theme::rule(ui);
    theme::label(ui, tr.t("gui-search-sort"), 13.0, c().fg, true);
    let mut remove = None;
    for (i, level) in scoring.levels.iter_mut().enumerate() {
        egui::Frame::new()
            .fill(c().muted)
            .corner_radius(8)
            .inner_margin(10)
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.spacing_mut().item_spacing.y = 8.0;
                theme::row(ui, 24.0, |ui| {
                    theme::label(
                        ui,
                        tr.t(if i == 0 {
                            "common-search-sort-by"
                        } else {
                            "common-search-then-by"
                        }),
                        12.0,
                        c().muted_fg,
                        true,
                    );
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        let remove_label = tr.t("gui-search-form-remove");
                        if theme::small_button(ui, &remove_label, Variant::Ghost).clicked() {
                            remove = Some(i);
                        }
                    });
                });
                level_rows(ui, view, level, i);
            });
    }
    if let Some(i) = remove {
        scoring.levels.remove(i);
    }
    if scoring.levels.len() < MAX_LEVELS {
        let add = theme::small_button(ui, &tr.t("gui-search-form-add-level"), Variant::Outline);
        if add.clicked() {
            let level = match view.settings.sortable.first() {
                Some(s) if !scoring.levels.is_empty() || view.scores => level_for(view, &s.field),
                _ => SearchSortLevel {
                    target: SearchSortTarget::Score,
                    field: None,
                    sort_type: SortType::Long,
                    reverse: false,
                    selector: SortSelector::Min,
                    missing: SortMissing::Default,
                },
            };
            scoring.levels.push(level);
        }
    }
    note(ui, &tr.t("gui-search-form-sort-note"));
}

fn level_rows(ui: &mut Ui, view: &SearchView, level: &mut SearchSortLevel, i: usize) {
    let tr = &crate::words::tr(ui.ctx());
    theme::row(ui, 34.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        let names: Vec<String> = TARGETS.iter().map(|t| target_title(tr, *t)).collect();
        let titles: Vec<&str> = names.iter().map(String::as_str).collect();
        let shown = target_title(tr, level.target);
        let id = ("sort-target", i); // not words: an id
        if let Some(t) = select(ui, id, 110.0, &shown, &titles) {
            level.target = TARGETS[t];
            if level.target == SearchSortTarget::Field && level.field.is_none() {
                if let Some(first) = view.settings.sortable.first() {
                    *level = level_for(view, &first.field);
                }
            } else if level.target != SearchSortTarget::Field {
                level.field = None;
            }
        }
        if level.target == SearchSortTarget::Field {
            let names: Vec<&str> = view
                .settings
                .sortable
                .iter()
                .map(|s| s.field.as_str())
                .collect();
            let value = level.field.clone().unwrap_or_default();
            let id = ("sort-field", i); // not words: an id
            if let Some(f) = select(ui, id, 140.0, &value, &names) {
                let reverse = level.reverse;
                *level = level_for(view, names[f]);
                level.reverse = reverse;
            }
        }
        if theme::switch(ui, level.reverse).clicked() {
            level.reverse = !level.reverse;
        }
        theme::label(
            ui,
            tr.t("gui-search-form-reversed"),
            12.0,
            c().muted_fg,
            false,
        );
    });
    if level.target != SearchSortTarget::Field {
        return;
    }
    let Some(sortable) = view
        .settings
        .sortable
        .iter()
        .find(|s| Some(&s.field) == level.field.as_ref())
    else {
        return;
    };
    theme::row(ui, 34.0, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        theme::label(
            ui,
            tr.t("gui-search-form-read-as"),
            12.0,
            c().muted_fg,
            false,
        );
        if numeric(sortable.doc_values) {
            let titles: Vec<&str> = NUMERIC_TYPES.iter().map(|t| type_title(*t)).collect();
            let id = ("sort-type", i); // not words: an id
            if let Some(t) = select(ui, id, 96.0, type_title(level.sort_type), &titles) {
                level.sort_type = NUMERIC_TYPES[t];
            }
        } else {
            theme::label(ui, type_title(SortType::String), 12.0, c().fg, false);
        }
        if sortable.selectors.len() > 1 {
            theme::label(ui, tr.t("common-column-value"), 12.0, c().muted_fg, false);
            let names: Vec<String> = sortable
                .selectors
                .iter()
                .map(|s| selector_title(tr, *s))
                .collect();
            let titles: Vec<&str> = names.iter().map(String::as_str).collect();
            let shown = selector_title(tr, level.selector);
            let id = ("sort-selector", i); // not words: an id
            if let Some(s) = select(ui, id, 110.0, &shown, &titles) {
                level.selector = sortable.selectors[s];
            }
        }
        theme::label(
            ui,
            tr.t("gui-search-column-missing"),
            12.0,
            c().muted_fg,
            false,
        );
        let names: Vec<String> = MISSING.iter().map(|m| missing_title(tr, *m)).collect();
        let titles: Vec<&str> = names.iter().map(String::as_str).collect();
        let shown = missing_title(tr, level.missing);
        let id = ("sort-missing", i); // not words: an id
        if let Some(m) = select(ui, id, 100.0, &shown, &titles) {
            level.missing = MISSING[m];
        }
    });
}

// --- The stored fields per hit (SE-4) ---------------------------------------------------------------

fn fields_rows(ui: &mut Ui, all: &[String], shown: &mut Vec<String>) {
    let tr = &crate::words::tr(ui.ctx());
    theme::row(ui, 28.0, |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;
        if theme::small_button(ui, &tr.t("gui-stop-words-all"), Variant::Ghost).clicked() {
            *shown = all.to_vec();
        }
        if theme::small_button(ui, &tr.t("gui-stop-words-none"), Variant::Ghost).clicked() {
            shown.clear();
        }
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            theme::label(
                ui,
                tr.t_args(
                    "gui-terms-of",
                    &[
                        Arg::number("shown", shown.len() as i64),
                        Arg::number("count", all.len() as i64),
                    ],
                ),
                12.0,
                c().faint_fg,
                false,
            );
        });
    });
    egui::ScrollArea::vertical()
        .id_salt("search-hit-fields")
        .max_height(320.0)
        .show(ui, |ui| {
            egui::Grid::new("search-hit-fields-grid")
                .num_columns(3)
                .spacing([12.0, 6.0])
                .show(ui, |ui| {
                    for (i, field) in all.iter().enumerate() {
                        let on = shown.contains(field);
                        let clicked = ui
                            .horizontal(|ui| {
                                ui.spacing_mut().item_spacing.x = 6.0;
                                let clicked = theme::checkbox(ui, on).clicked();
                                theme::label(ui, field, 12.0, c().fg, false);
                                clicked
                            })
                            .inner;
                        if clicked {
                            if on {
                                shown.retain(|f| f != field);
                            } else {
                                // In the order of all the fields.
                                shown.push(field.clone());
                                shown.sort_by_key(|f| all.iter().position(|a| a == f));
                            }
                        }
                        if i % 3 == 2 {
                            ui.end_row();
                        }
                    }
                });
        });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn stop_words_split_at_spaces_and_commas() {
        assert_eq!(split_words(" the, a  of,"), vec!["the", "a", "of"]);
    }

    #[test]
    fn k1_and_b_go_back_in_hundredths() {
        assert_eq!(hundredths(1.2), 120);
        assert_eq!(hundredths(0.755), 76);
        assert_eq!(hundredths(-1.0), 0);
    }

    #[test]
    fn a_point_takes_the_types_of_its_bytes() {
        assert_eq!(point_types(4), vec![PointType::Int, PointType::Float]);
        assert_eq!(point_types(8), vec![PointType::Long, PointType::Double]);
    }
}
