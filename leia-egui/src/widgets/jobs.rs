//! Running work (feature SH-6 of leia's `docs/ui/features.md`): a job where it was started, with
//! how far it is and its Cancel, and the title bar's indicator of every job running, whose popover
//! leads to each job's screen.

use egui::{
    Align, CornerRadius, Frame, Key, Layout, Margin, Modifiers, PopupCloseBehavior, RectAlign,
    Sense, Stroke, Ui, vec2,
};

use super::states::{Action, actions, actions_width};
use crate::{
    icons, keys,
    screens::Nav,
    shell,
    theme::{self, c},
};

/// A job as the widgets show it.
#[derive(Clone, Debug)]
pub struct Job {
    pub label: String,
    /// How far it is; `None` while that isn't known.
    pub fraction: Option<f32>,
    /// What it has done, or why it failed.
    pub detail: String,
    /// The screen it belongs to.
    pub place: Option<Nav>,
    /// Where else its link leads, such as a dialog of its own, by these words; the indicator
    /// answers the job's index when it is clicked.
    pub link: Option<String>,
    pub failed: bool,
    /// It ended well, and stays to be seen.
    pub done: bool,
}

/// The width of the jobs' popover.
const POPOVER: f32 = 360.0;

/// A job's bar: a fraction, a sweep, or full and red once it failed.
fn bar(ui: &mut Ui, job: &Job, width: f32) {
    match (job.failed, job.fraction) {
        (true, _) => theme::progress(ui, width, 1.0, c().red),
        (false, _) if job.done => theme::progress(ui, width, 1.0, c().green),
        (false, Some(fraction)) => theme::progress(ui, width, fraction, c().primary),
        (false, None) => theme::progress_indeterminate(ui, width, c().primary),
    }
}

/// A job where it was started: a spinner (or a cross once it failed), its label, what it has done,
/// its bar, and the actions, Cancel by default. Answers the action clicked.
pub fn job_row(ui: &mut Ui, job: &Job, buttons: &[Action<'_>]) -> Option<usize> {
    theme::row(ui, 36.0, |ui| {
        ui.spacing_mut().item_spacing.x = 12.0;
        if job.failed {
            theme::icon(ui, icons::CIRCLE_X, 15.0, c().red);
        } else if job.done {
            theme::icon(ui, icons::CHECK, 15.0, c().green);
        } else {
            theme::spinner(ui, 15.0);
        }
        let width = ui.available_width() - actions_width(ui, buttons, true) - 12.0;
        ui.allocate_ui_with_layout(vec2(width, 32.0), Layout::top_down(Align::Min), |ui| {
            ui.spacing_mut().item_spacing.y = 8.0;
            labels(ui, job, 13.0);
            bar(ui, job, width);
        });
        if buttons.is_empty() {
            None
        } else {
            actions(ui, buttons, true)
        }
    })
}

/// The label at the left and the detail at the right.
fn labels(ui: &mut Ui, job: &Job, size: f32) {
    theme::row(ui, 17.0, |ui| {
        theme::truncated(ui, &job.label, size, c().fg, true);
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            let color = if job.failed {
                c().red
            } else if job.done {
                c().green
            } else {
                c().muted_fg
            };
            theme::label(ui, &job.detail, 12.0, color, false);
        });
    });
}

/// What the indicator's popover asks for.
#[derive(Default, Debug)]
pub struct JobsAction {
    /// The screen of a job, to go to.
    pub go: Option<Nav>,
    /// A job to cancel, or one that ended to dismiss, by its index.
    pub cancel: Option<usize>,
    /// A job whose link was clicked, by its index.
    pub open: Option<usize>,
}

/// The title bar's indicator of the jobs running, or ended and not seen yet: a spinner (a check once
/// every one ended) and their number, Ctrl+Shift+J or a click opening their popover; `open` opens
/// it (for screenshots). Ctrl+J is the documents' Go to.
pub fn jobs_indicator(ui: &mut Ui, jobs: &[Job], open: bool) -> JobsAction {
    let mut action = JobsAction::default();
    if jobs.is_empty() {
        return action;
    }
    let (rect, response) = ui.allocate_exact_size(vec2(44.0, 28.0), Sense::click());
    let popup_id = egui::Popup::default_response_id(&response);
    let shown = egui::Popup::is_id_open(ui.ctx(), popup_id);
    if shown || response.hovered() {
        ui.painter()
            .rect_filled(rect, CornerRadius::same(theme::RADIUS), c().muted);
    }
    let galley = ui.painter().layout_no_wrap(
        jobs.len().to_string(),
        egui::FontId::new(12.0, theme::semibold()),
        c().fg,
    );
    let spinner = egui::pos2(
        rect.center().x - galley.size().x / 2.0 - 3.0,
        rect.center().y,
    );
    let ended = jobs.iter().all(|job| job.done || job.failed);
    let glyph = if ended { icons::CHECK } else { icons::LOADER };
    theme::paint_icon(ui.painter(), spinner, glyph, 14.0, c().fg);
    ui.painter().galley(
        egui::pos2(spinner.x + 10.0, rect.center().y - galley.size().y / 2.0),
        galley,
        c().fg,
    );
    theme::focus_ring(ui, &response, theme::RADIUS);
    keys::cap(&response, "⇧J");
    let words = if ended { "ended" } else { "running" };
    let response = response
        .on_hover_text(format!("{} {words}", plural(jobs.len())))
        .on_hover_cursor(egui::CursorIcon::PointingHand);
    if open || ui.input_mut(|i| i.consume_key(Modifiers::CTRL | Modifiers::SHIFT, Key::J)) {
        if open {
            egui::Popup::open_id(ui.ctx(), popup_id);
        } else {
            egui::Popup::toggle_id(ui.ctx(), popup_id);
        }
    }
    if shown && ui.input_mut(|i| i.consume_key(Modifiers::NONE, Key::Escape)) {
        egui::Popup::close_id(ui.ctx(), popup_id);
        response.request_focus();
    }
    let frame = Frame::new()
        .fill(c().card)
        .stroke(Stroke::new(1.0, c().border))
        .corner_radius(8)
        .inner_margin(Margin::same(12))
        .shadow(ui.visuals().popup_shadow);
    egui::Popup::from_toggle_button_response(&response)
        .close_behavior(PopupCloseBehavior::CloseOnClickOutside)
        .align(RectAlign::BOTTOM_END)
        .gap(6.0)
        .frame(frame)
        .width(POPOVER - 24.0)
        .show(|ui| {
            ui.set_width(POPOVER - 24.0);
            ui.spacing_mut().item_spacing.y = 4.0;
            theme::row(ui, 20.0, |ui| {
                ui.add_space(6.0);
                let heading = if ended { "ENDED" } else { "RUNNING" };
                ui.label(theme::text(heading, 11.0, c().faint_fg, true).extra_letter_spacing(0.6));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.add_space(6.0);
                    theme::label(ui, plural(jobs.len()), 12.0, c().faint_fg, false);
                });
            });
            for (i, job) in jobs.iter().enumerate() {
                let item = popover_item(ui, i, job);
                if item.cancel {
                    action.cancel = Some(i);
                }
                if item.go {
                    action.go = job.place;
                    if job.place.is_none() {
                        action.open = Some(i);
                    }
                }
            }
        });
    if action.go.is_some() || action.open.is_some() {
        egui::Popup::close_id(ui.ctx(), popup_id);
    }
    action
}

struct Item {
    go: bool,
    cancel: bool,
}

fn popover_item(ui: &mut Ui, index: usize, job: &Job) -> Item {
    let mut item = Item {
        go: false,
        cancel: false,
    };
    Frame::new()
        .inner_margin(Margin::symmetric(6, 8))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.horizontal_top(|ui| {
                ui.spacing_mut().item_spacing.x = 12.0;
                let width = ui.available_width() - 28.0 - 12.0;
                ui.allocate_ui_with_layout(vec2(width, 0.0), Layout::top_down(Align::Min), |ui| {
                    ui.spacing_mut().item_spacing.y = 6.0;
                    labels(ui, job, 13.0);
                    bar(ui, job, width);
                    if let Some(place) = job.place {
                        item.go = place_link(ui, index, place.title());
                    } else if let Some(link) = &job.link {
                        item.go = place_link(ui, index, link);
                    }
                });
                let close = if job.done || job.failed {
                    "Dismiss"
                } else {
                    "Cancel"
                };
                item.cancel = shell::icon_button(ui, icons::X)
                    .on_hover_text(close)
                    .clicked();
            });
        });
    item
}

/// The job's screen, as a link: its name and a chevron.
fn place_link(ui: &mut Ui, index: usize, title: &str) -> bool {
    let response = ui
        .horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 2.0;
            theme::label(ui, title, 12.0, c().muted_fg, false);
            theme::icon(ui, icons::CHEVRON_RIGHT, 12.0, c().faint_fg);
        })
        .response;
    let response = ui.interact(
        response.rect,
        egui::Id::unique(("leia-job-place", index)),
        Sense::click(),
    );
    if response.hovered() {
        ui.painter().hline(
            response.rect.x_range(),
            response.rect.bottom(),
            Stroke::new(1.0, c().muted_fg),
        );
    }
    theme::focus_ring(ui, &response, 4);
    response
        .on_hover_cursor(egui::CursorIcon::PointingHand)
        .clicked()
}

fn plural(n: usize) -> String {
    if n == 1 {
        "1 job".into()
    } else {
        format!("{n} jobs")
    }
}
