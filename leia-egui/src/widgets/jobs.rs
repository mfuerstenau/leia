//! Running work (feature SH-6 of leia's `docs/ui/features.md`): a job where it was started, with
//! how far it is and its Cancel, and the title bar's indicator of every job running, whose popover
//! leads to each job's screen.

use egui::{
    Align, Color32, FontId, Frame, Key, Layout, Margin, Modifiers, PopupCloseBehavior, Rect,
    RectAlign, Sense, Stroke, Ui, vec2,
};

use crate::{screens::Nav, shell};
use leia_widgets::button::{Button, Size};
use leia_widgets::states::{Action, actions, actions_width};
use leia_widgets::{
    icons, keys,
    theme::{self, Variant, c},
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
            labels(ui, job, 13.0, false);
            bar(ui, job, width);
        });
        if buttons.is_empty() {
            None
        } else {
            actions(ui, buttons, true)
        }
    })
}

/// The label at the left and the detail at the right, on one row while both fit. Where they don't,
/// `stack` puts the detail below, wrapped, as the popover has room to; else each is cut short to
/// its share of the row, the label to at least 40 % of it. Answers their rects.
fn labels(ui: &mut Ui, job: &Job, size: f32, stack: bool) -> (Rect, Rect) {
    const GAP: f32 = 8.0;
    let color = if job.failed {
        c().red
    } else if job.done {
        c().green
    } else {
        c().muted_fg
    };
    let width = ui.available_width();
    let measure = |s: &str, font: FontId| {
        ui.painter()
            .layout_no_wrap(s.to_owned(), font, c().fg)
            .size()
            .x
    };
    let label_w = measure(&job.label, FontId::new(size, theme::semibold()));
    let detail_w = measure(&job.detail, FontId::proportional(12.0));
    if job.detail.is_empty() || label_w + GAP + detail_w <= width {
        return one_row(ui, job, size, color, (width - detail_w - GAP).max(0.0));
    }
    if stack {
        let label = theme::row(ui, 17.0, |ui| {
            theme::truncated(ui, &job.label, size, c().fg, true).rect
        });
        let detail = ui
            .scope(|ui| {
                ui.set_max_width(width);
                theme::paragraph(ui, &job.detail, 12.0, color);
            })
            .response
            .rect;
        return (label, detail);
    }
    let label_share = label_w.min(width - GAP - (width * 0.6).min(detail_w));
    one_row(ui, job, size, color, label_share.max(0.0))
}

/// The label cut short to `label_w`, the detail cut short to the rest of the row at its right.
fn one_row(ui: &mut Ui, job: &Job, size: f32, color: Color32, label_w: f32) -> (Rect, Rect) {
    theme::row(ui, 17.0, |ui| {
        let label = ui
            .scope(|ui| {
                ui.set_max_width(label_w);
                theme::truncated(ui, &job.label, size, c().fg, true);
            })
            .response
            .rect;
        let detail = ui
            .with_layout(Layout::right_to_left(Align::Center), |ui| {
                theme::truncated(ui, &job.detail, 12.0, color, false).rect
            })
            .inner;
        (label, detail)
    })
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
    let ended = jobs.iter().all(|job| job.done || job.failed);
    let glyph = if ended { icons::CHECK } else { icons::LOADER };
    let count = jobs.len().to_string();
    let response = Button::new(&count)
        .variant(Variant::Ghost)
        .size(Size::Compact)
        .lead(glyph)
        .popup()
        .show(ui);
    let popup_id = egui::Popup::default_response_id(&response);
    let shown = egui::Popup::is_id_open(ui.ctx(), popup_id);
    keys::cap(&response, "⇧J");
    let tr = &crate::words::tr(ui.ctx());
    let response = response
        .on_hover_text(crate::format::counted(
            tr,
            if ended {
                "gui-jobs-ended"
            } else {
                "gui-jobs-running"
            },
            jobs.len(),
        ))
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
                let heading = tr.t(if ended {
                    "gui-jobs-heading-ended"
                } else {
                    "gui-jobs-heading-running"
                });
                ui.label(theme::text(&heading, 11.0, c().faint_fg, true).extra_letter_spacing(0.6));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.add_space(6.0);
                    theme::label(
                        ui,
                        crate::format::counted(tr, "gui-count-jobs", jobs.len()),
                        12.0,
                        c().faint_fg,
                        false,
                    );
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
    let tr = &crate::words::tr(ui.ctx());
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
                    labels(ui, job, 13.0, true);
                    bar(ui, job, width);
                    if let Some(place) = job.place {
                        item.go = place_link(ui, index, &place.title(tr));
                    } else if let Some(link) = &job.link {
                        item.go = place_link(ui, index, link);
                    }
                });
                let close = tr.t(if job.done || job.failed {
                    "gui-action-dismiss"
                } else {
                    "gui-action-cancel"
                });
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

#[cfg(test)]
mod tests {
    use super::*;
    use egui::{Pos2, RawInput, Rect};
    use leia_widgets::theme::Theme;

    fn job(label: &str, detail: &str) -> Job {
        Job {
            label: label.into(),
            fraction: None,
            detail: detail.into(),
            place: None,
            link: None,
            failed: false,
            done: true,
        }
    }

    /// The label's rect and the detail's, laid out `width` wide, stacked or not.
    fn laid_out(job: &Job, width: f32, stack: bool) -> (Rect, Rect) {
        let ctx = egui::Context::default();
        theme::apply(&ctx, Theme::ZincDark, true);
        let mut rects = (Rect::NOTHING, Rect::NOTHING);
        // Twice: the fonts are there from the second pass on.
        for _ in 0..2 {
            let input = RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, vec2(800.0, 600.0))),
                ..RawInput::default()
            };
            let mut output = ctx.run_ui(input, |ui| {
                ui.allocate_ui_with_layout(
                    vec2(width, 200.0),
                    Layout::top_down(Align::Min),
                    |ui| {
                        rects = labels(ui, job, 13.0, stack);
                    },
                );
            });
            output.textures_delta.clear();
        }
        rects
    }

    const LONG: &str = "Exported 2,000,000 terms to ~/Work/leia/leia-egui/target/sshd/key-terms.txt on this computer";

    #[test]
    fn a_long_detail_goes_below_the_label_in_the_popover() {
        let (label, detail) = laid_out(&job("Exporting the terms of key", LONG), 308.0, true);
        assert!(!label.intersects(detail), "{label:?} {detail:?}");
        assert!(detail.top() >= label.bottom(), "{label:?} {detail:?}");
        assert!(detail.right() <= 308.0 + 0.5, "{detail:?}");
    }

    #[test]
    fn a_long_detail_shares_the_row_where_it_can_t_stack() {
        let (label, detail) = laid_out(&job("Exporting the terms of key", LONG), 308.0, false);
        assert!(!label.intersects(detail), "{label:?} {detail:?}");
        assert!(label.width() > 40.0, "{label:?}");
        assert!(detail.right() <= 308.0 + 0.5, "{detail:?}");
    }

    #[test]
    fn a_short_detail_stays_on_the_label_s_row() {
        let (label, detail) = laid_out(&job("Counting the terms of key", "12 %"), 308.0, true);
        assert!(!label.intersects(detail), "{label:?} {detail:?}");
        assert!(
            (label.center().y - detail.center().y).abs() < 2.0,
            "{label:?} {detail:?}"
        );
    }
}
