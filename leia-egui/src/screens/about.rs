//! About (feature SH-1 of leia's `docs/ui/features.md`): a dialog behind the title bar's ⓘ (F1),
//! over whatever is shown. Its About tab has leia's name, version and build (`version`), the Java
//! that runs it, every runtime leia knows with its Lucene and where it came from, or why it isn't
//! loaded (`getRuntimes`, asked again as the dialog opens), the servers of `--server`, and the
//! open index with what reads it: the place that says why an index opened without a reader. Its
//! Notices tab has the licence, leia's `NOTICE` and the crates and fonts leia-gui is built from
//! (`THIRD-PARTY.md`), both embedded here, as the release zip has them side by side.

use egui::{Key, Modifiers, OpenUrl, ScrollArea, Ui};

use crate::{
    format::tilde,
    icons,
    language::Language,
    methods::Version,
    protocol::{
        OpenIndexResult, OpenMode, RuntimeFolder, RuntimeState, ServerRuntimeInfo, VersionParams,
        VersionResult,
    },
    rpc::{Call, Pending},
    screens::Nav,
    shell,
    theme::{self, Tone, Variant, c},
    widgets::{
        dialog,
        table::{Column, Height, Table, Width, Window},
    },
};

pub const URL: &str = "https://github.com/mfuerstenau/leia";
const LICENCE: &str = "leia is licensed under the Apache License, Version 2.0: \
                       https://www.apache.org/licenses/LICENSE-2.0";
/// leia's NOTICE: the libraries in leia.jar and the code adapted from Lucene.
const NOTICE: &str = include_str!("../../../NOTICE");
/// The crates and fonts of leia-gui, with their licences' texts.
const THIRD_PARTY: &str = include_str!("../../THIRD-PARTY.md");
const WIDTH: f32 = 640.0;
const NOTICE_LINE: f32 = 18.0;

const COLUMNS: [Column<'static>; 5] = [
    Column::left("Runtime", Width::Fixed(96.0)),
    Column::left("Lucene", Width::Fixed(70.0)),
    Column::left("Reads", Width::Fixed(76.0)),
    Column::left("State", Width::Fixed(108.0)),
    Column::left("From, or why not", Width::Fill(1.0)),
];

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Tab {
    #[default]
    About,
    Notices,
}

#[derive(Default)]
pub struct AboutWindow {
    version: Option<Pending<VersionResult>>,
    /// leia's version, once it answered: it doesn't change while leia runs.
    answered: Option<VersionResult>,
    open: bool,
    tab: Tab,
    /// The link was copied, to say so until the dialog closes.
    copied: bool,
}

/// What the dialog shows of the app: the runtimes, the open index and why it has no reader.
pub struct Facts<'a> {
    pub runtimes: &'a [RuntimeFolder],
    pub servers: &'a [ServerRuntimeInfo],
    pub opened: Option<&'a OpenIndexResult>,
    /// Why the open index opened without a reader, as the failed open said.
    pub missing_runtime: Option<&'a str>,
    /// The language chosen, and the code that named none (leia's ADR 0155 §9).
    pub language: &'a Language,
}

impl AboutWindow {
    /// Asks leia's version once, at startup.
    pub fn start(&mut self, client: &impl Call) {
        if self.answered.is_none() && self.version.is_none() {
            self.version = Some(client.call::<Version>(VersionParams {}));
        }
    }

    pub fn poll(&mut self) {
        if let Some(answer) = self.version.as_ref().and_then(Pending::poll) {
            self.version = None;
            if let Ok(version) = answer {
                self.answered = Some(version);
            }
        }
    }

    pub fn busy(&self) -> bool {
        self.version.is_some()
    }

    /// Opens the dialog on a tab.
    pub fn show(&mut self, tab: Tab) {
        self.open = true;
        self.tab = tab;
        self.copied = false;
    }

    /// The title bar's ⓘ; F1 opens the dialog too. Answers whether it opened, so that the app
    /// asks for the runtimes' states again.
    pub fn button(&mut self, ui: &mut Ui) -> bool {
        let clicked = shell::icon_button(ui, icons::INFO)
            .on_hover_text("About leia (F1)")
            .clicked();
        let pressed = ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::F1));
        if (clicked || pressed) && !self.open {
            self.show(Tab::About);
            return true;
        }
        false
    }

    /// Draws the dialog while it is open; answers a place to go to.
    pub fn ui(&mut self, ctx: &egui::Context, facts: &Facts<'_>) -> Option<Nav> {
        if !self.open {
            return None;
        }
        let mut nav = None;
        let mut close = false;
        let closed = dialog::window(ctx, "about", WIDTH, "About leia", "", |ui| {
            if let Some(i) = theme::segmented(ui, &["About", "Notices"], self.tab as usize) {
                self.tab = if i == 0 { Tab::About } else { Tab::Notices };
            }
            let room = (ctx.content_rect().height() - 260.0).max(240.0);
            match self.tab {
                Tab::About => {
                    ScrollArea::vertical()
                        .id_salt("about-scroll")
                        .max_height(room)
                        .auto_shrink([false, true])
                        .show(ui, |ui| {
                            ui.spacing_mut().item_spacing.y = 16.0;
                            self.about(ui, facts, &mut nav);
                        });
                }
                Tab::Notices => notices(ui, room),
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                close = theme::small_button(ui, "Close", Variant::Outline).clicked();
            });
        });
        if closed
            || close
            || nav.is_some()
            || ctx.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape))
        {
            self.open = false;
        }
        nav
    }

    fn about(&mut self, ui: &mut Ui, facts: &Facts<'_>, nav: &mut Option<Nav>) {
        let tr = &crate::words::tr(ui.ctx());
        self.header(ui);
        theme::rule(ui);
        if let Some(version) = &self.answered {
            pair(
                ui,
                "Java",
                &format!(
                    "{} · {} · {}",
                    version.java.version,
                    version.java.vendor,
                    tilde(&version.java.home)
                ),
            );
        }
        pair(ui, "Language", &facts.language.text(tr));
        if let Some(warning) = facts.language.warning(tr) {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::ALERT_TRIANGLE, 14.0, c().amber);
                theme::paragraph(ui, warning, 12.0, c().amber);
            });
        }
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, "Runtimes", 13.0, c().fg, true);
            runtimes_table(ui, facts.runtimes);
            for server in facts.servers {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::icon(ui, icons::DATABASE, 14.0, c().muted_fg);
                    theme::paragraph(ui, server_line(server), 12.0, c().fg);
                });
            }
        });
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, "Open index", 13.0, c().fg, true);
            let Some(opened) = facts.opened else {
                theme::label(ui, "No index open.", 13.0, c().muted_fg, false);
                return;
            };
            pair(ui, "Path", &tilde(&opened.path));
            pair(ui, "Read by", &read_by(tr, opened));
            if let Some(why) = no_reader(opened, facts.missing_runtime) {
                ui.horizontal_top(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::icon(ui, icons::LOCK, 14.0, c().amber);
                    theme::paragraph(ui, why, 12.0, c().amber);
                });
                if facts.missing_runtime.is_some()
                    && theme::small_button(ui, "Install runtimes", Variant::Outline).clicked()
                {
                    *nav = Some(Nav::Runtimes);
                }
            }
        });
    }

    /// leia's mark, name and version, its build, and the project's link.
    fn header(&mut self, ui: &mut Ui) {
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 12.0;
            let (rect, _) = ui.allocate_exact_size(egui::vec2(40.0, 40.0), egui::Sense::hover());
            ui.painter()
                .rect_filled(rect, egui::CornerRadius::same(8), c().primary);
            ui.painter().text(
                rect.center(),
                egui::Align2::CENTER_CENTER,
                "l",
                egui::FontId::new(20.0, theme::semibold()),
                c().primary_fg,
            );
            ui.vertical(|ui| {
                ui.spacing_mut().item_spacing.y = 2.0;
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::label(ui, "leia", 18.0, c().fg, true);
                    if let Some(version) = &self.answered {
                        theme::label(ui, &version.version, 14.0, c().muted_fg, false);
                    }
                });
                let build = self.answered.as_ref().map_or_else(String::new, build_line);
                theme::label(ui, build, 12.0, c().muted_fg, false);
            });
        });
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            theme::icon(ui, icons::EXTERNAL_LINK, 13.0, c().blue);
            let link = theme::label(ui, URL, 12.0, c().blue, false)
                .interact(egui::Sense::click())
                .on_hover_cursor(egui::CursorIcon::PointingHand)
                .on_hover_text("Open in the browser");
            if link.clicked() {
                ui.ctx().open_url(OpenUrl::new_tab(URL));
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                let label = if self.copied { "Copied" } else { "Copy link" };
                if theme::small_button(ui, label, Variant::Ghost).clicked() {
                    ui.ctx().copy_text(URL.to_owned());
                    self.copied = true;
                }
            });
        });
    }
}

/// A label and its value on a line.
fn pair(ui: &mut Ui, label: &str, value: &str) {
    ui.horizontal_top(|ui| {
        ui.spacing_mut().item_spacing.x = 12.0;
        ui.allocate_ui(egui::vec2(96.0, 18.0), |ui| {
            ui.set_width(96.0);
            theme::label(ui, label, 13.0, c().muted_fg, false);
        });
        theme::paragraph(ui, value, 13.0, c().fg);
    });
}

fn runtimes_table(ui: &mut Ui, runtimes: &[RuntimeFolder]) {
    if runtimes.is_empty() {
        theme::spinner(ui, 14.0);
        return;
    }
    Table::new("about-runtimes", &COLUMNS)
        .height(Height::Auto)
        .static_rows()
        .show_copyable(
            ui,
            &Window::whole(runtimes),
            |ui, runtime, column, _| match column {
                0 => {
                    theme::label(ui, &runtime.folder, 13.0, c().fg, true);
                }
                1 => {
                    let lucene = runtime.lucene_version.as_deref().unwrap_or("—");
                    theme::label(ui, lucene, 12.0, c().muted_fg, false);
                }
                2 => {
                    theme::label(ui, reads(&runtime.index_majors), 12.0, c().muted_fg, false);
                }
                3 => {
                    let (label, tone) = state_badge(runtime.state);
                    theme::badge(ui, label, tone);
                }
                _ => {
                    let (text, tone) = where_from(runtime);
                    let color = match tone {
                        Tone::Error => c().red,
                        Tone::Warning => c().amber,
                        _ => c().muted_fg,
                    };
                    theme::truncated(ui, text, 12.0, color, false);
                }
            },
            |runtime| {
                vec![
                    runtime.folder.clone(),
                    runtime.lucene_version.clone().unwrap_or_default(),
                    reads(&runtime.index_majors),
                    state_badge(runtime.state).0.to_owned(),
                    where_from(runtime).0,
                ]
            },
        );
}

/// The licence, leia's NOTICE and leia-gui's crates, each line in Hack, scrolling.
fn notices(ui: &mut Ui, room: f32) {
    theme::paragraph(ui, LICENCE, 13.0, c().muted_fg);
    let lines: Vec<&str> = notice_lines().collect();
    egui::Frame::new()
        .fill(c().bg)
        .stroke(egui::Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(egui::Margin::symmetric(12, 10))
        .show(ui, |ui| {
            ScrollArea::both()
                .id_salt("about-notices")
                .max_height(room - 40.0)
                .auto_shrink([false, true])
                .show_rows(ui, NOTICE_LINE, lines.len(), |ui, range| {
                    ui.spacing_mut().item_spacing.y = 0.0;
                    for line in &lines[range] {
                        ui.add_sized(
                            egui::vec2(ui.available_width(), NOTICE_LINE),
                            egui::Label::new(
                                egui::RichText::new(if line.is_empty() { " " } else { *line })
                                    .monospace()
                                    .size(12.0)
                                    .color(c().fg),
                            )
                            .extend(),
                        );
                    }
                });
        });
}

/// leia's NOTICE, then leia-gui's crates and fonts.
pub fn notice_lines() -> impl Iterator<Item = &'static str> {
    NOTICE.lines().chain(["", ""]).chain(THIRD_PARTY.lines())
}

/// The build: its commit and when it was made, as the day and the minute.
pub fn build_line(version: &VersionResult) -> String {
    let when = version
        .commit_time
        .split_once('T')
        .map(|(day, time)| format!("{day} {}", time.get(..5).unwrap_or(time)))
        .unwrap_or_else(|| version.commit_time.clone());
    format!(
        "A read-only Lucene index inspector · build {}, {when}",
        version.commit
    )
}

/// The index majors a runtime reads, such as `9.x, 10.x`.
pub fn reads(majors: &[i32]) -> String {
    majors
        .iter()
        .map(|m| format!("{m}.x"))
        .collect::<Vec<_>>()
        .join(", ")
}

/// A runtime's state as a badge.
pub fn state_badge(state: RuntimeState) -> (&'static str, Tone) {
    match state {
        RuntimeState::Loaded => ("Loaded", Tone::Success),
        RuntimeState::Missing => ("Missing", Tone::Error),
        RuntimeState::Incomplete => ("Incomplete", Tone::Warning),
        RuntimeState::Refused => ("Refused", Tone::Error),
        RuntimeState::Restart => ("Restart", Tone::Info),
    }
}

/// Where a loaded runtime came from, or why it isn't loaded, with the tone to say it in.
pub fn where_from(runtime: &RuntimeFolder) -> (String, Tone) {
    let problem = runtime.problem.as_deref();
    match runtime.state {
        RuntimeState::Loaded => (
            runtime
                .path
                .as_deref()
                .map_or_else(|| "the jars".to_owned(), tilde),
            Tone::Neutral,
        ),
        RuntimeState::Missing => (
            "Not installed: Runtimes downloads it.".to_owned(),
            Tone::Error,
        ),
        RuntimeState::Incomplete => (
            problem.map_or_else(
                || "A jar is missing: Runtimes downloads it.".to_owned(),
                |jar| format!("{jar} is missing."),
            ),
            Tone::Warning,
        ),
        RuntimeState::Refused => (
            problem.unwrap_or("leia refuses it.").to_owned(),
            Tone::Error,
        ),
        RuntimeState::Restart => (
            "Installed after jars were loaded: it loads when leia starts again.".to_owned(),
            Tone::Info,
        ),
    }
}

fn server_line(server: &ServerRuntimeInfo) -> String {
    let name = server.label.as_deref().unwrap_or("A server");
    format!(
        "{name} at {}: Lucene {}, reads {} first",
        tilde(&server.home),
        server.lucene_version,
        reads(&server.index_majors)
    )
}

/// What reads the open index.
pub fn read_by(tr: &crate::i18n::Tr, opened: &OpenIndexResult) -> String {
    match opened.mode {
        OpenMode::DirectoryOnly => {
            "nothing: opened without a reader, so only its commits and the check work".to_owned()
        }
        OpenMode::Reader => {
            let by = opened
                .server
                .clone()
                .unwrap_or_else(|| format!("Lucene {}", opened.lucene_runtime));
            let docs = opened
                .num_docs
                .map(|n| format!(": {} documents", crate::format::num(tr, n)))
                .unwrap_or_default();
            format!("{by}, with a reader{docs}")
        }
    }
}

/// Why the open index has no reader, where it has none: the failed open's reason, or that it was
/// opened without one.
pub fn no_reader<'a>(opened: &'a OpenIndexResult, missing: Option<&'a str>) -> Option<&'a str> {
    if opened.mode != OpenMode::DirectoryOnly {
        return None;
    }
    Some(match missing {
        Some(message) => shell::without_dir(message, &opened.path),
        None => "It was opened without one.",
    })
}

#[cfg(test)]
mod tests;
