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
    i18n::{Arg, Tr},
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
const LICENCE_URL: &str = "https://www.apache.org/licenses/LICENSE-2.0";
/// leia's NOTICE: the libraries in leia.jar and the code adapted from Lucene.
const NOTICE: &str = include_str!("../../../NOTICE"); // not words: a path
/// The crates and fonts of leia-gui, with their licences' texts.
const THIRD_PARTY: &str = include_str!("../../THIRD-PARTY.md"); // not words: a path
const WIDTH: f32 = 640.0;
/// How high both tabs are, so that the dialog keeps its size; a lower window gives them less.
const BODY: f32 = 500.0;
const NOTICE_LINE: f32 = 18.0;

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
    /// The host leia runs on, when it runs on another machine (ADR 0157).
    pub remote: Option<&'a str>,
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
        let tr = crate::words::tr(ui.ctx());
        let clicked = shell::icon_button(ui, icons::INFO)
            .on_hover_text(tr.t_args("gui-about-button", &[Arg::key("key", "F1")]))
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
        let tr = &crate::words::tr(ctx);
        let tabs = [tr.t("common-about-tab"), tr.t("gui-about-tab-notices")];
        let closed = dialog::window(ctx, "about", WIDTH, &tr.t("gui-about-title"), "", |ui| {
            if let Some(i) = theme::segmented(ui, &[&tabs[0], &tabs[1]], self.tab as usize) {
                self.tab = if i == 0 { Tab::About } else { Tab::Notices };
            }
            let body = BODY.min(ctx.content_rect().height() - 260.0).max(160.0);
            let size = egui::vec2(ui.available_width(), body);
            ui.allocate_ui_with_layout(size, egui::Layout::top_down(egui::Align::Min), |ui| {
                ui.set_min_height(body);
                match self.tab {
                    Tab::About => {
                        ScrollArea::vertical()
                            .id_salt("about-scroll")
                            .max_height(body)
                            .auto_shrink([false, false])
                            .show(ui, |ui| {
                                ui.spacing_mut().item_spacing.y = 16.0;
                                self.about(ui, facts, &mut nav);
                            });
                    }
                    Tab::Notices => notices(ui, tr),
                }
            });
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                close =
                    theme::small_button(ui, &tr.t("gui-action-close"), Variant::Outline).clicked();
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
        if let Some(host) = facts.remote {
            pair(
                ui,
                &tr.t("gui-about-runs-on"),
                &tr.t_args("gui-about-remote", &[Arg::text("host", host)]),
            );
        }
        if let Some(version) = &self.answered {
            pair(
                ui,
                &tr.t("gui-about-java"),
                &format!(
                    "{} · {} · {}",
                    version.java.version,
                    version.java.vendor,
                    tilde(&version.java.home)
                ),
            );
        }
        if let Some(used) = crate::renderer::used() {
            let mut text = tr.t_args(
                "gui-about-renderer-value",
                &[
                    Arg::text("backend", &used.backend),
                    Arg::text("adapter", &used.adapter),
                    Arg::text("choice", used.choice.slug()),
                ],
            );
            if let Some(latency) = used.latency {
                let latency = tr.t_args(
                    "gui-about-frame-latency",
                    &[Arg::number("frames", i64::from(latency))],
                );
                text = format!("{text} · {latency}"); // not words: joins two texts
            }
            if used.remote {
                text = format!("{text} · {}", tr.t("gui-about-remote-session")); // not words: joins two texts
            }
            pair(ui, &tr.t("gui-about-renderer"), &text);
        }
        pair(ui, &tr.t("common-language"), &facts.language.text(tr));
        let warnings = facts
            .language
            .warning(tr)
            .into_iter()
            .chain(facts.language.left_out_lines(tr));
        for warning in warnings {
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 8.0;
                theme::icon(ui, icons::ALERT_TRIANGLE, 14.0, c().amber);
                theme::paragraph(ui, warning, 12.0, c().amber);
            });
        }
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("gui-about-runtimes"), 13.0, c().fg, true);
            runtimes_table(ui, tr, facts.runtimes);
            for server in facts.servers {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::icon(ui, icons::DATABASE, 14.0, c().muted_fg);
                    theme::paragraph(ui, server_line(tr, server), 12.0, c().fg);
                });
            }
        });
        ui.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            theme::label(ui, tr.t("gui-about-open-index"), 13.0, c().fg, true);
            let Some(opened) = facts.opened else {
                theme::label(ui, tr.t("gui-about-no-index"), 13.0, c().muted_fg, false);
                return;
            };
            pair(ui, &tr.t("common-path"), &tilde(&opened.path));
            pair(ui, &tr.t("gui-about-read-by"), &read_by(tr, opened));
            if let Some(why) = no_reader(tr, opened, facts.missing_runtime) {
                ui.horizontal_top(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    theme::icon(ui, icons::LOCK, 14.0, c().amber);
                    theme::paragraph(ui, why, 12.0, c().amber);
                });
                if facts.missing_runtime.is_some()
                    && theme::small_button(
                        ui,
                        &tr.t("gui-action-install-runtimes"),
                        Variant::Outline,
                    )
                    .clicked()
                {
                    *nav = Some(Nav::Runtimes);
                }
            }
        });
    }

    /// leia's mark, name and version, its build, and the project's link.
    fn header(&mut self, ui: &mut Ui) {
        let tr = &crate::words::tr(ui.ctx());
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
                    theme::label(ui, "leia", 18.0, c().fg, true); // not words: the product's name
                    if let Some(version) = &self.answered {
                        theme::label(ui, &version.version, 14.0, c().muted_fg, false);
                    }
                });
                let build = self
                    .answered
                    .as_ref()
                    .map_or_else(String::new, |v| build_line(tr, v));
                theme::label(ui, build, 12.0, c().muted_fg, false);
            });
        });
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 6.0;
            theme::icon(ui, icons::EXTERNAL_LINK, 13.0, c().blue);
            let link = theme::label(ui, URL, 12.0, c().blue, false)
                .interact(egui::Sense::click())
                .on_hover_cursor(egui::CursorIcon::PointingHand)
                .on_hover_text(tr.t("gui-about-open-link"));
            if link.clicked() {
                ui.ctx().open_url(OpenUrl::new_tab(URL));
            }
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                let label = tr.t(if self.copied {
                    "gui-about-copied"
                } else {
                    "gui-about-copy-link"
                });
                if theme::small_button(ui, &label, Variant::Ghost).clicked() {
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

fn runtimes_table(ui: &mut Ui, tr: &Tr, runtimes: &[RuntimeFolder]) {
    if runtimes.is_empty() {
        theme::spinner(ui, 14.0);
        return;
    }
    let titles = [
        tr.t("gui-about-runtimes-runtime"),
        tr.t("common-column-lucene"),
        tr.t("gui-about-runtimes-reads"),
        tr.t("gui-about-runtimes-state"),
        tr.t("gui-about-runtimes-from"),
    ];
    let columns = [
        Column::left(&titles[0], Width::Fixed(96.0)),
        Column::left(&titles[1], Width::Fixed(70.0)),
        Column::left(&titles[2], Width::Fixed(76.0)),
        Column::left(&titles[3], Width::Fixed(108.0)),
        Column::left(&titles[4], Width::Fill(1.0)),
    ];
    Table::new("about-runtimes", &columns)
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
                    let (label, tone) = state_badge(tr, runtime.state);
                    theme::badge(ui, &label, tone);
                }
                _ => {
                    let (text, tone) = where_from(tr, runtime);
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
                    state_badge(tr, runtime.state).0,
                    where_from(tr, runtime).0,
                ]
            },
        );
}

/// The licence, leia's NOTICE and leia-gui's crates, each line in Hack, scrolling.
fn notices(ui: &mut Ui, tr: &Tr) {
    theme::paragraph(
        ui,
        tr.t_args("common-about-licensed", &[Arg::text("url", LICENCE_URL)]),
        13.0,
        c().muted_fg,
    );
    let lines: Vec<&str> = notice_lines().collect();
    egui::Frame::new()
        .fill(c().bg)
        .stroke(egui::Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(egui::Margin::symmetric(12, 10))
        .show(ui, |ui| {
            // Before show_rows, which counts the rows with the spacing it finds here.
            ui.spacing_mut().item_spacing.y = 0.0;
            ScrollArea::both()
                .id_salt("about-notices")
                .max_height(ui.available_height())
                .auto_shrink([false, false])
                .show_rows(ui, NOTICE_LINE, lines.len(), |ui, range| {
                    for line in &lines[range] {
                        let size = egui::vec2(ui.available_width(), NOTICE_LINE);
                        let left = egui::Layout::left_to_right(egui::Align::Center);
                        ui.allocate_ui_with_layout(size, left, |ui| {
                            ui.set_min_size(size);
                            ui.add(
                                egui::Label::new(
                                    egui::RichText::new(*line)
                                        .monospace()
                                        .size(12.0)
                                        .color(c().fg),
                                )
                                .extend(),
                            );
                        });
                    }
                });
        });
}

/// leia's NOTICE, then leia-gui's crates and fonts.
pub fn notice_lines() -> impl Iterator<Item = &'static str> {
    NOTICE.lines().chain(["", ""]).chain(THIRD_PARTY.lines())
}

/// The build: its commit and when it was made, as the day and the minute.
pub fn build_line(tr: &Tr, version: &VersionResult) -> String {
    let when = version
        .commit_time
        .split_once('T')
        .map(|(day, time)| format!("{day} {}", time.get(..5).unwrap_or(time)))
        .unwrap_or_else(|| version.commit_time.clone());
    tr.t_args(
        "gui-about-tagline",
        &[
            Arg::text("commit", &version.commit),
            Arg::text("when", when),
        ],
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
pub fn state_badge(tr: &Tr, state: RuntimeState) -> (String, Tone) {
    let (key, tone) = match state {
        RuntimeState::Loaded => ("gui-runtime-state-loaded", Tone::Success),
        RuntimeState::Missing => ("gui-runtime-state-missing", Tone::Error),
        RuntimeState::Incomplete => ("gui-runtime-state-incomplete", Tone::Warning),
        RuntimeState::Refused => ("gui-runtime-state-refused", Tone::Error),
        RuntimeState::Restart => ("gui-runtime-state-restart", Tone::Info),
    };
    (tr.t(key), tone)
}

/// Where a loaded runtime came from, or why it isn't loaded, with the tone to say it in.
pub fn where_from(tr: &Tr, runtime: &RuntimeFolder) -> (String, Tone) {
    let problem = runtime.problem.as_deref();
    match runtime.state {
        RuntimeState::Loaded => (
            runtime
                .path
                .as_deref()
                .map_or_else(|| tr.t("gui-runtime-from-jars"), tilde),
            Tone::Neutral,
        ),
        RuntimeState::Missing => (tr.t("gui-runtime-from-missing"), Tone::Error),
        RuntimeState::Incomplete => (
            problem.map_or_else(
                || tr.t("gui-runtime-from-incomplete"),
                |jar| tr.t_args("gui-runtime-from-incomplete-jar", &[Arg::text("jar", jar)]),
            ),
            Tone::Warning,
        ),
        RuntimeState::Refused => (
            problem.map_or_else(|| tr.t("gui-runtime-from-refused"), str::to_owned),
            Tone::Error,
        ),
        RuntimeState::Restart => (tr.t("gui-runtime-from-restart"), Tone::Info),
    }
}

fn server_line(tr: &Tr, server: &ServerRuntimeInfo) -> String {
    let name = server
        .label
        .clone()
        .unwrap_or_else(|| tr.t("gui-about-server-default"));
    tr.t_args(
        "gui-about-server",
        &[
            Arg::text("name", name),
            Arg::text("home", tilde(&server.home)),
            Arg::text("version", &server.lucene_version),
            Arg::text("majors", reads(&server.index_majors)),
        ],
    )
}

/// What reads the open index.
pub fn read_by(tr: &Tr, opened: &OpenIndexResult) -> String {
    match opened.mode {
        OpenMode::DirectoryOnly => tr.t("gui-about-read-by-nothing"),
        OpenMode::Reader => {
            let by = Arg::text(
                "by",
                opened.server.clone().unwrap_or_else(|| {
                    tr.t_args(
                        "gui-lucene",
                        &[Arg::text("version", &opened.lucene_runtime)],
                    )
                }),
            );
            match opened.num_docs {
                Some(n) => tr.t_args(
                    "gui-about-read-by-reader-docs",
                    &[
                        by,
                        Arg::text("docs", crate::format::counted(tr, "gui-count-documents", n)),
                    ],
                ),
                None => tr.t_args("gui-about-read-by-reader", &[by]),
            }
        }
    }
}

/// Why the open index has no reader, where it has none: the failed open's reason, or that it was
/// opened without one.
pub fn no_reader(tr: &Tr, opened: &OpenIndexResult, missing: Option<&str>) -> Option<String> {
    if opened.mode != OpenMode::DirectoryOnly {
        return None;
    }
    Some(match missing {
        Some(message) => shell::without_dir(message, &opened.path).to_owned(),
        None => tr.t("gui-about-opened-without-reader"),
    })
}

#[cfg(test)]
mod tests;
