//! The check (features CH-1 to CH-3 of leia's `docs/ui/features.md`): Lucene's `CheckIndex` over
//! the indexes of the open path. The indexes come with the segments of their latest commits, each
//! marked to be checked or not, and nothing marked checks everything (CH-1). The level and the
//! threads are the runtime's choices (CH-2). The check is a job, its report following its end as it
//! comes, and its outcome is joined to the targets with the problems worded (CH-3). All of it is the
//! check session's `CheckView` (leia's ADR 0146). This side keeps the cursor, which costs no call,
//! and the output pane's scroll, which moves the view's window of lines (`widgets::output`).
//!
//! Like the commits, it needs no reader. Its session starts when the place is first shown, not with
//! each index, as nothing jumps into it.

use egui::{CornerRadius, Key, Modifiers, Sense, Stroke, Ui, pos2, vec2};

use crate::{
    format::{num, size},
    i18n::Arg,
    methods::{
        CancelCheck, ListCheckTargetsAgain, RunCheck, ScrollCheckOutput, SetCheckLevel,
        SetCheckThreads, StartCheckScreen, ToggleCheck, ToggleCheckAll,
    },
    protocol::{
        CheckIndexRow, CheckLevelParams, CheckLineTone, CheckListing, CheckMark, CheckScrollParams,
        CheckSegmentRow, CheckState, CheckThreadsParams, CheckToggleParams, CheckTone, CheckView,
        SessionChanged, SessionParams, StartCheckScreenParams,
    },
    rpc::{Call, Client},
    screens::Nav,
    session::Session,
    shell,
    widgets::jobs::{Job, job_row},
    words,
};
use leia_widgets::{
    alert::{Kind, alert},
    icons, keys,
    output::{self, Lines, Output},
    table::{Column, HEADER, Height, ROW, SortKey, Table, TableResponse, WholeRows, Width},
    theme::{self, Variant, c},
};
use leia_widgets::{button::Size, field::Select};

/// How many lines of the output the view carries on either side of its anchor: more than a pane
/// shows, as the TUI's.
const WINDOW: i32 = 200;
/// The targets take at most this share of the room below the toolbar.
const TARGETS_SHARE: f32 = 0.4;
/// The output's least height.
const MIN_OUTPUT: f32 = 160.0;

/// A row of the targets: an index, or one of its segments.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Row {
    pub index: usize,
    /// The segment's position in its index's, none for the index itself.
    pub segment: Option<usize>,
}

#[derive(Default)]
pub struct CheckScreen {
    session: Session<CheckView>,
    /// The row the cursor is on, the screen's own (ADR 0146 §5).
    cursor: usize,
    /// Counts the checks started here, so that each report scrolls on its own.
    run: i64,
    /// The output takes the focus in the next frame, once a check starts.
    focus_output: bool,
}

/// What the screen's parts ask of the session.
#[derive(Clone, Debug, PartialEq)]
pub enum Ask {
    Toggle(Row),
    ToggleAll,
    Level(i32),
    Threads(i32),
    Run,
    Cancel,
    ListAgain,
    Scroll(usize, bool),
}

impl CheckScreen {
    /// Starts the check's session once it is shown, and again once leia ended it, as it does when
    /// another index opens.
    pub fn ensure_started(&mut self, client: &impl Call) {
        self.session.ensure_started(client, |c| {
            c.call::<StartCheckScreen>(StartCheckScreenParams {
                window: Some(WINDOW),
            })
        });
    }

    /// Another index opened: a start that failed is tried again for it; the cursor was the last
    /// one's.
    pub fn index_changed(&mut self) {
        if self.session.view().is_none() && self.session.error.is_some() && !self.session.busy() {
            self.session.forget();
        }
        self.cursor = 0;
        self.run += 1;
    }

    /// Whether the first view is still to come.
    pub fn waiting(&self) -> bool {
        self.session.view().is_none() && self.session.error.is_none()
    }

    /// Whether a call is in flight, the targets are being listed or a check runs.
    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.session.view().is_some_and(|v| {
                v.check == CheckState::Running || v.listing == CheckListing::Loading
            })
    }

    /// Takes the answers and this frame's notifications.
    pub fn poll(&mut self, client: &impl Call, changes: &[SessionChanged]) {
        self.session.update(client, changes);
    }

    /// The live view, for an operation: none once leia ended the session.
    fn live(&self) -> Option<&CheckView> {
        self.session.view().filter(|_| !self.session.closed())
    }

    fn act(&mut self, client: &impl Call, ask: Ask) {
        let Some(view) = self.live() else {
            return;
        };
        let session = view.session;
        let call = match ask {
            Ask::Toggle(row) => client.call::<ToggleCheck>(toggle_params(view, row)),
            Ask::ToggleAll => client.call::<ToggleCheckAll>(SessionParams { session }),
            Ask::Level(level) => client.call::<SetCheckLevel>(CheckLevelParams { session, level }),
            Ask::Threads(threads) => {
                client.call::<SetCheckThreads>(CheckThreadsParams { session, threads })
            }
            Ask::Run => {
                // A new report scrolls anew, following its end, as the session's does.
                self.run += 1;
                self.focus_output = true;
                client.call::<RunCheck>(SessionParams { session })
            }
            Ask::Cancel => client.call::<CancelCheck>(SessionParams { session }),
            Ask::ListAgain => client.call::<ListCheckTargetsAgain>(SessionParams { session }),
            Ask::Scroll(top, follow) => client.call::<ScrollCheckOutput>(CheckScrollParams {
                session,
                top: i32::try_from(top).unwrap_or(i32::MAX),
                follow,
            }),
        };
        self.session.push(call);
    }

    /// The title bar's action: list the indexes and their segments again, Ctrl+R.
    pub fn actions(&mut self, ui: &mut Ui, client: &Client) {
        if self.live().is_none() {
            return;
        }
        let tr = &crate::words::tr(ui.ctx());
        let again = theme::small_button(ui, &tr.t("gui-action-list-again"), Variant::Outline)
            .on_hover_text(tr.t("gui-check-list-again-tip"));
        keys::cap(&again, "R");
        if again.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::R)) {
            self.act(client, Ask::ListAgain);
        }
    }

    /// Draws the check.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client) {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(ui, &Nav::Check.title(tr), &tr.t("gui-check-description"));
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-check-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return;
        };
        let mut asks = Vec::new();
        let running = view.check == CheckState::Running;
        theme::page_header(ui, &Nav::Check.title(tr), &tr.t("gui-check-description"));
        toolbar(ui, &view, &mut asks);
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        if status(ui, &view) {
            asks.push(Ask::Cancel);
        }
        if running && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
            asks.push(Ask::Cancel);
        }

        match view.listing {
            CheckListing::NotLoaded | CheckListing::Loading => {
                theme::row(ui, 20.0, |ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::spinner(ui, 14.0);
                    let text = words::opt(tr, &view.listing_text)
                        .unwrap_or_else(|| tr.t("common-check-listing"));
                    theme::label(ui, text, 13.0, c().muted_fg, false);
                });
            }
            CheckListing::Failed => {
                let text = words::opt(tr, &view.listing_text).unwrap_or_default();
                if alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-check-list-failed"),
                    &text,
                    &[(&tr.t("gui-action-list-again"), Variant::Outline)],
                )
                .is_some()
                {
                    asks.push(Ask::ListAgain);
                }
            }
            CheckListing::Loaded => {}
        }

        let rows = rows(&view);
        if !rows.is_empty() {
            self.cursor = self.cursor.min(rows.len() - 1);
            let room = theme::room_below(ui, 0.0);
            let whole = HEADER + 1.0 + rows.len() as f32 * ROW;
            let most = ((room - 36.0) * TARGETS_SHARE).max(HEADER + 1.0 + 3.0 * ROW);
            let height = if whole <= most {
                Height::Auto
            } else {
                Height::Fixed(most)
            };
            let (table_id, answer) = targets(ui, &view, &rows, self.cursor, height, running);
            if let Some(row) = answer.select {
                self.cursor = row;
            }
            if let Some(row) = answer.toggle {
                self.cursor = row;
                asks.push(Ask::Toggle(rows[row]));
            }
            let focused = ui.memory(|m| m.has_focus(table_id));
            if answer.activate.is_some() && !running {
                asks.push(Ask::Run);
            }
            if focused && !running && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Space)) {
                asks.push(Ask::Toggle(rows[self.cursor]));
            }
            if ui.memory(|m| m.focused()).is_none() {
                ui.memory_mut(|m| m.request_focus(table_id));
            }
        }

        let lines: Vec<(&str, output::Tone)> = view
            .lines
            .iter()
            .map(|l| (l.text.as_str(), tone(l.tone)))
            .collect();
        let report = Lines {
            list: view.session * 1_000_000 + self.run,
            count: usize::try_from(view.line_count).unwrap_or(0),
            widest: usize::try_from(view.widest).unwrap_or(0),
            follow: view.follow,
            offset: usize::try_from(view.offset).unwrap_or(0),
            lines: &lines,
        };
        let height = theme::room_below(ui, MIN_OUTPUT + 28.0) - 28.0;
        let (output_title, empty_title, empty_body) = (
            tr.t("gui-check-output"),
            tr.t("gui-check-empty-title"),
            tr.t("gui-check-empty-body"),
        );
        let pane = Output::new("check-output", &output_title)
            .height(height)
            .empty(&empty_title, &empty_body);
        if self.focus_output {
            ui.memory_mut(|m| m.request_focus(pane.id()));
            self.focus_output = false;
        }
        if let Some((top, follow)) = pane.show(ui, &report).scroll {
            asks.push(Ask::Scroll(top, follow));
        }

        for ask in asks {
            self.act(client, ask);
        }
    }
}

/// The rows of the targets: each index, then its segments.
pub fn rows(view: &CheckView) -> Vec<Row> {
    let mut rows = Vec::new();
    for (index, i) in view.indexes.iter().enumerate() {
        rows.push(Row {
            index,
            segment: None,
        });
        rows.extend((0..i.segments.len()).map(|s| Row {
            index,
            segment: Some(s),
        }));
    }
    rows
}

/// The toggle of a row: the index by its position, a segment by its name.
pub fn toggle_params(view: &CheckView, row: Row) -> CheckToggleParams {
    let segment = row.segment.and_then(|s| {
        view.indexes
            .get(row.index)
            .and_then(|i| i.segments.get(s))
            .map(|s| s.target.name.clone())
    });
    CheckToggleParams {
        session: view.session,
        index: i32::try_from(row.index).unwrap_or(i32::MAX),
        segment,
    }
}

/// Whether every index is marked whole: Mark all then clears the marks, as leia's toggle does.
pub fn all_marked(view: &CheckView) -> bool {
    !view.indexes.is_empty() && view.indexes.iter().all(|i| i.mark == CheckMark::All)
}

/// A level as the select says it: `2 · integrity`.
pub fn level_text(level: i32, name: &str) -> String {
    format!("{level} · {name}")
}

/// The level and the threads, Mark all, and the check of the marked or of everything.
fn toolbar(ui: &mut Ui, view: &CheckView, asks: &mut Vec<Ask>) {
    let tr = &crate::words::tr(ui.ctx());
    let running = view.check == CheckState::Running;
    let compact = theme::compact(ui);
    theme::row(ui, 34.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        let levels: Vec<String> = view
            .levels
            .iter()
            .map(|l| level_text(l.level, &words::text(tr, &l.name)))
            .collect();
        let current = view
            .levels
            .iter()
            .find(|l| l.level == view.level)
            .map_or_else(
                || "–".to_owned(),
                |l| level_text(l.level, &words::text(tr, &l.name)),
            );
        let has_levels = !levels.is_empty();
        let level = ui.add_enabled_ui(has_levels && !running, |ui| {
            theme::label(ui, tr.t("common-check-level"), 12.0, c().muted_fg, false);
            let options: Vec<&str> = levels.iter().map(String::as_str).collect();
            Select::new("check-level", &current, &options)
                .width(150.0)
                .size(Size::Small)
                .show(ui)
        });
        if !has_levels {
            level
                .response
                .on_disabled_hover_text(tr.t("gui-check-no-levels"));
        }
        if let Some(i) = level.inner {
            asks.push(Ask::Level(view.levels[i].level));
        }
        ui.add_space(8.0);
        let threads: Vec<String> = view.thread_choices.iter().map(|t| t.to_string()).collect();
        let has_threads = !threads.is_empty();
        let current = if has_threads {
            view.threads.to_string()
        } else {
            "–".to_owned()
        };
        let chosen = ui.add_enabled_ui(has_threads && !running, |ui| {
            theme::label(ui, tr.t("common-check-threads"), 12.0, c().muted_fg, false);
            let options: Vec<&str> = threads.iter().map(String::as_str).collect();
            Select::new("check-threads", &current, &options)
                .width(80.0)
                .size(Size::Small)
                .show(ui)
        });
        if !has_threads {
            chosen
                .response
                .on_disabled_hover_text(tr.t("gui-check-one-thread"));
        }
        if let Some(i) = chosen.inner {
            asks.push(Ask::Threads(view.thread_choices[i]));
        }
        if !compact {
            ui.add_space(8.0);
        }
        let has_rows = !view.indexes.is_empty();
        let mark_all = ui
            .add_enabled_ui(has_rows && !running, |ui| {
                theme::small_button(
                    ui,
                    &tr.t(if all_marked(view) {
                        "gui-check-clear-marks"
                    } else {
                        "gui-check-mark-all"
                    }),
                    Variant::Ghost,
                )
            })
            .inner;
        keys::cap(&mark_all, "A");
        if has_rows
            && !running
            && (mark_all.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::A)))
        {
            asks.push(Ask::ToggleAll);
        }
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            let label = tr.t(if view.marked {
                "gui-check-marked"
            } else {
                "gui-check-all"
            });
            let go = ui
                .add_enabled_ui(has_rows && !running, |ui| {
                    theme::small_button(ui, &label, Variant::Primary)
                })
                .inner
                .on_hover_text(tr.t_args(
                    if view.marked {
                        "gui-check-marked-tip"
                    } else {
                        "gui-check-all-tip"
                    },
                    &[Arg::key("enter", "Enter"), Arg::key("space", "Space")],
                ));
            keys::cap(&go, "⏎");
            if go.clicked() {
                asks.push(Ask::Run);
            }
        });
    });
}

/// The check's state: the job while it runs, else how it went. Answers whether Cancel was clicked.
fn status(ui: &mut Ui, view: &CheckView) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let status = words::text(tr, &view.status);
    match view.check {
        CheckState::Idle => false,
        CheckState::Running => {
            let job = Job {
                label: status,
                fraction: None,
                detail: run_detail(tr, view),
                place: None,
                link: None,
                failed: false,
                done: false,
            };
            job_row(ui, &job, &[(&tr.t("gui-action-cancel"), Variant::Ghost)]).is_some()
        }
        CheckState::Done if view.tone == CheckTone::Bad => {
            let found = problems(tr, view);
            if found.is_empty() {
                status_line(ui, &status, CheckTone::Bad);
            } else {
                alert(ui, Kind::Error, &status, &found.join("\n"), &[]);
            }
            false
        }
        CheckState::Failed => {
            status_line(ui, &status, CheckTone::Bad);
            false
        }
        CheckState::Done | CheckState::Stopped => {
            status_line(ui, &status, view.tone);
            false
        }
    }
}

/// The level and the threads of a running check, beside its status.
fn run_detail(tr: &crate::i18n::Tr, view: &CheckView) -> String {
    let mut parts = Vec::new();
    if let Some(l) = view.levels.iter().find(|l| l.level == view.level) {
        parts.push(tr.t_args(
            "gui-check-level-of",
            &[Arg::text(
                "level",
                level_text(l.level, &words::text(tr, &l.name)),
            )],
        ));
    }
    if !view.thread_choices.is_empty() {
        parts.push(crate::format::counted(
            tr,
            "common-count-threads",
            view.threads,
        ));
    }
    parts.join(" · ")
}

/// A line of the outcome: OK in green, BAD in red, else plain.
fn status_line(ui: &mut Ui, text: &str, tone: CheckTone) {
    let (glyph, color, fg) = match tone {
        CheckTone::Ok => (icons::SHIELD_CHECK, c().green, c().green),
        CheckTone::Bad => (icons::CIRCLE_X, c().red, c().red),
        CheckTone::Plain => (icons::INFO, c().muted_fg, c().fg),
    };
    theme::row(ui, 20.0, |ui| {
        ui.spacing_mut().item_spacing.x = 8.0;
        theme::icon(ui, glyph, 15.0, color);
        theme::label(ui, text, 13.0, fg, true);
    });
}

/// What a BAD check found, a line each: an index's problems, its segments' errors and what it found
/// of indexes no longer listed.
pub fn problems(tr: &crate::i18n::Tr, view: &CheckView) -> Vec<String> {
    let mut found = Vec::new();
    for index in &view.indexes {
        let name = display_name(index);
        for problem in &index.problems {
            found.push(format!("{name}: {}", words::text(tr, problem)));
        }
        for segment in &index.segments {
            if let Some(error) = segment.outcome.as_ref().and_then(|o| o.error.as_deref()) {
                found.push(format!(
                    "{name}: {} ({}{}): {}",
                    segment.target.name,
                    crate::format::counted(tr, "common-count-docs", segment.target.max_doc),
                    segment
                        .target
                        .size_bytes
                        .map_or_else(String::new, |s| format!(", {}", size(tr, s))),
                    first_line(error)
                ));
            }
        }
    }
    for unlisted in &view.unlisted {
        let summary = words::text(tr, &unlisted.summary);
        let head = if unlisted.named {
            format!("{}: {summary}", unlisted.name)
        } else {
            summary
        };
        found.push(head);
        for problem in &unlisted.problems {
            found.push(format!("{}: {}", unlisted.name, words::text(tr, problem)));
        }
    }
    found
}

/// An index's name: below the opened path, or the opened folder's own where it is the path.
pub fn display_name(index: &CheckIndexRow) -> String {
    if index.name == "." || index.name.is_empty() {
        shell::file_name(&index.target.path).to_owned()
    } else {
        index.name.clone()
    }
}

fn first_line(s: &str) -> &str {
    s.lines().next().unwrap_or(s)
}

fn tone(tone: CheckLineTone) -> output::Tone {
    match tone {
        CheckLineTone::Plain => output::Tone::Plain,
        CheckLineTone::Warning => output::Tone::Warning,
        CheckLineTone::Error => output::Tone::Error,
    }
}

/// What the targets' table asks: the cursor moved, a box clicked, Enter.
#[derive(Default)]
struct TargetsAnswer {
    select: Option<usize>,
    toggle: Option<usize>,
    activate: Option<usize>,
}

/// A target as the table draws it.
enum Target<'a> {
    Index(&'a CheckIndexRow),
    Segment(&'a CheckSegmentRow),
}

fn targets(
    ui: &mut Ui,
    view: &CheckView,
    rows: &[Row],
    cursor: usize,
    height: Height,
    running: bool,
) -> (egui::Id, TargetsAnswer) {
    let tr = &crate::words::tr(ui.ctx());
    let items: Vec<(usize, Target<'_>)> = rows
        .iter()
        .enumerate()
        .map(|(i, r)| {
            let index = &view.indexes[r.index];
            let target = match r.segment {
                None => Target::Index(index),
                Some(s) => Target::Segment(&index.segments[s]),
            };
            (i, target)
        })
        .collect();
    // A tree: the indexes, each with its segments under it, which sort among themselves.
    let mut whole = WholeRows::new(&items, |(_, target): &(usize, Target<'_>), column| {
        match (target, column) {
            (Target::Index(index), 2) => SortKey::text(display_name(index)),
            (Target::Segment(segment), 2) => SortKey::text(segment.target.name.as_str()),
            (target, 3) => SortKey::opt_int(docs(target)),
            (Target::Segment(segment), 4) => SortKey::opt_int(segment.target.size_bytes),
            _ => SortKey::None,
        }
    })
    .tree(|(_, target)| usize::from(matches!(target, Target::Segment(_))))
    .list(view.session)
    .selection(Some(cursor));
    let compact = theme::compact(ui);
    let (target_title, docs_title, size_title) = (
        tr.t("gui-check-col-target"),
        tr.t("common-column-docs"),
        tr.t("common-column-size"),
    );
    let full = [
        Column::spacer(Width::Fixed(28.0)),
        Column::spacer(Width::Fixed(22.0)),
        Column::left(&target_title, Width::Fixed(220.0)),
        Column::right(&docs_title, Width::Fixed(72.0)),
        Column::right(&size_title, Width::Fixed(92.0)),
        Column::spacer(Width::Fixed(24.0)),
        Column::spacer(Width::Fill(1.0)),
    ];
    // Below the compact width: no detail column.
    let narrow = [
        Column::spacer(Width::Fixed(28.0)),
        Column::spacer(Width::Fixed(22.0)),
        Column::left(&target_title, Width::Fill(1.0)),
        Column::right(&docs_title, Width::Fixed(64.0)),
        Column::right(&size_title, Width::Fixed(92.0)),
    ];
    let columns: &[Column<'_>] = if compact { &narrow } else { &full };
    let table = Table::new("check-targets", columns).height(height);
    let id = table.id();
    let mut toggle = None;
    let mut answer = TableResponse::default();
    table.show_copyable(
        ui,
        &mut whole,
        &mut answer,
        |ui, (i, target), column, _| match (target, column) {
            (Target::Index(index), 0) => {
                if mark_box(ui, index.mark, !running).clicked() {
                    toggle = Some(*i);
                }
            }
            (Target::Segment(segment), 0) => {
                let mark = if segment.marked {
                    CheckMark::All
                } else {
                    CheckMark::None
                };
                if mark_box(ui, mark, !running).clicked() {
                    toggle = Some(*i);
                }
            }
            (Target::Index(index), 1) => outcome(ui, index.outcome.as_ref().map(|o| o.clean)),
            (Target::Segment(segment), 1) => {
                outcome(ui, segment.outcome.as_ref().map(|o| o.error.is_none()))
            }
            (Target::Index(index), 2) => {
                theme::truncated(ui, display_name(index), 12.0, c().fg, true);
            }
            (Target::Segment(segment), 2) => {
                ui.add_space(18.0);
                theme::truncated(ui, &segment.target.name, 12.0, c().fg, false);
            }
            (_, 3) => {
                if let Some(docs) = docs(target) {
                    theme::label(ui, num(tr, docs), 12.0, c().fg, false);
                }
            }
            (Target::Segment(segment), 4) => {
                if let Some(bytes) = segment.target.size_bytes {
                    theme::label(ui, size(tr, bytes), 12.0, c().muted_fg, false);
                }
            }
            (target, 6) => {
                let (text, error) = detail(tr, target);
                let color = if error { c().red } else { c().muted_fg };
                theme::truncated(ui, &text, 12.0, color, false);
            }
            _ => {}
        },
        |(_, target)| {
            let name = match target {
                Target::Index(index) => display_name(index),
                Target::Segment(segment) => segment.target.name.clone(),
            };
            let bytes = match target {
                Target::Segment(segment) => segment.target.size_bytes.map(|b| size(tr, b)),
                Target::Index(_) => None,
            };
            let mut texts = vec![
                String::new(),
                String::new(),
                name,
                docs(target).map(|d| d.to_string()).unwrap_or_default(),
                bytes.unwrap_or_default(),
            ];
            if !compact {
                texts.push(String::new());
                texts.push(detail(tr, target).0);
            }
            texts
        },
    );
    (
        id,
        TargetsAnswer {
            select: answer.select,
            toggle,
            activate: answer.activate,
        },
    )
}

/// An index's documents, its segments' together; a segment's own.
fn docs(target: &Target<'_>) -> Option<i64> {
    match target {
        Target::Index(index) if !index.target.segments.is_empty() => Some(
            index
                .target
                .segments
                .iter()
                .map(|s| i64::from(s.max_doc))
                .sum(),
        ),
        Target::Index(_) => None,
        Target::Segment(segment) => Some(i64::from(segment.target.max_doc)),
    }
}

/// The detail of a row and whether it is an error: an index's commit, or why it can't be read; a
/// segment's error once checked.
fn detail(tr: &crate::i18n::Tr, target: &Target<'_>) -> (String, bool) {
    match target {
        Target::Index(index) => {
            if let Some(error) = &index.target.error {
                return (first_line(error).to_owned(), true);
            }
            let mut text = index
                .target
                .segments_file
                .clone()
                .map_or_else(String::new, |f| {
                    format!(
                        "{f} · {}",
                        crate::format::counted(
                            tr,
                            "common-count-segments",
                            index.target.segments.len()
                        )
                    )
                });
            if index.target.skipped {
                text = tr.t_args("gui-check-skipped", &[Arg::text("text", &text)]);
            }
            (text, false)
        }
        Target::Segment(segment) => segment
            .outcome
            .as_ref()
            .and_then(|o| o.error.as_deref())
            .map_or((String::new(), false), |e| (first_line(e).to_owned(), true)),
    }
}

/// ✓ or ✗ once checked; nothing before.
fn outcome(ui: &mut Ui, clean: Option<bool>) {
    match clean {
        Some(true) => {
            theme::icon(ui, icons::CHECK, 14.0, c().green);
        }
        Some(false) => {
            theme::icon(ui, icons::X, 14.0, c().red);
        }
        None => {}
    }
}

/// The box of a row: all, some or none of it marked; a click answers, the caller decides.
fn mark_box(ui: &mut Ui, mark: CheckMark, enabled: bool) -> egui::Response {
    let tr = crate::words::tr(ui.ctx());
    ui.add_enabled_ui(enabled, |ui| {
        if mark != CheckMark::Some {
            return theme::checkbox(ui, mark == CheckMark::All);
        }
        let (rect, response) = ui.allocate_exact_size(vec2(16.0, 16.0), Sense::click());
        let fill = if ui.is_enabled() {
            c().primary
        } else {
            c().faint_fg
        };
        ui.painter().rect_filled(rect, CornerRadius::same(4), fill);
        let y = rect.center().y;
        ui.painter().line_segment(
            [
                pos2(rect.center().x - 4.0, y),
                pos2(rect.center().x + 4.0, y),
            ],
            Stroke::new(2.0, c().primary_fg),
        );
        theme::focus_ring(ui, &response, 4);
        response.on_hover_cursor(egui::CursorIcon::PointingHand)
    })
    .inner
    .on_hover_text(tr.t(match mark {
        CheckMark::None => "gui-check-mark-none",
        CheckMark::Some => "gui-check-mark-some",
        CheckMark::All => "gui-check-mark-all-marked",
    }))
}

#[cfg(test)]
mod tests;
