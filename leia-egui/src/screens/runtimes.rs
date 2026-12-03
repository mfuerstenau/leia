//! The runtimes window (features RT-1 to RT-6): the runtimes and the unused files to check, the
//! mirror, the install with its progress and its retry question, and the outcome. All of it is the
//! session's `RuntimesView` (leia's ADR 0148); this side keeps only the mirror chosen in the
//! retry question.

use egui::{Align, Color32, Frame, Id, Key, Layout, Margin, Modifiers, Stroke, Ui};

use crate::{
    methods::{
        AnswerRuntimesRetry, CancelRuntimesInstall, CheckRuntimesSection, CloseSession,
        GetRuntimesWindow, InstallRuntimes, StartRuntimesWindow, ToggleRuntimesRow,
        UseRuntimesMirror,
    },
    protocol::{
        InstallAnswer, InstallJarState, InstallResultKind, MirrorInfo, RuntimeFolder, RuntimeState,
        RuntimesLineTone, RuntimesMirrorParams, RuntimesRetry, RuntimesRetryParams, RuntimesRow,
        RuntimesRowKind, RuntimesRowParams, RuntimesSectionParams, RuntimesView,
        RuntimesWindowState, SessionChanged, SessionParams, StartRuntimesWindowParams,
    },
    rpc::Client,
    session::Session,
    theme::{self, Tone, Variant},
};

/// The table's columns for a width: the checkbox, the runtime, the majors it reads (folded into
/// the runtime's second line when narrow), the state; the size takes the rest.
struct Columns {
    check: f32,
    runtime: f32,
    majors: Option<f32>,
    state: f32,
}

impl Columns {
    const NARROW: f32 = 560.0;

    fn for_width(width: f32) -> Self {
        let check = 28.0;
        let rest = (width - check - 90.0).max(160.0);
        if width < Self::NARROW {
            Columns {
                check,
                runtime: rest * 0.6,
                majors: None,
                state: rest * 0.4,
            }
        } else {
            Columns {
                check,
                runtime: rest * 0.42,
                majors: Some(rest * 0.3),
                state: rest * 0.28,
            }
        }
    }
}

#[derive(Default)]
pub struct RuntimesScreen {
    session: Session<RuntimesView>,
    retry_choice: Option<(String, usize)>,
    /// The retry question whose Retry button was given the focus, so that it gets it once.
    retry_focused: Option<String>,
}

impl RuntimesScreen {
    pub fn started(&self) -> bool {
        self.session.view.is_some() || self.session.busy()
    }

    pub fn start(&mut self, client: &Client) {
        self.session.reset();
        self.session
            .push(client.call::<StartRuntimesWindow>(StartRuntimesWindowParams {}));
    }

    fn restart(&mut self, client: &Client) {
        if let Some(session) = self.session.id() {
            client.call::<CloseSession>(SessionParams { session });
        }
        self.start(client);
    }

    pub fn busy(&self) -> bool {
        self.session.busy()
            || self.session.view.as_ref().is_some_and(|v| {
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
        if let Some(id) = self.session.id()
            && changes.iter().any(|c| self.session.outdated_by(c))
        {
            self.session
                .push(client.call::<GetRuntimesWindow>(SessionParams { session: id }));
        }
        let before = self.session.view.as_ref().map(|v| v.version);
        self.session.poll();
        let view = self.session.view.as_ref()?;
        (before != Some(view.version)).then(|| view.runtimes.clone())
    }

    /// The top bar's actions on this screen.
    pub fn actions(&mut self, ui: &mut Ui, client: &Client) {
        let Some(view) = &self.session.view else {
            return;
        };
        match view.state {
            RuntimesWindowState::Choose
            | RuntimesWindowState::PlanFailed
            | RuntimesWindowState::Done => {
                let again = theme::small_button(ui, "Read again", Variant::Outline);
                crate::keys::cap(&again, "R");
                if again.clicked() || ui.input_mut(|i| i.consume_key(Modifiers::CTRL, Key::R)) {
                    self.restart(client);
                }
            }
            RuntimesWindowState::Installing | RuntimesWindowState::Retry => {
                let session = view.session;
                if theme::small_button(ui, "Cancel install", Variant::Outline).clicked() {
                    self.session
                        .push(client.call::<CancelRuntimesInstall>(SessionParams { session }));
                }
            }
            _ => {}
        }
    }

    /// Draws the window; `known` are the runtimes' states the app read, for rows without their own.
    pub fn ui(&mut self, ui: &mut Ui, client: &Client, known: &[RuntimeFolder]) {
        let Some(view) = self.session.view.clone() else {
            theme::page_header(
                ui,
                "Runtimes",
                "leia reads each Lucene version with a runtime of its own.",
            );
            if let Some(error) = &self.session.error {
                theme::alert(ui, "The runtimes window didn't start", &error.message);
            } else {
                theme::spinner(ui, 16.0);
            }
            return;
        };
        theme::page_header(
            ui,
            "Runtimes",
            &format!(
                "leia reads each Lucene version with a runtime of its own, downloaded into {}.",
                view.runtimes_dir
            ),
        );
        theme::gap(ui, 8.0);
        if let Some(error) = &self.session.error {
            theme::alert(ui, "That didn't work", &error.to_string());
        }
        match view.state {
            RuntimesWindowState::Planning => {
                self.table(ui, client, &view, known, false);
                ui.horizontal(|ui| {
                    theme::spinner(ui, 14.0);
                    theme::label(
                        ui,
                        "Checking the jars that are there…",
                        13.0,
                        theme::c().muted_fg,
                        false,
                    );
                });
            }
            RuntimesWindowState::PlanFailed => {
                let error = view
                    .plan_error
                    .clone()
                    .unwrap_or_else(|| "The plan failed.".into());
                let mut again = false;
                theme::alert_with(
                    ui,
                    "leia can't plan an install",
                    &error,
                    Some(|ui: &mut Ui| {
                        again = theme::small_button(ui, "Try again", Variant::Outline).clicked();
                    }),
                );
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
                        "Loading the runtimes…",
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
                    "Unused files",
                    "Removed with the install, unless unchecked.",
                );
                for (index, row) in unused {
                    self.unused_row(ui, client, view, index, row);
                }
            });
        }
        for problem in &view.mirror_problems {
            theme::paragraph(ui, problem, 12.0, theme::c().amber);
        }
        theme::rule(ui);
        let compact = theme::compact(ui);
        let mirror_title = |ui: &mut Ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                theme::label(ui, "Download from", 13.0, theme::c().fg, true);
                theme::label(
                    ui,
                    "Tried first; the others follow if it fails.",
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
        let summary = if view.summary.is_empty() {
            totals(view)
        } else {
            view.summary.join(" · ")
        };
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
                    0 if view.removal.files > 0 => "Remove unused files".to_owned(),
                    0 => "Install".to_owned(),
                    1 => "Install 1 runtime".to_owned(),
                    n => format!("Install {n} runtimes"),
                };
                let anything = view.checked.runtimes > 0 || view.removal.files > 0;
                let install = ui
                    .add_enabled_ui(anything, |ui| theme::button(ui, &label, Variant::Primary))
                    .inner;
                if anything {
                    crate::keys::cap(&install, "↵");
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
            theme::paragraph(ui, hint, 12.0, theme::c().muted_fg);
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
        // The rows' inner margin is 12 on each side.
        let columns = Columns::for_width(ui.available_width() - 24.0);
        theme::outlined(ui, |ui| {
            table_row(ui, false, |ui| {
                ui.allocate_exact_size(egui::vec2(columns.check, 16.0), egui::Sense::hover());
                let titles = [
                    ("Runtime", Some(columns.runtime)),
                    ("Reads indexes of", columns.majors),
                    ("State", Some(columns.state)),
                ];
                for (title, width) in titles {
                    if let Some(width) = width {
                        cell(ui, width, |ui| {
                            theme::label(ui, title, 12.0, theme::c().muted_fg, true)
                        });
                    }
                }
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    theme::label(ui, "Download", 12.0, theme::c().muted_fg, true);
                });
            });
            for (index, row) in view
                .rows
                .iter()
                .enumerate()
                .filter(|(_, r)| r.kind != RuntimesRowKind::Unused)
            {
                theme::rule(ui);
                let response = table_row(ui, true, |ui| {
                    let check = ui
                        .add_enabled_ui(editable, |ui| theme::checkbox(ui, row.checked))
                        .inner;
                    ui.add_space(columns.check - 16.0);
                    cell(ui, columns.runtime, |ui| {
                        ui.vertical(|ui| {
                            ui.spacing_mut().item_spacing.y = 2.0;
                            theme::label(ui, &row.name, 13.0, theme::c().fg, true);
                            let second = match columns.majors {
                                Some(_) => row.folder.clone(),
                                None => format!("{} · {}", row.folder, majors(&row.index_majors)),
                            };
                            theme::label(ui, second, 12.0, theme::c().faint_fg, false);
                        });
                    });
                    if let Some(width) = columns.majors {
                        cell(ui, width, |ui| {
                            theme::label(
                                ui,
                                majors(&row.index_majors),
                                13.0,
                                theme::c().muted_fg,
                                false,
                            )
                        });
                    }
                    cell(ui, columns.state, |ui| {
                        let (state, tone) = state(
                            row,
                            if view.runtimes.is_empty() {
                                known
                            } else {
                                &view.runtimes
                            },
                        );
                        theme::badge(ui, &state, tone).on_hover_text(
                            row.runtime
                                .as_ref()
                                .and_then(|r| r.problem.clone())
                                .unwrap_or_default(),
                        );
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        // The size leaves out the jars a local cache has (leia's ADR 0125).
                        let size = if row.size == 0 {
                            "Local copy".into()
                        } else {
                            bytes(row.size)
                        };
                        let (size, color) = match (row.kind, row.checked) {
                            (RuntimesRowKind::Offered, true) => (size, theme::c().fg),
                            (RuntimesRowKind::Offered, false) => (size, theme::c().faint_fg),
                            _ => ("—".into(), theme::c().faint_fg),
                        };
                        theme::label(ui, size, 13.0, color, false);
                    });
                    check.clicked()
                });
                if response && editable {
                    self.session
                        .push(client.call::<ToggleRuntimesRow>(RuntimesRowParams {
                            session: view.session,
                            row: index as i32,
                        }));
                }
            }
        });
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
                let label = if all {
                    "Uncheck all"
                } else {
                    "Check all to download"
                };
                if theme::small_button(ui, label, Variant::Ghost).clicked() {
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
                        theme::label(ui, &unused.reason, 12.0, theme::c().muted_fg, false);
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::label(ui, bytes(unused.size), 13.0, theme::c().muted_fg, false);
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
        let combo = egui::ComboBox::from_id_salt("mirror")
            .width(width)
            .selected_text(theme::text(mirror_name(first), 13.0, theme::c().fg, false))
            .show_ui(ui, |ui| {
                for mirror in &view.mirrors {
                    if ui
                        .selectable_label(mirror.uri == first.uri, mirror_name(mirror))
                        .clicked()
                    {
                        chosen = Some(mirror.uri.clone());
                    }
                }
            });
        theme::focus_ring(ui, &combo.response, theme::RADIUS);
        if let Some(uri) = chosen.filter(|uri| *uri != first.uri) {
            self.session
                .push(client.call::<UseRuntimesMirror>(RuntimesMirrorParams {
                    session: view.session,
                    uri,
                }));
        }
    }

    fn progress(&mut self, ui: &mut Ui, view: &RuntimesView) {
        let Some(progress) = &view.progress else {
            return;
        };
        theme::card(ui, |ui| {
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 10.0;
                theme::row(ui, 20.0, |ui| {
                    let runtimes = progress.runtimes.len();
                    let what = if progress.cancelled {
                        "Cancelling".to_owned()
                    } else {
                        "Installing".to_owned()
                    };
                    theme::label(
                        ui,
                        format!("{what} {runtimes} runtime{}", plural(runtimes)),
                        14.0,
                        theme::c().fg,
                        true,
                    );
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        theme::label(
                            ui,
                            format!("{} of {}", bytes(progress.done), bytes(progress.total)),
                            12.0,
                            theme::c().muted_fg,
                            false,
                        );
                    });
                });
                let fraction = if progress.total > 0 {
                    progress.done as f32 / progress.total as f32
                } else {
                    0.0
                };
                theme::progress(ui, ui.available_width(), fraction, theme::c().primary);
            });
            theme::rule(ui);
            for runtime in &progress.runtimes {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 10.0;
                    theme::label(ui, &runtime.folder, 12.0, theme::c().muted_fg, true);
                    if let Some(failure) = &runtime.failure {
                        theme::paragraph(ui, failure, 12.0, theme::c().red);
                    }
                    for jar in &runtime.jars {
                        theme::row(ui, 20.0, |ui| {
                            theme::label(ui, &jar.name, 13.0, theme::c().fg, false);
                            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                                let (note, color) = jar_note(jar.state, jar.bytes, jar.size);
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
        let key = format!("{}/{}", retry.folder, retry.jar);
        let choice = match &self.retry_choice {
            Some((k, choice)) if *k == key => *choice,
            _ => retry.first_untried.max(0) as usize,
        };
        let mut answer = None;
        let frame = Frame::new()
            .fill(theme::c().card)
            .stroke(Stroke::new(1.0, theme::c().border))
            .corner_radius(10)
            .inner_margin(Margin::same(24))
            .shadow(ui.visuals().window_shadow);
        egui::Modal::new(Id::unique("retry")).frame(frame).backdrop_color(theme::c().backdrop).show(
            ui.ctx(),
            |ui| {
                ui.set_width(432.0_f32.min(ui.ctx().content_rect().width() - 96.0));
                ui.spacing_mut().item_spacing.y = 20.0;
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    theme::label(ui, "Download failed", 16.0, theme::c().fg, true);
                    theme::paragraph(
                        ui,
                        format!(
                            "{} could not be downloaded from {}: {}. Retry from another mirror, skip {}, or stop.",
                            retry.jar,
                            mirror_name(&retry.mirror),
                            retry.reason,
                            retry.folder
                        ),
                        13.0,
                        theme::c().muted_fg,
                    );
                });
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    for (i, option) in retry.mirrors.iter().enumerate() {
                        let on = i == choice;
                        let response = Frame::new()
                            .stroke(Stroke::new(1.0, if on { theme::c().muted_fg } else { theme::c().border }))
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
                                            Some(failure) => theme::label(ui, failure, 12.0, theme::c().red, false),
                                            None => theme::label(ui, host(&option.mirror.uri), 12.0, theme::c().muted_fg, false),
                                        };
                                    });
                                    radio.clicked()
                                })
                                .inner
                            });
                        // The option's frame clicks too, but the radio is its focus stop.
                        if response.inner || response.response.interact(egui::Sense::CLICK).clicked() {
                            self.retry_choice = Some((key.clone(), i));
                        }
                    }
                });
                theme::row(ui, 36.0, |ui| {
                    if theme::button(ui, "Stop install", Variant::Destructive).clicked() {
                        answer = Some((InstallAnswer::Abort, None));
                    }
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        let target = retry.mirrors.get(choice).map(|m| &m.mirror);
                        let label = target.map_or("Retry".to_owned(), |m| format!("Retry from {}", mirror_name(m)));
                        let retry_button = theme::button(ui, &label, Variant::Primary);
                        // The focus starts on Retry, once per question; the modal keeps it inside.
                        if self.retry_focused.as_deref() != Some(key.as_str()) {
                            self.retry_focused = Some(key.clone());
                            retry_button.request_focus();
                            crate::keys::show_focus(ui.ctx());
                        }
                        if retry_button.clicked() {
                            answer = Some((InstallAnswer::Retry, target.map(|m| m.uri.clone())));
                        }
                        if theme::button(ui, &format!("Skip {}", retry.folder), Variant::Outline).clicked() {
                            answer = Some((InstallAnswer::Skip, None));
                        }
                    });
                });
            },
        );
        // Esc stops the install, as in the TUI.
        if answer.is_none() && ui.input(|i| i.key_pressed(egui::Key::Escape)) {
            answer = Some((InstallAnswer::Abort, None));
        }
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
        theme::card(ui, |ui| {
            theme::label(ui, "Done", 14.0, theme::c().fg, true);
            if let Some(outcome) = &view.outcome {
                ui.vertical(|ui| {
                    ui.spacing_mut().item_spacing.y = 8.0;
                    for runtime in &outcome.runtimes {
                        ui.horizontal(|ui| {
                            let (label, tone) = match runtime.result {
                                InstallResultKind::Installed => ("Installed", Tone::Success),
                                InstallResultKind::Failed => ("Failed", Tone::Error),
                                InstallResultKind::Cancelled => ("Cancelled", Tone::Warning),
                            };
                            theme::badge(ui, label, tone);
                            theme::label(ui, &runtime.folder, 13.0, theme::c().fg, true);
                            if let Some(message) = &runtime.message {
                                theme::label(ui, message, 12.0, theme::c().muted_fg, false);
                            }
                        });
                    }
                    if let Some(removed) = &outcome.removed
                        && removed.files > 0
                    {
                        theme::label(
                            ui,
                            format!(
                                "Removed {} file{}, {}.",
                                removed.files,
                                plural(removed.files as usize),
                                bytes(removed.bytes)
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
                        theme::paragraph(ui, &line.text, 13.0, color);
                    }
                });
            }
            theme::row(ui, 36.0, |ui| {
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let done = theme::button(ui, "Done", Variant::Primary);
                    crate::keys::cap(&done, "↵");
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

/// A row of the table, lit while the pointer is on it.
fn table_row<R>(ui: &mut Ui, hoverable: bool, add: impl FnOnce(&mut Ui) -> R) -> R {
    let id = ui.next_auto_id();
    let hovered = hoverable
        && ui
            .ctx()
            .memory(|m| m.data.get_temp::<bool>(id))
            .unwrap_or(false);
    let shown = Frame::new()
        .fill(if hovered {
            theme::c().muted
        } else {
            Color32::TRANSPARENT
        })
        .inner_margin(Margin::symmetric(12, 10))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 0.0;
                add(ui)
            })
            .inner
        });
    let now = shown.response.contains_pointer();
    if now != hovered && hoverable {
        ui.ctx().memory_mut(|m| m.data.insert_temp(id, now));
        ui.ctx().request_repaint();
    }
    shown.inner
}

fn cell<R>(ui: &mut Ui, width: f32, add: impl FnOnce(&mut Ui) -> R) -> R {
    ui.allocate_ui_with_layout(
        egui::vec2(width, 32.0),
        Layout::left_to_right(Align::Center),
        |ui| {
            ui.set_width(width);
            add(ui)
        },
    )
    .inner
}

/// A row's state: its own runtime's, else the one the window or the app read for its folder.
fn state(row: &RuntimesRow, known: &[RuntimeFolder]) -> (String, Tone) {
    let runtime = row
        .runtime
        .as_ref()
        .or_else(|| known.iter().find(|r| r.folder == row.folder));
    match runtime.map(|r| r.state) {
        Some(RuntimeState::Loaded) => ("Loaded".into(), Tone::Success),
        Some(RuntimeState::Missing) => ("Missing".into(), Tone::Error),
        Some(RuntimeState::Incomplete) => ("Incomplete".into(), Tone::Warning),
        Some(RuntimeState::Refused) => ("Refused".into(), Tone::Error),
        Some(RuntimeState::Restart) => ("Restart".into(), Tone::Info),
        None => (
            row.state.clone().unwrap_or_else(|| "—".into()),
            Tone::Neutral,
        ),
    }
}

fn jar_note(state: InstallJarState, done: i64, size: i64) -> (String, Color32) {
    match state {
        InstallJarState::Waiting => ("waiting".into(), theme::c().muted_fg),
        InstallJarState::Active => (
            format!("{}%", if size > 0 { done * 100 / size } else { 0 }),
            theme::c().fg,
        ),
        InstallJarState::Downloaded | InstallJarState::Copied | InstallJarState::Kept => {
            (bytes(size), theme::c().muted_fg)
        }
        InstallJarState::Failed => ("failed".into(), theme::c().red),
        InstallJarState::Cancelled => ("cancelled".into(), theme::c().amber),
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

fn totals(view: &RuntimesView) -> String {
    let mut parts = Vec::new();
    if view.checked.runtimes > 0 {
        parts.push(format!(
            "{} runtime{} · {} jar{} · {} to download",
            view.checked.runtimes,
            plural(view.checked.runtimes as usize),
            view.checked.files,
            plural(view.checked.files as usize),
            bytes(view.checked.bytes)
        ));
    }
    if view.removal.files > 0 {
        parts.push(format!(
            "{} file{} to remove",
            view.removal.files,
            plural(view.removal.files as usize)
        ));
    }
    if parts.is_empty() {
        "Nothing checked".into()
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

pub fn bytes(n: i64) -> String {
    match n {
        n if n >= 1 << 20 => format!("{:.1} MB", n as f64 / (1 << 20) as f64),
        n if n >= 1 << 10 => format!("{:.0} KB", n as f64 / (1 << 10) as f64),
        n => format!("{n} B"),
    }
}

fn plural(n: usize) -> &'static str {
    if n == 1 { "" } else { "s" }
}
