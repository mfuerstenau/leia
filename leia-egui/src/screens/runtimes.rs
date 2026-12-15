//! The runtimes window (features RT-1 to RT-6): the runtimes and the unused files to check, the
//! mirror, the install with its progress and its retry question, and the outcome. All of it is the
//! session's `RuntimesView` (leia's ADR 0148); this side keeps only the mirror chosen in the
//! retry question.

use egui::{Align, Color32, Frame, Key, Layout, Margin, Modifiers, Stroke, Ui, vec2};

use crate::{
    format,
    i18n::{Arg, Tr},
    methods::{
        AnswerRuntimesRetry, CancelRuntimesInstall, CheckRuntimesSection, InstallRuntimes,
        StartRuntimesWindow, ToggleRuntimesRow, UseRuntimesMirror,
    },
    protocol::{
        InstallAnswer, InstallJarState, InstallResultKind, MirrorInfo, RuntimeFolder,
        RuntimesLineTone, RuntimesMirrorParams, RuntimesRetry, RuntimesRetryMirror,
        RuntimesRetryParams, RuntimesRow, RuntimesRowKind, RuntimesRowParams,
        RuntimesSectionParams, RuntimesView, RuntimesWindowState, SessionChanged, SessionParams,
        StartRuntimesWindowParams,
    },
    rpc::{Call, Client},
    screens::Nav,
    session::Session,
    widgets::jobs::{self, Job},
    words,
};
use leia_widgets::{
    alert::{Kind, alert},
    dialog::Dialog,
    table::{Column, SortKey, Table, WholeRows, Width},
    theme::{self, Tone, Variant},
};

/// The table's columns: the checkbox, the runtime, the majors it reads (folded into the runtime's
/// second line when narrow), the state and the size.
#[derive(Clone, Copy, PartialEq, Eq)]
enum Col {
    Check,
    Runtime,
    Majors,
    State,
    Size,
}

/// Below this width, the majors go into the runtime's second line.
const NARROW: f32 = 560.0;

/// The titles of the table's columns, in the language: the runtime, the majors, the state and the
/// size.
fn titles(tr: &Tr) -> [String; 4] {
    [
        tr.t("gui-runtimes-col-runtime"),
        tr.t("gui-runtimes-col-majors"),
        tr.t("gui-runtimes-col-state"),
        tr.t("gui-runtimes-col-download"),
    ]
}

fn columns<'a>(width: f32, titles: &'a [String; 4]) -> Vec<(Col, Column<'a>)> {
    let mut columns = vec![
        (Col::Check, Column::spacer(Width::Fixed(28.0))),
        (Col::Runtime, Column::left(&titles[0], Width::Fill(0.42))),
    ];
    if width >= NARROW {
        columns.push((Col::Majors, Column::left(&titles[1], Width::Fill(0.3))));
    }
    columns.push((Col::State, Column::left(&titles[2], Width::Fill(0.28))));
    columns.push((Col::Size, Column::right(&titles[3], Width::Fixed(90.0))));
    columns
}

#[derive(Default)]
pub struct RuntimesScreen {
    session: Session<RuntimesView>,
    retry_choice: Option<(String, usize)>,
}

impl RuntimesScreen {
    /// Starts the window's session once it is shown, and again if leia ended it.
    pub fn ensure_started(&mut self, client: &Client) {
        self.session.ensure_started(client, |c| {
            c.call::<StartRuntimesWindow>(StartRuntimesWindowParams {})
        });
    }

    /// Reads the runtimes again: a new session, the old one closed.
    fn restart(&mut self, client: &Client) {
        let start = client.call::<StartRuntimesWindow>(StartRuntimesWindowParams {});
        self.session.start(client, start);
    }

    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.session.view().is_some_and(|v| {
                matches!(
                    v.state,
                    RuntimesWindowState::Planning
                        | RuntimesWindowState::Installing
                        | RuntimesWindowState::Loading
                )
            })
    }

    /// Takes the answers and notifications; answers the runtimes' states the view has.
    pub fn poll(
        &mut self,
        client: &Client,
        changes: &[SessionChanged],
    ) -> Option<Vec<RuntimeFolder>> {
        let before = self.session.view().map(|v| v.version);
        self.session.update(client, changes);
        let view = self.session.view()?;
        (before != Some(view.version)).then(|| view.runtimes.clone())
    }

    /// The top bar's actions on this screen.
    pub fn actions(&mut self, ui: &mut Ui, client: &Client) {
        let Some(view) = self.session.view() else {
            return;
        };
        let tr = &crate::words::tr(ui.ctx());
        match view.state {
            RuntimesWindowState::Choose
            | RuntimesWindowState::PlanFailed
            | RuntimesWindowState::Done => {
                let again =
                    theme::small_button(ui, &tr.t("gui-action-read-again"), Variant::Outline);
                leia_widgets::keys::cap(&again, "R");
                if again.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::R)) {
                    self.restart(client);
                }
            }
            RuntimesWindowState::Installing | RuntimesWindowState::Retry => {
                let session = view.session;
                if theme::small_button(ui, &tr.t("gui-runtimes-cancel-install"), Variant::Outline)
                    .clicked()
                {
                    self.session
                        .push(client.call::<CancelRuntimesInstall>(SessionParams { session }));
                }
            }
            _ => {}
        }
    }

    /// Draws the window; `known` are the runtimes' states the app read, for rows without their own.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client, known: &[RuntimeFolder]) {
        let tr = &crate::words::tr(ui.ctx());
        let Some(view) = self.session.view().cloned() else {
            theme::page_header(ui, &Nav::Runtimes.title(tr), &tr.t("gui-runtimes-intro"));
            if let Some(error) = &self.session.error {
                alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-runtimes-not-started"),
                    &error.message,
                    &[],
                );
            } else {
                theme::spinner(ui, 16.0);
            }
            return;
        };
        theme::page_header(ui, &Nav::Runtimes.title(tr), &intro(tr, &view.runtimes_dir));
        theme::gap(ui, 8.0);
        if let Some(error) = &self.session.error {
            alert(
                ui,
                Kind::Error,
                &tr.t("gui-error-didnt-work"),
                &error.text(tr),
                &[],
            );
        }
        match view.state {
            RuntimesWindowState::Planning => {
                self.table(ui, client, &view, known, false);
                ui.horizontal(|ui| {
                    theme::spinner(ui, 14.0);
                    theme::label(
                        ui,
                        tr.t("gui-runtimes-checking"),
                        13.0,
                        theme::c().muted_fg,
                        false,
                    );
                });
            }
            RuntimesWindowState::PlanFailed => {
                let error = words::opt(tr, &view.plan_error)
                    .unwrap_or_else(|| tr.t("gui-runtimes-plan-failed"));
                let try_again = tr.t("gui-action-try-again");
                let again = alert(
                    ui,
                    Kind::Error,
                    &tr.t("gui-runtimes-plan-failed-title"),
                    &error,
                    &[(&try_again, Variant::Outline)],
                )
                .is_some();
                if again {
                    self.restart(client);
                }
            }
            RuntimesWindowState::Choose => self.choose(ui, client, &view, known),
            RuntimesWindowState::Installing | RuntimesWindowState::Retry => {
                self.progress(ui, &view);
                if let Some(retry) = &view.retry {
                    self.retry(ui, client, &view, retry);
                }
            }
            RuntimesWindowState::Loading => {
                self.progress(ui, &view);
                ui.horizontal(|ui| {
                    theme::spinner(ui, 14.0);
                    theme::label(
                        ui,
                        tr.t("gui-runtimes-loading"),
                        13.0,
                        theme::c().muted_fg,
                        false,
                    );
                });
            }
            RuntimesWindowState::Done => self.done(ui, client, &view),
        }
    }

    fn choose(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        view: &RuntimesView,
        known: &[RuntimeFolder],
    ) {
        let tr = &crate::words::tr(ui.ctx());
        self.table(ui, client, view, known, true);
        let unused: Vec<(usize, &RuntimesRow)> = view
            .rows
            .iter()
            .enumerate()
            .filter(|(_, r)| r.kind == RuntimesRowKind::Unused)
            .collect();
        if !unused.is_empty() {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 12.0;
                theme::section_title(
                    ui,
                    &tr.t("gui-runtimes-unused"),
                    &tr.t("gui-runtimes-unused-hint"),
                );
                for (index, row) in unused {
                    self.unused_row(ui, client, view, index, row);
                }
            });
        }
        for problem in &view.mirror_problems {
            theme::paragraph(ui, words::text(tr, problem), 12.0, theme::c().amber);
        }
        theme::rule(ui);
        let compact = theme::compact(ui);
        let mirror_title = |ui: &mut Ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, tr.t("gui-runtimes-mirror"), 13.0, theme::c().fg, true);
                theme::label(
                    ui,
                    tr.t("gui-runtimes-mirror-hint"),
                    12.0,
                    theme::c().muted_fg,
                    false,
                );
            });
        };
        if compact {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 8.0;
                mirror_title(ui);
                self.mirror_select(ui, client, view);
            });
        } else {
            theme::row(ui, 40.0, |ui| {
                mirror_title(ui);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    self.mirror_select(ui, client, view)
                });
            });
        }
        let summary = outcome_summary(tr, view).unwrap_or_else(|| totals(tr, view));
        if compact {
            theme::paragraph(ui, &summary, 13.0, theme::c().muted_fg);
        }
        let install_key = ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter));
        theme::row(ui, 40.0, |ui| {
            if !compact {
                theme::label(ui, summary, 13.0, theme::c().muted_fg, false);
            }
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let label = match view.checked.runtimes {
                    0 if view.removal.files > 0 => tr.t("gui-runtimes-remove-unused"),
                    0 => tr.t("gui-runtimes-install"),
                    n => format::counted(tr, "gui-runtimes-install-count", n),
                };
                let anything = view.checked.runtimes > 0 || view.removal.files > 0;
                let install = ui
                    .add_enabled_ui(anything, |ui| theme::button(ui, &label, Variant::Primary))
                    .inner;
                if anything {
                    leia_widgets::keys::cap(&install, "↵");
                }
                if install.clicked() || (install_key && anything) {
                    self.session
                        .push(client.call::<InstallRuntimes>(SessionParams {
                            session: view.session,
                        }));
                }
            });
        });
        if let Some(hint) = &view.hint {
            theme::paragraph(ui, words::text(tr, hint), 12.0, theme::c().muted_fg);
        }
    }

    fn table(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        view: &RuntimesView,
        known: &[RuntimeFolder],
        editable: bool,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let names = titles(tr);
        let kinds = columns(ui.available_width() - 24.0, &names);
        let wide = kinds.iter().any(|(col, _)| *col == Col::Majors);
        let titles: Vec<Column<'_>> = kinds.iter().map(|(_, c)| *c).collect();
        let rows: Vec<(usize, &RuntimesRow)> = view
            .rows
            .iter()
            .enumerate()
            .filter(|(_, r)| r.kind != RuntimesRowKind::Unused)
            .collect();
        let states = if view.runtimes.is_empty() {
            known
        } else {
            &view.runtimes
        };
        let mut toggled = None;
        let mut whole = WholeRows::new(
            &rows,
            |(_, row): &(usize, &RuntimesRow), column| match kinds[column].0 {
                Col::Check => SortKey::None,
                Col::Runtime => SortKey::text(row.name.as_str()),
                Col::Majors => SortKey::opt_int(row.index_majors.iter().min().copied()),
                Col::State => SortKey::text(state(tr, row, states).0),
                Col::Size if row.kind == RuntimesRowKind::Offered => SortKey::int(row.size),
                Col::Size => SortKey::None,
            },
        );
        Table::new("runtimes", &titles)
            .row_height(54.0)
            .static_rows()
            .show(ui, &mut whole, &mut (), |ui, (index, row), column, _| {
                match kinds[column].0 {
                    Col::Check => {
                        let check = ui
                            .add_enabled_ui(editable, |ui| theme::checkbox(ui, row.checked))
                            .inner;
                        if check.clicked() {
                            toggled = Some(*index);
                        }
                    }
                    Col::Runtime => {
                        // Two lines, centred in the row as one.
                        let width = ui.available_width();
                        ui.allocate_ui_with_layout(
                            vec2(width, 34.0),
                            Layout::top_down(Align::Min),
                            |ui| {
                                ui.spacing_mut().item_spacing.y = 2.0;
                                theme::label(ui, &row.name, 13.0, theme::c().fg, true);
                                let second = if wide {
                                    row.folder.clone()
                                } else {
                                    format!("{} · {}", row.folder, majors(&row.index_majors))
                                };
                                theme::label(ui, second, 12.0, theme::c().faint_fg, false);
                            },
                        );
                    }
                    Col::Majors => {
                        theme::label(
                            ui,
                            majors(&row.index_majors),
                            13.0,
                            theme::c().muted_fg,
                            false,
                        );
                    }
                    Col::State => {
                        let (state, tone) = state(tr, row, states);
                        theme::badge(ui, &state, tone).on_hover_text(
                            row.runtime
                                .as_ref()
                                .and_then(|r| r.problem.clone())
                                .unwrap_or_default(),
                        );
                    }
                    Col::Size => {
                        // The size leaves out the jars a local cache has (leia's ADR 0125).
                        let size = if row.size == 0 {
                            tr.t("gui-runtimes-local-copy")
                        } else {
                            tr.size(row.size)
                        };
                        let (size, color) = match (row.kind, row.checked) {
                            (RuntimesRowKind::Offered, true) => (size, theme::c().fg),
                            (RuntimesRowKind::Offered, false) => (size, theme::c().faint_fg),
                            _ => ("—".into(), theme::c().faint_fg),
                        };
                        theme::label(ui, size, 13.0, color, false);
                    }
                }
            });
        if let Some(index) = toggled.filter(|_| editable) {
            self.session
                .push(client.call::<ToggleRuntimesRow>(RuntimesRowParams {
                    session: view.session,
                    row: index as i32,
                }));
        }
        if editable
            && let Some(first) = view
                .rows
                .iter()
                .position(|r| r.kind == RuntimesRowKind::Offered)
        {
            let all = view
                .rows
                .iter()
                .filter(|r| r.kind == RuntimesRowKind::Offered)
                .all(|r| r.checked);
            ui.horizontal(|ui| {
                let label = tr.t(if all {
                    "gui-runtimes-uncheck-all"
                } else {
                    "gui-runtimes-check-all"
                });
                if theme::small_button(ui, &label, Variant::Ghost).clicked() {
                    self.session
                        .push(client.call::<CheckRuntimesSection>(RuntimesSectionParams {
                            session: view.session,
                            row: first as i32,
                            checked: !all,
                        }));
                }
            });
        }
    }

    fn unused_row(
        &mut self,
        ui: &mut Ui,
        client: &Client,
        view: &RuntimesView,
        index: usize,
        row: &RuntimesRow,
    ) {
        let tr = &crate::words::tr(ui.ctx());
        let Some(unused) = &row.unused else { return };
        let clicked = Frame::new()
            .stroke(Stroke::new(1.0, theme::c().border))
            .corner_radius(8)
            .inner_margin(Margin::symmetric(12, 10))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 12.0;
                    let check = theme::checkbox(ui, row.checked);
                    ui.vertical(|ui| {
                        ui.spacing_mut().item_spacing.y = 2.0;
                        theme::label(ui, &unused.label, 13.0, theme::c().fg, true);
                        theme::label(
                            ui,
                            words::text(tr, &unused.reason),
                            12.0,
                            theme::c().muted_fg,
                            false,
                        );
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::label(ui, tr.size(unused.size), 13.0, theme::c().muted_fg, false);
                    });
                    check.clicked()
                })
                .inner
            })
            .inner;
        if clicked {
            self.session
                .push(client.call::<ToggleRuntimesRow>(RuntimesRowParams {
                    session: view.session,
                    row: index as i32,
                }));
        }
    }

    fn mirror_select(&mut self, ui: &mut Ui, client: &Client, view: &RuntimesView) {
        let Some(first) = view.mirrors.first() else {
            return;
        };
        let mut chosen = None;
        let width = if theme::compact(ui) {
            ui.available_width()
        } else {
            (ui.available_width() - 220.0).clamp(180.0, 320.0)
        };
        let names: Vec<String> = view.mirrors.iter().map(mirror_name).collect();
        let options: Vec<&str> = names.iter().map(String::as_str).collect();
        if let Some(i) =
            leia_widgets::field::select(ui, "mirror", width, &mirror_name(first), &options)
        {
            chosen = Some(view.mirrors[i].uri.clone());
        }
        if let Some(uri) = chosen.filter(|uri| *uri != first.uri) {
            self.session
                .push(client.call::<UseRuntimesMirror>(RuntimesMirrorParams {
                    session: view.session,
                    uri,
                }));
        }
    }

    fn progress(&mut self, ui: &mut Ui, view: &RuntimesView) {
        let tr = &crate::words::tr(ui.ctx());
        let Some(progress) = &view.progress else {
            return;
        };
        theme::card(ui, |ui| {
            let runtimes = progress.runtimes.len();
            let what = if progress.cancelled {
                "gui-runtimes-cancelling"
            } else {
                "gui-runtimes-installing"
            };
            let job = Job {
                label: format::counted(tr, what, runtimes),
                fraction: (progress.total > 0)
                    .then(|| progress.done as f32 / progress.total as f32),
                detail: tr.t_args(
                    "common-bytes-of",
                    &[
                        Arg::size("done", progress.done),
                        Arg::size("total", progress.total),
                    ],
                ),
                place: None,
                failed: false,
                link: None,
                done: false,
            };
            // Its Cancel is the title bar's.
            jobs::job_row(ui, &job, &[]);
            theme::rule(ui);
            for runtime in &progress.runtimes {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 10.0;
                    theme::label(ui, &runtime.folder, 12.0, theme::c().muted_fg, true);
                    if let Some(failure) = &runtime.failure {
                        theme::paragraph(ui, words::text(tr, failure), 12.0, theme::c().red);
                    }
                    for jar in &runtime.jars {
                        theme::row(ui, 20.0, |ui| {
                            theme::label(ui, &jar.name, 13.0, theme::c().fg, false);
                            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                                let (note, color) = jar_note(tr, jar.state, jar.bytes, jar.size);
                                ui.allocate_ui_with_layout(
                                    egui::vec2(72.0, 20.0),
                                    Layout::right_to_left(Align::Center),
                                    |ui| theme::label(ui, note, 12.0, color, false),
                                );
                                let fraction = if jar.size > 0 {
                                    jar.bytes as f32 / jar.size as f32
                                } else {
                                    0.0
                                };
                                let bar = if theme::compact(ui) { 72.0 } else { 160.0 };
                                theme::progress(ui, bar, fraction, jar_color(jar.state));
                            });
                        });
                    }
                });
            }
        });
    }

    fn retry(&mut self, ui: &mut Ui, client: &Client, view: &RuntimesView, retry: &RuntimesRetry) {
        let tr = &crate::words::tr(ui.ctx());
        let key = format!("{}/{}", retry.folder, retry.jar);
        let choice = match &self.retry_choice {
            Some((k, choice)) if *k == key => *choice,
            _ => retry.first_untried.max(0) as usize,
        };
        let target = retry.mirrors.get(choice).map(|m| &m.mirror);
        let retry_label = target.map_or_else(
            || tr.t("gui-runtimes-retry"),
            |m| {
                tr.t_args(
                    "gui-runtimes-retry-from",
                    &[Arg::text("mirror", mirror_name(m))],
                )
            },
        );
        let skip_label = tr.t_args("gui-runtimes-skip", &[Arg::text("folder", &retry.folder)]);
        let body = tr.t_args(
            "gui-runtimes-retry-body",
            &[
                Arg::text("jar", &retry.jar),
                Arg::text("mirror", mirror_name(&retry.mirror)),
                Arg::text("reason", words::text(tr, &retry.reason)),
                Arg::text("folder", &retry.folder),
            ],
        );
        let stop_label = tr.t("gui-runtimes-stop-install");
        let actions = [
            (stop_label.as_str(), Variant::Destructive),
            (skip_label.as_str(), Variant::Outline),
            (retry_label.as_str(), Variant::Primary),
        ];
        let mut chosen = None;
        // The focus starts on Retry, once per question; the modal keeps it inside.
        let answer = Dialog::new("retry", &tr.t("gui-runtimes-retry-title"), &body)
            .width(432.0)
            .actions(&actions, 1, 2)
            .show(ui.ctx(), |ui| {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    for (i, option) in retry.mirrors.iter().enumerate() {
                        if mirror_option(ui, i == choice, option) {
                            chosen = Some(i);
                        }
                    }
                });
            });
        if let Some(i) = chosen {
            self.retry_choice = Some((key, i));
        }
        let answer = match (answer.action, answer.escaped) {
            (Some(0), _) => Some((InstallAnswer::Abort, None)),
            (Some(1), _) => Some((InstallAnswer::Skip, None)),
            (Some(_), _) => Some((InstallAnswer::Retry, target.map(|m| m.uri.clone()))),
            // Esc stops the install, as in the TUI.
            (None, true) => Some((InstallAnswer::Abort, None)),
            (None, false) => None,
        };
        if let Some((answer, mirror)) = answer {
            self.session
                .push(client.call::<AnswerRuntimesRetry>(RuntimesRetryParams {
                    session: view.session,
                    answer,
                    mirror,
                }));
        }
    }

    fn done(&mut self, ui: &mut Ui, client: &Client, view: &RuntimesView) {
        let tr = &crate::words::tr(ui.ctx());
        theme::card(ui, |ui| {
            theme::label(ui, tr.t("gui-action-done"), 14.0, theme::c().fg, true);
            if let Some(outcome) = &view.outcome {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    for runtime in &outcome.runtimes {
                        ui.horizontal(|ui| {
                            let tone = match runtime.result {
                                InstallResultKind::Installed => Tone::Success,
                                InstallResultKind::Failed => Tone::Error,
                                InstallResultKind::Cancelled => Tone::Warning,
                            };
                            theme::badge(
                                ui,
                                &format::install_result_title(tr, runtime.result),
                                tone,
                            );
                            theme::label(ui, &runtime.folder, 13.0, theme::c().fg, true);
                            if let Some(message) = &runtime.message {
                                theme::label(
                                    ui,
                                    words::text(tr, message),
                                    12.0,
                                    theme::c().muted_fg,
                                    false,
                                );
                            }
                        });
                        for detail in &runtime.details {
                            ui.horizontal(|ui| {
                                ui.add_space(16.0);
                                theme::label(
                                    ui,
                                    words::text(tr, detail),
                                    12.0,
                                    theme::c().muted_fg,
                                    false,
                                );
                            });
                        }
                    }
                    if let Some(removed) = &outcome.removed
                        && removed.files > 0
                    {
                        theme::label(
                            ui,
                            tr.t_args(
                                "common-install-removed",
                                &[
                                    Arg::number("files", i64::from(removed.files)),
                                    Arg::size("size", removed.bytes),
                                ],
                            ),
                            13.0,
                            theme::c().muted_fg,
                            false,
                        );
                    }
                });
            }
            if !view.load_lines.is_empty() {
                theme::rule(ui);
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 4.0;
                    for line in &view.load_lines {
                        let color = match line.tone {
                            RuntimesLineTone::Plain => theme::c().muted_fg,
                            RuntimesLineTone::Success => theme::c().green,
                            RuntimesLineTone::Warning => theme::c().amber,
                            RuntimesLineTone::Error => theme::c().red,
                        };
                        theme::paragraph(ui, words::text(tr, &line.text), 13.0, color);
                    }
                    if view.reopen {
                        theme::paragraph(
                            ui,
                            tr.t("gui-runtimes-reopen"),
                            13.0,
                            theme::c().muted_fg,
                        );
                    }
                });
            }
            theme::row(ui, 36.0, |ui| {
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let done = theme::button(ui, &tr.t("gui-action-done"), Variant::Primary);
                    leia_widgets::keys::cap(&done, "↵");
                    if done.clicked()
                        || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::Enter))
                    {
                        self.restart(client);
                    }
                });
            });
        });
    }
}

/// A mirror to retry from, as a row with a radio; the radio is its focus stop, the row clicks too.
fn mirror_option(ui: &mut Ui, on: bool, option: &RuntimesRetryMirror) -> bool {
    let tr = &crate::words::tr(ui.ctx());
    let response = Frame::new()
        .stroke(Stroke::new(
            1.0,
            if on {
                theme::c().muted_fg
            } else {
                theme::c().border
            },
        ))
        .corner_radius(theme::RADIUS)
        .inner_margin(Margin::symmetric(12, 10))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                let radio = theme::radio(ui, on);
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    theme::label(ui, mirror_name(&option.mirror), 13.0, theme::c().fg, true);
                    match &option.failure {
                        Some(failure) => {
                            theme::label(ui, words::text(tr, failure), 12.0, theme::c().red, false)
                        }
                        None => theme::label(
                            ui,
                            host(&option.mirror.uri),
                            12.0,
                            theme::c().muted_fg,
                            false,
                        ),
                    };
                });
                radio.clicked()
            })
            .inner
        });
    response.inner || response.response.interact(egui::Sense::CLICK).clicked()
}

fn state(tr: &crate::i18n::Tr, row: &RuntimesRow, known: &[RuntimeFolder]) -> (String, Tone) {
    let runtime = row
        .runtime
        .as_ref()
        .or_else(|| known.iter().find(|r| r.folder == row.folder));
    match runtime.map(|r| r.state) {
        Some(state) => {
            let (label, tone) = crate::screens::about::state_badge(tr, state);
            (label, tone)
        }
        None => (
            words::opt(tr, &row.state).unwrap_or_else(|| "—".into()),
            Tone::Neutral,
        ),
    }
}

fn jar_note(tr: &Tr, state: InstallJarState, done: i64, size: i64) -> (String, Color32) {
    match state {
        InstallJarState::Waiting => (tr.t("gui-runtimes-jar-waiting"), theme::c().muted_fg),
        InstallJarState::Active => (
            format!("{}%", if size > 0 { done * 100 / size } else { 0 }),
            theme::c().fg,
        ),
        InstallJarState::Downloaded | InstallJarState::Copied | InstallJarState::Kept => {
            (tr.size(size), theme::c().muted_fg)
        }
        InstallJarState::Failed => (tr.t("common-failed"), theme::c().red),
        InstallJarState::Cancelled => (tr.t("gui-runtimes-jar-cancelled"), theme::c().amber),
    }
}

fn jar_color(state: InstallJarState) -> Color32 {
    match state {
        InstallJarState::Failed => theme::c().red,
        InstallJarState::Downloaded | InstallJarState::Copied | InstallJarState::Kept => {
            theme::c().green
        }
        _ => theme::c().primary,
    }
}

fn majors(majors: &[i32]) -> String {
    majors
        .iter()
        .map(|m| format!("{m}.x"))
        .collect::<Vec<_>>()
        .join(", ")
}

/// What came of the install, a part per runtime, such as `lucene9: installed`; none before it ended.
fn outcome_summary(tr: &crate::i18n::Tr, view: &RuntimesView) -> Option<String> {
    let outcome = view.outcome.as_ref()?;
    if outcome.runtimes.is_empty() {
        return None;
    }
    let parts: Vec<String> = outcome
        .runtimes
        .iter()
        .map(|runtime| match runtime.result {
            InstallResultKind::Failed => tr.t_args(
                "common-install-runtime-failed",
                &[
                    Arg::text("folder", runtime.folder.as_str()),
                    Arg::text(
                        "reason",
                        words::opt(tr, &runtime.message).unwrap_or_default(),
                    ),
                ],
            ),
            result => tr.t_args(
                "common-install-runtime",
                &[
                    Arg::text("folder", runtime.folder.as_str()),
                    Arg::key("result", format::install_result_key(result)),
                ],
            ),
        })
        .collect();
    Some(parts.join(" · "))
}

fn totals(tr: &Tr, view: &RuntimesView) -> String {
    let mut parts = Vec::new();
    if view.checked.runtimes > 0 {
        parts.push(tr.t_args(
            "gui-runtimes-totals-download",
            &[
                Arg::text(
                    "runtimes",
                    format::counted(tr, "common-count-runtimes", view.checked.runtimes),
                ),
                Arg::text(
                    "jars",
                    format::counted(tr, "common-count-jars", view.checked.files),
                ),
                Arg::size("size", view.checked.bytes),
            ],
        ));
    }
    if view.removal.files > 0 {
        parts.push(tr.t_args(
            "gui-runtimes-totals-remove",
            &[Arg::text(
                "files",
                format::counted(tr, "common-count-files", view.removal.files),
            )],
        ));
    }
    if parts.is_empty() {
        tr.t("gui-runtimes-totals-nothing")
    } else {
        parts.join(" · ")
    }
}

fn mirror_name(mirror: &MirrorInfo) -> String {
    if mirror.name.is_empty() {
        host(&mirror.uri).to_owned()
    } else {
        mirror.name.clone()
    }
}

fn host(uri: &str) -> &str {
    uri.split("://")
        .nth(1)
        .unwrap_or(uri)
        .split('/')
        .next()
        .unwrap_or(uri)
}

/// The page's line under its title: where the runtimes go, below the home folder as `~`.
fn intro(tr: &Tr, runtimes_dir: &str) -> String {
    tr.t_args(
        "gui-runtimes-intro-dir",
        &[Arg::text("dir", crate::format::tilde(runtimes_dir))],
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_intro_shows_the_folder_below_home_with_a_tilde() {
        let home = crate::format::leia_home().expect("a home folder");
        let tr = &crate::words::english();
        assert_eq!(
            intro(tr, &format!("{home}/leia/runtimes")),
            "leia reads each Lucene version with a runtime of its own, downloaded into ~/leia/runtimes."
        );
        assert_eq!(
            intro(tr, "/opt/leia/runtimes"),
            "leia reads each Lucene version with a runtime of its own, downloaded into /opt/leia/runtimes."
        );
    }
}
