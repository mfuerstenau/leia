//! The window shown when leia can't start, or ends: why, in leia's own words (its script's
//! stderr), and what helps. The GUI can't go on without leia, so it offers only to quit.

use std::path::{Path, PathBuf};

use egui::{Frame, Margin, Panel, Ui};

use crate::{
    rpc::Ended,
    shell, theme,
    theme::{Tone, Variant},
    window,
};

pub struct Failure {
    pub title: String,
    pub lines: Vec<String>,
    pub leia: PathBuf,
}

impl Failure {
    /// The script couldn't be run at all, such as when it isn't there.
    pub fn not_started(leia: &Path, error: &anyhow::Error) -> Self {
        Failure {
            title: "leia didn't start".into(),
            lines: vec![format!("{error:#}")],
            leia: leia.to_owned(),
        }
    }

    /// leia ran and ended, such as when its script found no Java 25.
    pub fn ended(leia: &Path, ended: &Ended) -> Self {
        let mut lines = ended.stderr.clone();
        lines.push(format!("leia ended: {}", ended.status));
        Failure {
            title: "leia ended".into(),
            lines,
            leia: leia.to_owned(),
        }
    }
}

/// Draws the whole window: a title bar to move and close it, and the failure.
pub fn ui(ui: &mut Ui, frameless: bool, failure: &Failure) {
    Panel::top("failure-titlebar")
        .exact_size(window::BAR)
        .resizable(false)
        .frame(Frame::new().fill(theme::c().bg))
        .show(ui, |ui| {
            if frameless {
                window::drag_area(ui, ui.max_rect(), "failure-drag");
            }
            ui.horizontal_centered(|ui| {
                ui.add_space(16.0);
                theme::label(ui, "leia", 13.0, theme::c().fg, true);
                if frameless {
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.spacing_mut().item_spacing.x = 0.0;
                        // Right to left here: close is the one that matters.
                        if shell::icon_button(ui, crate::icons::X).clicked() {
                            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
                        }
                    });
                }
            });
        });
    egui::CentralPanel::default()
        .frame(Frame::new().fill(theme::c().bg).inner_margin(Margin::same(40)))
        .show(ui, |ui| {
            egui::ScrollArea::vertical().show(ui, |ui| {
                ui.set_max_width(640.0);
                ui.spacing_mut().item_spacing.y = 20.0;
                theme::page_header(
                    ui,
                    &failure.title,
                    "leia-gui shows indexes through leia, which it starts with `leia --rpc`. \
                     Without it, it can't go on.",
                );
                theme::card(ui, |ui| {
                    ui.horizontal(|ui| {
                        theme::badge(ui, "Script", Tone::Neutral);
                        ui.add(
                            egui::Label::new(theme::text(
                                failure.leia.display().to_string(),
                                13.0,
                                theme::c().fg,
                                false,
                            ))
                            .truncate(),
                        );
                    });
                    Frame::new()
                        .fill(theme::c().muted)
                        .corner_radius(theme::RADIUS)
                        .inner_margin(Margin::same(12))
                        .show(ui, |ui| {
                            ui.set_width(ui.available_width());
                            ui.spacing_mut().item_spacing.y = 2.0;
                            for line in &failure.lines {
                                ui.add(
                                    egui::Label::new(
                                        egui::RichText::new(line)
                                            .monospace()
                                            .color(theme::c().fg),
                                    )
                                    .wrap(),
                                );
                            }
                        });
                    ui.vertical(|ui| {
                        ui.spacing_mut().item_spacing.y = 6.0;
                        theme::label(ui, "What helps", 13.0, theme::c().fg, true);
                        for hint in [
                            "leia needs Java 25: set JAVA_HOME to it, or put its java on PATH.",
                            "leia-gui runs the leia script beside it; --leia <script> names another.",
                            "leia writes what went wrong to leia.log, in its state folder \
                             (~/.local/state/leia, or %LOCALAPPDATA%\\leia).",
                        ] {
                            theme::paragraph(ui, format!("· {hint}"), 13.0, theme::c().muted_fg);
                        }
                    });
                    theme::row(ui, 36.0, |ui| {
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if theme::button(ui, "Quit", Variant::Primary).clicked() {
                                ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
                            }
                        });
                    });
                });
            });
        });
}

/// The app when leia couldn't be started at all.
pub struct FailedApp {
    pub failure: Failure,
    pub frameless: bool,
}

impl eframe::App for FailedApp {
    fn ui(&mut self, ui: &mut Ui, _frame: &mut eframe::Frame) {
        self::ui(ui, self.frameless, &self.failure);
        if self.frameless {
            window::outline(ui.ctx());
            window::resize_edges(ui.ctx());
        }
    }
}
