//! The analysis (features AN-1 to AN-6 of leia's `docs/ui/features.md`): a text and what an
//! analyzer makes of it, step by step: the text after each char filter, the tokens after the
//! tokenizer and each token filter, as a window that scrolls apart from the selection, and the
//! selected token's attributes; the field it is analyzed for, of the open index or any; its
//! analyzer, which a dialog edits and tries; the auto stop words, a job; and a document's value
//! handed over from the documents.
//!
//! The analysis is the client's: the search analyzes its queries with it. Its session needs no
//! index and outlives each, so it is started once and never closed by an open (leia's ADR 0144).
//! All of it is the session's `AnalysisView`.

mod form;
mod stop_words;

use egui::{Align, Frame, Key, Layout, Margin, Modifiers, Stroke, Ui};

use crate::{
    format::num,
    i18n::Arg,
    list_sort,
    methods::{
        AnalyzeAnalysisValue, ClearAnalysisStopWords, DropAnalysisFieldAnalyzer, OrderAnalysis,
        RepeatAnalysis, ScrollAnalysis, SelectAnalysisStep, SelectAnalysisToken, SetAnalysisField,
        StartAnalysisScreen, StartAnalysisStopWords, StopAnalysisStopWords, SubmitAnalysis,
        TryAnalysisAnalyzer,
    },
    protocol::{
        AnalysisAnalyzer, AnalysisAnalyzerParams, AnalysisComponentsState, AnalysisFieldParams,
        AnalysisOrderParams, AnalysisRowParams, AnalysisScrollParams, AnalysisStep,
        AnalysisStepKind, AnalysisStopWordsParams, AnalysisSubmitParams, AnalysisValueParams,
        AnalysisView, Float64, ListColumn, OpenIndexResult, SessionChanged, SessionParams,
        StartAnalysisScreenParams, Token,
    },
    rpc::{Call, Client},
    screens::Nav,
    session::Session,
    words,
};
use leia_widgets::{
    alert::{Kind, alert},
    icons, keys, split, states,
    table::{Column, Height, RowState, Table, TableResponse, Width, Windowed},
    theme::{self, Tone, Variant, c},
};
use leia_widgets::{button::Size, field::Select};

use form::AnalyzerForm;
use stop_words::StopWordsForm;

/// How many tokens the view carries around the selection, or the token scrolled to.
const WINDOW: i32 = 100;
/// The details' width until the divider is moved, and the least of either side.
const DETAILS_W: f32 = 280.0;
const MIN_SIDE: f32 = 280.0;
/// The panes' height at least, and below the compact width.
const MIN_HEIGHT: f32 = 300.0;
const STACKED_HEIGHT: f32 = 280.0;
/// The heading above the steps and the tokens.
const HEADING: f32 = 26.0;
/// The text's height.
const TEXT_HEIGHT: f32 = 64.0;

/// What another screen hands to the analysis.
#[derive(Clone, Debug, PartialEq)]
pub enum Show {
    /// Analyze for this field of the open index (AN-4), from the overview.
    Field(String),
    /// Analyze a document's value (AN-6), from the documents: for its field, if it is indexed.
    Value {
        label: String,
        value: String,
        field: Option<String>,
    },
}

#[derive(Default)]
pub struct AnalysisScreen {
    session: Session<AnalysisView>,
    /// The hand-offs, sent once the session is live.
    pending: Vec<Show>,
    /// The text as typed, and the view's line it was last taken from.
    text: String,
    text_from: Option<(i64, String)>,
    /// The analyzer dialog, while it is open; a key asked to open it in the next frame.
    form: Option<AnalyzerForm>,
    open_form: bool,
    /// The auto stop words dialog, while it is open.
    stop_words: Option<StopWordsForm>,
    open_stop_words: bool,
    /// Focus the text in the next frame.
    focus_text: bool,
}

impl AnalysisScreen {
    /// Starts the analysis's session once: it outlives the index, and leia never ends it.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartAnalysisScreen>(StartAnalysisScreenParams {
                window: Some(WINDOW),
            })
        });
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight, or leia analyzes or searches for stop words.
    pub fn busy(&self) -> bool {
        self.session.busy()
            || !self.pending.is_empty()
            || self.session.view().is_some_and(|v| {
                v.running
                    || v.stop_words.running
                    || v.components.state == AnalysisComponentsState::Loading
            })
    }

    /// Analyzes what another screen handed over, once the session is live.
    pub fn show(&mut self, show: Show) {
        self.pending.push(show);
    }

    /// Takes the answers and this frame's notifications, and sends the hand-offs once it can.
    pub fn poll(&mut self, tr: &crate::i18n::Tr, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
        let Some(session) = self.live().map(|v| v.session) else {
            return;
        };
        for show in std::mem::take(&mut self.pending) {
            let call = match show {
                Show::Field(field) => client.call::<SetAnalysisField>(AnalysisFieldParams {
                    session,
                    field: Some(field),
                }),
                Show::Value {
                    label,
                    value,
                    field,
                } => client.call::<AnalyzeAnalysisValue>(AnalysisValueParams {
                    session,
                    label,
                    value,
                    field,
                }),
            };
            self.session.push(call);
        }
        if let Some(form) = &mut self.form {
            let tried = self.session.view().and_then(|v| v.tried.as_ref());
            let tried_error = tried.and_then(|t| words::opt(tr, &t.error));
            if form.tried(tried.map(|t| t.serial), tried_error.as_deref()) {
                self.form = None;
            }
        }
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&AnalysisView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn call<M: crate::rpc::Method<Result = AnalysisView>>(
        &mut self,
        client: &impl Call,
        params: impl FnOnce(i64) -> M::Params,
    ) {
        if let Some(session) = self.live().map(|v| v.session) {
            self.session.push(client.call::<M>(params(session)));
        }
    }

    fn act(&mut self, client: &impl Call, ask: Ask) {
        match ask {
            Ask::Submit => {
                let text = self.text.clone();
                self.call::<SubmitAnalysis>(client, |session| AnalysisSubmitParams {
                    session,
                    text,
                });
            }
            Ask::Repeat => self.call::<RepeatAnalysis>(client, |session| SessionParams { session }),
            Ask::Field(field) => {
                self.call::<SetAnalysisField>(client, |session| AnalysisFieldParams {
                    session,
                    field,
                });
            }
            Ask::Try(analyzer) => {
                self.call::<TryAnalysisAnalyzer>(client, |session| AnalysisAnalyzerParams {
                    session,
                    analyzer: *analyzer,
                });
            }
            Ask::Drop => {
                self.call::<DropAnalysisFieldAnalyzer>(client, |session| SessionParams { session });
            }
            Ask::Step(row) => {
                self.call::<SelectAnalysisStep>(client, |session| AnalysisRowParams {
                    session,
                    row,
                });
            }
            Ask::Token(row) => {
                self.call::<SelectAnalysisToken>(client, |session| AnalysisRowParams {
                    session,
                    row,
                });
            }
            Ask::Scroll(list, row) => {
                self.call::<ScrollAnalysis>(client, |session| AnalysisScrollParams {
                    session,
                    list,
                    row,
                });
            }
            Ask::Order(by, descending) => {
                self.call::<OrderAnalysis>(client, |session| AnalysisOrderParams {
                    session,
                    by,
                    descending,
                });
            }
            Ask::StopWords(start) => {
                self.call::<StartAnalysisStopWords>(client, |session| AnalysisStopWordsParams {
                    session,
                    fields: start.fields,
                    max_doc_freq: start.max_doc_freq,
                    max_percent_docs: start.max_fraction.map(Float64::Double),
                });
            }
            Ask::StopStopWords => {
                self.call::<StopAnalysisStopWords>(client, |session| SessionParams { session });
            }
            Ask::ClearStopWords => {
                self.call::<ClearAnalysisStopWords>(client, |session| SessionParams { session });
            }
        }
    }

    /// The text follows the view when leia changed it, such as a value handed over; what is typed
    /// stays otherwise.
    fn follow(&mut self, view: &AnalysisView) {
        let from = (view.session, view.line.clone());
        if self.text_from.as_ref() != Some(&from) {
            self.text = view.line.clone();
            self.text_from = Some(from);
        }
    }

    /// Draws the analysis; answers a place to go to, such as the runtimes when none has analysis.
    pub fn ui(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        opened: Option<&OpenIndexResult>,
    ) -> Option<Nav> {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(
                ui,
                &Nav::Analysis.title(tr),
                &tr.t("gui-analysis-description"),
            );
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-analysis-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return None;
        };
        self.follow(&view);
        let mut asks: Vec<Ask> = Vec::new();
        theme::page_header(ui, &Nav::Analysis.title(tr), &subtitle(tr, opened));
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        match view.components.state {
            AnalysisComponentsState::NoAnalysis => {
                let clicked = alert(
                    ui,
                    Kind::Error,
                    &tr.t("common-analysis-no-runtime"),
                    &tr.t("gui-analysis-no-analysis-body"),
                    &[(&tr.t("gui-action-install-runtimes"), Variant::Outline)],
                );
                return clicked.map(|_| Nav::Runtimes);
            }
            AnalysisComponentsState::Failed => {
                let error = words::opt(tr, &view.components.error)
                    .unwrap_or_else(|| tr.t("gui-analysis-no-reason"));
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-analysis-list-failed"),
                    &error,
                    &[],
                );
            }
            AnalysisComponentsState::Loading | AnalysisComponentsState::Loaded => {}
        }
        self.analyzer_bar(ui, &view, &mut asks);
        ui.vertical(|ui| self.text_block(ui, &view, &mut asks));
        if let Some(error) = &view.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-analysis-cannot-analyze"),
                &words::text(tr, error),
                &[],
            );
        }
        let height = if theme::compact(ui) {
            STACKED_HEIGHT
        } else {
            theme::room_below(ui, MIN_HEIGHT)
        };
        if view.steps.is_empty() {
            if view.error.is_none() {
                ui.add_space(24.0);
                states::empty_state(
                    ui,
                    icons::FLASK,
                    &tr.t("gui-analysis-empty-title"),
                    &tr.t("gui-analysis-empty-body"),
                    &[],
                );
            }
        } else {
            asks.extend(panes(ui, &view, height));
        }

        let components = view.components.components.as_ref();
        if std::mem::take(&mut self.open_form) && self.form.is_none() && components.is_some() {
            self.form = Some(AnalyzerForm::new(&view.analyzer, view.field.as_deref()));
        }
        if let Some(form) = &mut self.form {
            let answer = form.show(ui.ctx(), components, view.tried.as_ref().map(|t| t.serial));
            if let Some(analyzer) = answer.tried {
                asks.push(Ask::Try(Box::new(analyzer)));
            }
            if answer.closed {
                self.form = None;
            }
        }
        if std::mem::take(&mut self.open_stop_words) && self.stop_words.is_none() {
            self.stop_words = Some(StopWordsForm::new(&view));
        }
        if let Some(form) = &mut self.stop_words {
            let answer = form.show(ui.ctx(), &view);
            if let Some(start) = answer.start {
                asks.push(Ask::StopWords(start));
            }
            if answer.stop {
                asks.push(Ask::StopStopWords);
            }
            if answer.clear {
                asks.push(Ask::ClearStopWords);
            }
            if answer.closed {
                self.stop_words = None;
            }
        }
        if self.form.is_none() && self.stop_words.is_none() && !keys::typing(ui.ctx()) {
            if ui.memory(|m| m.focused()).is_none() && view.tokens.is_some() {
                ui.memory_mut(|m| m.request_focus(tokens_id()));
            }
            self.keys_of(ui, &view, &mut asks);
        }
        for ask in asks {
            self.act(client, ask);
        }
        None
    }

    /// The field the text is analyzed for, its analyzer in words and whose it is; Drop, the
    /// analyzer's dialog and the stop words'.
    fn analyzer_bar(&mut self, ui: &mut Ui, view: &AnalysisView, asks: &mut Vec<Ask>) {
        let compact = theme::compact(ui);
        Frame::new()
            .fill(c().muted)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin {
                left: 12,
                right: 8,
                top: 8,
                bottom: 8,
            })
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                theme::row(ui, 34.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 10.0;
                    theme::label(
                        ui,
                        crate::words::tr(ui.ctx()).t("gui-analysis-for"),
                        12.0,
                        c().muted_fg,
                        false,
                    );
                    self.field_select(ui, view, asks);
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        self.bar_buttons(ui, view, asks);
                        if !compact {
                            badges(ui, view);
                            analyzer_words(ui, view);
                        }
                    });
                });
                if compact {
                    theme::row(ui, 24.0, |ui| {
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            ui.spacing_mut().item_spacing.x = 8.0;
                            badges(ui, view);
                            analyzer_words(ui, view);
                        });
                    });
                }
            });
    }

    fn field_select(&self, ui: &mut Ui, view: &AnalysisView, asks: &mut Vec<Ask>) {
        let tr = &crate::words::tr(ui.ctx());
        let any = tr.t("gui-analysis-any-field");
        let shown = view.field.as_deref().unwrap_or(&any);
        let mut names: Vec<&str> = vec![&any];
        names.extend(view.fields.iter().map(String::as_str));
        let shown_select = ui.add_enabled_ui(!view.fields.is_empty(), |ui| {
            Select::new("analysis-field", shown, &names)
                .width(160.0)
                .size(Size::Small)
                .show(ui)
        });
        shown_select
            .response
            .on_disabled_hover_text(tr.t("gui-analysis-no-fields"));
        if let Some(i) = shown_select.inner {
            asks.push(Ask::Field(field_at(view, i)));
        }
    }

    fn bar_buttons(&mut self, ui: &mut Ui, view: &AnalysisView, asks: &mut Vec<Ask>) {
        let tr = &crate::words::tr(ui.ctx());
        let stop = ui
            .add_enabled_ui(view.stop_words_unsupported.is_none(), |ui| {
                theme::small_button(ui, &tr.t("common-analyzer-stop-words"), Variant::Outline)
            })
            .inner;
        keys::cap(&stop, "W");
        let stop = match &view.stop_words_unsupported {
            Some(why) => stop.on_disabled_hover_text(tr.t_args(
                "gui-analysis-auto-unsupported",
                &[Arg::text("why", words::text(tr, why))],
            )),
            None => stop.on_hover_text(tr.t("gui-analysis-stop-words-tip")),
        };
        if stop.clicked() {
            self.open_stop_words = true;
        }
        let loaded = view.components.components.is_some();
        let edit = ui
            .add_enabled_ui(loaded, |ui| {
                theme::small_button(ui, &tr.t("common-analyzer"), Variant::Outline)
            })
            .inner
            .on_hover_text(tr.t("gui-analysis-analyzer-tip"))
            .on_disabled_hover_text(tr.t("gui-analysis-components-loading"));
        keys::cap(&edit, "E");
        if edit.clicked() {
            self.open_form = true;
        }
        if view.own {
            let drop = theme::small_button(ui, &tr.t("gui-analysis-drop"), Variant::Ghost)
                .on_hover_text(tr.t("gui-analysis-drop-tip"));
            if drop.clicked() {
                asks.push(Ask::Drop);
            }
        }
    }

    /// The text, a few lines high, with Analyze; Ctrl+Enter analyzes too.
    fn text_block(&mut self, ui: &mut Ui, view: &AnalysisView, asks: &mut Vec<Ask>) {
        let tr = &crate::words::tr(ui.ctx());
        let id = egui::Id::unique("leia-analysis-text");
        if std::mem::take(&mut self.focus_text) {
            ui.memory_mut(|m| m.request_focus(id));
        }
        let focused = ui.memory(|m| m.has_focus(id));
        // Before the text edit, which would take Ctrl+Enter as a line break.
        if focused && ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter)) {
            asks.push(Ask::Submit);
        }
        let stroke = if focused { c().muted_fg } else { c().input };
        ui.spacing_mut().item_spacing.y = 8.0;
        let shown = Frame::new()
            .fill(c().bg)
            .stroke(Stroke::new(1.0, stroke))
            .corner_radius(theme::RADIUS)
            .inner_margin(Margin::symmetric(12, 10))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                egui::ScrollArea::vertical()
                    .max_height(TEXT_HEIGHT)
                    .min_scrolled_height(TEXT_HEIGHT)
                    .id_salt("analysis-text")
                    .show(ui, |ui| {
                        ui.add(
                            egui::TextEdit::multiline(&mut self.text)
                                .id(id)
                                .frame(Frame::NONE)
                                .font(egui::FontId::proportional(13.0))
                                .text_color(c().fg)
                                .hint_text(theme::text(
                                    tr.t("gui-analysis-text-example"),
                                    13.0,
                                    c().faint_fg,
                                    false,
                                ))
                                .desired_rows(3)
                                .desired_width(f32::INFINITY),
                        )
                    })
                    .inner
            });
        let text = shown.inner;
        theme::focus_ring_at(ui, &text, shown.response.rect, theme::RADIUS);
        keys::cap(&text, "/");
        theme::row(ui, 32.0, |ui| {
            ui.spacing_mut().item_spacing.x = 10.0;
            if let Some(origin) = &view.origin {
                theme::icon(ui, icons::FILE_TEXT, 13.0, c().muted_fg);
                theme::truncated(ui, words::text(tr, origin), 12.0, c().muted_fg, false);
            }
            if stale(view, &self.text) {
                theme::label(ui, tr.t("gui-analysis-stale"), 12.0, c().amber, false);
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                let analyze =
                    theme::small_button(ui, &tr.t("gui-analysis-analyze"), Variant::Primary)
                        .on_hover_text(
                            tr.t_args("gui-analysis-analyze-tip", &[Arg::key("key", "Ctrl+Enter")]),
                        );
                if analyze.clicked() {
                    asks.push(Ask::Submit);
                }
                if view.running {
                    theme::spinner(ui, 14.0);
                }
            });
        });
    }

    /// The screen's keys, while nothing takes typing: `/` the text; ← and → the step before and
    /// after; Ctrl+E the analyzer, Ctrl+R
    /// analyzes again, Ctrl+F and Ctrl+Shift+F the next and previous field, Ctrl+Shift+D drops the
    /// field's own analyzer, Ctrl+W the auto stop words; Esc stops their search.
    fn keys_of(&mut self, ui: &Ui, view: &AnalysisView, asks: &mut Vec<Ask>) {
        let pressed = |modifiers, key| ui.input_mut(|i| i.consume_key(modifiers, key));
        let shift = Modifiers::CTRL | Modifiers::SHIFT;
        if pressed(Modifiers::NONE, Key::Slash) {
            self.focus_text = true;
            ui.ctx().request_repaint();
        } else if pressed(Modifiers::CTRL, Key::E) {
            self.open_form = view.components.components.is_some();
        } else if pressed(Modifiers::CTRL, Key::R) {
            asks.push(Ask::Repeat);
        } else if pressed(shift, Key::F) {
            if let Some(field) = next_field(view, false) {
                asks.push(Ask::Field(field));
            }
        } else if pressed(Modifiers::CTRL, Key::F) {
            if let Some(field) = next_field(view, true) {
                asks.push(Ask::Field(field));
            }
        } else if pressed(shift, Key::D) {
            if view.own {
                asks.push(Ask::Drop);
            }
        } else if pressed(Modifiers::CTRL, Key::W) {
            self.open_stop_words = view.stop_words_unsupported.is_none();
        } else if pressed(Modifiers::CTRL, Key::Enter) {
            asks.push(Ask::Submit);
        } else if pressed(Modifiers::NONE, Key::ArrowLeft) {
            if let Some(step) = view.step.filter(|s| *s > 0) {
                asks.push(Ask::Step(step - 1));
            }
        } else if pressed(Modifiers::NONE, Key::ArrowRight) {
            let last = i32::try_from(view.steps.len()).unwrap_or(i32::MAX) - 1;
            if let Some(step) = view.step.filter(|s| *s < last) {
                asks.push(Ask::Step(step + 1));
            }
        } else if pressed(Modifiers::NONE, Key::Escape) && view.stop_words.running {
            asks.push(Ask::StopStopWords);
        }
    }
}

/// What the screen's parts ask of the session.
#[derive(Debug)]
enum Ask {
    Submit,
    Repeat,
    Field(Option<String>),
    Try(Box<AnalysisAnalyzer>),
    Drop,
    Step(i32),
    Token(i32),
    Scroll(i64, i32),
    /// Sorts the tokens by a column, or back to their own order (ADR 0170).
    Order(Option<ListColumn>, bool),
    StopWords(stop_words::Start),
    StopStopWords,
    ClearStopWords,
}

fn subtitle(tr: &crate::i18n::Tr, opened: Option<&OpenIndexResult>) -> String {
    match opened {
        Some(opened) => tr.t_args(
            "gui-analysis-subtitle",
            &[Arg::text("name", crate::shell::file_name(&opened.path))],
        ),
        None => tr.t("gui-analysis-subtitle-no-index"),
    }
}

/// The field of the select's row `i`: none for Any field.
fn field_at(view: &AnalysisView, i: usize) -> Option<String> {
    i.checked_sub(1).and_then(|i| view.fields.get(i)).cloned()
}

/// The next or previous field from the shown one, through Any field.
fn next_field(view: &AnalysisView, forward: bool) -> Option<Option<String>> {
    if view.fields.is_empty() {
        return None;
    }
    let rows = view.fields.len() + 1;
    let at = view
        .field
        .as_ref()
        .and_then(|f| view.fields.iter().position(|g| g == f))
        .map_or(0, |i| i + 1);
    let next = if forward {
        (at + 1) % rows
    } else {
        (at + rows - 1) % rows
    };
    Some(field_at(view, next))
}

/// The analyzer in words, with the stop words of the analysis.
fn analyzer_text(tr: &crate::i18n::Tr, view: &AnalysisView) -> String {
    match words::opt(tr, &view.stop_words_text) {
        Some(stop_words) => format!(
            "{} · {stop_words}",
            words::join(tr, &view.analyzer_text, " · ")
        ),
        None => words::join(tr, &view.analyzer_text, " · "),
    }
}

/// Whose the analyzer is, the field's own or the default, and the field's auto stop words.
fn badges(ui: &mut Ui, view: &AnalysisView) {
    let tr = &crate::words::tr(ui.ctx());
    if view.field_stop_words > 0 {
        theme::badge(
            ui,
            &crate::format::counted(tr, "common-count-stop-words", view.field_stop_words),
            Tone::Warning,
        );
    }
    if view.field.is_some() {
        let (whose, tone) = if view.own {
            ("gui-analysis-own", Tone::Info)
        } else {
            ("gui-analysis-default", Tone::Neutral)
        };
        theme::badge(ui, &tr.t(whose), tone);
    }
}

fn analyzer_words(ui: &mut Ui, view: &AnalysisView) {
    let tr = &crate::words::tr(ui.ctx());
    ui.with_layout(Layout::left_to_right(Align::Center), |ui| {
        ui.add(
            egui::Label::new(theme::text(analyzer_text(tr, view), 12.0, c().fg, false).monospace())
                .truncate(),
        )
        .on_hover_text(analyzer_text(tr, view));
    });
}

/// Whether the text differs from the one analyzed last.
fn stale(view: &AnalysisView, text: &str) -> bool {
    match &view.analyzed_text {
        Some(analyzed) => analyzed != text,
        None => !text.is_empty() && view.error.is_none(),
    }
}

fn tokens_id() -> egui::Id {
    Table::new("analysis-tokens", &[]).id()
}

/// The steps as a chain, then the selected step's tokens or text, split from the selected
/// token's details.
fn panes(ui: &mut Ui, view: &AnalysisView, height: f32) -> Vec<Ask> {
    let top = ui.cursor().top();
    let mut asks = steps_bar(ui, view);
    let height = (height - (ui.cursor().top() - top)).max(MIN_HEIGHT - 60.0);
    let (tokens, ()) = split::split(
        ui,
        "analysis", // not words: the split's id
        ui.available_width() - DETAILS_W - 49.0,
        MIN_SIDE,
        |ui| tokens_pane(ui, view, height),
        |ui| details_pane(ui, view, height),
    );
    asks.extend(tokens);
    asks
}

/// The steps in order, a chip each with its count, the selected one filled; a click selects it.
fn steps_bar(ui: &mut Ui, view: &AnalysisView) -> Vec<Ask> {
    let selected = view.step.and_then(|s| usize::try_from(s).ok());
    let mut asks = Vec::new();
    ui.horizontal_wrapped(|ui| {
        ui.spacing_mut().item_spacing = egui::vec2(6.0, 8.0);
        for (i, step) in view.steps.iter().enumerate() {
            if i > 0 {
                theme::icon(ui, icons::CHEVRON_RIGHT, 12.0, c().faint_fg);
            }
            if step_chip(ui, i, step, selected == Some(i)).clicked() {
                asks.push(Ask::Step(i32::try_from(i).unwrap_or(i32::MAX)));
            }
        }
    });
    asks
}

fn step_chip(ui: &mut Ui, index: usize, step: &AnalysisStep, on: bool) -> egui::Response {
    let tr = &crate::words::tr(ui.ctx());
    let name_color = match (on, step.kind) {
        (true, _) | (false, AnalysisStepKind::Stage) => c().fg,
        (false, AnalysisStepKind::CharFilter) => c().muted_fg,
    };
    let frame = Frame::new()
        .fill(if on { c().accent } else { c().bg })
        .stroke(Stroke::new(1.0, if on { c().muted_fg } else { c().border }))
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::symmetric(10, 5))
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            ui.label(theme::text(step.name.as_str(), 12.0, name_color, on));
            ui.label(theme::text(step_count(tr, step), 12.0, c().muted_fg, false));
        });
    let response = ui
        .interact(
            frame.response.rect,
            egui::Id::unique(("leia-analysis-step", index)),
            egui::Sense::click(),
        )
        .on_hover_cursor(egui::CursorIcon::PointingHand);
    let key = match step.kind {
        AnalysisStepKind::CharFilter => "gui-analysis-step-text-tip",
        AnalysisStepKind::Stage => "gui-analysis-step-tokens-tip",
    };
    response.on_hover_text(tr.t_args(key, &[Arg::key("keys", "← →")]))
}

fn heading(ui: &mut Ui, title: &str, detail: &str) {
    heading_with(ui, title, detail, None);
}

/// A [`heading`] with a `note` after its detail, in a colour of its own.
fn heading_with(ui: &mut Ui, title: &str, detail: &str, note: Option<(String, egui::Color32)>) {
    theme::row(ui, HEADING - 8.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::label(ui, title, 13.0, c().fg, true);
        match note {
            Some((note, colour)) => {
                theme::label(ui, detail, 12.0, c().muted_fg, false);
                theme::truncated(ui, note.as_str(), 12.0, colour, false);
            }
            None => {
                theme::truncated(ui, detail, 12.0, c().muted_fg, false);
            }
        }
    });
}

/// Whether the analysis's terms are in the shown field (ADR 0159): the summary, amber if a term is in
/// no document, or why the lookup failed; none without one, or while it runs.
fn in_index_note(tr: &crate::i18n::Tr, view: &AnalysisView) -> Option<(String, egui::Color32)> {
    let in_index = view.in_index.as_ref()?;
    if let Some(error) = &in_index.error {
        return Some((words::text(tr, error), c().red));
    }
    let summary = in_index.summary.as_ref()?;
    let colour = if in_index.missing > 0 {
        c().amber
    } else {
        c().muted_fg
    };
    Some((words::text(tr, summary), colour))
}

/// How many documents of the shown field hold a token's term: a dash for a term not looked up. A
/// count of documents is data, not formatted by the language.
fn docs_text(doc_freq: i32) -> String {
    if doc_freq < 0 {
        "–".to_owned() // not words
    } else {
        doc_freq.to_string()
    }
}

/// The columns of the tokens' table.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum TokenColumn {
    Position,
    Gap,
    Term,
    Docs,
    Offsets,
    Type,
}

impl TokenColumn {
    /// The tokens' column that leia sorts them by (ADR 0170); none for the gap.
    fn list_column(self) -> Option<ListColumn> {
        match self {
            TokenColumn::Position => Some(ListColumn::Position),
            TokenColumn::Gap => None,
            TokenColumn::Term => Some(ListColumn::Term),
            TokenColumn::Docs => Some(ListColumn::Docs),
            TokenColumn::Offsets => Some(ListColumn::Offsets),
            TokenColumn::Type => Some(ListColumn::Type),
        }
    }
}

const TOKEN_DOCS: f32 = 72.0;
const TOKEN_OFFSETS: f32 = 72.0;
const TOKEN_TYPE: f32 = 100.0;

/// The least room the term keeps; narrower, the type goes first, then the offsets, which the token's
/// details show too.
const TOKEN_TERM: f32 = 120.0;

/// The columns of the tokens' table `width` wide: Docs with the documents looked up (ADR 0159), a gap
/// after it, the right-aligned numbers apart from the offsets.
fn token_columns(docs: bool, width: f32) -> Vec<TokenColumn> {
    use TokenColumn::*;
    let mut kinds = vec![Position, Gap, Term];
    let mut used = 52.0 + 12.0 + TOKEN_TERM;
    if docs {
        kinds.extend([Docs, Gap]);
        used += TOKEN_DOCS + 12.0;
    }
    if used + TOKEN_OFFSETS <= width {
        kinds.push(Offsets);
        used += TOKEN_OFFSETS;
        if used + TOKEN_TYPE <= width {
            kinds.push(Type);
        }
    }
    kinds
}

/// A token of the window with how many documents hold its term, if they were looked up.
struct TokenRow<'a> {
    token: &'a Token,
    docs: Option<i32>,
}

/// A step's count: `text` for a char filter, else its tokens, `+` if leia cut them.
fn step_count(tr: &crate::i18n::Tr, step: &AnalysisStep) -> String {
    match step.kind {
        AnalysisStepKind::CharFilter => tr.t("common-analysis-step-text"),
        AnalysisStepKind::Stage if step.truncated => {
            format!("{}+", num(tr, i64::from(step.tokens)))
        }
        AnalysisStepKind::Stage => num(tr, i64::from(step.tokens)),
    }
}

/// The position: `n`, `n–m` for a token spanning positions, and `·` after a gap.
fn position(token: &Token) -> String {
    let mut s = token.position.to_string();
    if token.position_length > 1 {
        s.push_str(&format!("–{}", token.position + token.position_length - 1));
    }
    if token.position_increment > 1 {
        s.push_str(" ·");
    }
    s
}

fn offsets(token: &Token) -> String {
    format!("{}–{}", token.start_offset, token.end_offset)
}

fn tokens_pane(ui: &mut Ui, view: &AnalysisView, height: f32) -> Vec<Ask> {
    let tr = &crate::words::tr(ui.ctx());
    let step = view
        .step
        .and_then(|s| usize::try_from(s).ok())
        .and_then(|s| view.steps.get(s));
    let Some(step) = step else {
        return Vec::new();
    };
    if step.kind == AnalysisStepKind::CharFilter {
        heading(
            ui,
            &tr.t_args(
                "common-analysis-text-after",
                &[Arg::text("step", &step.name)],
            ),
            &tr.t("gui-analysis-text-after-detail"),
        );
        Frame::new()
            .fill(c().bg)
            .stroke(Stroke::new(1.0, c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(14, 12))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.set_height(height - HEADING - 24.0);
                egui::ScrollArea::vertical()
                    .id_salt("analysis-char-text")
                    .auto_shrink([false, false])
                    .show(ui, |ui| {
                        theme::paragraph(
                            ui,
                            view.char_filter_text.clone().unwrap_or_default(),
                            13.0,
                            c().fg,
                        );
                    });
            });
        return Vec::new();
    }
    let Some(tokens) = &view.tokens else {
        return Vec::new();
    };
    let stacked = tokens
        .tokens
        .iter()
        .filter(|t| t.position_increment == 0)
        .count();
    let mut detail = num(tr, i64::from(tokens.size));
    if step.truncated {
        detail.push_str(" · ");
        detail.push_str(&tr.t("gui-analysis-first-only"));
    }
    if stacked > 0 && usize::try_from(tokens.size).is_ok_and(|n| n == tokens.tokens.len()) {
        detail.push_str(" · ");
        detail.push_str(&tr.t_args(
            "gui-analysis-stacked",
            &[Arg::number("count", stacked as i64)],
        ));
    }
    heading_with(
        ui,
        &tr.t_args(
            "gui-analysis-tokens-after",
            &[Arg::text("step", &step.name)],
        ),
        &detail,
        in_index_note(tr, view),
    );
    let docs = !tokens.doc_freqs.is_empty();
    let rows: Vec<TokenRow> = tokens
        .tokens
        .iter()
        .enumerate()
        .map(|(i, token)| TokenRow {
            token,
            docs: tokens.doc_freqs.get(i).copied(),
        })
        .collect();
    let window = Windowed::new(
        tokens.list,
        usize::try_from(tokens.offset).unwrap_or(0),
        &rows,
        usize::try_from(tokens.size)
            .unwrap_or(0)
            .max(tokens.tokens.len()),
    )
    .selection(usize::try_from(tokens.selected).ok());
    if tokens.size == 0 {
        ui.add_space(24.0);
        states::empty_state(
            ui,
            icons::INBOX,
            &tr.t("gui-analysis-no-tokens"),
            &tr.t_args(
                "gui-analysis-no-token-left",
                &[Arg::text("step", &step.name)],
            ),
            &[],
        );
        return Vec::new();
    }
    let kinds = token_columns(docs, ui.available_width());
    let titles: Vec<String> = kinds
        .iter()
        .map(|kind| match kind {
            TokenColumn::Position => tr.t("common-column-position"),
            TokenColumn::Term => tr.t("common-column-term"),
            TokenColumn::Docs => tr.t("common-column-docs"),
            TokenColumn::Offsets => tr.t("common-column-offsets"),
            TokenColumn::Type => tr.t("common-column-type"),
            TokenColumn::Gap => String::new(),
        })
        .collect();
    let columns: Vec<Column> = kinds
        .iter()
        .zip(&titles)
        .map(|(kind, title)| match kind {
            TokenColumn::Position => Column::right(title, Width::Fixed(52.0)),
            TokenColumn::Gap => Column::spacer(Width::Fixed(12.0)),
            TokenColumn::Term => Column::left(title, Width::Fill(1.0)),
            TokenColumn::Docs => Column::right(title, Width::Fixed(TOKEN_DOCS)),
            TokenColumn::Offsets => Column::left(title, Width::Fixed(TOKEN_OFFSETS)),
            TokenColumn::Type => Column::left(title, Width::Fixed(TOKEN_TYPE)),
        })
        .collect();
    let sorts: Vec<Option<ListColumn>> = kinds.iter().map(|kind| kind.list_column()).collect();
    let refused = list_sort::refusal(tr, tokens.sort.as_ref());
    let mut window = list_sort::windowed(window, tokens.sort.as_ref(), &sorts, refused.as_deref());
    let mut response = TableResponse::default();
    Table::new("analysis-tokens", &columns)
        .height(Height::Fixed(height - HEADING))
        .horizontal_arrows()
        .show_copyable(
            ui,
            &mut window,
            &mut response,
            |ui, row: &TokenRow, column, state| {
                let token = row.token;
                let stacked = token.position_increment == 0;
                let strong = if stacked { c().muted_fg } else { c().fg };
                let faint = if stacked && state == RowState::Normal {
                    c().faint_fg
                } else {
                    c().muted_fg
                };
                match kinds.get(column) {
                    Some(TokenColumn::Position) => {
                        theme::label(ui, position(token), 12.0, faint, false);
                    }
                    Some(TokenColumn::Term) => {
                        theme::truncated(ui, token.term.as_str(), 12.0, strong, false);
                    }
                    Some(TokenColumn::Docs) => {
                        if let Some(count) = row.docs {
                            let colour = if count == 0 { c().amber } else { strong };
                            theme::label(ui, docs_text(count), 12.0, colour, false);
                        }
                    }
                    Some(TokenColumn::Offsets) => {
                        theme::label(ui, offsets(token), 12.0, c().muted_fg, false);
                    }
                    Some(TokenColumn::Type) => {
                        theme::truncated(ui, token.type_.as_str(), 12.0, c().muted_fg, false);
                    }
                    Some(TokenColumn::Gap) | None => {}
                }
            },
            |row| {
                let token = row.token;
                kinds
                    .iter()
                    .map(|kind| match kind {
                        TokenColumn::Position => position(token),
                        TokenColumn::Term => token.term.clone(),
                        TokenColumn::Docs => row.docs.map(docs_text).unwrap_or_default(),
                        TokenColumn::Offsets => offsets(token),
                        TokenColumn::Type => token.type_.clone(),
                        TokenColumn::Gap => String::new(),
                    })
                    .collect()
            },
        );
    asks_of(tokens.list, &sorts, &response)
}

/// What the tokens' table asked for; `columns` is the list column of each of its columns.
fn asks_of(list: i64, columns: &[Option<ListColumn>], response: &TableResponse) -> Vec<Ask> {
    let row = |r: usize| i32::try_from(r).unwrap_or(i32::MAX);
    let mut asks = Vec::new();
    if let Some((by, descending)) = response.sort.and_then(|s| list_sort::asked(s, columns)) {
        asks.push(Ask::Order(Some(by), descending));
    }
    if response.stop_sorting {
        asks.push(Ask::Order(None, false));
    }
    if let Some(r) = response.load {
        asks.push(Ask::Scroll(list, row(r)));
    }
    if let Some(r) = response.select.or(response.activate) {
        asks.push(Ask::Token(row(r)));
    }
    asks
}

/// The selected token: its term, where it stands, and every attribute leia read of it.
fn details_pane(ui: &mut Ui, view: &AnalysisView, height: f32) {
    let token = view.tokens.as_ref().and_then(|tokens| {
        let at = usize::try_from(tokens.selected - tokens.offset).ok()?;
        tokens.tokens.get(at)
    });
    let Some(token) = token else {
        return;
    };
    let tr = &crate::words::tr(ui.ctx());
    egui::ScrollArea::vertical()
        .id_salt("analysis-details")
        .max_height(height)
        .auto_shrink([false, true])
        .show(ui, |ui| {
            ui.spacing_mut().item_spacing.y = 10.0;
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 4.0;
                theme::truncated(ui, token.term.as_str(), 16.0, c().fg, true);
                let place = if token.position_increment == 0 {
                    tr.t("gui-analysis-stacked-on")
                } else {
                    tr.t_args(
                        "gui-analysis-position",
                        &[Arg::text("position", token.position.to_string())],
                    )
                };
                theme::label(ui, place, 12.0, c().muted_fg, false);
            });
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 4.0;
                prop(
                    ui,
                    &tr.t("gui-analysis-attr-position"),
                    &token.position.to_string(),
                    false,
                );
                prop(
                    ui,
                    &tr.t("gui-analysis-attr-increment"),
                    &token.position_increment.to_string(),
                    false,
                );
                prop(
                    ui,
                    &tr.t("gui-analysis-attr-length"),
                    &token.position_length.to_string(),
                    false,
                );
                prop(
                    ui,
                    &tr.t("gui-analysis-attr-offsets"),
                    &offsets(token),
                    false,
                );
                prop(ui, &tr.t("gui-analysis-attr-type"), &token.type_, false);
            });
            let mut attribute: Option<&str> = None;
            for a in &token.attributes {
                if attribute != Some(a.attribute.as_str()) {
                    theme::rule(ui);
                    theme::label(ui, a.attribute.as_str(), 13.0, c().fg, true);
                    attribute = Some(a.attribute.as_str());
                }
                prop(ui, &a.key, &a.value, true);
            }
        });
}

fn prop(ui: &mut Ui, label: &str, value: &str, mono: bool) {
    theme::row(ui, 16.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        ui.allocate_ui(egui::vec2(96.0, 16.0), |ui| {
            theme::truncated(ui, label, 12.0, c().muted_fg, false);
        });
        let text = theme::text(value, 12.0, c().fg, false);
        let text = if mono { text.monospace() } else { text };
        let response = ui.add(egui::Label::new(text).truncate());
        theme::copy_menu(ui, &response, value.to_owned());
    });
}

#[cfg(test)]
mod tests;
